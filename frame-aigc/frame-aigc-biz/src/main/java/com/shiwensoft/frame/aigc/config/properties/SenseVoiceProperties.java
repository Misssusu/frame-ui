package com.shiwensoft.frame.aigc.config.properties;

import lombok.Data;

/**
 * SenseVoice 语音识别配置
 *
 * @author frame
 * @date 2025-11-30
 */
@Data
public class SenseVoiceProperties {

	/**
	 * 是否启用 SenseVoice 服务
	 */
	private boolean enabled = false;

	/**
	 * 是否使用私有化部署版本（true=本地私有化，false=云服务）
	 */
	private boolean isPrivate = false;

	/**
	 * SenseVoice 服务 API 地址
	 */
	private String baseUrl = "http://127.0.0.1:50000";

	/**
	 * 默认识别语言（auto, zh, en, yue, ja, ko, nospeech）
	 */
	private String defaultLanguage = "auto";

	/**
	 * 连接超时时间（秒）
	 */
	private int connectTimeout = 30;

	/**
	 * 读取超时时间（秒）
	 */
	private int readTimeout = 60;

}
