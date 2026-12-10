package com.shiwensoft.frame.aigc.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.spring.activerecord.Model;
import com.shiwensoft.frame.common.core.util.TenantTable;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * AI 问数数据报告当前态。
 */
@Data
@TenantTable
@TableName("ai_data_report")
@EqualsAndHashCode(callSuper = true)
@Schema(description = "AI问数数据报告")
public class AiDataReportEntity extends Model<AiDataReportEntity> {

	@TableId(type = IdType.ASSIGN_ID)
	@Schema(description = "报告ID")
	private Long reportId;

	@Schema(description = "AI问数数据集ID")
	private Long dataId;

	@Schema(description = "报告标题")
	private String title;

	@Schema(description = "补充要求")
	private String requirementText;

	@Schema(description = "主题编码")
	private String themeCode;

	@Schema(description = "生成状态 GENERATING/SUCCESS/FAILED")
	private String generationStatus;

	@Schema(description = "失败原因")
	private String errorMessage;

	@Schema(description = "选中问数结果标识 JSON")
	private String sourceRecordIds;

	@Schema(description = "生成时冻结的素材快照 JSON")
	private String sourceSnapshotJson;

	@Schema(description = "报告正文 HTML 当前态")
	private String bodyHtml;

	@Schema(description = "匿名分享开关")
	private String shareEnabled;

	@Schema(description = "匿名分享令牌")
	private String shareToken;

	@Schema(description = "生成时间")
	private LocalDateTime generatedTime;

	@TableField(fill = FieldFill.INSERT)
	private String createBy;

	@TableField(fill = FieldFill.INSERT)
	private LocalDateTime createTime;

	@TableField(fill = FieldFill.INSERT_UPDATE)
	private String updateBy;

	@TableField(fill = FieldFill.INSERT_UPDATE)
	private LocalDateTime updateTime;

	@TableLogic
	@TableField(fill = FieldFill.INSERT)
	private String delFlag;

	@Schema(description = "租户ID")
	private Long tenantId;
}
