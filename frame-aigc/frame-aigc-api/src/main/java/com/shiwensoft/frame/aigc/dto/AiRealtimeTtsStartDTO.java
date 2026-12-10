package com.shiwensoft.frame.aigc.dto;

import lombok.Data;

/**
 * 实时语音合成会话创建请求
 *
 * @author frame
 * @date 2026/6/20
 */
@Data
public class AiRealtimeTtsStartDTO {

	/**
	 * 模型名称
	 */
	private String modelName;

	/**
	 * 供应商
	 */
	private String provider;

	/**
	 * 音色（不传则取模型扩展配置 timbre，再回退默认音色）
	 */
	private String voice;

	/**
	 * 语速倍率
	 */
	private Float speechRate;

	/**
	 * 音量
	 */
	private Integer volume;

	/**
	 * 音调倍率
	 */
	private Float pitchRate;

	/**
	 * 提交模式：server_commit（服务端自动合成）/ commit（客户端显式提交）
	 */
	private String mode = "server_commit";

}
