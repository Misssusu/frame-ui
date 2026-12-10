package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * AI 标书大纲保存参数
 *
 * @author pig
 * @date 2026-07-26
 */
@Data
@Schema(description = "AI 标书大纲保存参数")
public class AiTenderOutlineSaveDTO {

	/** 项目版本 */
	@NotNull(message = "项目版本不能为空")
	@PositiveOrZero(message = "项目版本不能小于0")
	@Schema(description = "项目版本", requiredMode = Schema.RequiredMode.REQUIRED)
	private Integer projectVersion;

	/** 标书章节树 */
	@NotEmpty(message = "标书章节不能为空")
	@Size(max = 200, message = "顶级章节不能超过200个")
	@Schema(description = "标书章节树", requiredMode = Schema.RequiredMode.REQUIRED)
	private List<@NotNull(message = "标书章节不能为空") @Valid Node> sections;

	/**
	 * AI 标书大纲节点
	 */
	@Data
	@Schema(description = "AI 标书大纲节点")
	public static class Node {

		/** 章节ID，新增时为空 */
		@Positive(message = "章节ID必须为正数")
		@Schema(description = "章节ID，新增时为空")
		private Long id;

		/** 来源条目ID */
		@Positive(message = "来源条目ID必须为正数")
		@Schema(description = "来源条目ID")
		private Long sourceItemId;

		/** 章节标题 */
		@NotBlank(message = "章节标题不能为空")
		@Size(max = 255, message = "章节标题长度不能超过255个字符")
		@Schema(description = "章节标题", requiredMode = Schema.RequiredMode.REQUIRED)
		private String title;

		/** 撰写规划JSON */
		@Size(max = 50000, message = "撰写规划长度不能超过50000个字符")
		@Schema(description = "撰写规划JSON")
		private String planJson;

		/** 子章节 */
		@Size(max = 200, message = "同级子章节不能超过200个")
		@Schema(description = "子章节")
		private List<@NotNull(message = "子章节不能为空") @Valid Node> children;

	}

}
