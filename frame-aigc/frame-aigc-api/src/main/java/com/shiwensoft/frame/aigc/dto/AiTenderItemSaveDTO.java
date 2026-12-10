package com.shiwensoft.frame.aigc.dto;

import com.shiwensoft.frame.aigc.enums.AiTenderItemTypeEnum;
import com.shiwensoft.frame.aigc.enums.AiTenderRiskSeverityEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

/**
 * AI 标书要求条目保存参数
 *
 * @author pig
 * @date 2026-07-26
 */
@Data
@Schema(description = "AI 标书要求条目保存参数")
public class AiTenderItemSaveDTO {

	/** 条目ID，新增时为空 */
	@Positive(message = "条目ID必须为正数")
	@Schema(description = "条目ID，新增时为空")
	private Long id;

	/** 源文件ID */
	@Positive(message = "源文件ID必须为正数")
	@Schema(description = "源文件ID")
	private Long sourceId;

	/** 条目类型 */
	@NotNull(message = "条目类型不能为空")
	@Schema(description = "条目类型", requiredMode = Schema.RequiredMode.REQUIRED)
	private AiTenderItemTypeEnum itemType;

	/** 条目标题 */
	@NotBlank(message = "条目标题不能为空")
	@Size(max = 255, message = "条目标题长度不能超过255个字符")
	@Schema(description = "条目标题", requiredMode = Schema.RequiredMode.REQUIRED)
	private String title;

	/** 条目内容 */
	@NotBlank(message = "条目内容不能为空")
	@Size(max = 16000, message = "条目内容长度不能超过16000个字符")
	@Schema(description = "条目内容", requiredMode = Schema.RequiredMode.REQUIRED)
	private String content;

	/** 是否为强制要求 */
	@NotNull(message = "是否为强制要求不能为空")
	@Schema(description = "是否为强制要求", requiredMode = Schema.RequiredMode.REQUIRED)
	private Boolean mandatory;

	/** 最高分 */
	@DecimalMin(value = "0", message = "最高分不能小于0")
	@Digits(integer = 8, fraction = 2, message = "最高分最多支持8位整数和2位小数")
	@Schema(description = "最高分")
	private BigDecimal maxScore;

	/** 严重程度 */
	@Schema(description = "严重程度")
	private AiTenderRiskSeverityEnum severity;

	/** 来源定位信息 */
	@Size(max = 255, message = "来源定位信息长度不能超过255个字符")
	@Schema(description = "来源定位信息")
	private String sourceLocator;

	/** 原文证据 */
	@Size(max = 16000, message = "原文证据长度不能超过16000个字符")
	@Schema(description = "原文证据")
	private String evidenceText;

	/** 排序值 */
	@PositiveOrZero(message = "排序值不能小于0")
	@Schema(description = "排序值")
	private Integer sortOrder;

}
