package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 创建 AI 问数数据报告请求体。
 */
@Data
@Schema(description = "创建AI问数数据报告")
public class AiDataReportCreateDTO {

	/**
	 * AI 问数数据集 ID
	 */
	@NotNull(message = "请选择数据集")
	@Schema(description = "AI问数数据集ID")
	private Long dataId;

	/**
	 * AI 问数当前选择的模型引用
	 */
	@NotBlank(message = "请选择生成模型")
	@Schema(description = "生成模型引用")
	private String modelName;

	/**
	 * 报告标题，可空，空时使用数据集名称生成默认标题
	 */
	@Size(max = 255, message = "报告标题不能超过255个字符")
	@Schema(description = "报告标题")
	private String title;

	/**
	 * 用户补充要求，供模型编排时参考
	 */
	@Size(max = 1000, message = "补充要求不能超过1000个字符")
	@Schema(description = "补充要求")
	private String requirementText;

	/**
	 * 主题编码，非法值由服务端归一为默认主题
	 */
	@Schema(description = "主题编码")
	private String themeCode;

	/**
	 * 冻结后的问数素材列表
	 */
	@NotEmpty(message = "请选择报告素材")
	@Size(max = 20, message = "最多选择20条问数结果")
	@Valid
	@Schema(description = "报告素材列表")
	private List<AiDataReportSource> sources;
}
