package com.shiwensoft.frame.aigc.service;

import com.shiwensoft.frame.aigc.entity.AiGatewayAccountEntity;
import com.shiwensoft.frame.aigc.dto.GatewayMaskingPolicy;
import com.shiwensoft.frame.common.security.service.FrameUser;

import java.time.LocalDate;

/**
 * AI 网关账户、额度和不可变账目服务。
 *
 * @author frame
 * @date 2026/08/15
 */
public interface AiGatewayGovernanceService {

	/**
	 * 按当前登录用户名解析租户策略与用户账户，不自动开通。 用户名是账户主体，改名后不会自动继承原账户额度。
	 * @param user 已通过租户校验的登录用户，不能为 null；用户名为空视为未开通
	 * @return 后续限流与预占使用的账户快照
	 * @throws com.shiwensoft.frame.aigc.support.gateway.AiGatewayException 账户未开通或状态不可用
	 */
	PreparedAccounts prepare(FrameUser user);

	/**
	 * 确保当前租户存在默认策略账户；已存在则原样返回。
	 * @param tenantId 租户ID，不能为 null
	 * @param operator 操作人用户名，写入创建人/修改人
	 * @return 租户策略账户
	 */
	AiGatewayAccountEntity ensureTenantPolicy(Long tenantId, String operator);

	/**
	 * 为指定用户开通网关账户；已存在则原样返回，并确保租户策略存在。
	 * @param tenantId 租户ID，不能为 null
	 * @param username 用户名，不能为 blank；开通后作为账户主体，改名不会自动迁移
	 * @param deptId 部门快照，null 按 0 处理
	 * @param operator 操作人用户名
	 * @return 用户网关账户
	 * @throws IllegalArgumentException username 为 blank
	 */
	AiGatewayAccountEntity openUserAccount(Long tenantId, String username, Long deptId, String operator);

	/**
	 * 按估算 Token 预占租户与用户额度，并插入一条处理中调用事实。
	 * @param accounts {@link #prepare(FrameUser)} 的结果
	 * @param call 本次调用上下文，含 requestId 与 reservedTokens
	 * @return 用于后续 settle/release 的预占快照
	 * @throws com.shiwensoft.frame.aigc.support.gateway.AiGatewayException
	 * 停用或额度不足；此时已写入拒绝调用事实
	 */
	Reservation reserve(PreparedAccounts accounts, CallContext call);

	/**
	 * 按实际或估算用量入账，释放预占并把调用事实更新为终态；同一 requestId 只处理一次。
	 * @param reservation reserve 返回值
	 * @param completion 调用结果与用量，usage 为 null 时只释放预占并记 0 用量
	 */
	void settle(Reservation reservation, Completion completion);

	/**
	 * 失败或取消时只释放预占，不增加已用量，并把调用事实更新为终态；同一 requestId 只处理一次。
	 * @param reservation reserve 返回值
	 * @param completion 失败原因与耗时，usage 允许为 null
	 */
	void release(Reservation reservation, Completion completion);

	/**
	 * 记录一次未进入预占的拒绝，同一 requestId 只写一条调用事实。
	 * @param accounts 当前账户快照
	 * @param call 调用上下文
	 * @param completion 拒绝状态与错误码
	 */
	void reject(PreparedAccounts accounts, CallContext call, Completion completion);

	/**
	 * 限流与预占使用的账户快照。userRpm/userTpm/userConcurrency 为用户值，缺省继承租户，仍为 null 表示不限。
	 * tenantAllowedIps 为租户来源 IP 规则，blank 表示不限制来源。
	 * maskingPolicy 为不可变租户脱敏策略，不能由用户账户或请求参数覆盖。
	 */
	record PreparedAccounts(Long tenantId, String username, Long deptId, Long tenantAccountId, Long userAccountId,
			boolean tenantEnabled, boolean userEnabled, Integer userRpm, Long userTpm, Integer userConcurrency,
			String tenantAllowedIps, GatewayMaskingPolicy maskingPolicy) {
	}

	/**
	 * 调用方元数据，仅写入账本，不参与计费。
	 */
	record RequestMetadata(String clientIp, String userAgent) {
	}

	/**
	 * 单次模型调用的预占上下文。
	 */
	record CallContext(String requestId, Long modelId, Long providerId, String providerName, String modelName,
			boolean stream, long estimatedPromptTokens, long reservedTokens, String estimatorName,
			String estimatorVersion, RequestMetadata metadata) {
	}

	/**
	 * 预占成功后的调用主键与窗口快照，settle/release 用它判断是否跨窗口。
	 */
	record Reservation(PreparedAccounts accounts, CallContext call, Long callId, LocalDate tenantDailyWindowStart,
			LocalDate userDailyWindowStart) {
	}

	/**
	 * Token 用量。source 为 ACTUAL 或 ESTIMATED。
	 */
	record TokenUsage(Long promptTokens, Long completionTokens, Long totalTokens, Long cachedTokens,
			Long reasoningTokens, String source) {
	}

	/**
	 * 调用完成信息。callStatus 使用 AiGatewayConstants.CALL_*。
	 */
	record Completion(String callStatus, int httpStatus, String errorType, String errorCode, String upstreamRequestId,
			long durationMs, TokenUsage usage) {
	}

}
