package com.shiwensoft.frame.aigc.support.ilink;

import cn.hutool.core.util.StrUtil;
import com.github.wechat.ilink.sdk.ILinkClient;
import com.github.wechat.ilink.sdk.core.config.ILinkConfig;
import com.github.wechat.ilink.sdk.core.context.ContextKey;
import com.github.wechat.ilink.sdk.core.context.ConversationContext;
import com.github.wechat.ilink.sdk.core.context.ResumeContext;
import com.github.wechat.ilink.sdk.core.login.LoginContext;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.config.properties.ILinkProperties;
import com.shiwensoft.frame.aigc.entity.AiIlinkUserBindEntity;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * iLink Client 生命周期管理。
 *
 * @author frame
 * @date 2026/06/16
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ILinkClientManager implements AutoCloseable {

    private final AiKnowledgeProperties properties;

    private final Map<SessionKey, ILinkClient> clients = new ConcurrentHashMap<>();

    private volatile boolean closed;

    /**
     * 获取或创建指定绑定会话的 iLink 客户端，相同会话标识复用同一客户端。
     * @param bind 绑定会话，需携带 tenantId、botId、botToken、baseUrl、botUserId
     * @return 会话对应的 iLink 客户端
     * @throws IllegalStateException 管理器已关闭
     * @throws IllegalArgumentException 会话绑定信息不完整
     */
    public synchronized ILinkClient getOrCreate(AiIlinkUserBindEntity bind) {
        if (closed) {
            throw new IllegalStateException("iLink client manager 已关闭");
        }
        SessionKey key = validateSessionKey(bind);
        return clients.computeIfAbsent(key, value -> buildFromBind(bind));
    }

    /**
     * 关闭并移除指定绑定会话的 iLink 客户端，会话非法时静默忽略。
     * @param bind 绑定会话
     */
    public void closeSession(AiIlinkUserBindEntity bind) {
        if (invalidSession(bind)) {
            return;
        }
        ILinkClient sessionClient = clients.remove(sessionKey(bind));
        closeQuietly(sessionClient);
    }

    /**
     * 仅保留入参会话对应的客户端，其余客户端关闭并移除，供轮询周期回收失效会话。
     * @param sessions 当前活跃会话集合，可为 null
     */
    public void retainSessions(Collection<AiIlinkUserBindEntity> sessions) {
        Set<SessionKey> activeKeys = new HashSet<>();
        if (sessions != null) {
            for (AiIlinkUserBindEntity session : sessions) {
                if (!invalidSession(session)) {
                    activeKeys.add(sessionKey(session));
                }
            }
        }
        clients.forEach((key, sessionClient) -> {
            if (!activeKeys.contains(key) && clients.remove(key, sessionClient)) {
                closeQuietly(sessionClient);
            }
        });
    }

    private ILinkClient buildFromBind(AiIlinkUserBindEntity bind) {
        LoginContext loginContext = new LoginContext(bind.getBotToken(), bind.getBotUserId(), bind.getBotId(),
                bind.getBaseUrl());
        ResumeContext.Builder builder = ResumeContext.builder(loginContext);
        if (StrUtil.isNotBlank(bind.getPollCursor())) {
            builder.updatesCursor(bind.getPollCursor());
        }
        if (StrUtil.isNotBlank(bind.getIlinkUserId()) && StrUtil.isNotBlank(bind.getLatestContextToken())) {
            ContextKey contextKey = new ContextKey(bind.getBotId(), bind.getIlinkUserId());
            ConversationContext conversationContext = new ConversationContext(contextKey);
            conversationContext.setLatestContextToken(bind.getLatestContextToken());
            builder.conversationContexts(Map.of(contextKey.getBotId() + StrUtil.COLON + contextKey.getUserId(),
                    conversationContext));
        }
        return ILinkClient.builder()
                .config(buildSessionConfig())
                .resumeContext(builder.build())
                .build();
    }

    private ILinkConfig buildSessionConfig() {
        ILinkProperties ilink = properties.getIlink();
        return ILinkConfig.builder()
                .connectTimeoutMs(ilink.getConnectTimeoutMs())
                .readTimeoutMs(ilink.getReadTimeoutMs())
                .writeTimeoutMs(ilink.getWriteTimeoutMs())
                .heartbeatEnabled(false)
                .heartbeatIntervalMs(ilink.getHeartbeatIntervalMs())
                .channelVersion(ilink.getChannelVersion())
                .build();
    }

    private SessionKey validateSessionKey(AiIlinkUserBindEntity bind) {
        if (invalidSession(bind)) {
            throw new IllegalArgumentException("无效的 iLink 会话绑定");
        }
        return sessionKey(bind);
    }

    private boolean invalidSession(AiIlinkUserBindEntity bind) {
        return Objects.isNull(bind) || Objects.isNull(bind.getTenantId())
                || StrUtil.hasBlank(bind.getBotId(), bind.getBotToken(), bind.getBaseUrl(), bind.getBotUserId());
    }

    private SessionKey sessionKey(AiIlinkUserBindEntity bind) {
        return new SessionKey(bind.getTenantId(), bind.getBotId(), bind.getBotToken(), bind.getBaseUrl(),
                bind.getBotUserId());
    }

    private void closeSessions() {
        clients.forEach((key, sessionClient) -> {
            if (clients.remove(key, sessionClient)) {
                closeQuietly(sessionClient);
            }
        });
    }

    private void closeQuietly(ILinkClient closeClient) {
        if (Objects.isNull(closeClient)) {
            return;
        }
        try {
            closeClient.close();
        } catch (Exception exception) {
            log.warn("关闭 iLink client 失败", exception);
        }
    }

    /**
     * 关闭管理器并释放全部会话客户端，关闭后不可再创建会话。
     */
    @Override
    public synchronized void close() {
        closed = true;
        closeSessions();
    }

    private record SessionKey(Long tenantId, String botId, String botToken, String baseUrl, String botUserId) {
    }

}
