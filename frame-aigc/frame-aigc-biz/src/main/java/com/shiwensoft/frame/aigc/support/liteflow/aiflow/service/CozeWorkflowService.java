package com.shiwensoft.frame.aigc.support.liteflow.aiflow.service;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.lang.Dict;
import cn.hutool.core.util.StrUtil;
import com.coze.openapi.client.chat.CreateChatReq;
import com.coze.openapi.client.chat.model.Chat;
import com.coze.openapi.client.chat.model.ChatEvent;
import com.coze.openapi.client.chat.model.ChatEventType;
import com.coze.openapi.client.chat.model.ChatPoll;
import com.coze.openapi.client.connversations.message.model.Message;
import com.coze.openapi.client.connversations.message.model.MessageRole;
import com.coze.openapi.service.auth.TokenAuth;
import com.coze.openapi.service.service.CozeAPI;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.FlowConstant;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiCozeNode;
import com.shiwensoft.frame.aigc.support.util.FreeMarkerKit;
import io.reactivex.Flowable;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.adapter.rxjava.RxJava2Adapter;
import reactor.core.publisher.Flux;

import java.util.Collections;

/**
 * Coze Bot 服务封装
 * <p>
 * 提供 Coze Chat API 的调用封装，支持流式和阻塞两种模式
 *
 * @author frame
 * @date 2025/12/24
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CozeWorkflowService {

    private static final String DEFAULT_USER_ID = "default_user";

    /**
     * 流式调用 Coze Chat API
     *
     * @param config    节点配置
     * @param variables 输入变量
     * @return 流式响应
     */
    public Flux<ChatEvent> chatStream(AiCozeNode config, Dict variables) {
        // 1. 构建 Coze 客户端
        CozeAPI coze = buildCozeClient(config);

        // 2. 构建请求
        CreateChatReq request = buildChatRequest(config, variables);

        log.debug("执行 Coze Chat (流式): baseUrl={}, botId={}", config.getBaseUrl(), config.getBotId());

        // 4. 调用流式 API，转换为 Reactor Flux
        Flowable<ChatEvent> flowable = coze.chat().stream(request);
        return RxJava2Adapter.flowableToFlux(flowable);
    }

    /**
     * 阻塞调用 Coze Chat API（自动轮询至完成）
     *
     * @param config    节点配置
     * @param variables 输入变量
     * @return ChatPoll 响应（包含 Chat 和 Messages）
     */
    public ChatPoll chat(AiCozeNode config, Dict variables) throws Exception {
        // 1. 构建 Coze 客户端
        CozeAPI coze = buildCozeClient(config);

        // 2. 构建请求
        CreateChatReq request = buildChatRequest(config, variables);

        log.debug("执行 Coze Chat (阻塞): baseUrl={}, botId={}", config.getBaseUrl(), config.getBotId());

        // 4. 使用 createAndPoll 等待完成并获取消息（传入超时秒数，避免无限轮询）
        return coze.chat().createAndPoll(request, (long) config.getTimeoutSeconds());
    }

    public Flux<String> runStream(AiCozeNode config, Dict variables) {
        return chatStream(config, variables).map(this::extractStreamContent).filter(StrUtil::isNotBlank);
    }

    public String runBlocking(AiCozeNode config, Dict variables) throws Exception {
        return runBlockingResult(config, variables).getStr(FlowConstant.CONTENT);
    }

    public Dict runBlockingResult(AiCozeNode config, Dict variables) throws Exception {
        ChatPoll chatPoll = chat(config, variables);
        Chat chat = chatPoll.getChat();
        if (chat != null) {
            log.debug("Coze Chat 完成: conversationId={}", chat.getConversationID());
        }
        String content = StrUtil.EMPTY;
        if (chatPoll.getMessages() == null) {
            return buildBlockingResult(chat, content);
        }
        for (Message message : chatPoll.getMessages()) {
            if (MessageRole.ASSISTANT.equals(message.getRole()) && StrUtil.isNotBlank(message.getContent())) {
                content = message.getContent();
                break;
            }
        }
        return buildBlockingResult(chat, content);
    }

    private Dict buildBlockingResult(Chat chat, String content) {
        Integer tokens = chat != null && chat.getUsage() != null ? chat.getUsage().getTokenCount() : null;
        String conversationId = chat != null ? chat.getConversationID() : null;
        return Dict.create()
                .set(FlowConstant.CONTENT, content)
                .set(FlowConstant.TOKENS, tokens)
                .set("conversationId", conversationId)
                .set(FlowConstant.TIMESTAMP, System.currentTimeMillis());
    }

    CreateChatReq buildChatRequest(AiCozeNode config, Dict variables) {
        String messageContent = renderMessageContent(config, variables);
        return CreateChatReq.builder()
                .botID(config.getBotId())
                .userID(resolveUserId(config, variables))
                .conversationID(config.getConversationId())
                .messages(Collections.singletonList(Message.buildUserQuestionText(messageContent)))
                .build();
    }

    /**
     * 构建 Coze 客户端
     *
     * @param config 节点配置
     * @return CozeAPI 客户端
     */
    private CozeAPI buildCozeClient(AiCozeNode config) {
        return new CozeAPI.Builder()
                .baseURL(config.getBaseUrl())
                .auth(new TokenAuth(config.getApiKey()))
                .readTimeout(config.getTimeoutSeconds() * 1000)
                .build();
    }

    /**
     * 渲染消息内容
     * <p>
     * 拼接所有输入参数为消息内容
     *
     * @param config    节点配置
     * @param variables 变量上下文
     * @return 消息内容
     */
    private String renderMessageContent(AiCozeNode config, Dict variables) {
        StringBuilder content = new StringBuilder();
        if (CollUtil.isNotEmpty(config.getInputs())) {
            for (AiCozeNode.CozeInput input : config.getInputs()) {
                String value = renderTemplate(input.getValue(), variables);
                content.append(input.getKey()).append(": ").append(value).append("\n");
            }
        }
        return content.toString().trim();
    }

    /**
     * 渲染模板变量
     *
     * @param template  模板字符串
     * @param variables 变量上下文
     * @return 渲染后的字符串
     */
    private String renderTemplate(String template, Dict variables) {
        if (StrUtil.isBlank(template)) {
            return template;
        }
        try {
            return FreeMarkerKit.render(template, variables);
        } catch (Exception e) {
            log.warn("模板渲染失败: {}", template, e);
            return template;
        }
    }

    String resolveUserId(AiCozeNode config, Dict variables) {
        String userId = renderTemplate(config.getUserId(), variables);
        return StrUtil.blankToDefault(userId, DEFAULT_USER_ID);
    }

    /**
     * 从流式事件中提取内容
     *
     * @param event 事件对象
     * @return 内容字符串
     */
    public String extractStreamContent(ChatEvent event) {
        if (event == null || event.getEvent() == null) {
            return StrUtil.EMPTY;
        }

        // CONVERSATION_MESSAGE_DELTA 事件包含内容片段
        if (ChatEventType.CONVERSATION_MESSAGE_DELTA.equals(event.getEvent())) {
            return event.getMessage() != null ? event.getMessage().getContent() : "";
        }

        return StrUtil.EMPTY;
    }

    /**
     * 从流式事件中提取 Token 统计
     *
     * @param event 事件对象
     * @return Token 数量
     */
    public Integer extractTokenCount(ChatEvent event) {
        if (event == null || event.getEvent() == null) {
            return null;
        }

        // CONVERSATION_CHAT_COMPLETED 事件包含 token 统计
        if (ChatEventType.CONVERSATION_CHAT_COMPLETED.equals(event.getEvent())) {
            return event.getChat() != null && event.getChat().getUsage() != null
                    ? event.getChat().getUsage().getTokenCount() : null;
        }

        return null;
    }

}
