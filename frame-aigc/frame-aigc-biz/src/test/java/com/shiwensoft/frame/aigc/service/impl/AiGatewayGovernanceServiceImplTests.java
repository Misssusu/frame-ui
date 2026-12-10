package com.shiwensoft.frame.aigc.service.impl;

import com.shiwensoft.frame.aigc.constant.AiGatewayConstants;
import com.shiwensoft.frame.aigc.dto.GatewayMaskingPolicy;
import com.shiwensoft.frame.aigc.entity.AiGatewayAccountAuditEntity;
import com.shiwensoft.frame.aigc.entity.AiGatewayAccountEntity;
import com.shiwensoft.frame.aigc.entity.AiGatewayCallEntity;
import com.shiwensoft.frame.aigc.entity.AiGatewayQuotaCounterEntity;
import com.shiwensoft.frame.aigc.mapper.AiGatewayAccountAuditMapper;
import com.shiwensoft.frame.aigc.mapper.AiGatewayAccountMapper;
import com.shiwensoft.frame.aigc.mapper.AiGatewayCallMapper;
import com.shiwensoft.frame.aigc.mapper.AiGatewayQuotaCounterMapper;
import com.shiwensoft.frame.aigc.service.AiGatewayGovernanceService.CallContext;
import com.shiwensoft.frame.aigc.service.AiGatewayGovernanceService.Completion;
import com.shiwensoft.frame.aigc.service.AiGatewayGovernanceService.PreparedAccounts;
import com.shiwensoft.frame.aigc.service.AiGatewayGovernanceService.RequestMetadata;
import com.shiwensoft.frame.aigc.service.AiGatewayGovernanceService.Reservation;
import com.shiwensoft.frame.aigc.service.AiGatewayGovernanceService.TokenUsage;
import com.shiwensoft.frame.aigc.support.gateway.AiGatewayException;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.security.service.FrameUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link AiGatewayGovernanceServiceImpl} 额度事务测试。
 *
 * @author frame
 * @date 2026/08/16
 */
@ExtendWith(MockitoExtension.class)
class AiGatewayGovernanceServiceImplTests {

	@Mock
	private AiGatewayAccountMapper accountMapper;

	@Mock
	private AiGatewayQuotaCounterMapper quotaCounterMapper;

	@Mock
	private AiGatewayCallMapper callMapper;

	@Mock
	private AiGatewayAccountAuditMapper auditMapper;

	@Mock
	private ApplicationEventPublisher eventPublisher;

	private AiGatewayGovernanceServiceImpl service;

	private AiGatewayAccountEntity tenant;

	private AiGatewayAccountEntity user;

	private AiGatewayQuotaCounterEntity tenantCounter;

	private AiGatewayQuotaCounterEntity userCounter;

	private AiGatewayCallEntity insertedCall;

	private PreparedAccounts accounts;

	@BeforeEach
	void setUp() {
		service = new AiGatewayGovernanceServiceImpl(accountMapper, quotaCounterMapper, callMapper, auditMapper,
				eventPublisher);
		tenant = account(101L, AiGatewayConstants.ACCOUNT_TENANT, AiGatewayConstants.TENANT_POLICY_USERNAME);
		user = account(102L, AiGatewayConstants.ACCOUNT_USER, "tester");
		tenantCounter = counter(tenant.getId());
		userCounter = counter(user.getId());
		accounts = new PreparedAccounts(7L, "tester", 3L, tenant.getId(), user.getId(), true, true, null, null, null,
				null, new GatewayMaskingPolicy(7L, tenant.getId(), false, java.util.List.of()));
		org.mockito.Mockito.lenient().doAnswer(invocation -> {
			insertedCall = invocation.getArgument(0);
			insertedCall.setId(1001L);
			return 1;
		}).when(callMapper).insert(any(AiGatewayCallEntity.class));
	}

	@Test
	void rejectsUnopenedAccountWithoutCreatingIt() {
		FrameUser currentUser = org.mockito.Mockito.mock(FrameUser.class);
		when(currentUser.getTenantId()).thenReturn(7L);
		when(currentUser.getUsername()).thenReturn("tester");
		when(accountMapper.selectOne(any())).thenReturn(null);

		assertThatThrownBy(() -> service.prepare(currentUser)).isInstanceOfSatisfying(AiGatewayException.class,
				exception -> assertThat(exception.getCode()).isEqualTo("gateway_account_not_opened"));

		verify(accountMapper, never()).insert(any(AiGatewayAccountEntity.class));
	}

	@Test
	void prepareRejectsBlankUsernameWithoutLookingUpAccount() {
		FrameUser currentUser = org.mockito.Mockito.mock(FrameUser.class);
		when(currentUser.getUsername()).thenReturn("  ");

		assertThatThrownBy(() -> service.prepare(currentUser)).isInstanceOfSatisfying(AiGatewayException.class,
				exception -> assertThat(exception.getCode()).isEqualTo("gateway_account_not_opened"));

		verify(accountMapper, never()).selectOne(any());
	}

	@Test
	void prepareCarriesTenantIpRulesWithoutAddingUserOverrides() {
		FrameUser currentUser = org.mockito.Mockito.mock(FrameUser.class);
		tenant.setAllowedIps("192.168.1.0/24");
		tenant.setGatewayMaskingEnabled(true);
		tenant.setGatewayMaskingWords(java.util.List.of("内部项目"));
		user.setGatewayMaskingEnabled(false);
		user.setGatewayMaskingWords(java.util.List.of("用户不能覆盖"));
		when(currentUser.getTenantId()).thenReturn(7L);
		when(currentUser.getUsername()).thenReturn("tester");
		when(currentUser.getDeptId()).thenReturn(3L);
		when(accountMapper.selectOne(any())).thenReturn(tenant, user);

		PreparedAccounts prepared = service.prepare(currentUser);

		assertThat(prepared.tenantAllowedIps()).isEqualTo("192.168.1.0/24");
		assertThat(prepared.maskingPolicy()).isEqualTo(new GatewayMaskingPolicy(7L, tenant.getId(), true, java.util.List.of("内部项目")));
		assertThatThrownBy(() -> prepared.maskingPolicy().words().add("变更")).isInstanceOf(UnsupportedOperationException.class);
	}

	@Test
	void openUserAccountRejectsBlankUsername() {
		assertThatThrownBy(() -> service.openUserAccount(7L, " ", 3L, "admin"))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("用户名不能为空");

		verify(accountMapper, never()).insert(any(AiGatewayAccountEntity.class));
	}

	@Test
	void rejectsReservationWhenTenantDailyQuotaIsInsufficient() {
		stubLockedCounters();
		tenantCounter.setDailyTokenLimit(100L);
		tenantCounter.setDailyUsedTokens(90L);
		tenantCounter.setDailyReservedTokens(5L);

		assertThatThrownBy(() -> service.reserve(accounts, call("00000000-0000-0000-0000-000000000001", 10L)))
			.isInstanceOfSatisfying(AiGatewayException.class,
					exception -> assertThat(exception.getCode()).isEqualTo("quota_daily_exceeded"));

		assertThat(insertedCall.getCallStatus()).isEqualTo(AiGatewayConstants.CALL_STATUS_REJECTED);
		assertThat(insertedCall.getErrorCode()).isEqualTo("quota_daily_exceeded");
		assertThat(tenantCounter.getDailyReservedTokens()).isEqualTo(5L);
		assertThat(userCounter.getDailyReservedTokens()).isZero();
	}

	@Test
	void reservesThenSettlesOneCallAgainstTenantAndUserCounters() {
		stubLockedCounters();
		Reservation reservation = service.reserve(accounts, call("00000000-0000-0000-0000-000000000002", 100L));

		assertThat(tenantCounter.getTotalReservedTokens()).isEqualTo(100L);
		assertThat(userCounter.getTotalReservedTokens()).isEqualTo(100L);
		when(callMapper.selectByIdForUpdate(7L, reservation.callId())).thenReturn(insertedCall);
		service.settle(reservation, completion(20L));

		assertThat(tenantCounter.getTotalReservedTokens()).isZero();
		assertThat(userCounter.getTotalReservedTokens()).isZero();
		assertThat(tenantCounter.getTotalUsedTokens()).isEqualTo(20L);
		assertThat(userCounter.getTotalUsedTokens()).isEqualTo(20L);
		assertThat(insertedCall.getCallStatus()).isEqualTo(AiGatewayConstants.CALL_STATUS_SUCCESS);
		assertThat(insertedCall.getTotalTokens()).isEqualTo(20L);
		verify(callMapper).updateById(insertedCall);
	}

	@Test
	void releaseRestoresBothReservationsWithoutChargingUsage() {
		stubLockedCounters();
		Reservation reservation = service.reserve(accounts, call("00000000-0000-0000-0000-000000000003", 100L));
		when(callMapper.selectByIdForUpdate(7L, reservation.callId())).thenReturn(insertedCall);

		service.release(reservation,
				new Completion(AiGatewayConstants.CALL_CANCELLED, 499, "api_error", "cancelled", null, 1L, null));

		assertThat(tenantCounter.getTotalReservedTokens()).isZero();
		assertThat(userCounter.getTotalReservedTokens()).isZero();
		assertThat(tenantCounter.getTotalUsedTokens()).isZero();
		assertThat(userCounter.getTotalUsedTokens()).isZero();
		assertThat(insertedCall.getCallStatus()).isEqualTo(AiGatewayConstants.CALL_STATUS_CANCELLED);
	}

	@Test
	void appendsAlertToAuditTableWithoutAddingAnotherCallRow() {
		stubLockedCounters();
		userCounter.setDailyTokenLimit(100L);
		Reservation reservation = service.reserve(accounts, call("00000000-0000-0000-0000-000000000004", 90L));
		when(callMapper.selectByIdForUpdate(7L, reservation.callId())).thenReturn(insertedCall);

		service.settle(reservation, completion(85L));

		ArgumentCaptor<AiGatewayAccountAuditEntity> auditCaptor = ArgumentCaptor
			.forClass(AiGatewayAccountAuditEntity.class);
		verify(auditMapper).insert(auditCaptor.capture());
		assertThat(auditCaptor.getValue()).satisfies(alert -> {
			assertThat(alert.getTargetAccountId()).isEqualTo(user.getId());
			assertThat(alert.getPeriodType()).isEqualTo(AiGatewayConstants.PERIOD_CODE_DAILY);
			assertThat(alert.getAlertThreshold()).isEqualTo(80);
		});
		assertThat(userCounter.getDailyAlertLevel()).isEqualTo(80);
		verify(callMapper).updateById(insertedCall);
	}

	private void stubLockedCounters() {
		when(quotaCounterMapper.selectByAccountIdForUpdate(eq(7L), eq(tenant.getId()))).thenReturn(tenantCounter);
		when(quotaCounterMapper.selectByAccountIdForUpdate(eq(7L), eq(user.getId()))).thenReturn(userCounter);
	}

	private AiGatewayAccountEntity account(Long id, String type, String username) {
		AiGatewayAccountEntity account = new AiGatewayAccountEntity();
		account.setId(id);
		account.setAccountType(type);
		account.setUsername(username);
		account.setDeptId(AiGatewayConstants.ACCOUNT_TENANT.equals(type) ? 0L : 3L);
		account.setStatus(YesNoEnum.YES.getCode());
		account.setTenantId(7L);
		return account;
	}

	private AiGatewayQuotaCounterEntity counter(Long accountId) {
		AiGatewayQuotaCounterEntity counter = new AiGatewayQuotaCounterEntity();
		counter.setAccountId(accountId);
		counter.setTenantId(7L);
		counter.setDailyWindowStart(LocalDate.now());
		counter.setDailyUsedTokens(0L);
		counter.setDailyReservedTokens(0L);
		counter.setDailyAlertLevel(0);
		counter.setTotalUsedTokens(0L);
		counter.setTotalReservedTokens(0L);
		counter.setTotalAlertLevel(0);
		return counter;
	}

	private CallContext call(String requestId, long reservedTokens) {
		return new CallContext(requestId, 1L, 10L, "阿里百炼", "qwen-plus", false, 10L, reservedTokens,
				"qwen-char-upper-bound", "1", new RequestMetadata("127.0.0.1", "test"));
	}

	private Completion completion(long totalTokens) {
		return new Completion(AiGatewayConstants.CALL_SUCCESS, 200, null, null, "upstream-request", 10L,
				new TokenUsage(10L, totalTokens - 10L, totalTokens, null, null, AiGatewayConstants.USAGE_ACTUAL));
	}

}
