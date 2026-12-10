package com.shiwensoft.frame.aigc.service.impl;

import com.github.wechat.ilink.sdk.core.login.LoginContext;
import com.shiwensoft.frame.aigc.entity.AiIlinkUserBindEntity;
import com.shiwensoft.frame.aigc.mapper.AiIlinkUserBindMapper;
import com.shiwensoft.frame.aigc.support.ilink.ILinkBindSessionCache;
import com.shiwensoft.frame.aigc.support.ilink.ILinkStatusConstants;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link AiIlinkUserBindServiceImpl} 单元测试。
 *
 * @author frame
 * @date 2026/06/17
 */
@ExtendWith(MockitoExtension.class)
class AiIlinkUserBindServiceImplTests {

    @Mock
    private AiIlinkUserBindMapper mapper;

    @Mock
    private ILinkBindSessionCache bindSessionCache;

    private AiIlinkUserBindServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new AiIlinkUserBindServiceImpl(bindSessionCache);
        ReflectionTestUtils.setField(service, "baseMapper", mapper);
    }

    @Test
    void markLoginSuccessBindsUserWhenLoginContextContainsUserId() {
        when(bindSessionCache.getById(100L)).thenReturn(waitingBind());
        when(mapper.selectList(any())).thenReturn(List.of());
        when(mapper.insert(any(AiIlinkUserBindEntity.class))).thenReturn(1);

        service.markLoginSuccess(100L, loginContext("u@im.wechat"));

        ArgumentCaptor<AiIlinkUserBindEntity> entityCaptor = ArgumentCaptor.forClass(AiIlinkUserBindEntity.class);
        verify(mapper).insert(entityCaptor.capture());
        AiIlinkUserBindEntity updated = entityCaptor.getValue();
        assertThat(updated.getId()).isEqualTo(100L);
        assertThat(updated.getBotToken()).isEqualTo("bot-token");
        assertThat(updated.getBotId()).isEqualTo("bot@im.bot");
        assertThat(updated.getBotUserId()).isEqualTo("u@im.wechat");
        assertThat(updated.getIlinkUserId()).isEqualTo("u@im.wechat");
        assertThat(updated.getBaseUrl()).isEqualTo("https://ilinkai.weixin.qq.com");
        assertThat(updated.getBotLoginStatus()).isEqualTo(ILinkStatusConstants.BOT_LOGGED_IN);
        assertThat(updated.getBindStatus()).isEqualTo(ILinkStatusConstants.BIND_BOUND);
        assertThat(updated.getLoginTime()).isNotNull();
        verify(bindSessionCache).delete(updated);
    }

    @Test
    void markLoginSuccessKeepsWaitingMessageWhenLoginContextUserIdMissing() {
        when(bindSessionCache.getById(100L)).thenReturn(waitingBind());
        when(mapper.insert(any(AiIlinkUserBindEntity.class))).thenReturn(1);

        service.markLoginSuccess(100L, loginContext(null));

        ArgumentCaptor<AiIlinkUserBindEntity> entityCaptor = ArgumentCaptor.forClass(AiIlinkUserBindEntity.class);
        verify(mapper).insert(entityCaptor.capture());
        AiIlinkUserBindEntity updated = entityCaptor.getValue();
        assertThat(updated.getId()).isEqualTo(100L);
        assertThat(updated.getIlinkUserId()).isNull();
        assertThat(updated.getBotLoginStatus()).isEqualTo(ILinkStatusConstants.BOT_LOGGED_IN);
        assertThat(updated.getBindStatus()).isEqualTo(ILinkStatusConstants.BIND_WAIT_MESSAGE);
        verify(mapper, never()).selectById(any());
        verify(bindSessionCache).delete(updated);
    }

    private AiIlinkUserBindEntity waitingBind() {
        AiIlinkUserBindEntity bind = new AiIlinkUserBindEntity();
        bind.setId(100L);
        bind.setTenantId(1L);
        bind.setUserId(2L);
        bind.setUsername("admin");
        bind.setDefaultDatasetId(10L);
        bind.setBindScene("SCENE123");
        bind.setBindStatus(ILinkStatusConstants.BIND_WAIT_SCAN);
        bind.setBotLoginStatus(ILinkStatusConstants.BOT_WAIT_SCAN);
        bind.setEnabled(YesNoEnum.YES.getCode());
        return bind;
    }

    private LoginContext loginContext(String userId) {
        return new LoginContext("bot-token", userId, "bot@im.bot", "https://ilinkai.weixin.qq.com");
    }

}
