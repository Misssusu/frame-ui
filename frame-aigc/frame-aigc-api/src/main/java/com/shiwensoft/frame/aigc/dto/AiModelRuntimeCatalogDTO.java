package com.shiwensoft.frame.aigc.dto;

import java.util.List;

/**
 * PigWork 桌面端使用的企业模型目录。
 * <p>
 * 目录只包含模型展示与选择信息，不包含厂商 API Key 或真实 Base URL。
 *
 * @param version 目录内容版本
 * @param generatedAt 目录生成时间戳
 * @param defaultModel 默认模型引用，格式为 providerId/modelId
 * @param defaultImageModel 默认图片模型引用，格式为 providerId/modelId
 * @param realtimeSpeechRecognition 当前可用的实时语音识别能力；未配置时为 null
 * @param speechRecognition 语音输入能力，mode 为 realtime 或 file
 * @param providers 厂商列表
 * @author frame
 * @date 2026/08/14
 */
public record AiModelRuntimeCatalogDTO(String version, long generatedAt, String defaultModel, String defaultImageModel,
		RealtimeSpeechRecognition realtimeSpeechRecognition, SpeechRecognition speechRecognition,
		List<Provider> providers) {

	public AiModelRuntimeCatalogDTO {
		providers = List.copyOf(providers);
	}

	/**
	 * 模型厂商展示信息。
	 *
	 * @param id PigWork 运行时厂商ID
	 * @param sourceId PIGX 厂商记录ID，厂商记录缺失时为 null
	 * @param provider PIGX 厂商编码
	 * @param name 厂商名称
	 * @param logoKey Logo映射Key
	 * @param models 模型列表
	 */
	public record Provider(String id, Long sourceId, String provider, String name, String logoKey, List<Model> models) {

		public Provider {
			models = List.copyOf(models);
		}

	}

	/**
	 * 模型展示与选择信息。
	 *
	 * @param sourceId PIGX 模型记录ID
	 * @param id 厂商原始模型ID
	 * @param name 模型展示名称
	 * @param type 模型类型
	 * @param defaultModel 是否企业默认模型
	 * @param enabled 是否启用
	 * @param responseLimit 最大响应长度
	 * @param temperature 温度参数
	 * @param topP Top-P参数
	 * @param vision 是否支持视觉输入
	 * @param imageProfile 图片模型能力档案；非图片模型为 null
	 */
	public record Model(Long sourceId, String id, String name, String type, boolean defaultModel, boolean enabled,
			Integer responseLimit, Double temperature, Double topP, boolean vision, ImageProfile imageProfile) {
	}

	/**
	 * PigWork 实时语音识别能力。
	 *
	 * @param modelRef PIGX 模型引用，优先使用平台别名
	 * @param modelName 厂商原始模型名称
	 * @param provider 厂商编码
	 * @param sampleRate 输入 PCM 采样率
	 * @param encoding 输入音频编码
	 */
	public record RealtimeSpeechRecognition(String modelRef, String modelName, String provider, int sampleRate,
			String encoding) {
	}

	/**
	 * PigWork 语音输入能力；未配置可用模型时整个能力为 null。
	 *
	 * @param modelRef PIGX 模型引用，优先使用平台别名
	 * @param modelName 厂商原始模型名称
	 * @param provider 厂商编码
	 * @param sampleRate 输入 PCM 采样率，当前为 16000 Hz
	 * @param encoding 输入音频编码，当前为 pcm_s16le
	 * @param mode realtime 表示实时 PCM 识别，file 表示客户端将 PCM 包装为 WAV 后上传
	 */
	public record SpeechRecognition(String modelRef, String modelName, String provider, int sampleRate, String encoding,
			String mode) {
	}

	/**
	 * PigWork 图片创作可安全使用的脱敏能力档案。
	 *
	 * @param id 管理员显式配置的稳定档案 ID，例如 {@code seedream-5.0-pro}、{@code gpt-image-2}
	 * @param protocol 图片请求协议 ID，例如
	 * {@code ark-seedream-v1}、{@code openai-image-v1}；桌面端按该值选择 generations 或 edits，不能为空
	 * @param maxReferenceImages 单次请求允许的最大参考图数量
	 * @param sizes 目录兼容字段，当前固定为空列表；尺寸写在提示词里
	 * @param defaultSize 目录兼容字段，当前固定为空串
	 * @param outputFormats 支持的输出格式，不可变副本；不会为 null
	 * @param spatialEditing 模型是否支持空间编辑
	 * @param canvasExpansion 模型是否支持画布扩展
	 */
	public record ImageProfile(String id, String protocol, int maxReferenceImages, List<String> sizes,
			String defaultSize, List<String> outputFormats, boolean spatialEditing, boolean canvasExpansion) {

		public ImageProfile {
			sizes = List.copyOf(sizes);
			outputFormats = List.copyOf(outputFormats);
		}
	}

}
