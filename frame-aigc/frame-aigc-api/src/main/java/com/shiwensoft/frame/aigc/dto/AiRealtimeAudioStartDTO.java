package com.shiwensoft.frame.aigc.dto;

import lombok.Data;

/**
 * 实时语音识别会话创建请求
 *
 * @author frame
 * @date 2026/4/17
 */
@Data
public class AiRealtimeAudioStartDTO {

	/**
	 * 模型名称
	 */
	private String modelName;

	/**
	 * 供应商
	 */
	private String provider;

}
