package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.cache.Cache;
import cn.hutool.cache.CacheUtil;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.constant.ModelProviderFormatEnums;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.service.AiAssistantService;
import com.shiwensoft.frame.aigc.service.AiSimilarQuestionGenerateService;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.util.JSONRepairUtil;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import com.shiwensoft.frame.common.data.tenant.TenantBroker;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.ResponseFormat;
import dev.langchain4j.model.chat.request.json.JsonArraySchema;
import dev.langchain4j.model.chat.request.json.JsonSchema;
import dev.langchain4j.model.chat.request.json.JsonStringSchema;
import dev.langchain4j.model.chat.response.ChatResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.tuple.Triple;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

import static com.shiwensoft.frame.aigc.constant.PromptCodeConstants.*;
import static dev.langchain4j.data.message.SystemMessage.systemMessage;
import static dev.langchain4j.data.message.UserMessage.userMessage;
import static dev.langchain4j.model.chat.request.ResponseFormatType.JSON;

/**
 * AI相似问题生成服务实现
 *
 * @author frame
 * @date 2026/06/07
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiSimilarQuestionGenerateServiceImpl implements AiSimilarQuestionGenerateService {

    /**
     * 相似问题缓存：异步生成后写入、前端轮询读取后即时失效，5分钟TTL兜底防止驻留
     */
    private static final Cache<String, List<String>> SIMILAR_QUESTION_MAP = CacheUtil
            .newLRUCache(10000, TimeUnit.MINUTES.toMillis(5));

    @Lazy
    private final ModelProvider modelProvider;

    /**
     * 异步生成AI问数相似问题
     *
     * @param chatMessageDTO 聊天消息
     * @param tableSchema    表结构信息
     */
    @Async
    @Override
    public void generateDatabaseSimilarQuestions(ChatMessageDTO chatMessageDTO, String tableSchema) {
        if (Objects.isNull(chatMessageDTO) || Objects.isNull(chatMessageDTO.getMessageKey())
                || StrUtil.isBlank(tableSchema)) {
            return;
        }

        String messageKey = chatMessageDTO.getMessageKey().toString();
        Map<String, Object> params = Map.of("userQuery", chatMessageDTO.getContent(), "tableSchema", tableSchema);
        String userPrompt = PromptBuilder.render(SIMILAR_QUESTIONS_DATABASE_USER, params);
        generateAndCache(messageKey, chatMessageDTO, userPrompt, "AI问数");
    }

    /**
     * 异步生成RAG相似问题
     *
     * @param chatMessageDTO    聊天消息
     * @param retrievedContents 检索内容
     */
    @Async
    @Override
    public void generateSimilarQuestions(ChatMessageDTO chatMessageDTO, List<String> retrievedContents) {
        if (Objects.isNull(chatMessageDTO) || Objects.isNull(chatMessageDTO.getMessageKey())
                || retrievedContents == null || retrievedContents.isEmpty()) {
            return;
        }

        String context = String.join(StrUtil.LF, retrievedContents.subList(0, Math.min(3, retrievedContents.size())));
        if (StrUtil.isBlank(context)) {
            return;
        }

        String messageKey = chatMessageDTO.getMessageKey().toString();
        Map<String, Object> params = Map.of("userQuery", chatMessageDTO.getContent(), "context", context);
        String userPrompt = PromptBuilder.render(SIMILAR_QUESTIONS_USER, params);
        generateAndCache(messageKey, chatMessageDTO, userPrompt, "RAG");
    }

    /**
     * 获取相似问题
     *
     * @param messageKey 消息唯一标识
     * @return 相似问题列表，未生成完成时返回null
     */
    @Override
    public List<String> getSimilarQuestions(String messageKey) {
        List<String> questions = SIMILAR_QUESTION_MAP.get(messageKey);
        // 读取到有效结果后立即失效，避免一次性数据长期占用缓存
        if (CollUtil.isNotEmpty(questions)) {
            SIMILAR_QUESTION_MAP.remove(messageKey);
        }
        return questions;
    }

    /**
     * 生成并写入缓存
     *
     * @param messageKey     消息唯一标识
     * @param chatMessageDTO 聊天消息
     * @param userPrompt     用户提示词
     * @param scene          场景
     */
    private void generateAndCache(String messageKey, ChatMessageDTO chatMessageDTO, String userPrompt, String scene) {
        try {
            List<String> questions = TenantBroker
                    .applyAs(chatMessageDTO.getTenantId(), tenantId -> generateByPrompt(chatMessageDTO, userPrompt));

            List<String> result = Objects.nonNull(questions) ? questions : Collections.emptyList();
            SIMILAR_QUESTION_MAP.put(messageKey, result);
            log.debug("{}相似问题生成完成, messageKey: {}, count: {}", scene, messageKey, result.size());
        } catch (Exception e) {
            log.error("{}相似问题生成失败, messageKey: {}, error: {}", scene, messageKey, e.getMessage(), e);
            SIMILAR_QUESTION_MAP.put(messageKey, Collections.emptyList());
        }
    }

    /**
     * 使用阻塞JSON模型生成相似问题
     *
     * @param chatMessageDTO 聊天消息
     * @param userPrompt     用户提示词
     * @return 相似问题列表
     */
    private List<String> generateByPrompt(ChatMessageDTO chatMessageDTO, String userPrompt) {
        String systemPrompt = PromptBuilder.render(SIMILAR_QUESTIONS_SYSTEM);
        Triple<ChatModel, AiAssistantService, String> jsonAssistant = modelProvider
                .getAiJSONAssistant(chatMessageDTO.getModelName());

        ChatRequest.Builder builder = ChatRequest.builder().messages(buildMessages(systemPrompt, userPrompt));
        if (Objects.equals(jsonAssistant.getRight(), ModelProviderFormatEnums.OPENAI.getFormat())) {
            builder.responseFormat(ResponseFormat.builder().type(JSON).jsonSchema(buildSimilarQuestionsJsonSchema()).build());
        }

        ChatResponse response = jsonAssistant.getLeft().chat(builder.build());
        return parseQuestions(response.aiMessage().text());
    }

    /**
     * 构造消息列表
     *
     * @param systemPrompt 系统提示词
     * @param userPrompt   用户提示词
     * @return 消息列表
     */
    private List<ChatMessage> buildMessages(String systemPrompt, String userPrompt) {
        return List.of(systemMessage(systemPrompt), userMessage(userPrompt));
    }

    /**
     * 构建相似问题JSON Schema
     *
     * @return JSON Schema
     */
    private JsonSchema buildSimilarQuestionsJsonSchema() {
        return JsonSchema.builder()
                .name("SimilarQuestionsJsonSchema")
                .rootElement(JsonArraySchema.builder()
                        .description("相似问题列表")
                        .items(JsonStringSchema.builder().description("相似问题文本").build())
                        .build())
                .build();
    }

    /**
     * 解析相似问题JSON数组
     *
     * @param jsonResult 模型返回的JSON文本
     * @return 相似问题列表，解析失败时返回空列表
     */
    private List<String> parseQuestions(String jsonResult) {
        try {
            String repairedJson = JSONRepairUtil.repair(jsonResult);
            log.debug("原始JSON: {}", jsonResult);
            log.debug("修复后JSON: {}", repairedJson);
            return JSONUtil.toList(repairedJson, String.class);
        } catch (Exception e) {
            log.error("解析相似问题失败: {}", jsonResult);
            return Collections.emptyList();
        }
    }
}
