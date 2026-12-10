package com.shiwensoft.frame.aigc.support.handler.model;

import cn.hutool.cache.Cache;
import cn.hutool.cache.CacheUtil;
import cn.hutool.core.lang.Pair;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import com.shiwensoft.frame.aigc.constant.ModelTypeEnums;
import com.shiwensoft.frame.aigc.constant.VoiceTypeEnums;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.service.*;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.util.AiModelCapabilities;
import com.shiwensoft.frame.common.core.exception.CheckedException;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.embedding.DimensionAwareEmbeddingModel;
import dev.langchain4j.model.scoring.ScoringModel;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.tuple.Triple;

import java.util.Objects;

/**
 * 抽象模型构建处理器
 * <p>
 * 所有 AI 模型构建处理器的基类，实现「查缓存 → resolveRuntimeModel 解析模型引用 → buildXxx 构建 → 放缓存」的模板流程。
 * buildXxx 系列由子类按厂商协议实现，外部调用方只使用 {@link ModelProvider} 上的 getXxx 入口。
 * </p>
 * <p>
 * 使用 LRU 缓存策略，最大缓存 1024 个模型实例。
 * </p>
 *
 * @author frame
 * @date 2024/09/29
 */
@Slf4j
public abstract class AbstractModelBuildHandler implements ModelProvider {

    /**
     * AI 助手服务缓存
     * <p>
     * 缓存同步调用的聊天模型和对应的助手服务实例。 Key: 模型类型 + 模型引用，Value: Pair<聊天模型, 助手服务>
     * </p>
     */
    final static Cache<String, Pair<ChatModel, AiAssistantService>> AI_ASSISTANT_SERVICE_CACHE = CacheUtil.newLRUCache(1024);

    /**
     * AI JSON 助手服务缓存
     * <p>
     * 缓存支持 JSON 输出模式的聊天模型和对应的助手服务实例。 Key: 模型类型 + 模型引用，Value: Triple<聊天模型, 助手服务, 响应格式类型>
     * </p>
     */
    final static Cache<String, Triple<ChatModel, AiAssistantService, String>> AI_JSON_ASSISTANT_SERVICE_CACHE = CacheUtil.newLRUCache(1024);

    /**
     * AI 流式助手服务缓存
     * <p>
     * 缓存流式响应的聊天模型和对应的助手服务实例。 Key: 模型类型 + 模型引用，Value: Pair<流式聊天模型, 流式助手服务>
     * </p>
     */
    final static Cache<String, Pair<StreamingChatModel, AiStreamAssistantService>> AI_STREAM_ASSISTANT_SERVICE_CACHE = CacheUtil.newLRUCache(1024);

    /**
     * AI 无记忆流式助手服务缓存
     * <p>
     * 缓存不保存对话历史的流式聊天模型和对应的助手服务实例。 Key: 模型类型 + 模型引用，Value: Pair<流式聊天模型, 无记忆流式助手服务>
     * </p>
     */
    final static Cache<String, Pair<StreamingChatModel, AiNoMemoryStreamAssistantService>> AI_NOMEMORY_STREAM_ASSISTANT_SERVICE_CACHE = CacheUtil.newLRUCache(1024);

    /**
     * AI 函数助手服务缓存
     * <p>
     * 缓存支持 Function Calling 的流式聊天模型和对应的助手服务实例。 Key: 模型类型 + 模型引用，Value: Pair<流式聊天模型, 函数助手服务>
     * </p>
     */
    final static Cache<String, Pair<StreamingChatModel, AiFunctionAssistantService>> AI_FUNCTION_ASSISTANT_SERVICE_CACHE = CacheUtil.newLRUCache(1024);

    /**
     * AI 嵌入模型缓存
     * <p>
     * 缓存文本嵌入模型，用于将文本转换为向量表示。 Key: 模型类型 + 模型引用，Value: 嵌入模型实例
     * </p>
     */
    final static Cache<String, DimensionAwareEmbeddingModel> AI_EMBEDDING_CACHE = CacheUtil.newLRUCache(1024);

    /**
     * AI 图像/文件处理服务缓存
     * <p>
     * 缓存图像生成或文件处理相关的服务实例。 Key: 模型类型 + 模型引用，Value: Siliconflow 助手服务实例
     * </p>
     */
    final static Cache<String, AiAssistantSiliconflowService> AI_IMAGE_CACHE = CacheUtil.newLRUCache(1024);

    /**
     * AI助手方舟服务缓存，使用LRU算法，最大容量为1024
     */
    final static Cache<String, AiAssistantArkService> AI_ARK_CACHE = CacheUtil.newLRUCache(1024);

    /**
     * Gitee AI助手服务缓存，使用LRU算法，最大容量为1024
     */
    final static Cache<String, AiAssistantGiteeService> AI_GITEE_CACHE = CacheUtil.newLRUCache(1024);

    /**
     * AI 模型实体缓存
     * <p>
     * 根据厂商原始模型名缓存模型实体，避免频繁数据库查询。 Key: 原始模型名，Value: 模型实体
     * </p>
     */
    final static Cache<String, AiModelEntity> AI_MODEL_ENTITY_CACHE = CacheUtil.newLRUCache(1024);

    /**
     * AI 重排序模型缓存
     * <p>
     * 缓存重排序评分模型，用于对检索结果进行重新排序。 Key: 模型引用，Value: 评分模型实例
     * </p>
     */
    final static Cache<String, ScoringModel> AI_RERANKER_CACHE = CacheUtil.newLRUCache(1024);

    /**
     * 构建同步聊天助手
     *
     * @param aiModel AI模型配置
     * @return 聊天模型和助手服务的组合
     */
    protected abstract Pair<ChatModel, AiAssistantService> buildAiAssistant(AiModelEntity aiModel);

    /**
     * 构建JSON格式输出的聊天助手
     *
     * @param aiModel AI模型配置
     * @return 聊天模型、助手服务和JSON格式类型的三元组
     */
    protected abstract Triple<ChatModel, AiAssistantService, String> buildAiJSONAssistant(AiModelEntity aiModel);

    /**
     * 构建流式聊天助手
     *
     * @param aiModel AI模型配置
     * @return 流式聊天模型和助手服务的组合
     */
    protected abstract Pair<StreamingChatModel, AiStreamAssistantService> buildAiStreamAssistant(AiModelEntity aiModel);

    /**
     * 构建无记忆的流式聊天助手
     *
     * @param aiModel AI模型配置
     * @return 流式聊天模型和无记忆助手服务的组合
     */
    protected abstract Pair<StreamingChatModel, AiNoMemoryStreamAssistantService> buildAiNoMemoryStreamAssistant(AiModelEntity aiModel);

    /**
     * 构建函数调用助手
     *
     * @param aiModel AI模型配置
     * @return 流式聊天模型和函数助手服务的组合
     */
    protected abstract Pair<StreamingChatModel, AiFunctionAssistantService> buildAiFunctionAssistant(AiModelEntity aiModel);

    /**
     * 构建向量嵌入模型
     *
     * @param model 模型配置
     * @return 嵌入模型实例
     */
    protected abstract DimensionAwareEmbeddingModel buildEmbeddingModel(AiModelEntity model);

    /**
     * 构建重排序评分模型
     *
     * @param model 模型配置
     * @return 评分模型实例
     */
    protected abstract ScoringModel buildScoringModel(AiModelEntity model);

    /**
     * 构建文件处理助手（图像、音频、视频等）
     *
     * @param model 模型配置
     * @return 文件处理助手服务
     */
    protected abstract AiAssistantSiliconflowService buildFileAssistant(AiModelEntity model);

    /**
     * 构建ARK助手服务
     *
     * @param model AI模型实体
     * @return ARK助手服务实例
     */
    protected abstract AiAssistantArkService buildArkAssistant(AiModelEntity model);

    /**
     * 构建Gitee AI助手服务
     *
     * @param model AI模型实体
     * @return Gitee AI助手服务实例
     */
    protected abstract AiAssistantGiteeService buildGiteeAssistant(AiModelEntity model);

    private String cacheKey(ModelTypeEnums modelTypeEnums, String modelRef) {
        return cacheKey(modelTypeEnums, modelRef, Boolean.FALSE);
    }

    private String cacheKey(ModelTypeEnums modelTypeEnums, String modelRef, Boolean thinkingEnabled) {
        String key = modelTypeEnums.getType() + modelRef;
        if (ModelTypeEnums.CHAT == modelTypeEnums && Boolean.TRUE.equals(thinkingEnabled)) {
            return key + ":thinking";
        }
        return key;
    }

    /**
     * 获取 AI 助手服务（同步调用）
     * <p>
     * 返回指定模型的同步聊天模型和助手服务实例。 如果未指定模型引用，则使用默认聊天模型。 优先从缓存中获取，如果不存在则创建新实例并缓存。
     * </p>
     *
     * @param modelRef 模型引用，可以为空
     * @return 包含 ChatModel 和 AiAssistantService 的 Pair 对象
     */
    @Override
    public Pair<ChatModel, AiAssistantService> getAiAssistant(String modelRef) {
        return this.getAiAssistant(modelRef, ModelTypeEnums.CHAT);
    }

    /**
     * 按指定模型类型获取 AI 助手服务（同步调用）
     *
     * @param modelRef       模型引用
     * @param modelTypeEnums 模型类型枚举
     * @return 包含 ChatModel 和 AiAssistantService 的 Pair 对象
     */
    private Pair<ChatModel, AiAssistantService> getAiAssistant(String modelRef, ModelTypeEnums modelTypeEnums) {
        String cacheKey = cacheKey(modelTypeEnums, modelRef);
        Pair<ChatModel, AiAssistantService> aiAssistantServicePair = AI_ASSISTANT_SERVICE_CACHE.get(cacheKey);

        if (Objects.nonNull(aiAssistantServicePair)) {
            return aiAssistantServicePair;
        }

        aiAssistantServicePair = buildAiAssistant(resolveRuntimeModel(modelRef, modelTypeEnums));
        AI_ASSISTANT_SERVICE_CACHE.put(cacheKey, aiAssistantServicePair);
        return aiAssistantServicePair;
    }

    /**
     * 获取 AI 流式助手服务
     * <p>
     * 返回指定模型的流式聊天模型和助手服务实例。 流式响应允许实时接收 AI 生成的文本，提供更好的用户体验。
     * </p>
     *
     * @param modelRef 模型引用
     * @return 包含 StreamingChatModel 和 AiStreamAssistantService 的 Pair 对象
     */
    @Override
    public Pair<StreamingChatModel, AiStreamAssistantService> getAiStreamAssistant(String modelRef) {
        return this.getAiStreamAssistant(modelRef, false);
    }

    @Override
    public Pair<StreamingChatModel, AiStreamAssistantService> getAiStreamAssistant(String modelRef, boolean thinkingEnabled) {
        return this.getAiStreamAssistant(modelRef, ModelTypeEnums.CHAT, thinkingEnabled);
    }

    /**
     * 按指定模型类型获取AI流式助手服务
     *
     * @param modelRef       模型引用
     * @param modelTypeEnums 模型类型枚举
     * @return AI流式助手模型和服务的配对对象
     */
    private Pair<StreamingChatModel, AiStreamAssistantService> getAiStreamAssistant(String modelRef, ModelTypeEnums modelTypeEnums) {
        return this.getAiStreamAssistant(modelRef, modelTypeEnums, false);
    }

    private Pair<StreamingChatModel, AiStreamAssistantService> getAiStreamAssistant(String modelRef, ModelTypeEnums modelTypeEnums, boolean thinkingEnabled) {
        String cacheKey = cacheKey(modelTypeEnums, modelRef, thinkingEnabled);
        Pair<StreamingChatModel, AiStreamAssistantService> aiStreamAssistantServicePair = AI_STREAM_ASSISTANT_SERVICE_CACHE.get(cacheKey);

        if (Objects.nonNull(aiStreamAssistantServicePair)) {
            return aiStreamAssistantServicePair;
        }

        aiStreamAssistantServicePair = buildAiStreamAssistant(resolveRuntimeModel(modelRef, modelTypeEnums, thinkingEnabled));
        AI_STREAM_ASSISTANT_SERVICE_CACHE.put(cacheKey, aiStreamAssistantServicePair);
        return aiStreamAssistantServicePair;
    }

    /**
     * 获取 AI 函数助手服务
     * <p>
     * 返回支持 Function Calling 功能的流式聊天模型和助手服务实例。 Function Calling 允许 AI
     * 调用预定义的函数/工具，实现更复杂的交互逻辑。
     * </p>
     *
     * @param modelRef 模型引用
     * @return 包含 StreamingChatModel 和 AiFunctionAssistantService 的 Pair 对象
     */
    @Override
    public Pair<StreamingChatModel, AiFunctionAssistantService> getAiFunctionAssistant(String modelRef) {
        String cacheKey = cacheKey(ModelTypeEnums.CHAT, modelRef);
        Pair<StreamingChatModel, AiFunctionAssistantService> aiFunctionAssistantServicePair = AI_FUNCTION_ASSISTANT_SERVICE_CACHE.get(cacheKey);

        if (Objects.nonNull(aiFunctionAssistantServicePair)) {
            return aiFunctionAssistantServicePair;
        }

        aiFunctionAssistantServicePair = buildAiFunctionAssistant(resolveRuntimeModel(modelRef, ModelTypeEnums.CHAT));
        AI_FUNCTION_ASSISTANT_SERVICE_CACHE.put(cacheKey, aiFunctionAssistantServicePair);
        return aiFunctionAssistantServicePair;
    }

    /**
     * 获取文本嵌入模型
     * <p>
     * 返回指定的文本嵌入模型实例，用于将文本转换为向量表示。 这些向量可以用于语义搜索、文本相似度计算等任务。
     * </p>
     *
     * @param modelRef 模型引用
     * @return 支持维度感知的嵌入模型实例
     */
    @Override
    public DimensionAwareEmbeddingModel getEmbeddingModel(String modelRef) {

        String cacheKey = cacheKey(ModelTypeEnums.EMBEDDING, modelRef);
        DimensionAwareEmbeddingModel embeddingModel = AI_EMBEDDING_CACHE.get(cacheKey);

        if (Objects.nonNull(embeddingModel)) {
            return embeddingModel;
        }

        embeddingModel = buildEmbeddingModel(resolveRuntimeModel(modelRef, ModelTypeEnums.EMBEDDING));
        AI_EMBEDDING_CACHE.put(cacheKey, embeddingModel);
        return embeddingModel;
    }

    /**
     * 获取重排序模型
     * <p>
     * 返回指定的重排序评分模型实例，用于对检索结果进行重新排序。 重排序模型可以根据查询和文档的相关性重新评分，提高检索质量。 如果模型不存在，返回 null。
     * </p>
     *
     * @param modelRef 模型引用
     * @return 评分模型实例，如果不存在则返回 null
     */
    @Override
    public ScoringModel getRerankerModel(String modelRef) {
        ScoringModel scoringModel = AI_RERANKER_CACHE.get(modelRef);

        if (Objects.nonNull(scoringModel)) {
            return scoringModel;
        }

        AiModelEntity aiModelEntity = resolveRuntimeModel(modelRef, ModelTypeEnums.RERANKER);

        if (Objects.isNull(aiModelEntity)) {
            return null;
        }

        scoringModel = buildScoringModel(aiModelEntity);
        AI_RERANKER_CACHE.put(modelRef, scoringModel);
        return scoringModel;
    }

    /**
     * 获取 AI JSON 助手服务
     * <p>
     * 返回支持 JSON 格式输出的聊天模型和助手服务实例。 这种模式确保 AI 输出的内容是结构化的 JSON 格式， 方便程序解析和处理。
     * </p>
     *
     * @param modelRef 模型引用，可以为空
     * @return Triple 对象，包含：ChatModel、AiAssistantService 和响应格式类型
     */
    @Override
    public Triple<ChatModel, AiAssistantService, String> getAiJSONAssistant(String modelRef) {

        Triple<ChatModel, AiAssistantService, String> aiAssistantServicePair = null;
        if (StrUtil.isNotBlank(modelRef)) {
            aiAssistantServicePair = AI_JSON_ASSISTANT_SERVICE_CACHE.get(cacheKey(ModelTypeEnums.CHAT, modelRef));

            if (Objects.nonNull(aiAssistantServicePair)) {
                return aiAssistantServicePair;
            }
        }

        aiAssistantServicePair = buildAiJSONAssistant(resolveRuntimeModel(modelRef, ModelTypeEnums.CHAT));
        AI_JSON_ASSISTANT_SERVICE_CACHE.put(cacheKey(ModelTypeEnums.CHAT, modelRef), aiAssistantServicePair);
        return aiAssistantServicePair;
    }

    /**
     * 获取文件/图像处理助手服务
     * <p>
     * 返回用于处理文件或图像的服务实例。 目前主要用于 Siliconflow 等服务的图像生成或文件处理。
     * </p>
     *
     * @param modelRef 模型引用
     * @return Siliconflow 助手服务实例
     */
    @Override
    public AiAssistantSiliconflowService getSiliconflowAssistant(String modelRef) {
        String cacheKey = cacheKey(ModelTypeEnums.IMAGE, modelRef);
        AiAssistantSiliconflowService imageModel = AI_IMAGE_CACHE.get(cacheKey);

        if (Objects.nonNull(imageModel)) {
            return imageModel;
        }

        imageModel = buildFileAssistant(resolveRuntimeModel(modelRef, ModelTypeEnums.IMAGE));
        AI_IMAGE_CACHE.put(cacheKey, imageModel);
        return imageModel;
    }

    /**
     * 获取ARK助手服务
     *
     * @param modelRef 模型引用
     * @return ARK助手服务实例
     */
    @Override
    public AiAssistantArkService getArkAssistant(String modelRef) {
        return getArkAssistant(resolveRuntimeModel(modelRef, ModelTypeEnums.IMAGE));
    }

    /**
     * 基于已解析的运行时模型获取ARK助手服务
     *
     * @param model 已合并厂商凭据的 ARK 模型
     * @return ARK助手服务实例
     */
    @Override
    public AiAssistantArkService getArkAssistant(AiModelEntity model) {
        if (Objects.isNull(model)) {
            return null;
        }

        String cacheKey = StrUtil.format("{}{}", model.getModelType(), model.getName());
        AiAssistantArkService arkAssistantService = AI_ARK_CACHE.get(cacheKey);

        if (Objects.nonNull(arkAssistantService)) {
            return arkAssistantService;
        }

        arkAssistantService = buildArkAssistant(model);
        AI_ARK_CACHE.put(cacheKey, arkAssistantService);
        return arkAssistantService;
    }

    /**
     * 获取Gitee AI助手服务
     *
     * @param modelRef 模型引用
     * @return Gitee AI助手服务实例
     */
    @Override
    public AiAssistantGiteeService getGiteeAssistant(String modelRef) {
        AiAssistantGiteeService giteeAssistantService = AI_GITEE_CACHE.get(modelRef);

        if (Objects.nonNull(giteeAssistantService)) {
            return giteeAssistantService;
        }

        giteeAssistantService = buildGiteeAssistant(resolveRuntimeModel(modelRef, ModelTypeEnums.VOICE));
        AI_GITEE_CACHE.put(modelRef, giteeAssistantService);
        return giteeAssistantService;
    }

    /**
     * 获取默认的 AI 助手服务
     * <p>
     * 返回系统配置的默认聊天模型和助手服务实例。 默认模型是在数据库中标记为 default_model=1 的 CHAT 类型模型。
     * 如果没有配置默认模型，回退到使用系统内置模型。
     * </p>
     *
     * @return 包含默认 ChatModel 和 AiAssistantService 的 Pair 对象
     */
    @Override
    public Pair<ChatModel, AiAssistantService> getAiAssistant() {
        return this.getAiAssistant(null, ModelTypeEnums.CHAT);
    }

    /**
     * 获取默认 AI 视觉助手服务。
     * <p>
     * 返回已开启视觉能力的默认聊天模型和助手服务实例；没有默认项时回退到任意已启用的视觉聊天模型。
     * </p>
     *
     * @return 包含 ChatModel 和 AiAssistantService 的 Pair 对象
     * @throws CheckedException 未配置已开启视觉能力的聊天模型
     */
    @Override
    public Pair<ChatModel, AiAssistantService> getAiVisionAssistant() {
        return this.getAiVisionAssistant(null);
    }

    /**
     * 获取指定 AI 视觉助手服务。
     * <p>
     * 通过 {@link AiModelService#resolveRuntimeVisionModel(String)} 解析已开启视觉能力的聊天模型，结果按模型引用缓存。
     * {@code modelRef} 为空时与 {@link #getAiVisionAssistant()} 相同。
     * </p>
     *
     * @param modelRef 已开启视觉能力的聊天模型引用，可为空
     * @return 包含 ChatModel 和 AiAssistantService 的 Pair 对象
     * @throws CheckedException 聊天模型不存在或未开启视觉能力
     */
    @Override
    public Pair<ChatModel, AiAssistantService> getAiVisionAssistant(String modelRef) {
        String cacheKey = cacheKey(ModelTypeEnums.CHAT, modelRef) + StrUtil.COLON + AiModelCapabilities.VISION;
        Pair<ChatModel, AiAssistantService> assistant = AI_ASSISTANT_SERVICE_CACHE.get(cacheKey);
        if (Objects.nonNull(assistant)) {
            return assistant;
        }
        assistant = buildAiAssistant(SpringUtil.getBean(AiModelService.class).resolveRuntimeVisionModel(modelRef));
        AI_ASSISTANT_SERVICE_CACHE.put(cacheKey, assistant);
        return assistant;
    }

    /**
     * 获取默认 AI 视觉流式助手服务。
     * <p>
     * 返回已开启视觉能力的默认聊天模型和流式助手服务实例；没有默认项时回退到任意已启用的视觉聊天模型。
     * </p>
     *
     * @return 包含 StreamingChatModel 和 AiStreamAssistantService 的 Pair 对象
     * @throws CheckedException 未配置已开启视觉能力的聊天模型
     */
    @Override
    public Pair<StreamingChatModel, AiStreamAssistantService> getAiVisionStreamAssistant() {
        return this.getAiVisionStreamAssistant(null);
    }

    /**
     * 获取指定 AI 视觉流式助手服务。
     * <p>
     * 通过 {@link AiModelService#resolveRuntimeVisionModel(String)} 解析已开启视觉能力的聊天模型，结果按模型引用缓存。
     * {@code modelRef} 为空时与 {@link #getAiVisionStreamAssistant()} 相同。
     * </p>
     *
     * @param modelRef 已开启视觉能力的聊天模型引用，可为空
     * @return 包含 StreamingChatModel 和 AiStreamAssistantService 的 Pair 对象
     * @throws CheckedException 聊天模型不存在或未开启视觉能力
     */
    @Override
    public Pair<StreamingChatModel, AiStreamAssistantService> getAiVisionStreamAssistant(String modelRef) {
        String cacheKey = cacheKey(ModelTypeEnums.CHAT, modelRef) + StrUtil.COLON + AiModelCapabilities.VISION;
        Pair<StreamingChatModel, AiStreamAssistantService> assistant = AI_STREAM_ASSISTANT_SERVICE_CACHE.get(cacheKey);
        if (Objects.nonNull(assistant)) {
            return assistant;
        }
        assistant = buildAiStreamAssistant(SpringUtil.getBean(AiModelService.class).resolveRuntimeVisionModel(modelRef));
        AI_STREAM_ASSISTANT_SERVICE_CACHE.put(cacheKey, assistant);
        return assistant;
    }

    /**
     * 获取 AI 无记忆流式助手服务
     * <p>
     * 返回不保存对话历史的流式聊天模型和助手服务实例。 适用于不需要上下文记忆的场景，如一次性问答、单轮对话等。
     * </p>
     *
     * @param modelRef 模型引用
     * @return 包含 StreamingChatModel 和 AiNoMemoryStreamAssistantService 的 Pair 对象
     */
    @Override
    public Pair<StreamingChatModel, AiNoMemoryStreamAssistantService> getAiNoMemoryStreamAssistant(String modelRef) {
        String cacheKey = cacheKey(ModelTypeEnums.CHAT, modelRef);
        Pair<StreamingChatModel, AiNoMemoryStreamAssistantService> aiStreamAssistantServicePair = AI_NOMEMORY_STREAM_ASSISTANT_SERVICE_CACHE.get(cacheKey);

        if (Objects.nonNull(aiStreamAssistantServicePair)) {
            return aiStreamAssistantServicePair;
        }

        aiStreamAssistantServicePair = buildAiNoMemoryStreamAssistant(resolveRuntimeModel(modelRef, ModelTypeEnums.CHAT));
        AI_NOMEMORY_STREAM_ASSISTANT_SERVICE_CACHE.put(cacheKey, aiStreamAssistantServicePair);
        return aiStreamAssistantServicePair;
    }

    /**
     * 按厂商原始模型名查找模型配置
     *
     * @param modelName 厂商原始模型名
     * @return 对应的AI模型实体，未找到时返回null
     */
    @Override
    public AiModelEntity getByModelName(String modelName) {
        AiModelEntity aiModelEntity = AI_MODEL_ENTITY_CACHE.get(modelName);

        if (Objects.nonNull(aiModelEntity)) {
            return aiModelEntity;
        }

        aiModelEntity = SpringUtil.getBean(AiModelService.class).getByModelName(modelName);

        if (Objects.nonNull(aiModelEntity)) {
            AI_MODEL_ENTITY_CACHE.put(modelName, aiModelEntity);
        }
        return aiModelEntity;
    }

    /**
     * 解析运行时模型配置
     *
     * @param modelRef  模型引用
     * @param modelType 模型类型
     * @return 带厂商凭据的模型配置
     */
    @Override
    public AiModelEntity resolveRuntimeModel(String modelRef, ModelTypeEnums modelType) {
        return SpringUtil.getBean(AiModelService.class).resolveRuntimeModel(modelRef, modelType);
    }

    @Override
    public AiModelEntity resolveRuntimeModel(String modelRef, ModelTypeEnums modelType, Boolean thinkingEnabled) {
        return SpringUtil.getBean(AiModelService.class).resolveRuntimeModel(modelRef, modelType, thinkingEnabled);
    }

    @Override
    public AiModelEntity resolveRuntimeVoiceModel(String modelRef, VoiceTypeEnums voiceType) {
        return SpringUtil.getBean(AiModelService.class).resolveRuntimeVoiceModel(modelRef, voiceType);
    }

    /**
     * 清除所有模型缓存
     * <p>
     * 清空所有类型的模型缓存，通常在模型或厂商配置变更时使用。 清除后，下次调用时将重新创建模型实例。
     * </p>
     */
    @Override
    public void clearModels() {
        AI_ASSISTANT_SERVICE_CACHE.clear();
        AI_JSON_ASSISTANT_SERVICE_CACHE.clear();
        AI_STREAM_ASSISTANT_SERVICE_CACHE.clear();
        AI_FUNCTION_ASSISTANT_SERVICE_CACHE.clear();
        AI_NOMEMORY_STREAM_ASSISTANT_SERVICE_CACHE.clear();
        AI_EMBEDDING_CACHE.clear();
        AI_RERANKER_CACHE.clear();
        AI_IMAGE_CACHE.clear();
        AI_ARK_CACHE.clear();
        AI_GITEE_CACHE.clear();
        AI_MODEL_ENTITY_CACHE.clear();
    }

}
