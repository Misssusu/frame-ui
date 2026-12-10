package com.shiwensoft.frame.aigc.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.spring.activerecord.Model;
import com.shiwensoft.frame.common.core.util.TenantTable;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * AI 网关账户治理审计。
 *
 * @author frame
 * @date 2026/08/16
 */
@Data
@TenantTable
@TableName("ai_gateway_account_audit")
@EqualsAndHashCode(callSuper = true)
public class AiGatewayAccountAuditEntity extends Model<AiGatewayAccountAuditEntity> {

	@TableId(type = IdType.ASSIGN_ID)
	private Long id;

	private byte[] requestId;

	private String actionKey;

	private Long tenantId;

	private Long targetAccountId;

	private String targetUsername;

	private Long deptId;

	private Integer actionType;

	private Integer periodType;

	private Long adjustmentTokens;

	private Long limitBefore;

	private Long limitAfter;

	private Integer alertThreshold;

	private String changeReason;

	private String operatorUsername;

	private LocalDateTime createTime;

}
