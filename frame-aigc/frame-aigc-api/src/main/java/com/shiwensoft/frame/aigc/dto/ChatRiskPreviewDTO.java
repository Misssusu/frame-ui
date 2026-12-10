package com.shiwensoft.frame.aigc.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Data;

/** 使用未保存表单进行模拟；不调用模型、不写账单或聊天记录。 */
@Data
public class ChatRiskPreviewDTO {

	@NotNull
	@Valid
	private ChatRiskConfigDTO config;

	@NotBlank
	@Pattern(regexp = "internal|external")
	private String source;

	@Positive
	private Long userId;

	@NotNull
	@Min(0)
	@Max(1000000)
	private Integer count;

	@NotNull
	private Boolean sensitiveHit;

}
