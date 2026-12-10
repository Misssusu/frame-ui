package com.shiwensoft.frame.aigc.constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 特殊支持的模型枚举类 定义了系统中需要特殊处理的各种AI模型
 *
 * @author frame
 * @date 2024/4/15
 * <p>
 */
@Getter
@RequiredArgsConstructor
public enum ModelSupportEnums {

    /**
     * 阿里云CosyVoice V1 - 语音合成模型
     */
    ALIYUN_COSYVOICE_V1("cosyvoice-v1", "Aliyun", "Cosyvoice V1"),

    /**
     * 阿里百炼 Qwen3 流式语音识别模型。
     */
    ALIYUN_QWEN3_ASR_FLASH_REALTIME("qwen3-asr-flash-realtime", "Aliyun", "qwen3 asr flash realtime"),

    /**
     * 阿里云多模态嵌入V1 - 支持文本和图像的嵌入模型
     */
    ALIYUN_MULTIMODAL_V1("multimodal-embedding-v1", "Aliyun", "MULTIMODAL V1"),

    /**
     * 智谱GLM-4.7-Flash - 免费聊天模型，未配置默认聊天模型时的系统内置兜底
     */
    GLM_4_7_FLASH("glm-4.7-flash", "ChatGLM", "Glm 4.7 Flash"),

    /**
     * 智谱GLM-4.6V-Flash - 多模态视觉语言模型，未配置默认视觉模型时的系统内置兜底
     */
    GLM_4_6V_FLASH("glm-4.6v-flash", "ChatGLM", "Glm 4.6v Flash"),

    /**
     * Gitee提供的免费嵌入模型Qwen3-Embedding-8B
     */
    GITEE_QWEN3_EMBEDDING_8B("Qwen3-Embedding-8B", "Gitee", "Gitee free embed"),

    /**
     * SiliconFlow SenseVoice Small - 语音识别模型
     */
    SILICONFLOW_SENSE_VOICE_SMALL("FunAudioLLM/SenseVoiceSmall", "Siliconflow", "Fun Audio LLM Sense Voice Small"),

    /**
     * SiliconFlow GPT-SoVITS - 语音克隆与合成模型
     */
    SILICONFLOW_GPT_SOVITS("RVC-Boss/GPT-SoVITS", "Siliconflow", "RVC-Boss/GPT-SoVITS:alex"),

    /**
     * 豆包Seedream4模型ARK版本标识
     * <p>
     * 参数1: 模型唯一标识符 参数2: 平台名称(Ark) 参数3: 模型简称
     */
    ARK_DOUBAO_SEEDREAM4("doubao-seedream-4-5-251128", "Ark", "doubao-seedream-4.5"),

    /**
     * 豆包 Seedance 视频模型配置。
     */
    ARK_DOUBAO_SEEDANCE("doubao-seedance-1-5-pro-251215", "Ark", "doubao-seedance-1.5-pro"),

    /**
     * 豆包嵌入视觉模型配置
     */
    ARK_DOUBAO_EMBEDDING_VISION("doubao-embedding-vision-251215", "Ark", "doubao-embedding-vision"),

    /**
     * 豆包语音合成大模型 2.0。
     */
    ARK_DOUBAO_TTS_2_0("seed-tts-2.0", "Ark", "doubao seed tts 2.0"),

    /**
     * 豆包大模型流式语音识别优化版。
     */
    ARK_DOUBAO_ASR_BIGMODEL_ASYNC("bigmodel_async", "Ark", "doubao bigmodel async asr"),

    /**
     * Jina Reader - 网页内容提取模型
     */
    JINA_READER("jina-ai/jina-reader", "Jina", "Jina Reader"),

    /**
     * DeepSeek Fetch - 网页内容提取，与 Search 共用厂商凭据、独立启用
     */
    DEEPSEEK_FETCH("deepseek-web-fetch", "DeepSeek", "DeepSeek Fetch"),

    /**
     * 阿里云GTE-Rerank V2 - 文本重排序模型
     */
    ALIYUN_GTE_RERANK_V2("gte-rerank-v2", "Aliyun", "gte-rerank-v2"),

    /**
     * Gitee SenseVoice Small - 语音识别模型
     */
    GITEE_SENSE_VOICE_SMALL("SenseVoiceSmall", "Gitee", "SenseVoiceSmall"),

    /**
     * Mineru - 文档解析服务
     */
    MINERU("mineru", "Mineru", "Mineru Document Parser"),

    /**
     * PP-OCR - 版面解析OCR服务
     */
    PPOCR("ppocr", "PPOcr", "PaddleOCR VL 1.5 Layout Parser"),

    /**
     * Docling - 文档解析服务
     */
    DOCLING("docling", "Docling", "Docling Document Parser"),

    /**
     * Knowhere - 官方文档解析服务
     */
    KNOWHERE("knowhere", "Knowhere", "Knowhere Document Parser");

    /**
     * 模型编码
     */
    private final String code;

    /**
     * 模型提供商
     */
    private final String provider;

    /**
     * 模型描述
     */
    private final String desc;

}
