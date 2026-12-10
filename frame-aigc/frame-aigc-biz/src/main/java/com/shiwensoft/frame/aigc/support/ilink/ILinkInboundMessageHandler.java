package com.shiwensoft.frame.aigc.support.ilink;

import cn.hutool.core.util.StrUtil;
import com.github.wechat.ilink.sdk.ILinkClient;
import com.github.wechat.ilink.sdk.core.model.MessageItem;
import com.github.wechat.ilink.sdk.core.model.WeixinMessage;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.entity.AiIlinkUserBindEntity;
import com.shiwensoft.frame.aigc.service.AiIlinkUserBindService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;

/**
 * iLink 入站消息处理器。
 *
 * @author frame
 * @date 2026/06/16
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ILinkInboundMessageHandler {

    private static final String MSG_UNSUPPORTED = "当前仅支持文本知识库问答";

    private static final String MSG_BIND_SUCCESS = "绑定成功，现在可以直接发送问题进行知识库对话";

    private static final String FIELD_CREATE_TIME_MS = "create_time_ms";

    private final ILinkIdempotentService idempotentService;

    private final AiIlinkUserBindService bindService;

    private final ILinkKnowledgeChatService knowledgeChatService;

    private final AiKnowledgeProperties properties;

    /**
     * 处理单个会话本批次拉取的入站消息。
     * <p>
     * 逐条消息按幂等键去重后完成绑定或知识库问答并回复；任一条处理失败立即抛出异常中断本批次，
     * 阻止上层更新轮询游标，确保失败消息下轮重新拉取。
     * @param session 当前 Bot 会话
     * @param client 会话对应的 iLink 客户端，用于回复消息
     * @param messages 本批次拉取的消息列表
     */
    public void handle(AiIlinkUserBindEntity session, ILinkClient client, List<WeixinMessage> messages) {
        if (invalidSession(session) || Objects.isNull(client) || messages == null || messages.isEmpty()) {
            return;
        }
        for (WeixinMessage message : messages) {
            try {
                handleOne(session, client, message);
            } catch (Exception exception) {
                log.error("iLink 单条消息处理失败 tenantId={}, botId={}, messageId={}, fromUserId={}，"
                                + "立即中断本批次并阻止游标更新",
                        session.getTenantId(), session.getBotId(), messageId(message), fromUserId(message), exception);
                throw new IllegalStateException("iLink 入站消息处理失败，跳过本批次游标更新", exception);
            }
        }
    }

    private void handleOne(AiIlinkUserBindEntity session, ILinkClient client, WeixinMessage message) {
        if (Objects.isNull(message)) {
            return;
        }
        String fromUserId = message.getFrom_user_id();
        if (StrUtil.isBlank(fromUserId)) {
            return;
        }
        String text = extractText(message);
        String idempotentKey = buildIdempotentKey(session, message, text);
        if (idempotentService.isDone(idempotentKey)) {
            log.debug("忽略重复 iLink 消息 tenantId={}, botId={}, fromUserId={}", session.getTenantId(),
                    session.getBotId(), fromUserId);
            return;
        }
        if (!idempotentService.tryClaimProcessing(idempotentKey)) {
            log.debug("iLink 消息正在处理中，跳过本次轮询 tenantId={}, botId={}, fromUserId={}", session.getTenantId(),
                    session.getBotId(), fromUserId);
            throw new IllegalStateException("iLink 消息正在其它实例处理中，跳过本批次游标更新");
        }
        try {
            if (idempotentService.isDone(idempotentKey)) {
                idempotentService.releaseProcessing(idempotentKey);
                log.debug("忽略重复 iLink 消息 tenantId={}, botId={}, fromUserId={}", session.getTenantId(),
                        session.getBotId(), fromUserId);
                return;
            }
            AiIlinkUserBindEntity bound = bindService.bindFromMessage(session, fromUserId, message);
            if (Objects.nonNull(bound) && ILinkStatusConstants.BIND_BOUND.equals(bound.getBindStatus())) {
                sendText(client, fromUserId, MSG_BIND_SUCCESS);
                idempotentService.markDone(idempotentKey);
                return;
            }
            bindService.updateMessageContext(session, fromUserId, message);
            String answer = StrUtil.isBlank(text)
                    ? MSG_UNSUPPORTED
                    : knowledgeChatService.chat(session, fromUserId, text);
            sendText(client, fromUserId, answer);
            idempotentService.markDone(idempotentKey);
        } catch (RuntimeException exception) {
            releaseProcessing(idempotentKey, exception);
            throw exception;
        }
    }

    private void releaseProcessing(String idempotentKey, RuntimeException exception) {
        try {
            idempotentService.releaseProcessing(idempotentKey);
        } catch (RuntimeException releaseException) {
            exception.addSuppressed(releaseException);
        }
    }

    private String extractText(WeixinMessage message) {
        if (message.getItem_list() == null) {
            return StrUtil.EMPTY;
        }
        return message.getItem_list().stream()
                .map(this::textOf)
                .filter(StrUtil::isNotBlank)
                .findFirst()
                .orElse(StrUtil.EMPTY);
    }

    private String textOf(MessageItem item) {
        if (Objects.isNull(item) || Objects.isNull(item.getText_item())) {
            return StrUtil.EMPTY;
        }
        return item.getText_item().getText();
    }

    private String buildIdempotentKey(AiIlinkUserBindEntity session, WeixinMessage message, String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            String botToken = session.getBotToken();
            appendDigest(digest, Objects.toString(session.getTenantId(), StrUtil.EMPTY));
            appendDigest(digest, session.getBotId());
            appendDigest(digest, botToken);
            appendDigest(digest, message.getFrom_user_id());
            String messageId = messageId(message);
            appendDigest(digest, StrUtil.blankToDefault(messageId, message.getContext_token()));
            if (StrUtil.isBlank(messageId)) {
                appendDigest(digest, FIELD_CREATE_TIME_MS);
                appendDigest(digest, Objects.toString(message.getCreate_time_ms(), StrUtil.EMPTY));
            }
            appendDigest(digest, text);
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 摘要算法不可用", exception);
        }
    }

    private void appendDigest(MessageDigest digest, String value) {
        byte[] bytes = StrUtil.nullToEmpty(value).getBytes(StandardCharsets.UTF_8);
        digest.update(ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
        digest.update(bytes);
    }

    private boolean invalidSession(AiIlinkUserBindEntity session) {
        return Objects.isNull(session) || Objects.isNull(session.getTenantId())
                || StrUtil.hasBlank(session.getBotId(), session.getBotToken());
    }

    private String messageId(WeixinMessage message) {
        if (Objects.isNull(message) || Objects.isNull(message.getMessage_id())) {
            return StrUtil.EMPTY;
        }
        return message.getMessage_id().toString();
    }

    private String fromUserId(WeixinMessage message) {
        if (Objects.isNull(message)) {
            return StrUtil.EMPTY;
        }
        return message.getFrom_user_id();
    }

    private void sendText(ILinkClient client, String fromUserId, String answer) {
        if (Objects.isNull(client)) {
            throw new IllegalStateException("iLink 客户端不可用");
        }
        try {
            client.sendTextWithTyping(fromUserId, answer, properties.getIlink().getSendTypingDelay());
        } catch (Exception exception) {
            throw new IllegalStateException("iLink 回复消息失败", exception);
        }
    }

}
