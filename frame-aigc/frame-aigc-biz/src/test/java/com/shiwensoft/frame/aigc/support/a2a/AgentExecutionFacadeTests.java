package com.shiwensoft.frame.aigc.support.a2a;

import com.shiwensoft.frame.aigc.config.properties.A2aAgentProperties;
import com.shiwensoft.frame.aigc.constant.AgentRunStatus;
import com.shiwensoft.frame.aigc.entity.AiSkillsEntity;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.attachment.SkillAttachmentException;
import com.shiwensoft.frame.aigc.support.attachment.SkillAttachmentWorkspaceService;
import com.shiwensoft.frame.aigc.support.attachment.SkillAttachmentWorkspaceService.Attachment;
import com.shiwensoft.frame.aigc.support.attachment.SkillAttachmentWorkspaceService.AttachmentKind;
import com.shiwensoft.frame.aigc.support.attachment.SkillAttachmentWorkspaceService.AttachmentSnapshot;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import com.shiwensoft.frame.common.security.util.NonWebTokenContextHolder;
import com.shiwensoft.frame.aigc.service.AiBillService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AgentExecutionFacadeTests {

	private final A2aAgentProperties properties = new A2aAgentProperties();

	@Mock
	private AgentContextManager contextManager;

	@Mock
	private AgentWorkspaceManager workspaceManager;

	@Mock
	private AioAgentRuntime runtime;

	@Mock
	private ScenarioInstructionRenderer instructionRenderer;

	@Mock
	private SkillAttachmentWorkspaceService attachmentWorkspaceService;

	@Mock
	private ModelProvider modelProvider;

	@Mock
	private AiBillService billService;

	private AgentExecutionFacade facade;

	@BeforeEach
	void setUp() {
		facade = new AgentExecutionFacade(properties, contextManager, workspaceManager, runtime, attachmentWorkspaceService,
				instructionRenderer, modelProvider, billService);
	}

	@AfterEach
	void clearRequestContext() {
		NonWebTokenContextHolder.clear();
		TenantContextHolder.clear();
	}

	@Test
	void emitsFailedCompletionWhenContextStartupFails() throws Exception {
		AgentExecutionRequest request = AgentExecutionRequest.builder()
			.scenario(AgentScenario.SUPER_AGENT)
			.contextId("run-1")
			.model(model())
			.username("tester")
			.build();
		when(contextManager.acquire(any(), anyString()))
			.thenThrow(new AgentExecutionException("A2A 容器启动失败"));

		List<AgentExecutionEvent> events = facade.execute(request)
			.filter(event -> event.type() != AgentEventType.STATUS).collectList().block();

		assertThat(events).extracting(AgentExecutionEvent::type)
			.containsExactly(AgentEventType.ERROR, AgentEventType.COMPLETED);
		assertThat(events.get(0).content()).isEqualTo("A2A 容器启动失败");
		assertThat(events.get(1).agentInfo().getStatus()).isEqualTo(AgentRunStatus.FAILED.getCode());
		assertThat(events.get(1).agentInfo().getError()).isEqualTo("A2A 容器启动失败");
	}

	@Test
	void emitsFailedCompletionWhenRequestValidationFails() {
		List<AgentExecutionEvent> events = facade.execute(null).collectList().block();

		assertThat(events).extracting(AgentExecutionEvent::type)
			.containsExactly(AgentEventType.ERROR, AgentEventType.COMPLETED);
		assertThat(events.get(1).agentInfo().getStatus()).isEqualTo(AgentRunStatus.FAILED.getCode());
		assertThat(events.get(1).agentInfo().getError()).isEqualTo("Agent 执行场景不能为空");
	}

	@Test
	void removesCreatedContextWhenSkillPreparationFails() throws Exception {
		Path workspace = Path.of("/tmp/frame-a2a-startup-failure");
		AgentExecutionContext context = new AgentExecutionContext("run-2", AgentScenario.SUPER_AGENT,
				workspace);
		AiSkillsEntity skill = new AiSkillsEntity();
		AgentExecutionRequest request = AgentExecutionRequest.builder()
			.scenario(AgentScenario.SUPER_AGENT)
			.contextId("run-2")
			.model(model())
			.username("tester")
			.skills(List.of(skill))
			.build();
		when(contextManager.acquire(any(), anyString())).thenReturn(context);
		doThrow(new IOException("skill export failed")).when(workspaceManager)
			.prepareSkills(same(context), anyList());

		List<AgentExecutionEvent> events = facade.execute(request)
			.filter(event -> event.type() != AgentEventType.STATUS).collectList().block();

		assertThat(events).extracting(AgentExecutionEvent::type)
			.containsExactly(AgentEventType.ERROR, AgentEventType.COMPLETED);
		assertThat(events.get(1).agentInfo().getStatus()).isEqualTo(AgentRunStatus.FAILED.getCode());
		verify(contextManager, timeout(1000)).remove(context);
	}

	@Test
	void removesCreatedContextWhenAttachmentPreparationFails() throws Exception {
		Path workspace = Path.of("/tmp/frame-a2a-attachment-failure");
		AgentExecutionContext context = new AgentExecutionContext("run-3", AgentScenario.SUPER_AGENT,
				workspace);
		Attachment attachment = new Attachment(AttachmentKind.FILE, "stored-file", "/file", "需求.md", "md",
				"attachments/需求.md", true);
		AttachmentSnapshot attachments = new AttachmentSnapshot(List.of(attachment));
		AgentExecutionRequest request = AgentExecutionRequest.builder()
			.scenario(AgentScenario.SUPER_AGENT)
			.contextId("run-3")
			.model(model())
			.username("tester")
			.attachments(attachments)
			.build();
		when(contextManager.acquire(any(), anyString())).thenReturn(context);
		doThrow(new SkillAttachmentException("附件下载失败")).when(attachmentWorkspaceService)
			.transfer(same(attachments), any());

		List<AgentExecutionEvent> events = facade.execute(request)
			.filter(event -> event.type() != AgentEventType.STATUS).collectList().block();

		assertThat(events).extracting(AgentExecutionEvent::type)
			.containsExactly(AgentEventType.ERROR, AgentEventType.COMPLETED);
		assertThat(events.get(0).content()).contains("附件下载失败");
		verify(contextManager, timeout(1000)).remove(context);
		verify(attachmentWorkspaceService).transfer(same(attachments), any());
	}

	@Test
	void streamsStartupStatusBeforeStartupCompletesWithoutAddingAnswerText() throws Exception {
		var request = AgentExecutionRequest.builder().scenario(AgentScenario.SUPER_AGENT)
			.contextId("progress").username("tester").model(model()).build();
		var context = new AgentExecutionContext("progress", AgentScenario.SUPER_AGENT, Path.of("/workspace/tester"));
		when(contextManager.acquire(any(), anyString())).thenReturn(context);
		var entered = new java.util.concurrent.CountDownLatch(1);
		var release = new java.util.concurrent.CountDownLatch(1);
		var finished = new java.util.concurrent.CountDownLatch(1);
		org.mockito.Mockito.doAnswer(invocation -> {
			java.util.function.Consumer<String> progress = invocation.getArgument(2);
			progress.accept("AGENT_STARTING");
			entered.countDown();
			release.await(5, java.util.concurrent.TimeUnit.SECONDS);
			throw new AgentExecutionException("启动失败");
		}).when(contextManager).connect(same(context), any(), any());
		var frames = new java.util.concurrent.CopyOnWriteArrayList<com.shiwensoft.frame.aigc.dto.AiMessageResultDTO>();
		var subscription = facade.execute(request).map(new AgentMessageMapper()::toDto)
			.subscribe(frames::add, error -> finished.countDown(), finished::countDown);
		try {
			assertThat(entered.await(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
			assertThat(frames).extracting(frame -> frame.getAgentInfo().getPhase())
				.containsExactly("SANDBOX_PREPARING", "AGENT_STARTING");
			assertThat(frames).allSatisfy(frame -> {
				assertThat(frame.getMessage()).isNull();
				assertThat(frame.getReasoningContent()).isNull();
				assertThat(frame.isFinish()).isFalse();
			});
			release.countDown();
			assertThat(finished.await(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
			assertThat(frames.get(frames.size() - 1).getAgentInfo().getStatus()).isEqualTo(AgentRunStatus.FAILED.getCode());
			assertThat(frames.get(frames.size() - 1).getAgentInfo().getPhase()).isNull();
		}
		finally {
			release.countDown();
			subscription.dispose();
		}
	}

	private static AiModelEntity model() {
		AiModelEntity model = new AiModelEntity();
		model.setModelName("test-model");
		model.setBaseUrl("http://localhost/v1");
		model.setApiKey("test-key");
		return model;
	}

}
