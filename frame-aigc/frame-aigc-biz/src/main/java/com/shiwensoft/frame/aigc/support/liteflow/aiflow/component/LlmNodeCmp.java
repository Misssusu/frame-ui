package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import cn.hutool.core.date.DateUtil;
import cn.hutool.core.lang.Dict;
import cn.hutool.core.lang.Pair;
import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.service.AiAssistantService;
import com.shiwensoft.frame.aigc.service.AiStreamAssistantService;
import com.shiwensoft.frame.aigc.support.handler.core.FrameChatModelListener;
import com.shiwensoft.frame.aigc.support.handler.websearch.WebSearchProvider;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.AiFlowNodeConstants;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.FlowConstant;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.AiFlowContext;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.NodeCompletion;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiLLMNode;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.media.AiFlowMediaService;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.media.AiFlowVisionMessageBuilder;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.util.ConnectionUtils;
import com.shiwensoft.frame.aigc.support.util.FreeMarkerKit;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.yomahub.liteflow.annotation.LiteflowComponent;
import dev.langchain4j.data.message.*;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import dev.langchain4j.service.Result;
import dev.langchain4j.service.TokenStream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

import java.util.*;
import java.util.stream.Collectors;

import static com.shiwensoft.frame.aigc.constant.PromptCodeConstants.WEB_SEARCH;

/**
 * 大语言模型节点 LiteFlow 组件
 * <p>
 * 支持流式和非流式对话，支持普通文本和视觉模型
 *
 * @author frame
 * @date 2025/12/19
 */
@Slf4j
@RequiredArgsConstructor
@LiteflowComponent(AiFlowNodeConstants.LLM)
public class LlmNodeCmp extends AbstractAiFlowNodeComponent {

    private final ModelProvider modelProvider;

    private final AiFlowMediaService mediaService;

    private final WebSearchProvider webSearchProvider;

    @Override
    protected Dict doProcess(AiNodeDefinition node, AiFlowContext context) throws Exception {
        AiLLMNode config = validateNodeConfig(node);
        Dict variables = getInputVariables(node, context);
        boolean isVision = YesNoEnum.YES.getCode().equals(config.getModelConfig().getIsVision());
        Object mediaParameter = null;
        Dict messageVariables = variables;
        if (isVision) {
            String mediaInput = config.getModelConfig().getMediaInput();
            if (StrUtil.isBlank(mediaInput)) {
                throw FlowException.invalidParam("LLM节点未配置多模态输入变量");
            }
            mediaParameter = variables.get(mediaInput);
            messageVariables = Dict.create();
            messageVariables.putAll(variables);
            messageVariables.set(mediaInput, StrUtil.EMPTY);
        }
        List<ChatMessage> chatMessages = processChatMessages(config.getMessages(), messageVariables);

        if (Boolean.TRUE.equals(config.getModelConfig().getWebSearch())) {
            chatMessages = enhanceWithWebSearch(chatMessages);
        }

        if (isVision) {
            chatMessages = AiFlowVisionMessageBuilder.merge(chatMessages, mediaService.resolve(mediaParameter));
        }
        List<ChatMessage> messages = chatMessages;
        return FrameChatModelListener.withFlowBilling(context.getAiFlowExecuteDTO(),
                () -> callModel(messages, config, isVision, node, context));
    }

    private Dict callModel(List<ChatMessage> chatMessages, AiLLMNode config, boolean isVision,
                           AiNodeDefinition node, AiFlowContext context) {
        if (context.getStreamingTargets().contains(node.getId())) {
            long startTime = System.currentTimeMillis();
            if (isVision) {
                buildVisionStreamFlux(chatMessages, config.getModelConfig(), node, context, startTime);
            }
            else {
                buildRegularStreamFlux(chatMessages, config.getModelConfig(), node, context, startTime);
            }
            return Dict.create()
                    .set(FlowConstant.CONTENT, FlowConstant.STREAM_PLACEHOLDER)
                    .set(FlowConstant.TIMESTAMP, System.currentTimeMillis());
        }

        return isVision ? processVisionModel(chatMessages, config.getModelConfig())
                : processNonStreamModel(chatMessages, config.getModelConfig(), context, node);
    }

    /**
     * 验证 LLM 节点配置
     */
    private AiLLMNode validateNodeConfig(AiNodeDefinition node) {
        AiLLMNode config = node.getLlmParams();
        if (config == null) {
            throw FlowException.invalidParam("LLM节点配置无效");
        }

        if (config.getModelConfig() == null) {
            throw FlowException.invalidParam("LLM节点模型配置无效");
        }

        if (config.getMessages() == null || config.getMessages().isEmpty()) {
            throw FlowException.invalidParam("LLM节点消息配置无效");
        }

        return config;
    }

    /**
     * 处理聊天消息，替换变量并转换为 ChatMessage 对象
     */
    private List<ChatMessage> processChatMessages(List<AiLLMNode.Message> messages, Dict variables) {
        return messages.stream().map(msg -> {
            // 使用模板引擎渲染消息内容
            String renderedContent = FreeMarkerKit.render(msg.getContent(), variables);

            // 根据消息角色创建对应类型的 ChatMessage
            if (msg.getRole().equals(ChatMessageType.AI.name())) {
                return AiMessage.aiMessage(renderedContent);
            }
            if (msg.getRole().equals(ChatMessageType.SYSTEM.name())) {
                return SystemMessage.from(renderedContent);
            }
            return UserMessage.from(renderedContent);
        }).collect(Collectors.toCollection(ArrayList::new));
    }

    /**
     * 使用联网搜索增强消息列表
     * 找到最后一条 USER 消息，用 WEB_SEARCH 模板包装
     */
    private List<ChatMessage> enhanceWithWebSearch(List<ChatMessage> chatMessages) {
        UserMessage lastUserMsg = chatMessages.stream()
                .filter(UserMessage.class::isInstance)
                .map(UserMessage.class::cast)
                .reduce((a, b) -> b)
                .filter(msg -> StrUtil.isNotBlank(msg.singleText()))
                .orElseThrow(() -> FlowException.invalidParam("联网搜索需要至少一条用户消息"));

        String enhancedContent = PromptBuilder.render(WEB_SEARCH, Map.of(
                "input", lastUserMsg.singleText(),
                "currentDate", DateUtil.now(),
                "searchResult", webSearchProvider.search(lastUserMsg.singleText())
        ));

        chatMessages.set(chatMessages.lastIndexOf(lastUserMsg), UserMessage.from(enhancedContent));
        return chatMessages;
    }

    /**
     * 处理普通文本模型请求（流式）
     * 使用 TokenStream API 实现自动记忆管理和思考过程输出
     */
    private Flux<String> buildRegularStreamFlux(List<ChatMessage> chatMessages, AiLLMNode.Model modelConfig,
                                                AiNodeDefinition node, AiFlowContext context, long startTime) {

        Pair<StreamingChatModel, AiStreamAssistantService> assistantPair = modelProvider
                .getAiStreamAssistant(modelConfig.getModel());

        // 提取系统消息和用户消息
        String systemMessage = chatMessages.stream()
                .filter(msg -> msg instanceof SystemMessage)
                .map(msg -> ((SystemMessage) msg).text())
                .collect(Collectors.joining("\n"));

        String userMessage = chatMessages.stream()
                .filter(msg -> msg instanceof UserMessage)
                .map(msg -> ((UserMessage) msg).singleText())
                .collect(Collectors.joining("\n"));

        // 使用 TokenStream API，自动管理记忆
        TokenStream tokenStream;
        if (StrUtil.isNotBlank(systemMessage)) {
            tokenStream = assistantPair.getValue().chatTokenStream(
                    AiFlowNodeConstants.LLM + context.getConversationId(),
                    systemMessage,
                    userMessage
            );
        } else {
            tokenStream = assistantPair.getValue().chatTokenStream(
                    AiFlowNodeConstants.LLM + context.getConversationId(),
                    userMessage
            );
        }

        Sinks.Many<String> sink = Sinks.many().unicast().onBackpressureBuffer();
        Flux<String> flux = sink.asFlux();
        context.registerStreamSource(node.getId(), flux);
        StringBuilder responseBuilder = new StringBuilder();

        tokenStream
                .onPartialResponse(msg -> {
                    responseBuilder.append(msg);
                    sink.tryEmitNext(msg);
                })
                .onPartialThinking(partialThinking -> {
                    if (context.getOutputSink() != null) {
                        context.getOutputSink().thinking(partialThinking.text());
                    }
                })
                .onCompleteResponse(completeResponse -> {
                    Integer tokens = (completeResponse.tokenUsage() != null)
                            ? completeResponse.tokenUsage().totalTokenCount() : null;
                    long duration = System.currentTimeMillis() - startTime;
                    Dict output = Dict.create()
                            .set(FlowConstant.CONTENT, responseBuilder.toString())
                            .set(FlowConstant.TOKENS, tokens)
                            .set(FlowConstant.TIMESTAMP, System.currentTimeMillis());
                    context.getStreamCompletions().get(node.getId())
                            .complete(new NodeCompletion(node, tokens, duration, output));
                    sink.tryEmitComplete();
                })
                .onError(error -> {
                    if (ConnectionUtils.isConnectionBroken(error)) {
                        long duration = System.currentTimeMillis() - startTime;
                        Dict output = Dict.create()
                                .set(FlowConstant.CONTENT, responseBuilder.toString())
                                .set(FlowConstant.TIMESTAMP, System.currentTimeMillis());
                        context.getStreamCompletions().get(node.getId())
                                .complete(new NodeCompletion(node, null, duration, output));
                        sink.tryEmitComplete();
                        return;
                    }
                    log.error("流式聊天发生错误", error);
                    context.failStreamingNode(node.getId(), error);
                    context.getStreamCompletions().get(node.getId()).completeExceptionally(error);
                    sink.tryEmitError(error);
                })
                .start();
        return flux;
    }


    /**
     * 视觉流式请求：chatMessages 已含图片，直接交给 StreamingChatModel。
     */
    private Flux<String> buildVisionStreamFlux(List<ChatMessage> chatMessages, AiLLMNode.Model modelConfig,
                                               AiNodeDefinition node, AiFlowContext context, long startTime) {

        Pair<StreamingChatModel, AiStreamAssistantService> assistantPair = modelProvider
                .getAiStreamAssistant(modelConfig.getModel());

        Sinks.Many<String> sink = Sinks.many().unicast().onBackpressureBuffer();
        Flux<String> flux = sink.asFlux();
        context.registerStreamSource(node.getId(), flux);
        StringBuilder responseBuilder = new StringBuilder();

        assistantPair.getKey().chat(chatMessages, new StreamingChatResponseHandler() {
            @Override
            public void onPartialResponse(String msg) {
                responseBuilder.append(msg);
                sink.tryEmitNext(msg);
            }

            @Override
            public void onCompleteResponse(ChatResponse chatResponse) {
                Integer tokens = (chatResponse != null && chatResponse.tokenUsage() != null)
                        ? chatResponse.tokenUsage().totalTokenCount() : null;
                long duration = System.currentTimeMillis() - startTime;
                Dict output = Dict.create()
                        .set(FlowConstant.CONTENT, responseBuilder.toString())
                        .set(FlowConstant.TOKENS, tokens)
                        .set(FlowConstant.TIMESTAMP, System.currentTimeMillis());
                context.getStreamCompletions().get(node.getId())
                        .complete(new NodeCompletion(node, tokens, duration, output));
                sink.tryEmitComplete();
            }

            @Override
            public void onError(Throwable throwable) {
                log.error("流式视觉模型聊天发生错误", throwable);
                context.failStreamingNode(node.getId(), throwable);
                context.getStreamCompletions().get(node.getId()).completeExceptionally(throwable);
                sink.tryEmitError(throwable);
            }
        });
        return flux;
    }

    /**
     * 视觉非流式请求：chatMessages 已含图片，直接交给 ChatModel。
     */
    private Dict processVisionModel(List<ChatMessage> chatMessages, AiLLMNode.Model modelConfig) {

        Pair<ChatModel, AiAssistantService> assistantPair = modelProvider.getAiAssistant(modelConfig.getModel());
        ChatResponse chatResponse = assistantPair.getKey().chat(chatMessages);
        return formatResponse(chatResponse);
    }

    /**
     * 处理非流式模型请求
     */
    private Dict processNonStreamModel(List<ChatMessage> chatMessages, AiLLMNode.Model modelConfig,
                                       AiFlowContext context, AiNodeDefinition node) {

        Pair<ChatModel, AiAssistantService> assistantPair = modelProvider.getAiAssistant(modelConfig.getModel());

        String userMessage = chatMessages.stream()
                .filter(chatMessage -> chatMessage.type().equals(ChatMessageType.USER))
                .findFirst()
                .map(chatMessage -> {
                    UserMessage message = (UserMessage) chatMessage;
                    return message.singleText();
                })
                .orElse(StrUtil.EMPTY);

        String conversationKey = AiFlowNodeConstants.LLM + context.getConversationId();
        // 若消息列表中存在 SystemMessage，则将其单独传入接口以触发动态系统提示词路径
        Optional<SystemMessage> systemMsg = chatMessages.stream()
                .filter(msg -> msg instanceof SystemMessage)
                .map(msg -> (SystemMessage) msg)
                .findFirst();

        Result<String> result = systemMsg
                .map(sys -> assistantPair.getValue().chatResult(conversationKey, sys.text(), userMessage))
                .orElseGet(() -> assistantPair.getValue().chatResult(conversationKey, userMessage));

        return Dict.create().set(FlowConstant.CONTENT, result.content())
                .set(FlowConstant.TOKENS, result.tokenUsage() != null ? result.tokenUsage().totalTokenCount() : null)
                .set(FlowConstant.TIMESTAMP, System.currentTimeMillis());
    }

    /**
     * 格式化模型响应结果
     */
    private Dict formatResponse(ChatResponse chatResponse) {
        Integer totalTokens = Objects.nonNull(chatResponse.tokenUsage()) ? chatResponse.tokenUsage().totalTokenCount()
                : null;
        String content = chatResponse.aiMessage().text();
        String role = chatResponse.aiMessage().type().name();

        return Dict.create()
                .set(FlowConstant.CONTENT, content)
                .set(FlowConstant.ROLE, role)
                .set(FlowConstant.TOKENS, totalTokens)
                .set(FlowConstant.TIMESTAMP, System.currentTimeMillis());
    }

}
