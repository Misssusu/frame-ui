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
 * AI 网关单次物理模型调用。
 *
 * @author frame
 * @date 2026/08/16
 */
@Data
@TenantTable
@TableName("ai_gateway_call")
@EqualsAndHashCode(callSuper = true)
public class AiGatewayCallEntity extends Model<AiGatewayCallEntity> {

	@TableId(type = IdType.ASSIGN_ID)
	private Long id;

	private byte[] requestId;

	private String sessionId;

	private String rootRunId;

	private String parentSessionId;

	private Integer callPurpose;

	private Integer attemptNo;

	private Long tenantAccountId;

	private Long userAccountId;

	private Long tenantId;

	private String username;

	private Long deptId;

	private Long providerId;

	private Long modelId;

	private String providerName;

	private String modelName;

	private Integer callStatus;

	private Integer httpStatus;

	private String errorType;

	private String errorCode;

	private Integer streamFlag;

	private byte[] clientIp;

	private String userAgent;

	private String upstreamRequestId;

	private Long durationMs;

	private Long reservedTokens;

	private Long promptTokens;

	private Long completionTokens;

	private Long totalTokens;

	private Long cachedTokens;

	private Long reasoningTokens;

	private Integer usageSource;

	private String estimatorName;

	private String estimatorVersion;

	private LocalDateTime createTime;

	private LocalDateTime finishTime;

	private LocalDateTime updateTime;

}
