package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * AI 标书项目生成设置。
 */
@Data
public class AiTenderSettingsDTO {

	@NotNull
	@Schema(description = "是否启用自动配图")
	private Boolean autoIllustration;

}
