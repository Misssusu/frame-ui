package com.shiwensoft.frame.aigc.support.rule;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.constant.ModelTypeEnums;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.entity.AiSkillsEntity;
import com.shiwensoft.frame.aigc.service.AiSkillsService;
import com.shiwensoft.frame.aigc.support.a2a.AgentExecutionFacade;
import com.shiwensoft.frame.aigc.support.a2a.AgentExecutionRequest;
import com.shiwensoft.frame.aigc.support.a2a.AgentMessageMapper;
import com.shiwensoft.frame.aigc.support.attachment.SkillAttachmentWorkspaceService;
import com.shiwensoft.frame.aigc.support.attachment.SkillAttachmentWorkspaceService.Attachment;
import com.shiwensoft.frame.aigc.support.attachment.SkillAttachmentWorkspaceService.AttachmentKind;
import com.shiwensoft.frame.aigc.support.attachment.SkillAttachmentWorkspaceService.AttachmentSnapshot;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Flux;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SkillsChatRuleTests {

	@Mock
	private AgentExecutionFacade agentExecutionFacade;

	@Mock
	private AgentMessageMapper agentMessageMapper;

	@Mock
	private AiSkillsService aiSkillsService;

	@Mock
	private SkillAttachmentWorkspaceService attachmentWorkspaceService;

	@Mock
	private ModelProvider modelProvider;

	private SkillsChatRule rule;

	@BeforeEach
	void setUp() {
		rule = new SkillsChatRule(agentExecutionFacade, agentMessageMapper, aiSkillsService,
				attachmentWorkspaceService, modelProvider);
	}

	@Test
	void processCreatesEphemeralContextForBlankConversation() {
		AiModelEntity model = new AiModelEntity();
		model.setName("OpenAI:selected-model");
		model.setModelName("selected-model");
		model.setBaseUrl("https://selected.invalid/v1");
		model.setApiKey("fixture-key");
		when(modelProvider.resolveRuntimeModel(model.getName(), ModelTypeEnums.CHAT)).thenReturn(model);
		Attachment attachment = new Attachment(AttachmentKind.FILE, "stored-file", "/file", "需求.md", "md",
				"attachments/需求.md", true);
		AttachmentSnapshot attachments = new AttachmentSnapshot(List.of(attachment));
		when(attachmentWorkspaceService.resolve(any())).thenReturn(attachments);
		when(attachmentWorkspaceService.renderPromptContext(attachments)).thenReturn("\n附件：attachments/需求.md");
		AiSkillsEntity skill = new AiSkillsEntity();
		skill.setSkillId(1L);
		skill.setName("review");
		skill.setSkillEnabled("1");
		when(aiSkillsService.list(any(Wrapper.class))).thenReturn(List.of(skill));
		when(agentExecutionFacade.execute(any())).thenReturn(Flux.empty());
		ChatMessageDTO message = new ChatMessageDTO();
		message.setContent("检查代码");
		message.setConversationId(" ");
		message.setModelName(model.getName());

		rule.process(message).collectList().block();

		ArgumentCaptor<AgentExecutionRequest> requestCaptor = ArgumentCaptor.forClass(AgentExecutionRequest.class);
		verify(agentExecutionFacade).execute(requestCaptor.capture());
		assertThat(requestCaptor.getValue().getContextId()).isNotBlank();
		assertThat(requestCaptor.getValue().getModel()).isSameAs(model);
		assertThat(requestCaptor.getValue().getAttachments()).isSameAs(attachments);
		assertThat(requestCaptor.getValue().getUserPrompt()).contains("attachments/需求.md");
		assertThat(requestCaptor.getValue().isCloseAfterTurn()).isTrue();
	}

	@Test
	void heartbeatCancelsSilentAgentWithoutStartingItTwice() {
		AiModelEntity model = new AiModelEntity();
		model.setModelName("fixture-model");
		model.setBaseUrl("https://fixture.invalid/v1");
		model.setApiKey("fixture-key");
		when(modelProvider.resolveRuntimeModel(null, ModelTypeEnums.CHAT)).thenReturn(model);
		when(attachmentWorkspaceService.resolve(any())).thenReturn(AttachmentSnapshot.empty());
		when(aiSkillsService.list(any(Wrapper.class))).thenReturn(List.of(new AiSkillsEntity()));
		AtomicInteger subscriptions = new AtomicInteger();
		AtomicBoolean cancelled = new AtomicBoolean();
		when(agentExecutionFacade.execute(any())).thenReturn(Flux.<com.shiwensoft.frame.aigc.support.a2a.AgentExecutionEvent>never()
			.doOnSubscribe(ignored -> subscriptions.incrementAndGet()).doOnCancel(() -> cancelled.set(true)));
		ChatMessageDTO message = new ChatMessageDTO();
		message.setContent("执行长时间命令");
		message.setConversationId("heartbeat-test");

		AiMessageResultDTO heartbeat = rule.process(message).blockFirst(Duration.ofSeconds(8));

		assertThat(heartbeat).isNotNull();
		assertThat(heartbeat.getMessage()).isNull();
		assertThat(heartbeat.getToolInfo()).isNull();
		assertThat(subscriptions.get()).isEqualTo(1);
		assertThat(cancelled.get()).isTrue();
	}

	@Test
	void processRejectsBlankTaskDescription() {
		ChatMessageDTO message = new ChatMessageDTO();
		message.setContent(" ");

		List<AiMessageResultDTO> results = rule.process(message).collectList().block();

		assertThat(results).hasSize(1);
		assertThat(results.get(0).getMessage()).isEqualTo("请输入任务说明");
		verify(attachmentWorkspaceService, never()).resolve(any());
		verify(agentExecutionFacade, never()).execute(any());
	}

	@Test
	void rejectsUnavailableSelectionInsteadOfUsingFallbackModel() {
		when(attachmentWorkspaceService.resolve(any())).thenReturn(AttachmentSnapshot.empty());
		when(aiSkillsService.list(any(Wrapper.class))).thenReturn(List.of(new AiSkillsEntity()));
		AiModelEntity fallback = new AiModelEntity();
		fallback.setModelName("deepseek-v4-flash");
		fallback.setBaseUrl("https://fallback.invalid/v1");
		fallback.setApiKey("fixture-key");
		when(modelProvider.resolveRuntimeModel("missing-model", ModelTypeEnums.CHAT)).thenReturn(fallback);
		ChatMessageDTO message = new ChatMessageDTO();
		message.setContent("检查代码");
		message.setModelName("missing-model");

		List<AiMessageResultDTO> results = rule.process(message).collectList().block();

		assertThat(results).hasSize(1);
		assertThat(results.get(0).getMessage()).contains("所选模型不可用");
		verify(agentExecutionFacade, never()).execute(any());
	}

}
