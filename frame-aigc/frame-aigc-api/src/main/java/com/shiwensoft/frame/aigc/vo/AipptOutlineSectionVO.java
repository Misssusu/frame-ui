package com.shiwensoft.frame.aigc.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * AI 演示文稿大纲章节
 *
 * @author pig
 * @date 2026-07-10
 */
@Data
@Schema(description = "AI 演示文稿大纲章节")
public class AipptOutlineSectionVO {

	/** 章节ID */
	@Schema(description = "章节ID")
	private String id;

	/** 章节标题 */
	@NotBlank(message = "章节标题不能为空")
	@Size(max = 255, message = "章节标题长度不能超过255个字符")
	@Schema(description = "章节标题", requiredMode = Schema.RequiredMode.REQUIRED)
	private String title;

	/** 章节简介 */
	@Size(max = 1000, message = "章节简介长度不能超过1000个字符")
	@Schema(description = "章节简介")
	private String description;

	/** 章节页面 */
	@NotEmpty(message = "章节页面不能为空")
	@Schema(description = "章节页面", requiredMode = Schema.RequiredMode.REQUIRED)
	private List<@Valid AipptOutlinePageVO> pages;

}
