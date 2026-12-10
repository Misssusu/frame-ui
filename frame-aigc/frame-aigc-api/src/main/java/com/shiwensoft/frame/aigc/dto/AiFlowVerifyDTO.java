package com.shiwensoft.frame.aigc.dto;

import lombok.Data;

/**
 * AI流程访问密钥验证参数。
 *
 * @author frame
 * @date 2026-04-24
 */
@Data
public class AiFlowVerifyDTO {

	/**
	 * 流程ID。
	 */
	private Long flowId;

	/**
	 * 访问密钥。
	 */
	private String token;

}
