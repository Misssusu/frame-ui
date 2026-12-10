package com.shiwensoft.frame.aigc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * 报告生成时冻结的单条问数素材。
 * <p>
 * 创建后写入 sourceSnapshotJson，后续预览/导出只读此快照，不回查聊天记录。
 * </p>
 */
@Data
@Schema(description = "数据报告冻结素材")
public class AiDataReportSource {

	/**
	 * 问数结果记录 ID
	 */
	@NotNull(message = "问数结果标识不能为空")
	@Schema(description = "问数结果标识")
	private Long recordId;

	/**
	 * 用户问题
	 */
	@NotBlank(message = "问数问题不能为空")
	@Schema(description = "问数问题")
	private String question;

	/**
	 * 模型回答原文（含 Markdown 表格）
	 */
	@NotBlank(message = "问数回答不能为空")
	@Schema(description = "问数回答")
	private String answer;

	/**
	 * 图表类型编码，对齐 AiChartTypeEnums
	 */
	@Schema(description = "图表类型")
	private String chartType;

	/**
	 * 冻结的 ECharts option
	 */
	@Schema(description = "图表option")
	private LinkedHashMap<String, Object> chartOption;

	/**
	 * 素材产生时间
	 */
	@Schema(description = "素材时间")
	private LocalDateTime createTime;

	/**
	 * 结构化表格行；若回答中可解析 Markdown 表，服务端会优先使用解析结果
	 */
	@Schema(description = "结构化数据行")
	private List<LinkedHashMap<String, Object>> rows;
}
