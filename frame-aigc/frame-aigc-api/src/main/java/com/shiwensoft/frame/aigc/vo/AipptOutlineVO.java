package com.shiwensoft.frame.aigc.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * AI 演示文稿大纲
 *
 * @author pig
 * @date 2026-07-10
 */
@Data
@Schema(description = "AI 演示文稿大纲")
public class AipptOutlineVO {

	/** 演示文稿标题 */
	@NotBlank(message = "演示文稿标题不能为空")
	@Size(max = 255, message = "演示文稿标题长度不能超过255个字符")
	@Schema(description = "演示文稿标题", requiredMode = Schema.RequiredMode.REQUIRED)
	private String title;

	/** 封面副标题 */
	@Size(max = 255, message = "封面副标题长度不能超过255个字符")
	@Schema(description = "封面副标题")
	private String coverSubtitle;

	/** 结束语 */
	@NotBlank(message = "结束语不能为空")
	@Size(max = 255, message = "结束语长度不能超过255个字符")
	@Schema(description = "结束语", requiredMode = Schema.RequiredMode.REQUIRED)
	private String endText;

	/** 大纲章节 */
	@NotEmpty(message = "大纲章节不能为空")
	@Schema(description = "大纲章节", requiredMode = Schema.RequiredMode.REQUIRED)
	private List<@Valid AipptOutlineSectionVO> sections;

}
