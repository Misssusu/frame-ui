package com.shiwensoft.frame.aigc.dto;

import lombok.Data;

/**
 * 实时语音合成文本追加请求
 *
 * @author frame
 * @date 2026/6/20
 */
@Data
public class AiRealtimeTtsAppendDTO {

	/**
	 * 待合成的文本分片
	 */
	private String text;

}
