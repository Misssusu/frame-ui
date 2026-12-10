package com.shiwensoft.frame.aigc.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.spring.activerecord.Model;
import com.shiwensoft.frame.aigc.enums.AiTenderRunStatusEnum;
import com.shiwensoft.frame.aigc.enums.AiTenderRunTypeEnum;
import com.shiwensoft.frame.common.core.util.TenantTable;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.FieldNameConstants;

import java.time.LocalDateTime;

/**
 * AI 标书运行记录
 *
 * @author pig
 * @date 2026-07-26
 */
@Data
@TenantTable
@TableName("ai_tender_run")
@FieldNameConstants
@EqualsAndHashCode(callSuper = true)
@Schema(description = "AI 标书运行记录")
public class AiTenderRunEntity extends Model<AiTenderRunEntity> {

	/** 运行ID */
	@TableId(value = "run_id", type = IdType.ASSIGN_ID)
	@Schema(description = "运行ID")
	private Long runId;

	/** 项目ID */
	@Schema(description = "项目ID")
	private Long projectId;

	/** 章节ID */
	@Schema(description = "章节ID")
	private Long sectionId;

	/** 运行类型 */
	@Schema(description = "运行类型")
	private AiTenderRunTypeEnum runType;

	/** 运行状态 */
	@Schema(description = "运行状态")
	private AiTenderRunStatusEnum status;

	/** 运行进度（0-100） */
	@Schema(description = "运行进度（0-100）")
	private Integer progress;

	/** 生成模型名称 */
	@Schema(description = "生成模型名称")
	private String modelName;

	/** 输入快照JSON */
	@Schema(description = "输入快照JSON")
	private String inputSnapshotJson;

	/** 结果快照JSON */
	@Schema(description = "结果快照JSON")
	private String resultSnapshotJson;

	/** 失败原因 */
	@Schema(description = "失败原因")
	private String errorMessage;

	/** 开始时间 */
	@Schema(description = "开始时间")
	private LocalDateTime startTime;

	/** 结束时间 */
	@Schema(description = "结束时间")
	private LocalDateTime endTime;

	/** 执行耗时（毫秒） */
	@Schema(description = "执行耗时（毫秒）")
	private Long durationMs;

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
