package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * AI 标书信息图启停参数。
 */
@Data
public class AiTenderVisualStatusDTO {

	@NotNull
	@Schema(description = "是否启用信息图")
	private Boolean enabled;

}
