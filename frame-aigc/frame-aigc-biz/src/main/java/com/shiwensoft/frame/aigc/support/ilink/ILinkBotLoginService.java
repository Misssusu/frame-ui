package com.shiwensoft.frame.aigc.support.ilink;

import cn.hutool.core.util.StrUtil;
import com.github.wechat.ilink.sdk.ILinkClient;
import com.github.wechat.ilink.sdk.core.config.ILinkConfig;
import com.github.wechat.ilink.sdk.core.listener.OnLoginListener;
import com.github.wechat.ilink.sdk.core.login.LoginContext;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.config.properties.ILinkProperties;
import com.shiwensoft.frame.aigc.entity.AiIlinkUserBindEntity;
import com.shiwensoft.frame.aigc.service.AiIlinkUserBindService;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * iLink Bot 扫码登录服务。
 * <p>
 * 为每条绑定记录创建独立的待扫码 {@link ILinkClient}，登录成功后回写绑定登录态。
 * 通过 {@code pendingClients} 以 bindId 维度管理未完成登录的客户端，保证同一绑定仅保留最新一个等待扫码的客户端。
 *
 * @author frame
 * @date 2026/06/16
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ILinkBotLoginService {

    private final AiKnowledgeProperties properties;

    private final AiIlinkUserBindService bindService;

    private final Map<Long, ILinkClient> pendingClients = new ConcurrentHashMap<>();

    /**
     * 为指定绑定创建待扫码登录二维码。
     * <p>
     * 登录回调由 SDK 异步触发：成功时回写登录态，失败或被新客户端取代时静默关闭旧客户端。
     * @param bind 绑定记录，需携带有效 id
     * @return 二维码内容；bind 非法时返回空串
     */
    public String createLoginQrCode(AiIlinkUserBindEntity bind) {
        if (bind == null || bind.getId() == null) {
            return StrUtil.EMPTY;
        }
        Long bindId = bind.getId();
        AtomicReference<ILinkClient> currentClient = new AtomicReference<>();
        ILinkClient client = ILinkClient.builder()
                .config(buildConfig())
                .onLogin(new OnLoginListener() {
                    @Override
                    public void onLoginSuccess(LoginContext context) {
                        ILinkClient callbackClient = currentClient.get();
                        boolean claimed = claimPending(bindId, callbackClient);
                        try {
                            if (!claimed) {
                                log.debug("忽略非当前 pending 的 iLink 登录成功 bindId={}", bindId);
                                return;
                            }
                            bindService.markLoginSuccess(bindId, context);
                            log.info("iLink 登录成功 bindId={}, botId={}", bindId,
                                    context == null ? null : context.getBotId());
                        } finally {
                            closeQuietly(callbackClient);
                        }
                    }

                    @Override
                    public void onLoginFailure(Throwable throwable) {
                        ILinkClient callbackClient = currentClient.get();
                        boolean claimed = claimPending(bindId, callbackClient);
                        try {
                            if (claimed) {
                                log.error("iLink 登录失败 bindId={}", bindId, throwable);
                            } else {
                                log.debug("忽略非当前 pending 的 iLink 登录失败 bindId={}", bindId);
                            }
                        } finally {
                            closeQuietly(callbackClient);
                        }
                    }
                })
                .build();
        currentClient.set(client);
        replacePending(bindId, client);
        try {
            String qrCode = client.executeLogin();
            if (StrUtil.isBlank(qrCode)) {
                closePendingIfCurrent(bindId, client);
            }
            return qrCode;
        } catch (RuntimeException | Error exception) {
            closePendingIfCurrent(bindId, client);
            throw exception;
        }
    }

    /**
     * 关闭等待扫码的 client。任务 5 的绑定会话过期路径会调用此方法释放未扫码登录资源。
     * @param bindId 绑定记录 ID
     */
    public void closePending(Long bindId) {
        if (bindId == null) {
            return;
        }
        closeQuietly(pendingClients.remove(bindId));
    }

    @PreDestroy
    public void destroy() {
        pendingClients.forEach(this::closePendingIfCurrent);
    }

    private void replacePending(Long bindId, ILinkClient client) {
        ILinkClient oldClient = pendingClients.put(bindId, client);
        closeQuietly(oldClient);
    }

    private void closePendingIfCurrent(Long bindId, ILinkClient client) {
        if (claimPending(bindId, client)) {
            closeQuietly(client);
        }
    }

    private boolean claimPending(Long bindId, ILinkClient client) {
        return bindId != null && client != null && pendingClients.remove(bindId, client);
    }

    private void closeQuietly(ILinkClient client) {
        if (client == null) {
            return;
        }
        try {
            client.close();
        } catch (Exception exception) {
            log.warn("关闭 iLink pending client 失败", exception);
        }
    }

    private ILinkConfig buildConfig() {
        ILinkProperties ilink = properties.getIlink();
        return ILinkConfig.builder()
                .connectTimeoutMs(ilink.getConnectTimeoutMs())
                .readTimeoutMs(ilink.getReadTimeoutMs())
                .writeTimeoutMs(ilink.getWriteTimeoutMs())
                .heartbeatEnabled(ilink.isHeartbeatEnabled())
                .heartbeatIntervalMs(ilink.getHeartbeatIntervalMs())
                .channelVersion(ilink.getChannelVersion())
                .build();
    }

}
