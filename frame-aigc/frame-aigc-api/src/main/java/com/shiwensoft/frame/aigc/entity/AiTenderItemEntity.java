package com.shiwensoft.frame.aigc.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.spring.activerecord.Model;
import com.shiwensoft.frame.aigc.enums.AiTenderItemTypeEnum;
import com.shiwensoft.frame.aigc.enums.AiTenderRiskSeverityEnum;
import com.shiwensoft.frame.common.core.util.TenantTable;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.FieldNameConstants;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * AI 标书要求条目
 *
 * @author pig
 * @date 2026-07-26
 */
@Data
@TenantTable
@TableName("ai_tender_item")
@FieldNameConstants
@EqualsAndHashCode(callSuper = true)
@Schema(description = "AI 标书要求条目")
public class AiTenderItemEntity extends Model<AiTenderItemEntity> {

	/** 条目ID */
	@TableId(type = IdType.ASSIGN_ID)
	@Schema(description = "条目ID")
	private Long id;

	/** 项目ID */
	@Schema(description = "项目ID")
	private Long projectId;

	/** 源文件ID */
	@Schema(description = "源文件ID")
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
	@TableField("mandatory_flag")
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

	/** 判定原因 */
	@Schema(description = "判定原因")
	private String reason;

	/** 处理建议 */
	@Schema(description = "处理建议")
	private String suggestion;

	/** 排序值 */
	@Schema(description = "排序值")
	private Integer sortOrder;

	/** 租户ID */
	@Schema(description = "租户ID")
	private Long tenantId;

	/** 创建人 */
	@TableField(fill = FieldFill.INSERT)
	@Schema(description = "创建人")
	private String createBy;

	/** 修改人 */
	@TableField(fill = FieldFill.INSERT_UPDATE)
	@Schema(description = "修改人")
	private String updateBy;

	/** 创建时间 */
	@TableField(fill = FieldFill.INSERT)
	@Schema(description = "创建时间")
	private LocalDateTime createTime;

	/** 修改时间 */
	@TableField(fill = FieldFill.INSERT_UPDATE)
	@Schema(description = "修改时间")
	private LocalDateTime updateTime;

	/** 删除标记 */
	@TableLogic
	@TableField(fill = FieldFill.INSERT)
	@Schema(description = "删除标记（0-正常，1-删除）")
	private String delFlag;

}
