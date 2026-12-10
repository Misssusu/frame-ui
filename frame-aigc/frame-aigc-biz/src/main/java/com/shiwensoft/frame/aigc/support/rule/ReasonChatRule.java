package com.shiwensoft.frame.aigc.support.rule;

import cn.hutool.core.date.DateUtil;
import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.service.AiStreamAssistantService;
import com.shiwensoft.frame.aigc.service.Mem0MemoryService;
import com.shiwensoft.frame.aigc.support.handler.websearch.WebSearchProvider;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.util.GlobalMemoryPromptSupport;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import dev.langchain4j.service.TokenStream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.util.Map;

import static com.shiwensoft.frame.aigc.constant.PromptCodeConstants.REASON_SYSTEM;
import static com.shiwensoft.frame.aigc.constant.PromptCodeConstants.WEB_SEARCH;

/**
 * 深度推理聊天规则实现类
 * <p>
 * 该类保留深度推理入口的提示词、联网搜索和推理内容流式展示能力。
 * 模型来源使用统一的聊天模型配置，每次调用按厂商协议强制开启思考，不回写模型属性。
 *
 * @author frame
 * @date 2025/06/19
 */
@Slf4j
@Component("reasonChat")
@RequiredArgsConstructor
public class ReasonChatRule implements ChatRule {

    private final WebSearchProvider webSearchProvider;

    private final ModelProvider modelProvider;

    private final Mem0MemoryService mem0MemoryService;

    @Override
    public Flux<AiMessageResultDTO> process(ChatMessageDTO chatMessageDTO) {
        // 构建用户输入内容
        String userContent;

        // 如果启用了 Web 搜索功能，则增强用户内容
        if (chatMessageDTO.isWebsearch()) {
            String searchResult = webSearchProvider.search(chatMessageDTO.getContent());
            userContent = PromptBuilder.render(WEB_SEARCH, Map.of("input", chatMessageDTO.getContent(),
                    "currentDate", DateUtil.now(), "searchResult", searchResult));
        } else {
            userContent = chatMessageDTO.getContent();
        }

        // 使用推理系统提示和当前时间
        String systemPrompt = PromptBuilder.render(REASON_SYSTEM, Map.of("systemTime", DateUtil.now()));
        systemPrompt = GlobalMemoryPromptSupport.append(systemPrompt, mem0MemoryService.renderMemoryPrompt(chatMessageDTO));

        // 获取流式聊天助手服务（带记忆管理）
        AiStreamAssistantService streamAssistantService = modelProvider
                .getAiStreamAssistant(chatMessageDTO.getModelName(), true)
                .getValue();

        // 使用TokenStream获取推理内容，同时自动管理对话记忆
        TokenStream tokenStream = streamAssistantService.chatTokenStream(
                chatMessageDTO.getConversationId(),
                systemPrompt,
                userContent
        );

        return Flux.create(emitter -> {
            // 处理订阅取消
            emitter.onDispose(() -> log.debug("Stream cancelled for conversation: {}", chatMessageDTO.getConversationId()));

            tokenStream
                    .onPartialResponse(partialResponse -> {
                        AiMessageResultDTO result = new AiMessageResultDTO();
                        result.setMessage(partialResponse);
                        emitter.next(result);
                    })
                    .onPartialThinking(partialThinking -> {
                        AiMessageResultDTO result = new AiMessageResultDTO();
                        result.setReasoningContent(partialThinking.text());
                        emitter.next(result);
                    })
                    .onCompleteResponse(completeResponse -> {
                        // 发送对话完成的标志
                        AiMessageResultDTO finalMessage = new AiMessageResultDTO();
                        finalMessage.setFinish(true);
                        emitter.next(finalMessage);
                        emitter.complete();
                    })
                    .onError(error -> {
                        log.error("Error in reasoning chat for conversation {}: {}",
                                chatMessageDTO.getConversationId(), error.getMessage(), error);
                        emitter.error(error);
                    })
                    .start();
        });
    }

}
