package com.shiwensoft.frame.aigc.dto;

import lombok.Builder;
import lombok.Data;

/**
 * 实时语音识别会话响应
 *
 * @author frame
 * @date 2026/4/17
 */
@Data
@Builder
public class AiRealtimeAudioSessionDTO {

	/**
	 * 会话ID
	 */
	private String sessionId;

	/**
	 * 模型名称
	 */
	private String modelName;

	/**
	 * 供应商
	 */
	private String provider;

	/**
	 * 是否实时模式
	 */
	private Boolean realtime;

}
