package com.shiwensoft.frame.aigc.vo;

import com.shiwensoft.frame.aigc.enums.AiTenderItemTypeEnum;
import com.shiwensoft.frame.aigc.enums.AiTenderRiskSeverityEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

/**
 * AI 标书要求与风险条目。
 */
@Data
@Schema(description = "AI 标书要求与风险条目")
public class AiTenderItemVO {

	/** 条目 ID */
	@Schema(description = "条目 ID")
	private Long id;

	/** 项目 ID */
	@Schema(description = "项目 ID")
	private Long projectId;

	/** 源文件 ID */
	@Schema(description = "源文件 ID")
	private Long sourceId;

	/** 条目类型 */
	@Schema(description = "条目类型")
	private AiTenderItemTypeEnum itemType;

	/** 条目编码 */
	@Schema(description = "条目编码")
	private String itemCode;

	/** 条目标题 */
	@Schema(description = "条目标题")
	private String title;

	/** 条目内容 */
	@Schema(description = "条目内容")
	private String content;

	/** 是否为强制要求 */
	@Schema(description = "是否为强制要求")
	private Boolean mandatory;

	/** 最高分 */
	@Schema(description = "最高分")
	private BigDecimal maxScore;

	/** 严重程度 */
	@Schema(description = "严重程度")
	private AiTenderRiskSeverityEnum severity;

	/** 来源定位信息 */
	@Schema(description = "来源定位信息")
	private String sourceLocator;

	/** 原文证据 */
	@Schema(description = "原文证据")
	private String evidenceText;

	/** 风险判定原因 */
	@Schema(description = "风险判定原因")
	private String reason;

	/** 风险处理建议 */
	@Schema(description = "风险处理建议")
	private String suggestion;

	/** 排序值 */
	@Schema(description = "排序值")
	private Integer sortOrder;

}
