package com.shiwensoft.frame.aigc.dto;

import lombok.Data;

/**
 * 实时语音识别音频分片上传请求
 *
 * @author frame
 * @date 2026/4/17
 */
@Data
public class AiRealtimeAudioAppendDTO {

	/**
	 * base64 编码后的 PCM 音频分片
	 */
	private String audio;

	/**
	 * 分片序号
	 */
	private Long seq;

}
