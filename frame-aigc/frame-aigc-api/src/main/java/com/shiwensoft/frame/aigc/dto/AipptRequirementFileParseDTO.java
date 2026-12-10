package com.shiwensoft.frame.aigc.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** AI 演示文稿需求文件解析参数。 */
@Data
public class AipptRequirementFileParseDTO {

	@NotBlank(message = "文件名称不能为空")
	@Size(max = 255, message = "文件名称长度不能超过255个字符")
	private String fileName;

	@NotBlank(message = "文件地址不能为空")
	@Size(max = 1000, message = "文件地址长度不能超过1000个字符")
	private String fileUrl;

}
