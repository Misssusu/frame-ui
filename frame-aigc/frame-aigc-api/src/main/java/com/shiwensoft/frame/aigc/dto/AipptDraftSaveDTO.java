package com.shiwensoft.frame.aigc.dto;

import com.shiwensoft.frame.aigc.enums.AipptContentStyleEnum;
import com.shiwensoft.frame.aigc.annotation.AipptPageCount;
import com.shiwensoft.frame.aigc.vo.AipptOutlineVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 显式保存内容规划草稿。 */
@Data
public class AipptDraftSaveDTO {

	@NotBlank(message = "演示文稿标题不能为空")
	@Size(max = 255, message = "演示文稿标题长度不能超过255个字符")
	private String title;

	@Size(max = 5000, message = "补充说明长度不能超过5000个字符")
	private String supplement;

	@Size(max = 255, message = "需求文件名称长度不能超过255个字符")
	private String requirementFileName;

	@Size(max = 1000, message = "需求文件地址长度不能超过1000个字符")
	private String requirementFileUrl;

	@Size(max = 50000, message = "需求文件内容不能超过50000个字符")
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

	@Valid
	@NotNull(message = "演示文稿大纲不能为空")
	private AipptOutlineVO outline;

}
