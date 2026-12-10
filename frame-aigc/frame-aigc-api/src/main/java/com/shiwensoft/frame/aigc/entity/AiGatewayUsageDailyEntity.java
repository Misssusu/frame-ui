package com.shiwensoft.frame.aigc.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.spring.activerecord.Model;
import com.shiwensoft.frame.common.core.util.TenantTable;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * AI 网关按日用量聚合。
 *
 * @author frame
 * @date 2026/08/15
 */
@Data
@TenantTable
@TableName("ai_gateway_usage_daily")
@EqualsAndHashCode(callSuper = true)
@Schema(description = "AI 网关日用量聚合")
public class AiGatewayUsageDailyEntity extends Model<AiGatewayUsageDailyEntity> {

	@TableId(type = IdType.ASSIGN_ID)
	@Schema(description = "聚合ID")
	private Long id;

	@Schema(description = "统计日期")
	private LocalDate statDate;

	@Schema(description = "用户名")
	private String username;

	@Schema(description = "部门快照")
	private Long deptId;

	@Schema(description = "厂商记录ID，0表示未解析")
	private Long providerId;

	@Schema(description = "模型记录ID，0表示未解析")
	private Long modelId;

	@Schema(description = "厂商名称快照")
	private String providerName;

	@Schema(description = "模型名称")
	private String modelName;

	@Schema(description = "调用总数")
	private Long callCount;

	@Schema(description = "成功调用数")
	private Long successCount;

	@Schema(description = "网关拒绝数")
	private Long rejectCount;

	@Schema(description = "上游或流式错误数")
	private Long errorCount;

	@Schema(description = "取消调用数")
	private Long cancelCount;

	@Schema(description = "输入Token")
	private Long promptTokens;

	@Schema(description = "输出Token")
	private Long completionTokens;

	@Schema(description = "总Token")
	private Long totalTokens;

	@Schema(description = "缓存Token")
	private Long cachedTokens;

	@Schema(description = "推理Token")
	private Long reasoningTokens;

	@Schema(description = "租户ID")
	private Long tenantId;

	@TableField(exist = false)
	@Schema(description = "调用用户名快照，兼容既有接口")
	private String createBy;

	@TableField(fill = FieldFill.INSERT)
	@Schema(description = "创建时间")
	private LocalDateTime createTime;

	@TableField(fill = FieldFill.INSERT_UPDATE)
	@Schema(description = "修改时间")
	private LocalDateTime updateTime;

}
