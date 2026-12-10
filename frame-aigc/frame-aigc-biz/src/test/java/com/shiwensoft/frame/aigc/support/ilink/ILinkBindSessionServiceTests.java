package com.shiwensoft.frame.aigc.support.ilink;

import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.entity.AiIlinkUserBindEntity;
import com.shiwensoft.frame.aigc.service.AiIlinkUserBindService;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import com.shiwensoft.frame.common.security.service.FrameUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ILinkBindSessionService} 单元测试。
 *
 * @author frame
 * @date 2026/06/16
 */
@ExtendWith(MockitoExtension.class)
class ILinkBindSessionServiceTests {

    @Mock
    private AiIlinkUserBindService bindService;

    @Mock
    private ILinkBotLoginService loginService;

    @Mock
    private ILinkBindSessionCache bindSessionCache;

    private AiKnowledgeProperties properties;

    private ILinkBindSessionService service;

    @BeforeEach
    void setUp() {
        TenantContextHolder.clear();
        properties = new AiKnowledgeProperties();
        service = new ILinkBindSessionService(bindService, loginService, bindSessionCache, properties);
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void createReturnsQrCodeAndSavesPendingBind() {
        properties.getIlink().setEnabled(true);
        when(loginService.createLoginQrCode(any(AiIlinkUserBindEntity.class))).thenReturn("qr-content");

        ILinkBindSessionCreateResponse result = service.create(10L, user());

        assertThat(result.isReady()).isTrue();
        assertThat(result.getScene()).isNotBlank();
        assertThat(result.getCode()).isEqualTo(result.getScene());
        assertThat(result.getQrCodeContent()).isEqualTo("qr-content");
        assertThat(result.getBindStatus()).isEqualTo(ILinkStatusConstants.BIND_WAIT_SCAN);
        assertThat(result.getBotLoginStatus()).isEqualTo(ILinkStatusConstants.BOT_WAIT_SCAN);
        assertThat(result.getDatasetId()).isEqualTo(10L);
        assertThat(result.getUserId()).isEqualTo(2L);
        assertThat(result.getUsername()).isEqualTo("admin");

        ArgumentCaptor<AiIlinkUserBindEntity> captor = ArgumentCaptor.forClass(AiIlinkUserBindEntity.class);
        verify(bindSessionCache).save(captor.capture(), anyLong());
        AiIlinkUserBindEntity bind = captor.getValue();
        verify(loginService).createLoginQrCode(bind);
        verify(bindService, never()).save(any(AiIlinkUserBindEntity.class));
        assertThat(bind.getId()).isNotNull();
        assertThat(bind.getTenantId()).isEqualTo(1L);
        assertThat(bind.getUserId()).isEqualTo(2L);
        assertThat(bind.getUsername()).isEqualTo("admin");
        assertThat(bind.getDefaultDatasetId()).isEqualTo(10L);
        assertThat(bind.getBindScene()).isEqualTo(result.getScene());
        assertThat(bind.getBindStatus()).isEqualTo(ILinkStatusConstants.BIND_WAIT_SCAN);
        assertThat(bind.getBotLoginStatus()).isEqualTo(ILinkStatusConstants.BOT_WAIT_SCAN);
        assertThat(bind.getEnabled()).isEqualTo(YesNoEnum.YES.getCode());
        assertThat(bind.getBindExpireTime()).isEqualTo(result.getExpireTime());
        assertThat(bind.getBindExpireTime()).isAfter(LocalDateTime.now());
        assertThat(bind.getRemark()).contains("10");
    }

	@Test
	void createRetriesWhenSceneDuplicatedInCache() {
		properties.getIlink().setEnabled(true);
		when(bindSessionCache.getByScene(anyString()))
				.thenReturn(waitingScanBind())
                .thenReturn(null);
        when(loginService.createLoginQrCode(any(AiIlinkUserBindEntity.class))).thenReturn("qr-content");

        ILinkBindSessionCreateResponse result = service.create(10L, user());

		assertThat(result.isReady()).isTrue();
		verify(bindSessionCache).save(any(AiIlinkUserBindEntity.class), anyLong());
	}

	@Test
	void createRetriesWhenSceneDuplicatedInDatabase() {
		properties.getIlink().setEnabled(true);
		when(bindService.getByScene(anyString()))
				.thenReturn(boundBind())
				.thenReturn(null);
		when(loginService.createLoginQrCode(any(AiIlinkUserBindEntity.class))).thenReturn("qr-content");

		ILinkBindSessionCreateResponse result = service.create(10L, user());

		assertThat(result.isReady()).isTrue();
		verify(bindSessionCache).save(any(AiIlinkUserBindEntity.class), anyLong());
		verify(bindService, never()).save(any(AiIlinkUserBindEntity.class));
	}

	@Test
	void getStatusReturnsWaitingMessageBind() {
		AiIlinkUserBindEntity bind = waitingMessageBind();
		when(bindSessionCache.getByScene("SCENE123")).thenReturn(bind);

        ILinkBindSessionStatusResponse result = service.getStatus("SCENE123", user());

        assertThat(result.getStatus()).isEqualTo(ILinkStatusConstants.FRONT_PENDING);
        assertThat(result.isWaitingMessage()).isTrue();
        assertThat(result.getMessage()).isEqualTo("请在微信中发送任意消息完成绑定");
        assertThat(result.getScene()).isEqualTo("SCENE123");
        assertThat(result.getBindStatus()).isEqualTo(ILinkStatusConstants.BIND_WAIT_MESSAGE);
        assertThat(result.getBotLoginStatus()).isEqualTo(ILinkStatusConstants.BOT_LOGGED_IN);
        assertThat(result.getTenantId()).isEqualTo(1L);
        assertThat(result.getUserId()).isEqualTo(2L);
        assertThat(result.getDatasetId()).isEqualTo(10L);
        verify(bindService, never()).getByScene("SCENE123");
    }

    @Test
    void getStatusReturnsBoundBindAfterLoginSuccess() {
        AiIlinkUserBindEntity bind = boundBind();
        when(bindService.getByScene("SCENE123")).thenReturn(bind);

        ILinkBindSessionStatusResponse result = service.getStatus("SCENE123", user());

        assertThat(result.getStatus()).isEqualTo(ILinkStatusConstants.FRONT_BOUND);
        assertThat(result.isBound()).isTrue();
        assertThat(result.isWaitingMessage()).isFalse();
        assertThat(result.getMessage()).isEqualTo("绑定成功");
        assertThat(result.getBindStatus()).isEqualTo(ILinkStatusConstants.BIND_BOUND);
        assertThat(result.getBotLoginStatus()).isEqualTo(ILinkStatusConstants.BOT_LOGGED_IN);
        assertThat(result.getIlinkUserId()).isEqualTo("FROM_USER_001");
        assertThat(result.getBotId()).isEqualTo("BOT_001");
    }

    @Test
    void getCurrentReturnsBoundBind() {
        AiIlinkUserBindEntity bind = boundBind();
        when(bindService.getOne(any(), eq(false))).thenReturn(bind);

        ILinkBindSessionStatusResponse result = service.getCurrent(10L, user());

        assertThat(result.isBound()).isTrue();
        assertThat(result.getStatus()).isEqualTo(ILinkStatusConstants.FRONT_BOUND);
        assertThat(result.getBindStatus()).isEqualTo(ILinkStatusConstants.BIND_BOUND);
        assertThat(result.getBotLoginStatus()).isEqualTo(ILinkStatusConstants.BOT_LOGGED_IN);
        assertThat(result.getIlinkUserId()).isEqualTo("FROM_USER_001");
        assertThat(result.getDatasetId()).isEqualTo(10L);
        assertThat(result.getMessage()).isEqualTo("绑定成功");
    }

    @Test
    void getCurrentReturnsUnboundWhenMissing() {
        when(bindService.getOne(any(), eq(false))).thenReturn(null);

        ILinkBindSessionStatusResponse result = service.getCurrent(10L, user());

        assertThat(result.isBound()).isFalse();
        assertThat(result.getStatus()).isEqualTo(ILinkStatusConstants.FRONT_PENDING);
        assertThat(result.getIlinkUserId()).isNull();
        assertThat(result.getDatasetId()).isEqualTo(10L);
        assertThat(result.getMessage()).isEqualTo("未绑定");
    }

    private AiIlinkUserBindEntity boundBind() {
        AiIlinkUserBindEntity bind = waitingMessageBind();
        bind.setBindStatus(ILinkStatusConstants.BIND_BOUND);
        bind.setBotLoginStatus(ILinkStatusConstants.BOT_LOGGED_IN);
        bind.setBotId("BOT_001");
        bind.setIlinkUserId("FROM_USER_001");
        return bind;
    }

    private AiIlinkUserBindEntity waitingScanBind() {
        AiIlinkUserBindEntity bind = waitingMessageBind();
        bind.setBindStatus(ILinkStatusConstants.BIND_WAIT_SCAN);
        bind.setBotLoginStatus(ILinkStatusConstants.BOT_WAIT_SCAN);
        return bind;
    }

    private AiIlinkUserBindEntity waitingMessageBind() {
        AiIlinkUserBindEntity bind = new AiIlinkUserBindEntity();
        bind.setId(100L);
        bind.setTenantId(1L);
        bind.setUserId(2L);
        bind.setUsername("admin");
        bind.setDefaultDatasetId(10L);
        bind.setBindScene("SCENE123");
        bind.setBindStatus(ILinkStatusConstants.BIND_WAIT_MESSAGE);
        bind.setBotLoginStatus(ILinkStatusConstants.BOT_LOGGED_IN);
        bind.setBindExpireTime(LocalDateTime.now().plusMinutes(5));
        bind.setEnabled(YesNoEnum.YES.getCode());
        return bind;
    }

    private FrameUser user() {
        return new FrameUser(2L, "admin", List.of(), null, List.of(), List.of(), null, null,
                "管理员", "管理员", "admin@example.com", 1L, "password", true, true, "sys", true,
                LocalDateTime.now(), true, List.of());
    }

}
