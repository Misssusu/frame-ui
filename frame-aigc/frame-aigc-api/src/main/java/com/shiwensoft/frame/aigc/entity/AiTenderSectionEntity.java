package com.shiwensoft.frame.aigc.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.spring.activerecord.Model;
import com.shiwensoft.frame.aigc.enums.AiTenderSectionTypeEnum;
import com.shiwensoft.frame.aigc.enums.AiTenderWriteStatusEnum;
import com.shiwensoft.frame.common.core.util.TenantTable;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.FieldNameConstants;

import java.time.LocalDateTime;

/**
 * AI 标书章节
 *
 * @author pig
 * @date 2026-07-26
 */
@Data
@TenantTable
@TableName("ai_tender_section")
@FieldNameConstants
@EqualsAndHashCode(callSuper = true)
@Schema(description = "AI 标书章节")
public class AiTenderSectionEntity extends Model<AiTenderSectionEntity> {

	/** 章节ID */
	@TableId(type = IdType.ASSIGN_ID)
	@Schema(description = "章节ID")
	private Long id;

	/** 项目ID */
	@Schema(description = "项目ID")
	private Long projectId;

	/** 父章节ID */
	@Schema(description = "父章节ID")
	private Long parentId;

	/** 来源条目ID */
	@Schema(description = "来源条目ID")
	private Long sourceItemId;

	/** 章节编号 */
	@Schema(description = "章节编号")
	private String sectionNo;

	/** 章节标题 */
	@Schema(description = "章节标题")
	private String title;

	/** 章节类型 */
	@Schema(description = "章节类型")
	private AiTenderSectionTypeEnum sectionType;

	/** 章节层级 */
	@Schema(description = "章节层级")
	private Integer level;

	/** 排序值 */
	@Schema(description = "排序值")
	private Integer sortOrder;

	/** 撰写规划JSON */
	@Schema(description = "撰写规划JSON")
	private String planJson;

	/** 章节正文Markdown */
	@Schema(description = "章节正文Markdown")
	private String contentMd;

	/** 撰写状态 */
	@Schema(description = "撰写状态")
	private AiTenderWriteStatusEnum writeStatus;

	/** 内容版本 */
	@Schema(description = "内容版本")
	private Integer contentVersion;

	/** 最近一次运行ID */
	@Schema(description = "最近一次运行ID")
	private Long lastRunId;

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
