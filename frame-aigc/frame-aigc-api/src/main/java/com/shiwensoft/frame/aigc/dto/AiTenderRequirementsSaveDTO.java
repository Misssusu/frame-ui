package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * AI 标书要求保存参数
 *
 * @author pig
 * @date 2026-07-26
 */
@Data
@Schema(description = "AI 标书要求保存参数")
public class AiTenderRequirementsSaveDTO {

	/** 项目版本 */
	@NotNull(message = "项目版本不能为空")
	@PositiveOrZero(message = "项目版本不能小于0")
	@Schema(description = "项目版本", requiredMode = Schema.RequiredMode.REQUIRED)
	private Integer projectVersion;

	/** 招标要求条目 */
	@NotEmpty(message = "招标要求条目不能为空")
	@Size(max = 1000, message = "招标要求条目不能超过1000条")
	@Schema(description = "招标要求条目", requiredMode = Schema.RequiredMode.REQUIRED)
	private List<@NotNull(message = "招标要求条目不能为空") @Valid AiTenderItemSaveDTO> items;

}
