package com.shiwensoft.frame.aigc.config.properties;

import lombok.Data;

/**
 * CosyVoice 语音合成配置
 *
 * @author frame
 * @date 2025-11-30
 */
@Data
public class CosyVoiceProperties {

	/**
	 * 是否启用 CosyVoice 服务
	 */
	private boolean enabled = false;

	/**
	 * 是否使用私有化部署版本（true=本地私有化，false=云服务）
	 */
	private boolean isPrivate = false;

	/**
	 * CosyVoice 服务 API 地址
	 */
	private String baseUrl = "http://127.0.0.1:50000";

	/**
	 * 默认预训练音色 ID（例如：中文女、中文男、英文女、英文男、日语男、粤语女、韩语女）
	 */
	private String defaultVoice = "中文女";

	/**
	 * 音频采样率（Hz）
	 * <p>
	 * CosyVoice 默认为 22050 Hz，其他常见值：
	 * - 16000: 电话质量
	 * - 22050: CosyVoice 默认
	 * - 44100: CD 质量
	 * - 48000: 专业音频
	 */
	private int sampleRate = 22050;

	/**
	 * 音频声道数
	 * <p>
	 * 1 = 单声道（默认）
	 * 2 = 立体声
	 */
	private int channels = 1;

	/**
	 * 每样本位数（bit depth）
	 * <p>
	 * 通常为 16 位，其他可选值：8, 24, 32
	 */
	private int bitsPerSample = 16;

	/**
	 * 连接超时时间（秒）
	 */
	private int connectTimeout = 30;

	/**
	 * 读取超时时间（秒），TTS 生成较慢，建议设置较长时间
	 */
	private int readTimeout = 120;

}
