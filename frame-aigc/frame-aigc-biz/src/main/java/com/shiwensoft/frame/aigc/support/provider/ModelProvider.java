package com.shiwensoft.frame.aigc.support.provider;

import cn.hutool.core.lang.Pair;
import com.shiwensoft.frame.aigc.constant.ModelTypeEnums;
import com.shiwensoft.frame.aigc.constant.VoiceTypeEnums;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.service.*;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.embedding.DimensionAwareEmbeddingModel;
import dev.langchain4j.model.scoring.ScoringModel;
import org.apache.commons.lang3.tuple.Triple;

/**
 * AI模型提供者接口
 * <p>
 * 对外提供各类 AI 助手与模型实例的统一获取入口，内部带缓存。
 * <p>
 * 模型引用（modelRef）解析规则，所有 getXxx(String modelRef) 方法的入参遵循同一约定：
 * <ul>
 * <li>空白 → 使用该类型标记为默认的模型（ai_model.default_model = 1）</li>
 * <li>非空 → 按序精确查库：平台别名（ai_model.name）→ 厂商原始模型名（ai_model.model_name），
 * 不解析引用格式；模型落库时别名默认为 provider:modelName，该形式同样由别名命中</li>
 * </ul>
 * 注意与 {@link AiModelEntity#getModelName()}（厂商原始模型名，如 {@code gpt-4o}）区分。
 *
 * @author frame
 * @date 2024/09/29
 */
public interface ModelProvider {

    /**
     * 清除所有缓存的模型实例
     */
    void clearModels();

    /**
     * 判断是否支持指定的模型类型
     *
     * @param aiModel 模型实体
     * @return 是否支持
     */
    boolean support(AiModelEntity aiModel);

    /**
     * 校验模型参数是否合法
     *
     * @param aiModel 模型实体
     * @return 参数是否有效
     */
    default boolean checkParams(AiModelEntity aiModel) {
        return true;
    }

    /**
     * 获取文件处理助手（Siliconflow 图像/音频等）
     *
     * @param modelRef 模型引用，解析规则见类注释
     * @return 文件处理助手服务
     */
    AiAssistantSiliconflowService getSiliconflowAssistant(String modelRef);

    /**
     * 获取ARK助手服务
     *
     * @param modelRef 模型引用，解析规则见类注释
     * @return ARK助手服务实例
     */
    AiAssistantArkService getArkAssistant(String modelRef);

    /**
     * 基于已解析的运行时模型获取 ARK 助手服务
     *
     * @param model 已合并厂商凭据的 ARK 模型
     * @return ARK助手服务实例
     */
    AiAssistantArkService getArkAssistant(AiModelEntity model);

    /**
     * 获取Gitee AI助手服务
     *
     * @param modelRef 模型引用，解析规则见类注释
     * @return Gitee AI助手服务实例
     */
    AiAssistantGiteeService getGiteeAssistant(String modelRef);

    /**
     * 获取指定模型的同步聊天助手
     *
     * @param modelRef 模型引用，解析规则见类注释
     * @return 聊天模型和助手服务的组合
     */
    Pair<ChatModel, AiAssistantService> getAiAssistant(String modelRef);

    /**
     * 获取默认的AI助手
     *
     * @return 默认聊天模型和助手服务的组合
     */
    Pair<ChatModel, AiAssistantService> getAiAssistant();

    /**
     * 获取默认视觉理解 AI 助手。
     * <p>
     * 选择已开启视觉能力的默认聊天模型；未配置时回退到任意已启用的视觉聊天模型。
     * </p>
     * @return 视觉聊天模型和助手服务的组合
     * @throws com.shiwensoft.frame.common.core.exception.CheckedException 未配置已开启视觉能力的聊天模型
     */
    Pair<ChatModel, AiAssistantService> getAiVisionAssistant();

    /**
     * 获取指定视觉理解 AI 助手。
     * @param modelRef 已开启视觉能力的聊天模型引用，为空则与 {@link #getAiVisionAssistant()} 相同
     * @return 视觉聊天模型和助手服务的组合
     * @throws com.shiwensoft.frame.common.core.exception.CheckedException 聊天模型不存在或未开启视觉能力
     */
    Pair<ChatModel, AiAssistantService> getAiVisionAssistant(String modelRef);

    /**
     * 获取默认视觉理解流式 AI 助手。
     * <p>
     * 选择已开启视觉能力的默认聊天模型；未配置时回退到任意已启用的视觉聊天模型。
     * </p>
     * @return 视觉流式聊天模型和助手服务的组合
     * @throws com.shiwensoft.frame.common.core.exception.CheckedException 未配置已开启视觉能力的聊天模型
     */
    Pair<StreamingChatModel, AiStreamAssistantService> getAiVisionStreamAssistant();

    /**
     * 获取指定视觉理解流式 AI 助手。
     * @param modelRef 已开启视觉能力的聊天模型引用，为空则与 {@link #getAiVisionStreamAssistant()} 相同
     * @return 视觉流式聊天模型和助手服务的组合
     * @throws com.shiwensoft.frame.common.core.exception.CheckedException 聊天模型不存在或未开启视觉能力
     */
    Pair<StreamingChatModel, AiStreamAssistantService> getAiVisionStreamAssistant(String modelRef);

    /**
     * 获取JSON格式输出的AI助手
     *
     * @param modelRef 模型引用，解析规则见类注释
     * @return 聊天模型、助手服务和JSON格式类型的三元组
     */
    Triple<ChatModel, AiAssistantService, String> getAiJSONAssistant(String modelRef);

    /**
     * 获取流式AI助手
     *
     * @param modelRef 模型引用，解析规则见类注释
     * @return 流式聊天模型和助手服务的组合
     */
    Pair<StreamingChatModel, AiStreamAssistantService> getAiStreamAssistant(String modelRef);

    /**
     * 获取流式AI助手
     *
     * @param modelRef 模型引用，解析规则见类注释
     * @param thinkingEnabled 是否强制开启本次 Chat 调用的思考；false 保留模型配置
     * @return 流式聊天模型和助手服务的组合
     */
    Pair<StreamingChatModel, AiStreamAssistantService> getAiStreamAssistant(String modelRef, boolean thinkingEnabled);

    /**
     * 获取无记忆的流式AI助手
     *
     * @param modelRef 模型引用，解析规则见类注释
     * @return 流式聊天模型和无记忆助手服务的组合
     */
    Pair<StreamingChatModel, AiNoMemoryStreamAssistantService> getAiNoMemoryStreamAssistant(String modelRef);

    /**
     * 获取函数调用AI助手
     *
     * @param modelRef 模型引用，解析规则见类注释
     * @return 流式聊天模型和函数助手服务的组合
     */
    Pair<StreamingChatModel, AiFunctionAssistantService> getAiFunctionAssistant(String modelRef);

    /**
     * 获取向量嵌入模型
     *
     * @param modelRef 模型引用，解析规则见类注释
     * @return 嵌入模型实例
     */
    DimensionAwareEmbeddingModel getEmbeddingModel(String modelRef);

    /**
     * 获取重排序评分模型
     *
     * @param modelRef 模型引用，解析规则见类注释
     * @return 评分模型实例
     */
    ScoringModel getRerankerModel(String modelRef);

    /**
     * 解析运行时模型配置
     *
     * @param modelRef  模型引用，解析规则见类注释
     * @param modelType 模型类型
     * @return 带厂商凭据的模型配置
     */
    AiModelEntity resolveRuntimeModel(String modelRef, ModelTypeEnums modelType);

    /**
     * 解析运行时模型配置
     *
     * @param modelRef  模型引用，解析规则见类注释
     * @param modelType 模型类型
     * @param thinkingEnabled 是否强制开启本次 Chat 调用的思考；false 保留模型配置
     * @return 带厂商凭据的模型配置
     */
    AiModelEntity resolveRuntimeModel(String modelRef, ModelTypeEnums modelType, Boolean thinkingEnabled);

    /**
     * 解析语音运行时模型配置
     *
     * @param modelRef  模型引用，解析规则见类注释
     * @param voiceType 语音模型用途
     * @return 带厂商凭据的模型配置
     */
    AiModelEntity resolveRuntimeVoiceModel(String modelRef, VoiceTypeEnums voiceType);

    /**
     * 按厂商原始模型名查找模型配置
     * <p>
     * 用于工具型模型场景（mineru、ppocr、docling、jina-reader 等），入参是 ai_model.model_name
     * 原始模型名而非模型引用；未命中模型记录时回退按厂商编码或名称构造运行时配置。
     *
     * @param modelName 厂商原始模型名
     * @return 对应的AI模型实体，未找到时返回null
     */
    AiModelEntity getByModelName(String modelName);

}
