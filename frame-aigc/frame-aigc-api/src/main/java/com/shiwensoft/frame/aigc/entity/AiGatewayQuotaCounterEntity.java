package com.shiwensoft.frame.aigc.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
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
 * AI 网关账户额度高频计数。
 *
 * @author frame
 * @date 2026/08/16
 */
@Data
@TenantTable
@TableName("ai_gateway_quota_counter")
@EqualsAndHashCode(callSuper = true)
@Schema(description = "AI 网关额度计数")
public class AiGatewayQuotaCounterEntity extends Model<AiGatewayQuotaCounterEntity> {

	@TableId(type = IdType.INPUT)
	private Long accountId;

	private Long tenantId;

	private LocalDate dailyWindowStart;

	@TableField(updateStrategy = FieldStrategy.ALWAYS)
	private Long dailyTokenLimit;

	private Long dailyUsedTokens;

	private Long dailyReservedTokens;

	private Integer dailyAlertLevel;

	@TableField(updateStrategy = FieldStrategy.ALWAYS)
	private Long totalTokenLimit;

	private Long totalUsedTokens;

	private Long totalReservedTokens;

	private Integer totalAlertLevel;

	private LocalDateTime lastCallTime;

	private LocalDateTime updateTime;

}
