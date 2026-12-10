package com.shiwensoft.frame.aigc.support.rule;

import cn.hutool.core.date.DateUtil;
import cn.hutool.core.util.ReflectUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.constant.EmbedBizTypeEnums;
import com.shiwensoft.frame.aigc.constant.ModelProviderFormatEnums;
import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import com.shiwensoft.frame.aigc.dto.BaseAiRequest;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.entity.AiChatRecordEntity;
import com.shiwensoft.frame.aigc.mapper.AiChatRecordMapper;
import com.shiwensoft.frame.aigc.service.AiAssistantService;
import com.shiwensoft.frame.aigc.service.AiDataService;
import com.shiwensoft.frame.aigc.service.AiSimilarQuestionGenerateService;
import com.shiwensoft.frame.aigc.support.function.Chat2SqlFunctionCalling;
import com.shiwensoft.frame.aigc.support.function.FunctionCalling;
import com.shiwensoft.frame.aigc.support.provider.ChatMemoryAdvisorProvider;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.systemone.DecisionRoutingService;
import com.shiwensoft.frame.aigc.entity.AiDataEntity;
import com.shiwensoft.frame.aigc.support.provider.SimpleEmbeddingProvider;
import com.shiwensoft.frame.aigc.support.util.ChatMessageContextHolder;
import com.shiwensoft.frame.aigc.support.util.JSONRepairUtil;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import com.shiwensoft.frame.aigc.support.util.ToolSpecificationsUtils;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.memory.ChatMemory;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.ResponseFormat;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import dev.langchain4j.model.chat.request.json.JsonSchema;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.store.embedding.EmbeddingSearchResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.tuple.Triple;
import org.jetbrains.annotations.Nullable;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static com.shiwensoft.frame.aigc.constant.AiPromptField.systemTime;
import static com.shiwensoft.frame.aigc.constant.PromptCodeConstants.*;
import static com.shiwensoft.frame.aigc.support.provider.SimpleEmbeddingProvider.TEMP_ID;
import static dev.langchain4j.data.message.SystemMessage.systemMessage;
import static dev.langchain4j.data.message.UserMessage.userMessage;
import static dev.langchain4j.model.chat.request.ResponseFormatType.JSON;
import static dev.langchain4j.store.embedding.filter.MetadataFilterBuilder.metadataKey;

/**
 * 数据库聊天规则实现
 * <p>
 * 实现基于自然语言的数据库查询功能，将用户的自然语言转换为SQL语句并执行。 支持自动匹配数据集、生成图表、使用JSON Schema进行结构化输出等功能。
 *
 * @author frame
 * @date 2024/3/26
 */
@Slf4j
@Component("databaseChat")
@RequiredArgsConstructor
public class DatabaseChatRule implements ChatRule {

    private final Chat2SqlFunctionCalling chat2SqlFunctionCalling;

    private final ChatMemoryAdvisorProvider chatMemoryAdvisorProvider;

    private final AiChatRecordMapper chatRecordMapper;

    private final AiDataService aiDataService;

    private final ModelProvider modelProvider;

    private final DecisionRoutingService decisionRoutingService;

    private final AiKnowledgeProperties knowledgeProperties;

    private final AiSimilarQuestionGenerateService similarQuestionGenerateService;

    private boolean isTableOnly(ChatMessageDTO chatMessageDTO) {
        return chatMessageDTO != null && chatMessageDTO.getExtDetails() != null
                && Boolean.TRUE.equals(chatMessageDTO.getExtDetails().getTableOnly());
    }

    /**
     * 表格模式问数，供 AI Flow 问数节点调用。
     * <p>
     * 强制开启 tableOnly，跳过图表生成、推荐问题和聊天记录落库，同步收口流式结果并返回 markdown 表格。
     * @param chatMessageDTO 聊天上下文，需已设置数据集 dataId
     * @return markdown 表格文本，无结果时返回空字符串
     */
    public String processTableOnly(ChatMessageDTO chatMessageDTO) {
        if (chatMessageDTO.getExtDetails() == null) {
            chatMessageDTO.setExtDetails(new ChatMessageDTO.ExtDetails());
        }
        chatMessageDTO.getExtDetails().setTableOnly(true);
        if (chatMessageDTO.getMessageKey() == null) {
            chatMessageDTO.setMessageKey(System.currentTimeMillis());
        }

        String result = process(chatMessageDTO).map(AiMessageResultDTO::getMessage).filter(StrUtil::isNotBlank)
                .collectList().map(messages -> String.join(StrUtil.EMPTY, messages)).block();
        return StrUtil.nullToEmpty(result);
    }

    /**
     * 优先使用已配置的决策模型，否则基于向量相似度自动匹配数据集
     * <p>
     * 当用户没有指定具体数据集时，通过向量搜索自动匹配语义最相似的数据集。 使用嵌入向量搜索CHAT2SQL类型的数据集。
     *
     * @param chatMessageDTO 聊天消息DTO，包含用户输入内容
     * @return 如果找不到匹配的数据集返回错误提示，找到则返回null并更新上下文
     */
    @Nullable
    private Flux<AiMessageResultDTO> autoChoice(ChatMessageDTO chatMessageDTO) {
        DecisionRoutingService.Selection<AiDataEntity> selection = decisionRoutingService.selectData(chatMessageDTO);
        if (!selection.useLegacy()) {
            if (selection.status() != DecisionRoutingService.Status.MATCH) {
                return Flux.just(new AiMessageResultDTO(selection.message("问数数据集")));
            }
            chatMessageDTO.getExtDetails().setDataId(selection.items().get(0).getDataId());
            ChatMessageContextHolder.set(chatMessageDTO);
            return null;
        }
        EmbeddingSearchResult<TextSegment> searchResult = SimpleEmbeddingProvider.search(chatMessageDTO.getContent(),
                metadataKey(EmbedBizTypeEnums.Fields.type).isEqualTo(EmbedBizTypeEnums.CHAT2SQL.getType()));

        if (Objects.isNull(searchResult) || searchResult.matches().isEmpty()) {
            return Flux.just(new AiMessageResultDTO("未找到相关数据集建模，请点击下方+按钮选择目标数据集合"));
        }

        Long dataId = searchResult.matches().get(0).embedded().metadata().getLong(TEMP_ID);
        // 修改上下文中目标功能名称
        chatMessageDTO.getExtDetails().setDataId(dataId);
        ChatMessageContextHolder.set(chatMessageDTO);
        return null;
    }

    /**
     * 构建聊天请求
     * <p>
     * 根据不同的模型提供商（OpenAI或其他）构建相应格式的聊天请求。 包含JSON Schema定义，确保模型输出符合预期的结构化格式。
     *
     * @param chatMemory      聊天记忆，存储历史对话
     * @param functionCalling 函数调用接口，定义输出格式
     * @param inputText       用户输入文本
     * @param jsonModel       JSON模型格式（OpenAI或其他）
     * @return 构建好的聊天请求对象
     */
    private ChatRequest buildChatRequest(ChatMemory chatMemory, FunctionCalling functionCalling, String inputText,
                                         String jsonModel) {
        ChatRequest.Builder builder = ChatRequest.builder();
        Class genericType = functionCalling.getGenericType();
        Field[] fields = ReflectUtil.getFields(genericType);
        JsonObjectSchema jsonObjectSchema = ToolSpecificationsUtils.parametersFrom(fields);
        JsonSchema jsonSchema = JsonSchema.builder()
                .name(functionCalling.functionName())
                .rootElement(jsonObjectSchema)
                .build();

        String metadata = PromptBuilder.render(KNOWLEDGE_FUNC_METADATA, Map.of(BaseAiRequest.Fields.messageKey,
                ChatMessageContextHolder.get().getMessageKey(), systemTime, DateUtil.now()));

        // JSON Schema
        if (Objects.equals(jsonModel, ModelProviderFormatEnums.OPENAI.getFormat())) {
            chatMemory.add(userMessage(inputText + StrUtil.LF + metadata));
            List<ChatMessage> chatMessages = new ArrayList<>();
            chatMessages.add(systemMessage(PromptBuilder.render(OCR_SYSTEM_JSON)));
            chatMessages.addAll(chatMemory.messages());
            builder.messages(chatMessages)
                    .responseFormat(ResponseFormat.builder().type(JSON).jsonSchema(jsonSchema).build());
        } else {
            chatMemory.add(userMessage(PromptBuilder.render(USER_JSON,
                    Map.of("userInput", inputText + StrUtil.LF + metadata, "jsonSchema", jsonObjectSchema))));
            List<ChatMessage> chatMessages = new ArrayList<>();
            chatMessages.add(systemMessage(PromptBuilder.render(OCR_SYSTEM_JSON)));
            chatMessages.addAll(chatMemory.messages());
            builder.messages(chatMessages);
        }

        return builder.build();
    }

    /**
     * 处理数据库聊天请求
     * <p>
     * 主要流程： 1. 如果用户未指定数据集，自动匹配合适的数据集 2. 获取数据集的表结构信息 3. 使用AI模型将自然语言转换为SQL 4.
     * 执行SQL并返回结果，支持图表展示
     *
     * @param chatMessageDTO 聊天上下文信息
     * @return AI响应结果流，包含查询结果和可选的图表信息
     */
    @Override
    public Flux<AiMessageResultDTO> process(ChatMessageDTO chatMessageDTO) {

        if (chatMessageDTO.getExtDetails() == null) {
            chatMessageDTO.setExtDetails(new ChatMessageDTO.ExtDetails());
        }
        // 未显式选择时自动识别问数数据集。
        if (Objects.isNull(chatMessageDTO.getExtDetails().getDataId())) {
            Flux<AiMessageResultDTO> just = autoChoice(chatMessageDTO);
            if (just != null)
                return just;
        }

        Long dataId = chatMessageDTO.getExtDetails().getDataId();
        String tableSchemas = aiDataService.queryDataSchema(dataId);
        String terminologies = aiDataService.queryTerminology(dataId);
        chatMessageDTO.getExtDetails().setDataId(dataId);
        chatMessageDTO.getExtDetails().setFuncName(chat2SqlFunctionCalling.functionName());
        ChatMessageContextHolder.set(chatMessageDTO);

        // 更新record 记录
        if (!isTableOnly(chatMessageDTO)) {
            AiChatRecordEntity recordEntity = new AiChatRecordEntity();
            recordEntity.setRecordId(chatMessageDTO.getMessageKey());
            recordEntity.setExtDetails(JSONUtil.toJsonStr(chatMessageDTO.getExtDetails()));
            chatRecordMapper.updateById(recordEntity);
        }

        Triple<ChatModel, AiAssistantService, String> jsonAssistantTriple = modelProvider
                .getAiJSONAssistant(chatMessageDTO.getModelName());

        ChatMemory chatMemory = chatMemoryAdvisorProvider.get(chatMessageDTO.getConversationId());

        String render = PromptBuilder.render(CHAT2DB_USER, Map.of("terminologies", terminologies, "tableSchema",
                tableSchemas, "userInput", chatMessageDTO.getContent(), "tenantId",
                Objects.nonNull(TenantContextHolder.getTenantId()) ? TenantContextHolder.getTenantId() : StrUtil.EMPTY,
                systemTime, DateUtil.now()));

        if (!isTableOnly(chatMessageDTO) && knowledgeProperties.isShowSimilarQuestions()) {
            similarQuestionGenerateService.generateDatabaseSimilarQuestions(chatMessageDTO, tableSchemas);
        }

        ChatRequest chatRequest = buildChatRequest(chatMemory, chat2SqlFunctionCalling, render,
                jsonAssistantTriple.getRight());
        ChatResponse chatResponse = jsonAssistantTriple.getLeft().chat(chatRequest);

        String repair = JSONRepairUtil.repair(chatResponse.aiMessage().text());
        log.info("json chatResponse: {}", chatResponse.aiMessage().text());

        // 使用参数调用原有的函数逻辑
        ToolExecutionRequest toolExecutionRequest = ToolExecutionRequest.builder()
                .name(chat2SqlFunctionCalling.functionName())
                .arguments(repair)
                .id(chatMessageDTO.getConversationId())
                .build();

        R<String> resultR = isTableOnly(chatMessageDTO)
                ? chat2SqlFunctionCalling.executeTableOnly(repair, chatMessageDTO)
                : chat2SqlFunctionCalling.execute(toolExecutionRequest);
        String result = StrUtil.isBlank(resultR.getData()) ? resultR.getMsg() : resultR.getData();
        chatMemory.add(AiMessage.from(chatResponse.aiMessage().text() + StrUtil.LF + result));

        ChatMessageDTO resultChatMessageDTO = ChatMessageContextHolder.get();

        AiMessageResultDTO aiMessageResultDTO = new AiMessageResultDTO(result);
        if (!isTableOnly(chatMessageDTO) && Objects.nonNull(resultChatMessageDTO)
                && Objects.nonNull(resultChatMessageDTO.getExtDetails())
                && Objects.nonNull(resultChatMessageDTO.getExtDetails().getChartType())) {
            aiMessageResultDTO.setChartType(resultChatMessageDTO.getExtDetails().getChartType());
            aiMessageResultDTO.setChartId(resultChatMessageDTO.getExtDetails().getChartId());
        }

        return Flux.just(aiMessageResultDTO);
    }

}
