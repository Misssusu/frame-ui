package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 切换数据报告主题请求体。
 */
@Data
@Schema(description = "切换报告主题")
public class AiDataReportThemeDTO {

	/**
	 * 主题编码，如 tech-blue / business-gray / fresh-green
	 */
	@NotBlank(message = "请选择报告主题")
	@Schema(description = "主题编码")
	private String themeCode;
}
