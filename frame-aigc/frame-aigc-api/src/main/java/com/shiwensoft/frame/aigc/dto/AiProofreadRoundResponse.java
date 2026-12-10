package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 新建审校轮次响应。
 */
@Data
@AllArgsConstructor
@Schema(description = "新建审校轮次响应")
public class AiProofreadRoundResponse {

	private Long jobId;

	private Integer roundNo;
}
