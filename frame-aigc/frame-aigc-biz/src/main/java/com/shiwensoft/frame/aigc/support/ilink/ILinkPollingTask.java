package com.shiwensoft.frame.aigc.support.ilink;

import cn.hutool.core.util.StrUtil;
import com.github.wechat.ilink.sdk.ILinkClient;
import com.github.wechat.ilink.sdk.core.context.ResumeContext;
import com.github.wechat.ilink.sdk.core.model.WeixinMessage;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.entity.AiIlinkUserBindEntity;
import com.shiwensoft.frame.aigc.service.AiIlinkUserBindService;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * iLink 消息轮询任务。
 *
 * @author frame
 * @date 2026/06/16
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ILinkPollingTask {

    private final ExecutorService executorService = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable);
        thread.setName("frame-ilink-polling");
        thread.setDaemon(true);
        return thread;
    });

    private final AiKnowledgeProperties properties;

    private final ILinkClientManager clientManager;

    private final AiIlinkUserBindService bindService;

    private final ILinkInboundMessageHandler messageHandler;

    private final AtomicBoolean started = new AtomicBoolean();

    private volatile boolean stopping;

    /**
     * 应用就绪后启动单线程轮询循环，未启用 iLink 或已启动时跳过。
     */
    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        if (!properties.getIlink().isEnabled()) {
            return;
        }
        if (!started.compareAndSet(false, true)) {
            return;
        }
        executorService.submit(this::pollLoop);
    }

    /**
     * 容器销毁时停止轮询线程，最多等待 5 秒。
     */
    @PreDestroy
    public void stop() {
        stopping = true;
        started.set(true);
        executorService.shutdownNow();
        try {
            if (!executorService.awaitTermination(5, TimeUnit.SECONDS)) {
                log.warn("iLink 轮询线程未在预期时间内停止");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private void pollLoop() {
        while (!stopping && !Thread.currentThread().isInterrupted()) {
            try {
                List<AiIlinkUserBindEntity> sessions = bindService.listActiveBotSessions();
                clientManager.retainSessions(sessions);
                if (sessions != null) {
                    for (AiIlinkUserBindEntity session : sessions) {
                        if (stopping || Thread.currentThread().isInterrupted()) {
                            return;
                        }
                        pollSession(session);
                    }
                }
            } catch (Exception exception) {
                if (stopping || Thread.currentThread().isInterrupted()) {
                    log.debug("iLink 轮询任务停止", exception);
                    return;
                }
                log.error("iLink 轮询消息失败", exception);
            }
            sleep();
        }
    }

    private void pollSession(AiIlinkUserBindEntity session) {
        ILinkClient client;
        List<WeixinMessage> messages;
        try {
            client = clientManager.getOrCreate(session);
            messages = client.getUpdates();
        } catch (Exception exception) {
            handleSessionFailure(session, exception);
            return;
        }
        try {
            messageHandler.handle(session, client, messages);
        } catch (Exception exception) {
            log.error("iLink 消息处理失败 botId={}, bindId={}", botId(session), bindId(session), exception);
            return;
        }
        updateCursor(session, client);
    }

    private void updateCursor(AiIlinkUserBindEntity session, ILinkClient client) {
        try {
            ResumeContext resumeContext = client.exportResumeContext();
            String updatesCursor = resumeContext == null ? null : resumeContext.getUpdatesCursor();
            if (StrUtil.isNotBlank(updatesCursor)) {
                bindService.updatePollCursor(session, updatesCursor);
            }
        } catch (Exception exception) {
            log.error("iLink 轮询游标更新失败 botId={}, bindId={}", botId(session), bindId(session), exception);
        }
    }

    private void handleSessionFailure(AiIlinkUserBindEntity session, Exception exception) {
        if (shouldSkipSessionFailure()) {
            log.debug("iLink 会话轮询停止，跳过登录过期标记 botId={}, bindId={}", botId(session),
                    bindId(session), exception);
            return;
        }
        log.error("iLink 会话轮询失败 botId={}, bindId={}", botId(session), bindId(session), exception);
        if (ILinkExceptions.isLoginExpired(exception)) {
            try {
                bindService.markLoginExpired(session);
            } finally {
                clientManager.closeSession(session);
            }
        }
    }

    private boolean shouldSkipSessionFailure() {
        return stopping || Thread.currentThread().isInterrupted();
    }

    private String botId(AiIlinkUserBindEntity session) {
        return session == null ? null : session.getBotId();
    }

    private Long bindId(AiIlinkUserBindEntity session) {
        return session == null ? null : session.getId();
    }

    private void sleep() {
        try {
            TimeUnit.MILLISECONDS.sleep(properties.getIlink().getPollInterval().toMillis());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

}
