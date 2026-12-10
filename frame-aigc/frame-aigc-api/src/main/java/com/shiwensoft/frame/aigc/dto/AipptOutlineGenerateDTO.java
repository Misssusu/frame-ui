package com.shiwensoft.frame.aigc.dto;

import com.shiwensoft.frame.aigc.enums.AipptContentStyleEnum;
import com.shiwensoft.frame.aigc.annotation.AipptPageCount;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * AI 演示文稿大纲生成参数
 *
 * @author pig
 * @date 2026-07-10
 */
@Data
@Schema(description = "AI 演示文稿大纲生成参数")
public class AipptOutlineGenerateDTO {

	/** 项目ID，首次生成时为空 */
	@Positive(message = "项目ID必须为正数")
	@Schema(description = "项目ID，首次生成时为空")
	private Long projectId;

	/** 演示文稿标题，同时作为生成主题 */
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

	/** 补充说明 */
	@Size(max = 5000, message = "补充说明长度不能超过5000个字符")
	@Schema(description = "补充说明")
	private String supplement;

	@Size(max = 50000, message = "需求文件内容不能超过50000个字符")
	@Schema(description = "需求文件解析正文")
	private String requirementFileContent;

	/** 内容语言 */
	@NotBlank(message = "内容语言不能为空")
	@Pattern(regexp = "zh-CN|en", message = "内容语言仅支持zh-CN或en")
	@Schema(description = "内容语言（zh-CN、en）", requiredMode = Schema.RequiredMode.REQUIRED)
	private String language;

	/** 内容风格 */
	@NotNull(message = "内容风格不能为空")
	@Schema(description = "内容风格", requiredMode = Schema.RequiredMode.REQUIRED)
	private AipptContentStyleEnum contentStyle;

	/** 参考正文页数 */
	@NotNull(message = "参考正文页数不能为空")
	@AipptPageCount
	@Schema(description = "参考正文页数（8、12、16、20）", requiredMode = Schema.RequiredMode.REQUIRED)
	private Integer contentPageCount;

	/** 生成模型名称 */
	@NotBlank(message = "生成模型名称不能为空")
	@Size(max = 128, message = "生成模型名称长度不能超过128个字符")
	@Schema(description = "生成模型名称", requiredMode = Schema.RequiredMode.REQUIRED)
	private String modelName;

}
