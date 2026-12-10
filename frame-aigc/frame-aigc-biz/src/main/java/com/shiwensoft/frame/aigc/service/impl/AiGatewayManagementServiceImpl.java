package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.shiwensoft.frame.admin.api.entity.SysUser;
import com.shiwensoft.frame.admin.api.feign.RemoteUserService;
import com.shiwensoft.frame.aigc.constant.AiGatewayConstants;
import com.shiwensoft.frame.aigc.dto.AiGatewayAccountBatchOpenDTO;
import com.shiwensoft.frame.aigc.dto.AiGatewayAccountBatchOpenResult;
import com.shiwensoft.frame.aigc.dto.AiGatewayAccountUpdateDTO;
import com.shiwensoft.frame.aigc.dto.AiGatewayAdjustmentDTO;
import com.shiwensoft.frame.aigc.dto.AiGatewayDailyQueryDTO;
import com.shiwensoft.frame.aigc.dto.AiGatewayEventQueryDTO;
import com.shiwensoft.frame.aigc.dto.AiGatewayQuotaModeDTO;
import com.shiwensoft.frame.aigc.entity.AiGatewayAccountAuditEntity;
import com.shiwensoft.frame.aigc.entity.AiGatewayAccountEntity;
import com.shiwensoft.frame.aigc.entity.AiGatewayCallEntity;
import com.shiwensoft.frame.aigc.entity.AiGatewayEventEntity;
import com.shiwensoft.frame.aigc.entity.AiGatewayQuotaCounterEntity;
import com.shiwensoft.frame.aigc.entity.AiGatewayUsageDailyEntity;
import com.shiwensoft.frame.aigc.mapper.AiGatewayAccountAuditMapper;
import com.shiwensoft.frame.aigc.mapper.AiGatewayAccountMapper;
import com.shiwensoft.frame.aigc.mapper.AiGatewayCallMapper;
import com.shiwensoft.frame.aigc.mapper.AiGatewayQuotaCounterMapper;
import com.shiwensoft.frame.aigc.mapper.AiGatewayUsageDailyMapper;
import com.shiwensoft.frame.aigc.service.AiGatewayGovernanceService;
import com.shiwensoft.frame.aigc.service.AiGatewayManagementService;
import com.shiwensoft.frame.aigc.support.gateway.AiGatewayBinary;
import com.shiwensoft.frame.aigc.support.gateway.AiGatewayIpRules;
import com.shiwensoft.frame.aigc.support.proxy.OpenAIProxyAccessValidator;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.core.util.RetOps;
import com.shiwensoft.frame.common.data.datascope.DataScope;
import com.shiwensoft.frame.common.security.service.FrameUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * AI 网关管理与个人查询实现。
 *
 * @author frame
 * @date 2026/08/16
 */
@Service
@RequiredArgsConstructor
public class AiGatewayManagementServiceImpl implements AiGatewayManagementService {

	private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");

	private static final long MAX_OFFSET = 10_000L;

	private static final long MAX_DETAIL_PAGE_SIZE = 200L;

	private final AiGatewayAccountMapper accountMapper;

	private final AiGatewayQuotaCounterMapper quotaCounterMapper;

	private final AiGatewayCallMapper callMapper;

	private final AiGatewayAccountAuditMapper auditMapper;

	private final AiGatewayUsageDailyMapper usageDailyMapper;

	private final AiGatewayGovernanceService governanceService;

	private final RemoteUserService remoteUserService;

	private final OpenAIProxyAccessValidator accessValidator;

	@Override
	public List<AiGatewayAccountEntity> myAccounts() {
		FrameUser user = requiredUser();
		AiGatewayAccountEntity account = findAccount(user.getTenantId(), AiGatewayConstants.ACCOUNT_USER,
				user.getUsername());
		if (account == null) {
			return List.of();
		}
		AiGatewayAccountEntity tenant = findAccount(user.getTenantId(), AiGatewayConstants.ACCOUNT_TENANT,
				AiGatewayConstants.TENANT_POLICY_USERNAME);
		List<AiGatewayAccountEntity> accounts = tenant == null ? List.of(account) : List.of(tenant, account);
		// 个人额度接口不要求网关管理权限，不返回租户自定义敏感词。
		accounts.forEach(item -> item.setGatewayMaskingWords(null));
		return hydrateAccounts(accounts);
	}

	@Override
	public Page<AiGatewayEventEntity> myEvents(Page<AiGatewayEventEntity> page, AiGatewayEventQueryDTO query) {
		FrameUser user = requiredUser();
		validatePage(page);
		normalizeTime(query, 31);
		if (quotaLedger(query)) {
			Page<AiGatewayAccountAuditEntity> source = entityPage(page);
			auditMapper.selectPage(source,
					auditWrapper(query).eq(AiGatewayAccountAuditEntity::getTenantId, user.getTenantId())
						.eq(AiGatewayAccountAuditEntity::getTargetUsername, user.getUsername())
						.orderByDesc(AiGatewayAccountAuditEntity::getCreateTime)
						.orderByDesc(AiGatewayAccountAuditEntity::getId));
			return mapPage(page, source, this::auditEvent);
		}
		Page<AiGatewayCallEntity> source = entityPage(page);
		callMapper.selectPage(source,
				callWrapper(query).eq(AiGatewayCallEntity::getTenantId, user.getTenantId())
					.eq(AiGatewayCallEntity::getUsername, user.getUsername())
					.orderByDesc(AiGatewayCallEntity::getCreateTime)
					.orderByDesc(AiGatewayCallEntity::getId));
		return mapPage(page, source, this::callEvent);
	}

	@Override
	public Page<AiGatewayUsageDailyEntity> myDaily(Page<AiGatewayUsageDailyEntity> page, AiGatewayDailyQueryDTO query) {
		FrameUser user = requiredUser();
		Page<AiGatewayUsageDailyEntity> result = usageDailyMapper.selectPage(page,
				dailyWrapper(query).eq(AiGatewayUsageDailyEntity::getTenantId, user.getTenantId())
					.eq(AiGatewayUsageDailyEntity::getUsername, user.getUsername())
					.orderByDesc(AiGatewayUsageDailyEntity::getStatDate));
		result.getRecords().forEach(item -> item.setCreateBy(item.getUsername()));
		return result;
	}

	@Override
	public AiGatewayAccountEntity tenantPolicy() {
		FrameUser operator = requiredUser();
		AiGatewayAccountEntity account = findAccount(operator.getTenantId(), AiGatewayConstants.ACCOUNT_TENANT,
				AiGatewayConstants.TENANT_POLICY_USERNAME);
		return account == null ? null : hydrateAccount(account, quotaCounterMapper.selectById(account.getId()));
	}

	@Override
	public AiGatewayAccountEntity initializeTenantPolicy() {
		FrameUser operator = requiredUser();
		return governanceService.ensureTenantPolicy(operator.getTenantId(), operator.getUsername());
	}

	@Override
	public Page<AiGatewayAccountEntity> accountPage(Page<AiGatewayAccountEntity> page, AiGatewayAccountEntity query) {
		DataScope scope = usernameScope("username");
		Page<AiGatewayAccountEntity> result = accountMapper.selectPageByScope(page,
				Wrappers.<AiGatewayAccountEntity>lambdaQuery()
					.eq(StrUtil.isNotBlank(query.getAccountType()), AiGatewayAccountEntity::getAccountType,
							query.getAccountType())
					.likeRight(StrUtil.isNotBlank(query.getUsername()), AiGatewayAccountEntity::getUsername,
							query.getUsername())
					.eq(StrUtil.isNotBlank(query.getStatus()), AiGatewayAccountEntity::getStatus, query.getStatus())
					.orderByDesc(AiGatewayAccountEntity::getCreateTime)
					.orderByDesc(AiGatewayAccountEntity::getId),
				scope);
		hydrateAccounts(result.getRecords());
		return result;
	}

	@Override
	public Page<AiGatewayEventEntity> eventPage(Page<AiGatewayEventEntity> page, AiGatewayEventQueryDTO query) {
		validatePage(page);
		boolean subjectScoped = StrUtil.isNotBlank(query.getUsername()) || StrUtil.isNotBlank(query.getRootRunId())
				|| StrUtil.isNotBlank(query.getSessionId());
		normalizeTime(query, subjectScoped ? 31 : 1);
		if (quotaLedger(query)) {
			Page<AiGatewayAccountAuditEntity> source = entityPage(page);
			auditMapper.selectPageByScope(source,
					auditWrapper(query).orderByDesc(AiGatewayAccountAuditEntity::getCreateTime)
						.orderByDesc(AiGatewayAccountAuditEntity::getId),
					usernameScope("target_username"));
			return mapPage(page, source, this::auditEvent);
		}
		Page<AiGatewayCallEntity> source = entityPage(page);
		callMapper.selectPageByScope(source, callWrapper(query).orderByDesc(AiGatewayCallEntity::getCreateTime)
			.orderByDesc(AiGatewayCallEntity::getId), usernameScope("username"));
		return mapPage(page, source, this::callEvent);
	}

	@Override
	public Page<AiGatewayUsageDailyEntity> dailyPage(Page<AiGatewayUsageDailyEntity> page,
			AiGatewayDailyQueryDTO query) {
		Page<AiGatewayUsageDailyEntity> result = usageDailyMapper.selectPageByScope(page,
				dailyWrapper(query).orderByDesc(AiGatewayUsageDailyEntity::getStatDate), usernameScope("username"));
		result.getRecords().forEach(item -> item.setCreateBy(item.getUsername()));
		return result;
	}

	@Override
	@Transactional
	public AiGatewayAccountBatchOpenResult openUserAccounts(AiGatewayAccountBatchOpenDTO dto) {
		FrameUser operator = requiredUser();
		List<Long> userIds = dto.getUserIds().stream().filter(Objects::nonNull).distinct().toList();
		if (userIds.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "用户不能为空");
		}
		List<SysUser> users = RetOps.of(remoteUserService.getUserById(userIds)).getData().orElse(List.of());
		Map<Long, SysUser> usersById = users.stream()
			.collect(Collectors.toMap(SysUser::getUserId, user -> user, (left, right) -> left, LinkedHashMap::new));
		if (usersById.size() != userIds.size()) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "部分用户不存在");
		}
		if (users.stream().anyMatch(user -> !Objects.equals(operator.getTenantId(), user.getTenantId()))) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "不能配置其他租户用户");
		}
		if (users.stream().anyMatch(user -> StrUtil.isBlank(user.getUsername()))) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "用户名为空，无法开通网关账户");
		}
		Set<String> existingUsernames = accountMapper
			.selectList(Wrappers.<AiGatewayAccountEntity>lambdaQuery()
				.eq(AiGatewayAccountEntity::getAccountType, AiGatewayConstants.ACCOUNT_USER)
				.in(AiGatewayAccountEntity::getUsername, users.stream().map(SysUser::getUsername).toList()))
			.stream()
			.map(AiGatewayAccountEntity::getUsername)
			.collect(Collectors.toSet());
		List<AiGatewayAccountEntity> created = new ArrayList<>();
		List<Long> skipped = new ArrayList<>();
		for (Long userId : userIds) {
			SysUser user = usersById.get(userId);
			if (existingUsernames.contains(user.getUsername())) {
				skipped.add(userId);
				continue;
			}
			created.add(governanceService.openUserAccount(operator.getTenantId(), user.getUsername(), user.getDeptId(),
					operator.getUsername()));
		}
		return new AiGatewayAccountBatchOpenResult(created, skipped);
	}

	@Override
	public AiGatewayAccountEntity createUserAccount(Long userId) {
		FrameUser operator = requiredUser();
		List<SysUser> users = RetOps.of(remoteUserService.getUserById(List.of(userId))).getData().orElse(List.of());
		if (users.size() != 1) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "用户不存在");
		}
		SysUser user = users.get(0);
		if (!Objects.equals(operator.getTenantId(), user.getTenantId())) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "不能配置其他租户用户");
		}
		if (StrUtil.isBlank(user.getUsername())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "用户名为空，无法开通网关账户");
		}
		return governanceService.openUserAccount(operator.getTenantId(), user.getUsername(), user.getDeptId(),
				operator.getUsername());
	}

	@Override
	@Transactional
	public void closeUserAccount(Long id) {
		FrameUser operator = requiredUser();
		AiGatewayAccountEntity account = requiredAccount(id, operator.getTenantId());
		if (!AiGatewayConstants.ACCOUNT_USER.equals(account.getAccountType())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "仅支持关闭用户网关账户");
		}
		AiGatewayQuotaCounterEntity counter = requiredCounter(id, operator.getTenantId());
		if (value(counter.getDailyReservedTokens()) > 0 || value(counter.getTotalReservedTokens()) > 0) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "该账户有调用尚未结算，请稍后重试");
		}
		quotaCounterMapper.deleteById(id);
		accountMapper.deleteById(id);
	}

	@Override
	@Transactional
	public AiGatewayAccountEntity updateAccount(Long id, AiGatewayAccountUpdateDTO dto) {
		FrameUser operator = requiredUser();
		AiGatewayAccountEntity account = requiredAccount(id, operator.getTenantId());
		boolean tenantPolicy = AiGatewayConstants.ACCOUNT_TENANT.equals(account.getAccountType());
		if (!tenantPolicy && (Objects.nonNull(dto.getGatewayMaskingEnabled()) || Objects.nonNull(dto.getGatewayMaskingWords()))) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "仅租户默认策略支持配置网关脱敏");
		}
		if (tenantPolicy) {
			if (Objects.nonNull(dto.getGatewayMaskingEnabled())) account.setGatewayMaskingEnabled(dto.getGatewayMaskingEnabled());
			if (Objects.nonNull(dto.getGatewayMaskingWords())) {
				if (dto.getGatewayMaskingWords().size() > 200 || dto.getGatewayMaskingWords().stream()
						.anyMatch(word -> StrUtil.isBlank(word) || word.length() > 256)) {
					throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "脱敏词最多200项，每项1至256字符");
				}
				account.setGatewayMaskingWords(dto.getGatewayMaskingWords().stream().map(String::trim).distinct().toList());
			}
		}
		if (dto.getStatus() != null) {
			account.setStatus(dto.getStatus());
		}
		account.setRpmLimit(dto.getRpmLimit());
		account.setTpmLimit(dto.getTpmLimit());
		account.setConcurrencyLimit(dto.getConcurrencyLimit());
		if (StrUtil.isNotBlank(dto.getAllowedIps())
				&& !AiGatewayConstants.ACCOUNT_TENANT.equals(account.getAccountType())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "仅租户默认策略支持配置来源 IP");
		}
		if (AiGatewayConstants.ACCOUNT_TENANT.equals(account.getAccountType()) && dto.getAllowedIps() != null) {
			try {
				account.setAllowedIps(AiGatewayIpRules.normalize(dto.getAllowedIps()));
			}
			catch (IllegalArgumentException exception) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage(), exception);
			}
		}
		account.setUpdateBy(operator.getUsername());
		accountMapper.updateById(account);
		return hydrateAccount(account, quotaCounterMapper.selectById(account.getId()));
	}

	@Override
	@Transactional
	public AiGatewayAccountEntity adjust(Long id, AiGatewayAdjustmentDTO dto) {
		if (dto.getAdjustmentTokens() == 0) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "调整 Token 数不能为 0");
		}
		FrameUser operator = requiredUser();
		AiGatewayAccountEntity account = requiredAccount(id, operator.getTenantId());
		AiGatewayQuotaCounterEntity counter = requiredCounter(id, operator.getTenantId());
		Long current = periodLimit(counter, dto.getPeriodType());
		if (current == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "不限额度不能按增量调整，请先变更额度模式");
		}
		long adjusted;
		try {
			adjusted = Math.addExact(current, dto.getAdjustmentTokens());
		}
		catch (ArithmeticException exception) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "调整后的额度超出支持范围");
		}
		validateQuota(adjusted, periodUsed(counter, dto.getPeriodType()), periodReserved(counter, dto.getPeriodType()));
		setPeriodLimit(counter, dto.getPeriodType(), adjusted);
		insertQuotaAudit(account, AiGatewayConstants.EVENT_ADJUST, dto.getPeriodType(), dto.getAdjustmentTokens(),
				current, adjusted, dto.getReason(), operator);
		counter.setUpdateTime(LocalDateTime.now(SHANGHAI));
		quotaCounterMapper.updateById(counter);
		return hydrateAccount(account, counter);
	}

	@Override
	@Transactional
	public AiGatewayAccountEntity changeQuotaMode(Long id, AiGatewayQuotaModeDTO dto) {
		FrameUser operator = requiredUser();
		AiGatewayAccountEntity account = requiredAccount(id, operator.getTenantId());
		AiGatewayQuotaCounterEntity counter = requiredCounter(id, operator.getTenantId());
		Long current = periodLimit(counter, dto.getPeriodType());
		Long changed;
		if (Boolean.TRUE.equals(dto.getLimited())) {
			if (current != null) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "当前已经是有限额度，请使用增量调整");
			}
			if (dto.getLimitTokens() == null) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "有限额度不能为空");
			}
			validateQuota(dto.getLimitTokens(), periodUsed(counter, dto.getPeriodType()),
					periodReserved(counter, dto.getPeriodType()));
			changed = dto.getLimitTokens();
		}
		else {
			if (current == null) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "当前已经是不限额度");
			}
			changed = null;
		}
		setPeriodLimit(counter, dto.getPeriodType(), changed);
		insertQuotaAudit(account, AiGatewayConstants.EVENT_QUOTA_MODE, dto.getPeriodType(), null, current, changed,
				dto.getReason(), operator);
		counter.setUpdateTime(LocalDateTime.now(SHANGHAI));
		quotaCounterMapper.updateById(counter);
		return hydrateAccount(account, counter);
	}

	private LambdaQueryWrapper<AiGatewayCallEntity> callWrapper(AiGatewayEventQueryDTO query) {
		LambdaQueryWrapper<AiGatewayCallEntity> wrapper = Wrappers.lambdaQuery(AiGatewayCallEntity.class)
			.likeRight(StrUtil.isNotBlank(query.getUsername()), AiGatewayCallEntity::getUsername, query.getUsername())
			.eq(StrUtil.isNotBlank(query.getRequestId()), AiGatewayCallEntity::getRequestId,
					requestId(query.getRequestId()))
			.eq(StrUtil.isNotBlank(query.getModelName()), AiGatewayCallEntity::getModelName, query.getModelName())
			.eq(StrUtil.isNotBlank(query.getErrorCode()), AiGatewayCallEntity::getErrorCode, query.getErrorCode())
			.ge(AiGatewayCallEntity::getCreateTime, query.getStartTime())
			.le(AiGatewayCallEntity::getCreateTime, query.getEndTime());
		if (StrUtil.isNotBlank(query.getCallStatus())) {
			try {
				wrapper.eq(AiGatewayCallEntity::getCallStatus,
						AiGatewayConstants.callStatusCode(query.getCallStatus()));
			}
			catch (IllegalArgumentException exception) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "调用状态不合法");
			}
		}
		if (AiGatewayConstants.EVENT_SETTLE.equals(query.getEventType())) {
			wrapper.eq(AiGatewayCallEntity::getCallStatus, AiGatewayConstants.CALL_STATUS_SUCCESS);
		}
		else if (AiGatewayConstants.EVENT_REJECT.equals(query.getEventType())) {
			wrapper.eq(AiGatewayCallEntity::getCallStatus, AiGatewayConstants.CALL_STATUS_REJECTED);
		}
		else if (AiGatewayConstants.EVENT_RELEASE.equals(query.getEventType())) {
			wrapper.in(AiGatewayCallEntity::getCallStatus, AiGatewayConstants.CALL_STATUS_CANCELLED,
					AiGatewayConstants.CALL_STATUS_UPSTREAM_ERROR, AiGatewayConstants.CALL_STATUS_STREAM_ERROR);
		}
		if (StrUtil.isNotBlank(query.getRootRunId())) {
			wrapper.eq(AiGatewayCallEntity::getRootRunId, query.getRootRunId());
		}
		if (StrUtil.isNotBlank(query.getSessionId())) {
			wrapper.eq(AiGatewayCallEntity::getSessionId, query.getSessionId());
		}
		return wrapper;
	}

	private LambdaQueryWrapper<AiGatewayAccountAuditEntity> auditWrapper(AiGatewayEventQueryDTO query) {
		LambdaQueryWrapper<AiGatewayAccountAuditEntity> wrapper = Wrappers
			.lambdaQuery(AiGatewayAccountAuditEntity.class)
			.likeRight(StrUtil.isNotBlank(query.getUsername()), AiGatewayAccountAuditEntity::getTargetUsername,
					query.getUsername())
			.eq(StrUtil.isNotBlank(query.getRequestId()), AiGatewayAccountAuditEntity::getRequestId,
					requestId(query.getRequestId()))
			.ge(AiGatewayAccountAuditEntity::getCreateTime, query.getStartTime())
			.le(AiGatewayAccountAuditEntity::getCreateTime, query.getEndTime());
		if (StrUtil.isNotBlank(query.getEventType())) {
			try {
				wrapper.eq(AiGatewayAccountAuditEntity::getActionType,
						AiGatewayConstants.auditTypeCode(query.getEventType()));
			}
			catch (IllegalArgumentException exception) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "审计事件类型不合法");
			}
		}
		return wrapper;
	}

	private LambdaQueryWrapper<AiGatewayUsageDailyEntity> dailyWrapper(AiGatewayDailyQueryDTO query) {
		LocalDate end = Objects.requireNonNullElse(query.getEndDate(), LocalDate.now(SHANGHAI));
		LocalDate start = Objects.requireNonNullElse(query.getStartDate(), end.minusDays(6));
		if (end.isBefore(start) || ChronoUnit.DAYS.between(start, end) > 365) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "日统计查询范围必须在 1 到 366 天之间");
		}
		return Wrappers.lambdaQuery(AiGatewayUsageDailyEntity.class)
			.likeRight(StrUtil.isNotBlank(query.getUsername()), AiGatewayUsageDailyEntity::getUsername,
					query.getUsername())
			.eq(StrUtil.isNotBlank(query.getModelName()), AiGatewayUsageDailyEntity::getModelName, query.getModelName())
			.between(AiGatewayUsageDailyEntity::getStatDate, start, end);
	}

	private void insertQuotaAudit(AiGatewayAccountEntity account, String eventType, String period, Long delta,
			Long before, Long after, String reason, FrameUser operator) {
		AiGatewayAccountAuditEntity audit = new AiGatewayAccountAuditEntity();
		audit.setRequestId(AiGatewayBinary.uuid(UUID.randomUUID().toString()));
		audit.setActionKey(period);
		audit.setTenantId(account.getTenantId());
		audit.setTargetAccountId(account.getId());
		audit.setTargetUsername(account.getUsername());
		audit.setDeptId(account.getDeptId());
		audit.setActionType(AiGatewayConstants.auditTypeCode(eventType));
		audit.setPeriodType(periodCode(period));
		audit.setAdjustmentTokens(delta);
		audit.setLimitBefore(before);
		audit.setLimitAfter(after);
		audit.setChangeReason(reason);
		audit.setOperatorUsername(operator.getUsername());
		audit.setCreateTime(LocalDateTime.now(SHANGHAI));
		auditMapper.insert(audit);
	}

	private AiGatewayEventEntity callEvent(AiGatewayCallEntity call) {
		AiGatewayEventEntity event = new AiGatewayEventEntity();
		event.setId(call.getId());
		event.setRequestId(AiGatewayBinary.uuid(call.getRequestId()));
		event.setEventType(callEventType(call.getCallStatus()));
		event.setEventKey(StrUtil.EMPTY);
		event.setTenantAccountId(call.getTenantAccountId());
		event.setUserAccountId(call.getUserAccountId());
		event.setUsername(call.getUsername());
		event.setDeptId(call.getDeptId());
		event.setProviderId(call.getProviderId());
		event.setModelId(call.getModelId());
		event.setSessionId(call.getSessionId());
		event.setRootRunId(call.getRootRunId());
		event.setParentSessionId(call.getParentSessionId());
		event.setCallPurpose(call.getCallPurpose());
		event.setAttemptNo(call.getAttemptNo());
		event.setModelName(call.getModelName());
		event.setCallStatus(AiGatewayConstants.callStatusName(call.getCallStatus()));
		event.setHttpStatus(call.getHttpStatus());
		event.setErrorType(call.getErrorType());
		event.setErrorCode(call.getErrorCode());
		event.setStreamFlag(Objects.equals(call.getStreamFlag(), 1) ? YesNoEnum.YES.getCode() : YesNoEnum.NO.getCode());
		event.setClientIp(AiGatewayBinary.ip(call.getClientIp()));
		event.setUserAgent(call.getUserAgent());
		event.setUpstreamRequestId(call.getUpstreamRequestId());
		event.setDurationMs(call.getDurationMs());
		event.setReservedTokens(call.getReservedTokens());
		event.setPromptTokens(call.getPromptTokens());
		event.setCompletionTokens(call.getCompletionTokens());
		event.setTotalTokens(call.getTotalTokens());
		event.setCachedTokens(call.getCachedTokens());
		event.setReasoningTokens(call.getReasoningTokens());
		event.setUsageSource(AiGatewayConstants.usageSourceName(call.getUsageSource()));
		event.setEstimatorName(call.getEstimatorName());
		event.setEstimatorVersion(call.getEstimatorVersion());
		event.setTenantId(call.getTenantId());
		event.setCreateBy(call.getUsername());
		event.setCreateTime(call.getCreateTime());
		return event;
	}

	private AiGatewayEventEntity auditEvent(AiGatewayAccountAuditEntity audit) {
		AiGatewayEventEntity event = new AiGatewayEventEntity();
		event.setId(audit.getId());
		event.setRequestId(AiGatewayBinary.uuid(audit.getRequestId()));
		event.setEventType(AiGatewayConstants.auditTypeName(audit.getActionType()));
		event.setEventKey(audit.getActionKey());
		event.setTargetAccountId(audit.getTargetAccountId());
		event.setUsername(audit.getTargetUsername());
		event.setDeptId(audit.getDeptId());
		event.setCallStatus(AiGatewayConstants.CALL_ADJUSTED);
		event.setStreamFlag(YesNoEnum.NO.getCode());
		event.setAdjustmentTokens(audit.getAdjustmentTokens());
		event.setAdjustedLimit(audit.getLimitAfter());
		event.setChangeReason(audit.getChangeReason());
		event.setPeriodType(AiGatewayConstants.periodName(audit.getPeriodType()));
		event.setAlertThreshold(audit.getAlertThreshold());
		event.setTenantId(audit.getTenantId());
		event.setCreateBy(audit.getOperatorUsername());
		event.setCreateTime(audit.getCreateTime());
		return event;
	}

	private String callEventType(Integer status) {
		if (Objects.equals(status, AiGatewayConstants.CALL_STATUS_SUCCESS)) {
			return AiGatewayConstants.EVENT_SETTLE;
		}
		if (Objects.equals(status, AiGatewayConstants.CALL_STATUS_REJECTED)) {
			return AiGatewayConstants.EVENT_REJECT;
		}
		if (Objects.equals(status, AiGatewayConstants.CALL_STATUS_PROCESSING)) {
			return AiGatewayConstants.EVENT_RESERVE;
		}
		return AiGatewayConstants.EVENT_RELEASE;
	}

	private List<AiGatewayAccountEntity> hydrateAccounts(List<AiGatewayAccountEntity> accounts) {
		if (accounts.isEmpty()) {
			return accounts;
		}
		Map<Long, AiGatewayQuotaCounterEntity> counters = quotaCounterMapper
			.selectBatchIds(accounts.stream().map(AiGatewayAccountEntity::getId).toList())
			.stream()
			.collect(Collectors.toMap(AiGatewayQuotaCounterEntity::getAccountId, Function.identity()));
		accounts.forEach(account -> hydrateAccount(account, counters.get(account.getId())));
		return accounts;
	}

	private AiGatewayAccountEntity hydrateAccount(AiGatewayAccountEntity account, AiGatewayQuotaCounterEntity counter) {
		if (counter == null) {
			return account;
		}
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

	private AiGatewayAccountEntity findAccount(Long tenantId, String accountType, String username) {
		return accountMapper.selectOne(Wrappers.<AiGatewayAccountEntity>lambdaQuery()
			.eq(AiGatewayAccountEntity::getTenantId, tenantId)
			.eq(AiGatewayAccountEntity::getAccountType, accountType)
			.eq(AiGatewayAccountEntity::getUsername, username));
	}

	private AiGatewayAccountEntity requiredAccount(Long id, Long tenantId) {
		AiGatewayAccountEntity account = accountMapper.selectOne(Wrappers.<AiGatewayAccountEntity>lambdaQuery()
			.eq(AiGatewayAccountEntity::getId, id)
			.eq(AiGatewayAccountEntity::getTenantId, tenantId));
		if (account == null) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "网关账户不存在");
		}
		return account;
	}

	private AiGatewayQuotaCounterEntity requiredCounter(Long accountId, Long tenantId) {
		AiGatewayQuotaCounterEntity counter = quotaCounterMapper.selectByAccountIdForUpdate(tenantId, accountId);
		if (counter == null) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "网关额度账户不存在");
		}
		return counter;
	}

	private void validateQuota(Long limit, Long used, Long reserved) {
		if (limit == null || limit < 0) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "额度不能小于 0");
		}
		if (limit < value(used) + value(reserved)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "额度不能低于当前已用量与预占量之和");
		}
	}

	private Long periodLimit(AiGatewayQuotaCounterEntity counter, String period) {
		return switch (period) {
			case AiGatewayConstants.PERIOD_DAILY -> counter.getDailyTokenLimit();
			case AiGatewayConstants.PERIOD_TOTAL -> counter.getTotalTokenLimit();
			default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "额度周期不合法");
		};
	}

	private Long periodUsed(AiGatewayQuotaCounterEntity counter, String period) {
		return switch (period) {
			case AiGatewayConstants.PERIOD_DAILY -> counter.getDailyUsedTokens();
			case AiGatewayConstants.PERIOD_TOTAL -> counter.getTotalUsedTokens();
			default -> 0L;
		};
	}

	private Long periodReserved(AiGatewayQuotaCounterEntity counter, String period) {
		return switch (period) {
			case AiGatewayConstants.PERIOD_DAILY -> counter.getDailyReservedTokens();
			case AiGatewayConstants.PERIOD_TOTAL -> counter.getTotalReservedTokens();
			default -> 0L;
		};
	}

	private void setPeriodLimit(AiGatewayQuotaCounterEntity counter, String period, Long limit) {
		switch (period) {
			case AiGatewayConstants.PERIOD_DAILY -> counter.setDailyTokenLimit(limit);
			case AiGatewayConstants.PERIOD_TOTAL -> counter.setTotalTokenLimit(limit);
			default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "额度周期不合法");
		}
	}

	private Integer periodCode(String period) {
		try {
			return AiGatewayConstants.periodCode(period);
		}
		catch (IllegalArgumentException exception) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "额度周期不合法");
		}
	}

	private void validatePage(Page<?> page) {
		long current = page.getCurrent();
		long size = page.getSize();
		if (current < 1 || size < 1 || size > MAX_DETAIL_PAGE_SIZE) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "调用明细每页条数必须在 1 到 200 之间");
		}
		long offset;
		try {
			offset = Math.multiplyExact(current - 1L, size);
		}
		catch (ArithmeticException exception) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "分页参数超出支持范围");
		}
		if (offset > MAX_OFFSET) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "调用明细最大 offset 为 10000");
		}
	}

	private void normalizeTime(AiGatewayEventQueryDTO query, long maxDays) {
		LocalDateTime end = Objects.requireNonNullElse(query.getEndTime(), LocalDateTime.now(SHANGHAI));
		LocalDateTime start = Objects.requireNonNullElse(query.getStartTime(), end.minusDays(maxDays));
		if (end.isBefore(start) || start.isBefore(end.minusDays(maxDays))) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "调用明细查询时间范围超过 " + maxDays + " 天");
		}
		query.setStartTime(start);
		query.setEndTime(end);
	}

	private byte[] requestId(String value) {
		if (StrUtil.isBlank(value)) {
			return null;
		}
		try {
			return AiGatewayBinary.uuid(value);
		}
		catch (IllegalArgumentException exception) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "网关调用ID格式不合法");
		}
	}

	private DataScope usernameScope(String column) {
		DataScope scope = DataScope.of();
		scope.setScopeUserName(column);
		return scope;
	}

	private boolean quotaLedger(AiGatewayEventQueryDTO query) {
		return "QUOTA".equals(query.getLedgerType());
	}

	private <T> Page<T> entityPage(Page<?> page) {
		return new Page<>(page.getCurrent(), page.getSize());
	}

	private <T> Page<AiGatewayEventEntity> mapPage(Page<AiGatewayEventEntity> target, Page<T> source,
			Function<T, AiGatewayEventEntity> mapper) {
		target.setTotal(source.getTotal());
		target.setRecords(source.getRecords().stream().map(mapper).toList());
		return target;
	}

	private long value(Long value) {
		return Objects.requireNonNullElse(value, 0L);
	}

	private FrameUser requiredUser() {
		return accessValidator.requireTenantUser();
	}

}
