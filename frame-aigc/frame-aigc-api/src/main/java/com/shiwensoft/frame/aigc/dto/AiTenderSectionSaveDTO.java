package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * AI 标书章节保存参数
 *
 * @author pig
 * @date 2026-07-26
 */
@Data
@Schema(description = "AI 标书章节保存参数")
public class AiTenderSectionSaveDTO {

	/** 项目版本 */
	@NotNull(message = "项目版本不能为空")
	@PositiveOrZero(message = "项目版本不能小于0")
	@Schema(description = "项目版本", requiredMode = Schema.RequiredMode.REQUIRED)
	private Integer projectVersion;

	/** 章节正文Markdown */
	@NotBlank(message = "章节正文不能为空")
	@Size(max = 500000, message = "章节正文长度不能超过500000个字符")
	@Schema(description = "章节正文Markdown", requiredMode = Schema.RequiredMode.REQUIRED)
	private String contentMd;

}
