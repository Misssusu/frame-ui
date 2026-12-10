package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 保存数据报告正文 HTML 请求体。
 */
@Data
@Schema(description = "数据报告正文HTML")
public class AiDataReportHtmlDTO {

	/**
	 * 编辑器提交的正文 HTML 片段
	 */
	@NotBlank(message = "报告内容不能为空")
	@Schema(description = "报告正文HTML")
	private String bodyHtml;
}
