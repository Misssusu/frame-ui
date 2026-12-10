package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.shiwensoft.frame.aigc.constant.AiGatewayConstants;
import com.shiwensoft.frame.aigc.entity.AiGatewayAccountAuditEntity;
import com.shiwensoft.frame.aigc.entity.AiGatewayAccountEntity;
import com.shiwensoft.frame.aigc.dto.GatewayMaskingPolicy;
import com.shiwensoft.frame.aigc.entity.AiGatewayCallEntity;
import com.shiwensoft.frame.aigc.entity.AiGatewayQuotaCounterEntity;
import com.shiwensoft.frame.aigc.mapper.AiGatewayAccountAuditMapper;
import com.shiwensoft.frame.aigc.mapper.AiGatewayAccountMapper;
import com.shiwensoft.frame.aigc.mapper.AiGatewayCallMapper;
import com.shiwensoft.frame.aigc.mapper.AiGatewayQuotaCounterMapper;
import com.shiwensoft.frame.aigc.service.AiGatewayGovernanceService;
import com.shiwensoft.frame.aigc.support.event.AiGatewayFactRecorded;
import com.shiwensoft.frame.aigc.support.gateway.AiGatewayBinary;
import com.shiwensoft.frame.aigc.support.gateway.AiGatewayException;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.security.service.FrameUser;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;

/**
 * AI 网关 MySQL 额度与单调用账目实现。
 *
 * @author frame
 * @date 2026/08/16
 */
@Service
@RequiredArgsConstructor
public class AiGatewayGovernanceServiceImpl implements AiGatewayGovernanceService {

	private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");

	private final AiGatewayAccountMapper accountMapper;

	private final AiGatewayQuotaCounterMapper quotaCounterMapper;

	private final AiGatewayCallMapper callMapper;

	private final AiGatewayAccountAuditMapper auditMapper;

	private final ApplicationEventPublisher eventPublisher;

	@Override
	@Transactional
	public PreparedAccounts prepare(FrameUser user) {
		if (StrUtil.isBlank(user.getUsername())) {
			throw AiGatewayException.notOpened();
		}
		AiGatewayAccountEntity tenant = findAccount(user.getTenantId(), AiGatewayConstants.ACCOUNT_TENANT,
				AiGatewayConstants.TENANT_POLICY_USERNAME);
		AiGatewayAccountEntity account = findAccount(user.getTenantId(), AiGatewayConstants.ACCOUNT_USER,
				user.getUsername());
		if (tenant == null || account == null) {
			throw AiGatewayException.notOpened();
		}
		Long deptId = Objects.requireNonNullElse(user.getDeptId(), 0L);
		if (!Objects.equals(account.getDeptId(), deptId)) {
			account.setDeptId(deptId);
			account.setUpdateBy(user.getUsername());
			accountMapper.updateById(account);
		}
		return new PreparedAccounts(user.getTenantId(), user.getUsername(), account.getDeptId(), tenant.getId(),
				account.getId(), enabled(tenant), enabled(account), first(account.getRpmLimit(), tenant.getRpmLimit()),
				first(account.getTpmLimit(), tenant.getTpmLimit()),
				first(account.getConcurrencyLimit(), tenant.getConcurrencyLimit()), tenant.getAllowedIps(),
				new GatewayMaskingPolicy(user.getTenantId(), tenant.getId(), Boolean.TRUE.equals(tenant.getGatewayMaskingEnabled()),
						Objects.requireNonNullElse(tenant.getGatewayMaskingWords(), java.util.List.of())));
	}

	@Override
	@Transactional
	public AiGatewayAccountEntity ensureTenantPolicy(Long tenantId, String operator) {
		return ensureAccount(tenantId, AiGatewayConstants.ACCOUNT_TENANT, AiGatewayConstants.TENANT_POLICY_USERNAME, 0L,
				operator);
	}

	@Override
	@Transactional
	public AiGatewayAccountEntity openUserAccount(Long tenantId, String username, Long deptId, String operator) {
		if (StrUtil.isBlank(username)) {
			throw new IllegalArgumentException("网关账户用户名不能为空");
		}
		ensureTenantPolicy(tenantId, operator);
		return ensureAccount(tenantId, AiGatewayConstants.ACCOUNT_USER, username,
				Objects.requireNonNullElse(deptId, 0L), operator);
	}

	@Override
	@Transactional(noRollbackFor = AiGatewayException.class)
	public Reservation reserve(PreparedAccounts accounts, CallContext call) {
		AiGatewayQuotaCounterEntity tenantCounter = requiredCounterLocked(accounts.tenantId(),
				accounts.tenantAccountId());
		AiGatewayQuotaCounterEntity userCounter = requiredCounterLocked(accounts.tenantId(), accounts.userAccountId());
		rollWindow(tenantCounter);
		rollWindow(userCounter);
		LocalDateTime now = LocalDateTime.now(SHANGHAI);
		tenantCounter.setLastCallTime(now);
		userCounter.setLastCallTime(now);
		if (!accounts.tenantEnabled() || !accounts.userEnabled()) {
			updateCounters(tenantCounter, userCounter, now);
			AiGatewayException exception = AiGatewayException.disabled("模型调用账户已停用");
			insertRejectedCall(accounts, call, exception.getStatus().value(), exception.getType(), exception.getCode());
			throw exception;
		}
		String deniedPeriod = deniedPeriod(tenantCounter, userCounter, call.reservedTokens());
		if (deniedPeriod != null) {
			updateCounters(tenantCounter, userCounter, now);
			AiGatewayException exception = AiGatewayException.quota("quota_" + deniedPeriod.toLowerCase() + "_exceeded",
					"Token 额度不足");
			insertRejectedCall(accounts, call, exception.getStatus().value(), exception.getType(), exception.getCode());
			throw exception;
		}
		reserve(tenantCounter, call.reservedTokens());
		reserve(userCounter, call.reservedTokens());
		updateCounters(tenantCounter, userCounter, now);
		AiGatewayCallEntity entity = baseCall(accounts, call);
		entity.setCallStatus(AiGatewayConstants.CALL_STATUS_PROCESSING);
		entity.setReservedTokens(call.reservedTokens());
		callMapper.insert(entity);
		return new Reservation(accounts, call, entity.getId(), tenantCounter.getDailyWindowStart(),
				userCounter.getDailyWindowStart());
	}

	@Override
	@Transactional
	public void settle(Reservation reservation, Completion completion) {
		AiGatewayCallEntity call = requiredCallLocked(reservation);
		if (!Objects.equals(call.getCallStatus(), AiGatewayConstants.CALL_STATUS_PROCESSING)) {
			return;
		}
		AiGatewayQuotaCounterEntity tenantCounter = requiredCounterLocked(reservation.accounts().tenantId(),
				reservation.accounts().tenantAccountId());
		AiGatewayQuotaCounterEntity userCounter = requiredCounterLocked(reservation.accounts().tenantId(),
				reservation.accounts().userAccountId());
		long actual = completion.usage() == null ? 0L : positive(completion.usage().totalTokens());
		settle(tenantCounter, reservation.tenantDailyWindowStart(), reservation.call().reservedTokens(), actual);
		settle(userCounter, reservation.userDailyWindowStart(), reservation.call().reservedTokens(), actual);
		List<AiGatewayAccountAuditEntity> alerts = createAlerts(reservation, tenantCounter, userCounter, call);
		LocalDateTime now = LocalDateTime.now(SHANGHAI);
		updateCounters(tenantCounter, userCounter, now);
		completeCall(call, completion, now);
		callMapper.updateById(call);
		alerts.forEach(auditMapper::insert);
		eventPublisher.publishEvent(new AiGatewayFactRecorded(call));
	}

	@Override
	@Transactional
	public void release(Reservation reservation, Completion completion) {
		AiGatewayCallEntity call = requiredCallLocked(reservation);
		if (!Objects.equals(call.getCallStatus(), AiGatewayConstants.CALL_STATUS_PROCESSING)) {
			return;
		}
		AiGatewayQuotaCounterEntity tenantCounter = requiredCounterLocked(reservation.accounts().tenantId(),
				reservation.accounts().tenantAccountId());
		AiGatewayQuotaCounterEntity userCounter = requiredCounterLocked(reservation.accounts().tenantId(),
				reservation.accounts().userAccountId());
		release(tenantCounter, reservation.tenantDailyWindowStart(), reservation.call().reservedTokens());
		release(userCounter, reservation.userDailyWindowStart(), reservation.call().reservedTokens());
		LocalDateTime now = LocalDateTime.now(SHANGHAI);
		updateCounters(tenantCounter, userCounter, now);
		completeCall(call, completion, now);
		callMapper.updateById(call);
		eventPublisher.publishEvent(new AiGatewayFactRecorded(call));
	}

	@Override
	@Transactional
	public void reject(PreparedAccounts accounts, CallContext call, Completion completion) {
		AiGatewayCallEntity entity = baseCall(accounts, call);
		completeCall(entity, completion, LocalDateTime.now(SHANGHAI));
		try {
			callMapper.insert(entity);
			eventPublisher.publishEvent(new AiGatewayFactRecorded(entity));
		}
		catch (DuplicateKeyException ignored) {
			// 同一租户 requestId 只保留一个调用事实。
		}
	}

	private AiGatewayAccountEntity ensureAccount(Long tenantId, String type, String username, Long deptId,
			String operator) {
		AiGatewayAccountEntity account = findAccount(tenantId, type, username);
		if (account == null) {
			account = new AiGatewayAccountEntity();
			account.setAccountType(type);
			account.setUsername(username);
			account.setDeptId(deptId);
			account.setStatus(YesNoEnum.YES.getCode());
			account.setTenantId(tenantId);
			account.setCreateBy(operator);
			account.setUpdateBy(operator);
			try {
				accountMapper.insert(account);
			}
			catch (DuplicateKeyException exception) {
				account = findAccount(tenantId, type, username);
			}
		}
		AiGatewayQuotaCounterEntity counter = ensureCounter(account);
		return hydrate(account, counter);
	}

	private AiGatewayQuotaCounterEntity ensureCounter(AiGatewayAccountEntity account) {
		AiGatewayQuotaCounterEntity counter = quotaCounterMapper.selectById(account.getId());
		if (counter != null) {
			return counter;
		}
		counter = new AiGatewayQuotaCounterEntity();
		counter.setAccountId(account.getId());
		counter.setTenantId(account.getTenantId());
		counter.setDailyWindowStart(LocalDate.now(SHANGHAI));
		counter.setDailyUsedTokens(0L);
		counter.setDailyReservedTokens(0L);
		counter.setDailyAlertLevel(0);
		counter.setTotalUsedTokens(0L);
		counter.setTotalReservedTokens(0L);
		counter.setTotalAlertLevel(0);
		counter.setUpdateTime(LocalDateTime.now(SHANGHAI));
		try {
			quotaCounterMapper.insert(counter);
			return counter;
		}
		catch (DuplicateKeyException exception) {
			return quotaCounterMapper.selectById(account.getId());
		}
	}

	private AiGatewayAccountEntity findAccount(Long tenantId, String type, String username) {
		return accountMapper.selectOne(Wrappers.<AiGatewayAccountEntity>lambdaQuery()
			.eq(AiGatewayAccountEntity::getTenantId, tenantId)
			.eq(AiGatewayAccountEntity::getAccountType, type)
			.eq(AiGatewayAccountEntity::getUsername, username));
	}

	private AiGatewayQuotaCounterEntity requiredCounterLocked(Long tenantId, Long accountId) {
		AiGatewayQuotaCounterEntity counter = quotaCounterMapper.selectByAccountIdForUpdate(tenantId, accountId);
		if (counter == null) {
			throw AiGatewayException.storage("网关额度状态不可用");
		}
		return counter;
	}

	private AiGatewayCallEntity requiredCallLocked(Reservation reservation) {
		AiGatewayCallEntity call = callMapper.selectByIdForUpdate(reservation.accounts().tenantId(),
				reservation.callId());
		if (call == null) {
			throw AiGatewayException.storage("网关调用账目不可用");
		}
		return call;
	}

	private void rollWindow(AiGatewayQuotaCounterEntity counter) {
		LocalDate today = LocalDate.now(SHANGHAI);
		if (!today.equals(counter.getDailyWindowStart())) {
			counter.setDailyWindowStart(today);
			counter.setDailyUsedTokens(0L);
			counter.setDailyReservedTokens(0L);
			counter.setDailyAlertLevel(0);
		}
	}

	private String deniedPeriod(AiGatewayQuotaCounterEntity tenant, AiGatewayQuotaCounterEntity user, long tokens) {
		if (denied(tenant.getDailyTokenLimit(), tenant.getDailyUsedTokens(), tenant.getDailyReservedTokens(), tokens)
				|| denied(first(user.getDailyTokenLimit(), tenant.getDailyTokenLimit()), user.getDailyUsedTokens(),
						user.getDailyReservedTokens(), tokens)) {
			return AiGatewayConstants.PERIOD_DAILY;
		}
		return denied(tenant.getTotalTokenLimit(), tenant.getTotalUsedTokens(), tenant.getTotalReservedTokens(), tokens)
				|| denied(first(user.getTotalTokenLimit(), tenant.getTotalTokenLimit()), user.getTotalUsedTokens(),
						user.getTotalReservedTokens(), tokens) ? AiGatewayConstants.PERIOD_TOTAL : null;
	}

	private boolean denied(Long limit, Long used, Long reserved, long requested) {
		return limit != null && positive(used) + positive(reserved) + requested > limit;
	}

	private void reserve(AiGatewayQuotaCounterEntity counter, long tokens) {
		counter.setDailyReservedTokens(Math.addExact(positive(counter.getDailyReservedTokens()), tokens));
		counter.setTotalReservedTokens(Math.addExact(positive(counter.getTotalReservedTokens()), tokens));
	}

	private void settle(AiGatewayQuotaCounterEntity counter, LocalDate windowStart, long reserved, long actual) {
		if (Objects.equals(counter.getDailyWindowStart(), windowStart)) {
			counter.setDailyReservedTokens(subtract(counter.getDailyReservedTokens(), reserved));
			counter.setDailyUsedTokens(Math.addExact(positive(counter.getDailyUsedTokens()), actual));
		}
		counter.setTotalReservedTokens(subtract(counter.getTotalReservedTokens(), reserved));
		counter.setTotalUsedTokens(Math.addExact(positive(counter.getTotalUsedTokens()), actual));
	}

	private void release(AiGatewayQuotaCounterEntity counter, LocalDate windowStart, long reserved) {
		if (Objects.equals(counter.getDailyWindowStart(), windowStart)) {
			counter.setDailyReservedTokens(subtract(counter.getDailyReservedTokens(), reserved));
		}
		counter.setTotalReservedTokens(subtract(counter.getTotalReservedTokens(), reserved));
	}

	private List<AiGatewayAccountAuditEntity> createAlerts(Reservation reservation, AiGatewayQuotaCounterEntity tenant,
			AiGatewayQuotaCounterEntity user, AiGatewayCallEntity call) {
		List<AiGatewayAccountAuditEntity> alerts = new java.util.ArrayList<>();
		appendAlerts(alerts, reservation.accounts().tenantAccountId(), AiGatewayConstants.TENANT_POLICY_USERNAME, 0L,
				tenant, tenant.getDailyTokenLimit(), tenant.getTotalTokenLimit(), call);
		appendAlerts(alerts, reservation.accounts().userAccountId(), reservation.accounts().username(),
				reservation.accounts().deptId(), user, first(user.getDailyTokenLimit(), tenant.getDailyTokenLimit()),
				first(user.getTotalTokenLimit(), tenant.getTotalTokenLimit()), call);
		return alerts;
	}

	private void appendAlerts(List<AiGatewayAccountAuditEntity> alerts, Long accountId, String username, Long deptId,
			AiGatewayQuotaCounterEntity counter, Long dailyLimit, Long totalLimit, AiGatewayCallEntity call) {
		List<AlertPeriod> periods = List.of(
				new AlertPeriod(AiGatewayConstants.PERIOD_DAILY, dailyLimit,
						positive(counter.getDailyUsedTokens()) + positive(counter.getDailyReservedTokens()),
						Objects.requireNonNullElse(counter.getDailyAlertLevel(), 0)),
				new AlertPeriod(AiGatewayConstants.PERIOD_TOTAL, totalLimit,
						positive(counter.getTotalUsedTokens()) + positive(counter.getTotalReservedTokens()),
						Objects.requireNonNullElse(counter.getTotalAlertLevel(), 0)));
		for (AlertPeriod period : periods) {
			int reached = alertLevel(period.limit(), period.used());
			for (int threshold : List.of(80, 100)) {
				if (period.currentLevel() < threshold && reached >= threshold) {
					AiGatewayAccountAuditEntity alert = new AiGatewayAccountAuditEntity();
					alert.setRequestId(call.getRequestId());
					alert.setActionKey(StrUtil.join(StrUtil.COLON, accountId, period.name(), threshold));
					alert.setTenantId(call.getTenantId());
					alert.setTargetAccountId(accountId);
					alert.setTargetUsername(username);
					alert.setDeptId(deptId);
					alert.setActionType(AiGatewayConstants.AUDIT_ALERT);
					alert.setPeriodType(AiGatewayConstants.periodCode(period.name()));
					alert.setAlertThreshold(threshold);
					alert.setCreateTime(LocalDateTime.now(SHANGHAI));
					alerts.add(alert);
				}
			}
			setAlertLevel(counter, period.name(), Math.max(period.currentLevel(), reached));
		}
	}

	private int alertLevel(Long limit, Long used) {
		if (limit == null || limit <= 0) {
			return limit != null && limit == 0 ? 100 : 0;
		}
		long percentage = positive(used) * 100 / limit;
		return percentage >= 100 ? 100 : percentage >= 80 ? 80 : 0;
	}

	private void setAlertLevel(AiGatewayQuotaCounterEntity counter, String period, int level) {
		switch (period) {
			case AiGatewayConstants.PERIOD_DAILY -> counter.setDailyAlertLevel(level);
			case AiGatewayConstants.PERIOD_TOTAL -> counter.setTotalAlertLevel(level);
			default -> throw new IllegalArgumentException("未知额度周期: " + period);
		}
	}

	private AiGatewayCallEntity baseCall(PreparedAccounts accounts, CallContext call) {
		LocalDateTime now = LocalDateTime.now(SHANGHAI);
		AiGatewayCallEntity entity = new AiGatewayCallEntity();
		entity.setRequestId(AiGatewayBinary.uuid(call.requestId()));
		entity.setCallPurpose(AiGatewayConstants.CALL_PURPOSE_UNKNOWN);
		entity.setAttemptNo(1);
		entity.setTenantAccountId(accounts.tenantAccountId());
		entity.setUserAccountId(accounts.userAccountId());
		entity.setTenantId(accounts.tenantId());
		entity.setUsername(accounts.username());
		entity.setDeptId(accounts.deptId());
		entity.setModelId(call.modelId());
		entity.setProviderId(call.providerId());
		entity.setProviderName(call.providerName());
		entity.setModelName(call.modelName());
		entity.setStreamFlag(call.stream() ? 1 : 0);
		entity.setClientIp(AiGatewayBinary.ip(call.metadata() == null ? null : call.metadata().clientIp()));
		entity.setUserAgent(truncate(call.metadata() == null ? null : call.metadata().userAgent(), 512));
		entity.setEstimatorName(call.estimatorName());
		entity.setEstimatorVersion(call.estimatorVersion());
		entity.setCreateTime(now);
		entity.setUpdateTime(now);
		return entity;
	}

	private void completeCall(AiGatewayCallEntity call, Completion completion, LocalDateTime now) {
		call.setCallStatus(AiGatewayConstants.callStatusCode(completion.callStatus()));
		call.setHttpStatus(completion.httpStatus());
		call.setErrorType(completion.errorType());
		call.setErrorCode(completion.errorCode());
		call.setUpstreamRequestId(completion.upstreamRequestId());
		call.setDurationMs(completion.durationMs());
		TokenUsage usage = completion.usage();
		if (usage != null) {
			call.setPromptTokens(usage.promptTokens());
			call.setCompletionTokens(usage.completionTokens());
			call.setTotalTokens(usage.totalTokens());
			call.setCachedTokens(usage.cachedTokens());
			call.setReasoningTokens(usage.reasoningTokens());
			call.setUsageSource(AiGatewayConstants.usageSourceCode(usage.source()));
		}
		call.setFinishTime(now);
		call.setUpdateTime(now);
	}

	private void insertRejectedCall(PreparedAccounts accounts, CallContext call, int status, String type, String code) {
		AiGatewayCallEntity entity = baseCall(accounts, call);
		completeCall(entity, new Completion(AiGatewayConstants.CALL_REJECTED, status, type, code, null, 0L, null),
				LocalDateTime.now(SHANGHAI));
		callMapper.insert(entity);
		eventPublisher.publishEvent(new AiGatewayFactRecorded(entity));
	}

	private void updateCounters(AiGatewayQuotaCounterEntity tenant, AiGatewayQuotaCounterEntity user,
			LocalDateTime now) {
		tenant.setUpdateTime(now);
		user.setUpdateTime(now);
		quotaCounterMapper.updateById(tenant);
		quotaCounterMapper.updateById(user);
	}

	private AiGatewayAccountEntity hydrate(AiGatewayAccountEntity account, AiGatewayQuotaCounterEntity counter) {
		account.setDailyTokenLimit(counter.getDailyTokenLimit());
		account.setDailyWindowStart(counter.getDailyWindowStart());
		account.setDailyUsedTokens(counter.getDailyUsedTokens());
		account.setDailyReservedTokens(counter.getDailyReservedTokens());
		account.setDailyAlertLevel(counter.getDailyAlertLevel());
		account.setTotalTokenLimit(counter.getTotalTokenLimit());
		account.setTotalUsedTokens(counter.getTotalUsedTokens());
		account.setTotalReservedTokens(counter.getTotalReservedTokens());
		account.setTotalAlertLevel(counter.getTotalAlertLevel());
		account.setLastCallTime(counter.getLastCallTime());
		return account;
	}

	private boolean enabled(AiGatewayAccountEntity account) {
		return YesNoEnum.YES.getCode().equals(account.getStatus());
	}

	private long positive(Long value) {
		return Math.max(0L, Objects.requireNonNullElse(value, 0L));
	}

	private long subtract(Long value, long amount) {
		return Math.max(0L, positive(value) - amount);
	}

	private <T> T first(T preferred, T fallback) {
		return preferred != null ? preferred : fallback;
	}

	private String truncate(String value, int max) {
		return value == null ? null : StrUtil.sub(value, 0, max);
	}

	private record AlertPeriod(String name, Long limit, Long used, int currentLevel) {
	}

}
