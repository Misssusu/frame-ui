package com.shiwensoft.frame.aigc.support.ilink;

import com.shiwensoft.frame.aigc.constant.AiChatConstants;
import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.dto.VisibilitySubject;
import com.shiwensoft.frame.aigc.entity.AiIlinkUserBindEntity;
import com.shiwensoft.frame.aigc.service.AiDatasetService;
import com.shiwensoft.frame.aigc.service.AiIlinkUserBindService;
import com.shiwensoft.frame.aigc.service.ChatService;
import com.shiwensoft.frame.aigc.support.visibility.VisibilitySubjectResolver;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.core.util.R;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Flux;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link ILinkKnowledgeChatService} 单元测试。
 *
 * @author frame
 * @date 2026/06/16
 */
@ExtendWith(MockitoExtension.class)
class ILinkKnowledgeChatServiceTests {

	@Mock
	private AiIlinkUserBindService bindService;

	@Mock
	private AiDatasetService datasetService;

	@Mock
	private VisibilitySubjectResolver subjectResolver;

	@Mock
	private ChatService chatService;

	private ILinkKnowledgeChatService service;

	@BeforeEach
	void setUp() {
		service = new ILinkKnowledgeChatService(bindService, chatService, subjectResolver, datasetService);
	}

	@Test
	void chatReturnsUnboundMessageWhenBindMissing() {
		AiIlinkUserBindEntity session = session();
		when(bindService.getEnabledBind(session, "u@im.wechat")).thenReturn(null);

		String answer = service.chat(session, "u@im.wechat", "你好");

		assertThat(answer).contains("未绑定");
	}

	@Test
	void chatReturnsNoDatasetMessageWhenDatasetMissing() {
		AiIlinkUserBindEntity session = session();
		AiIlinkUserBindEntity bind = bind();
		when(bindService.getEnabledBind(session, "u@im.wechat")).thenReturn(bind);
		when(datasetService.canAccess(eq(10L), any())).thenReturn(false);

		String answer = service.chat(session, "u@im.wechat", "你好");

		assertThat(answer).contains("未配置可访问知识库");
	}

	@Test
	void chatAggregatesMessagesWhenDatasetIsAccessible() {
		AiIlinkUserBindEntity session = session();
		AiIlinkUserBindEntity bind = bind();
		when(bindService.getEnabledBind(session, "u@im.wechat")).thenReturn(bind);
		when(datasetService.canAccess(eq(10L), any())).thenReturn(true);
		when(subjectResolver.forUser(1L))
			.thenReturn(new VisibilitySubject(1L, List.of(2L), List.of(3L), List.of(20L, 30L)));
		when(chatService.saveInternalConnectionParams(any(), eq(1L), eq("admin"), eq(1L))).thenReturn(R.ok(99L));
		when(chatService.chatList(99L))
			.thenReturn(Flux.just(new AiMessageResultDTO("你好"), new AiMessageResultDTO("，这是答案")));

		String answer = service.chat(session, "u@im.wechat", "你好");

		assertThat(answer).isEqualTo("你好，这是答案");

		ArgumentCaptor<ChatMessageDTO> captor = ArgumentCaptor.forClass(ChatMessageDTO.class);
		verify(chatService).saveInternalConnectionParams(captor.capture(), eq(1L), eq("admin"), eq(1L));
		assertThat(captor.getValue().getExtDetails().getChannel()).isEqualTo(AiChatConstants.CHANNEL_ILINK);
		assertThat(captor.getValue().getExtDetails().getRoleIds()).containsExactly(20L, 30L);
		assertThat(captor.getValue().getExtDetails().getVisibilitySubject().deptIds()).containsExactly(2L);
		assertThat(captor.getValue().getExtDetails().getVisibilitySubject().postIds()).containsExactly(3L);
		verify(chatService).chatList(99L);
	}

	@Test
	void chatStopsWhenIdentityCannotBeResolved() {
		AiIlinkUserBindEntity session = session();
		when(bindService.getEnabledBind(session, "u@im.wechat")).thenReturn(bind());
		when(subjectResolver.forUser(1L)).thenThrow(new IllegalStateException("用户不匹配"));
		assertThat(service.chat(session, "u@im.wechat", "你好")).contains("稍后重试");
		verifyNoInteractions(chatService);
	}

	private AiIlinkUserBindEntity session() {
		AiIlinkUserBindEntity session = new AiIlinkUserBindEntity();
		session.setTenantId(1L);
		session.setBotId("bot");
		session.setBotToken("bot-token");
		return session;
	}

	private AiIlinkUserBindEntity bind() {
		AiIlinkUserBindEntity bind = new AiIlinkUserBindEntity();
		bind.setId(100L);
		bind.setTenantId(1L);
		bind.setBotId("bot");
		bind.setBotToken("bot-token");
		bind.setIlinkUserId("u@im.wechat");
		bind.setUserId(1L);
		bind.setUsername("admin");
		bind.setDefaultDatasetId(10L);
		bind.setBindStatus(ILinkStatusConstants.BIND_BOUND);
		bind.setBotLoginStatus(ILinkStatusConstants.BOT_LOGGED_IN);
		bind.setEnabled(YesNoEnum.YES.getCode());
		bind.setLatestContextToken("context-token");
		return bind;
	}

}
