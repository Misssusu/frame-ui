package com.shiwensoft.frame.aigc.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * AI 演示文稿大纲页面
 *
 * @author pig
 * @date 2026-07-10
 */
@Data
@Schema(description = "AI 演示文稿大纲页面")
public class AipptOutlinePageVO {

	/** 页面ID */
	@Schema(description = "页面ID")
	private String id;

	/** 页面标题 */
	@NotBlank(message = "页面标题不能为空")
	@Size(max = 255, message = "页面标题长度不能超过255个字符")
	@Schema(description = "页面标题", requiredMode = Schema.RequiredMode.REQUIRED)
	private String title;

	/** 页面要点 */
	@NotEmpty(message = "页面要点不能为空")
	@Schema(description = "页面要点", requiredMode = Schema.RequiredMode.REQUIRED)
	private List<@NotBlank(message = "页面要点不能为空") @Size(max = 1000, message = "单条页面要点长度不能超过1000个字符") String> points;

}
