package com.shiwensoft.frame.aigc.support.rule;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.date.DateUtil;
import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.service.AiStreamAssistantService;
import com.shiwensoft.frame.aigc.service.ChatToFileService;
import com.shiwensoft.frame.aigc.service.Mem0MemoryService;
import com.shiwensoft.frame.aigc.support.handler.websearch.WebSearchProvider;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.util.GlobalMemoryPromptSupport;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import dev.langchain4j.service.TokenStream;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.util.Map;
import java.util.Objects;

import static com.shiwensoft.frame.aigc.constant.AiPromptField.systemTime;
import static com.shiwensoft.frame.aigc.constant.PromptCodeConstants.BASE_SIMPLE_SYSTEM;
import static com.shiwensoft.frame.aigc.constant.PromptCodeConstants.WEB_SEARCH;

/**
 * 简单聊天规则实现类，负责在普通聊天、联网搜索、图片问答、文件问答之间路由。
 *
 * @author frame
 * @date 2024/3/26
 */
@Slf4j
@Component("simpleChat")
@RequiredArgsConstructor
public class SimpleChatRule implements ChatRule {

    private final ModelProvider modelProvider;

    private final WebSearchProvider webSearchProvider;

    private final ChatToFileService chatToFileService;

    private final Mem0MemoryService mem0MemoryService;

    /**
     * 处理聊天消息主入口
     * <p>
     * 根据消息中的附件类型和搜索设置自动路由到不同的处理方法： - 如果包含图片，调用图片理解功能 - 如果包含文件，调用文档问答功能 -
     * 如果启用了网络搜索，使用web-search模板增强用户输入 - 否则执行普通文本聊天
     * <p>
     * 使用TokenStream实现流式响应，支持处理推理模型返回的reasoning content。
     *
     * @param chatMessageDTO 聊天消息DTO，包含文本内容、可能的附件信息和搜索设置
     * @return 包含AI响应的Flux流
     * @throws Exception 处理过程中可能抛出的异常
     */
    @SneakyThrows
    public Flux<AiMessageResultDTO> process(ChatMessageDTO chatMessageDTO) {
        // 如果图片不为空
        if (Objects.nonNull(chatMessageDTO.getExtDetails())
                && CollUtil.isNotEmpty(chatMessageDTO.getExtDetails().getImages())) {
            return chatToFileService.chatImage(chatMessageDTO);
        }

        // 如果office不为空
        if (Objects.nonNull(chatMessageDTO.getExtDetails())
                && CollUtil.isNotEmpty(chatMessageDTO.getExtDetails().getFiles())) {
            return chatToFileService.chatFile(chatMessageDTO);
        }

        // 构建用户输入内容
        String userContent;
        String systemPrompt;

        // 如果启用了 Web 搜索功能，则增强用户内容
        if (chatMessageDTO.isWebsearch()) {
            String searchResult = webSearchProvider.search(chatMessageDTO.getContent());
            userContent = PromptBuilder.render(WEB_SEARCH, Map.of("input", chatMessageDTO.getContent(),
                    "currentDate", DateUtil.now(), "searchResult", searchResult));
            // 使用网络搜索系统提示模板
            systemPrompt = PromptBuilder.render(BASE_SIMPLE_SYSTEM, Map.of(systemTime, DateUtil.now()));
        } else {
            userContent = chatMessageDTO.getContent();
            systemPrompt = PromptBuilder.render(BASE_SIMPLE_SYSTEM);
        }

        // 获取流式聊天助手服务（带记忆管理）
        AiStreamAssistantService streamAssistantService = modelProvider
                .getAiStreamAssistant(chatMessageDTO.getModelName())
                .getValue();
        systemPrompt = GlobalMemoryPromptSupport.append(systemPrompt, mem0MemoryService.renderMemoryPrompt(chatMessageDTO));

        // 使用TokenStream获取响应，支持处理推理内容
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
                        log.error("Error in simple chat for conversation {}: {}",
                                chatMessageDTO.getConversationId(), error.getMessage(), error);
                        emitter.error(error);
                    })
                    .start();
        });
    }

}
