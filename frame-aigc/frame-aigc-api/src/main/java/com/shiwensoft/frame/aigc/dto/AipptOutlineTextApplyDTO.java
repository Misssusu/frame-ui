package com.shiwensoft.frame.aigc.dto;

import com.shiwensoft.frame.aigc.enums.AipptContentStyleEnum;
import com.shiwensoft.frame.aigc.annotation.AipptPageCount;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 用户确认并应用 AI 演示文稿大纲文本。 */
@Data
@Schema(description = "AI 演示文稿大纲文本应用参数")
public class AipptOutlineTextApplyDTO {

	@NotBlank(message = "演示文稿标题不能为空")
	@Size(max = 255, message = "演示文稿标题长度不能超过255个字符")
	private String title;

	@Size(max = 255, message = "封面副标题长度不能超过255个字符")
	private String coverSubtitle;

	@NotBlank(message = "结束语不能为空")
	@Size(max = 255, message = "结束语长度不能超过255个字符")
	private String endText;

	@Size(max = 5000, message = "补充说明长度不能超过5000个字符")
	private String supplement;

	@Size(max = 255)
	private String requirementFileName;

	@Size(max = 1000)
	private String requirementFileUrl;

	@Size(max = 50000)
	private String requirementFileContent;

	@NotBlank(message = "内容语言不能为空")
	@Pattern(regexp = "zh-CN|en", message = "内容语言仅支持zh-CN或en")
	private String language;

	@NotNull(message = "内容风格不能为空")
	private AipptContentStyleEnum contentStyle;

	@NotNull(message = "参考正文页数不能为空")
	@AipptPageCount
	private Integer contentPageCount;

	@NotBlank(message = "生成模型名称不能为空")
	@Size(max = 128, message = "生成模型名称长度不能超过128个字符")
	private String modelName;

	@NotBlank(message = "大纲文本不能为空")
	@Schema(description = "用户确认后的 Markdown 大纲文本", requiredMode = Schema.RequiredMode.REQUIRED)
	private String outlineText;

}
