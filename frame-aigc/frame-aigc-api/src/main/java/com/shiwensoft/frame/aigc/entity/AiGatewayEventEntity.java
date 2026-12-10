package com.shiwensoft.frame.aigc.entity;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * AI 网关调用与账户审计统一响应。
 *
 * @author frame
 * @date 2026/08/15
 */
@Data
@Schema(description = "AI 网关调用与账户审计统一响应")
public class AiGatewayEventEntity {

	@Schema(description = "账目ID")
	private Long id;

	@Schema(description = "网关调用ID")
	private String requestId;

	@Schema(description = "事件类型：RESERVE/SETTLE/RELEASE/ADJUST/QUOTA_MODE/REJECT/ALERT")
	private String eventType;

	@Schema(description = "同类事件去重键")
	private String eventKey;

	@Schema(description = "租户账户ID")
	private Long tenantAccountId;

	@Schema(description = "用户账户ID")
	private Long userAccountId;

	@Schema(description = "调整或预警目标账户ID")
	private Long targetAccountId;

	@Schema(description = "调用用户名")
	private String username;

	@Schema(description = "调用时部门快照")
	private Long deptId;

	@Schema(description = "模型记录ID")
	private Long modelId;

	@Schema(description = "厂商记录ID")
	private Long providerId;

	@Schema(description = "PigWork 会话ID")
	private String sessionId;

	@Schema(description = "PigWork 一次用户操作ID")
	private String rootRunId;

	@Schema(description = "父会话ID")
	private String parentSessionId;

	@Schema(description = "调用目的编码")
	private Integer callPurpose;

	@Schema(description = "调用尝试序号")
	private Integer attemptNo;

	@Schema(description = "模型名称")
	private String modelName;

	@Schema(description = "规范化调用状态")
	private String callStatus;

	@Schema(description = "HTTP状态码")
	private Integer httpStatus;

	@Schema(description = "规范化错误类型")
	private String errorType;

	@Schema(description = "规范化错误码")
	private String errorCode;

	@Schema(description = "是否流式，YesNoEnum 编码")
	private String streamFlag;

	@Schema(description = "客户端IP")
	private String clientIp;

	@Schema(description = "客户端User-Agent")
	private String userAgent;

	@Schema(description = "上游请求ID")
	private String upstreamRequestId;

	@Schema(description = "调用耗时毫秒")
	private Long durationMs;

	@Schema(description = "预占Token")
	private Long reservedTokens;

	@Schema(description = "输入Token")
	private Long promptTokens;

	@Schema(description = "输出Token")
	private Long completionTokens;

	@Schema(description = "计费总Token")
	private Long totalTokens;

	@Schema(description = "缓存命中Token")
	private Long cachedTokens;

	@Schema(description = "推理Token")
	private Long reasoningTokens;

	@Schema(description = "额度调整量")
	private Long adjustmentTokens;

	@Schema(description = "调整后额度，null 表示不限")
	private Long adjustedLimit;

	@Schema(description = "额度调整或模式变更原因")
	private String changeReason;

	@Schema(description = "额度周期")
	private String periodType;

	@Schema(description = "预警阈值")
	private Integer alertThreshold;

	@Schema(description = "用量来源：ACTUAL/ESTIMATED")
	private String usageSource;

	@Schema(description = "估算器名称")
	private String estimatorName;

	@Schema(description = "估算器版本")
	private String estimatorVersion;

	@Schema(description = "租户ID")
	private Long tenantId;

	@Schema(description = "调用用户名快照")
	private String createBy;

	@Schema(description = "账目时间")
	private LocalDateTime createTime;

}
