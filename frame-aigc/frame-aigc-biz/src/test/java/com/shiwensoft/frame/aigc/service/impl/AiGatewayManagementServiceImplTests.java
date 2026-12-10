package com.shiwensoft.frame.aigc.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.shiwensoft.frame.admin.api.entity.SysUser;
import com.shiwensoft.frame.admin.api.feign.RemoteUserService;
import com.shiwensoft.frame.aigc.constant.AiGatewayConstants;
import com.shiwensoft.frame.aigc.dto.AiGatewayAdjustmentDTO;
import com.shiwensoft.frame.aigc.dto.AiGatewayAccountUpdateDTO;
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
import com.shiwensoft.frame.aigc.support.gateway.AiGatewayBinary;
import com.shiwensoft.frame.aigc.support.proxy.OpenAIProxyAccessValidator;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.security.service.FrameUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link AiGatewayManagementServiceImpl} 管理约束测试。
 *
 * @author frame
 * @date 2026/08/16
 */
@ExtendWith(MockitoExtension.class)
class AiGatewayManagementServiceImplTests {

	@Mock
	private AiGatewayAccountMapper accountMapper;

	@Mock
	private AiGatewayQuotaCounterMapper quotaCounterMapper;

	@Mock
	private AiGatewayCallMapper callMapper;

	@Mock
	private AiGatewayAccountAuditMapper auditMapper;

	@Mock
	private AiGatewayUsageDailyMapper usageDailyMapper;

	@Mock
	private AiGatewayGovernanceService governanceService;

	@Mock
	private RemoteUserService remoteUserService;

	@Mock
	private OpenAIProxyAccessValidator accessValidator;

	@Mock
	private FrameUser operator;

	private AiGatewayManagementServiceImpl service;

	private AiGatewayAccountEntity account;

	private AiGatewayQuotaCounterEntity counter;

	@BeforeEach
	void setUp() {
		service = new AiGatewayManagementServiceImpl(accountMapper, quotaCounterMapper, callMapper, auditMapper,
				usageDailyMapper, governanceService, remoteUserService, accessValidator);
		account = new AiGatewayAccountEntity();
		account.setId(102L);
		account.setAccountType(AiGatewayConstants.ACCOUNT_USER);
		account.setUsername("frame");
		account.setDeptId(3L);
		account.setTenantId(7L);
		counter = new AiGatewayQuotaCounterEntity();
		counter.setAccountId(102L);
		counter.setTenantId(7L);
		counter.setDailyWindowStart(LocalDate.now());
		counter.setDailyUsedTokens(80L);
		counter.setDailyReservedTokens(30L);
		counter.setTotalUsedTokens(80L);
		counter.setTotalReservedTokens(30L);
	}

	private void stubOperator() {
		when(accessValidator.requireTenantUser()).thenReturn(operator);
		when(operator.getTenantId()).thenReturn(7L);
		when(accountMapper.selectOne(any())).thenReturn(account);
		when(quotaCounterMapper.selectByAccountIdForUpdate(7L, 102L)).thenReturn(counter);
	}

	@Test
	void closesUserAccountAndCounterWhilePreservingHistory() {
		stubOperator();
		counter.setDailyReservedTokens(0L);
		counter.setTotalReservedTokens(0L);

		service.closeUserAccount(102L);

		verify(quotaCounterMapper).deleteById(102L);
		verify(accountMapper).deleteById(102L);
		verifyNoInteractions(callMapper, auditMapper, usageDailyMapper, remoteUserService);
	}

	@Test
	void rejectsClosingAccountWithUnsettledCalls() {
		stubOperator();

		assertThatThrownBy(() -> service.closeUserAccount(102L))
			.isInstanceOfSatisfying(ResponseStatusException.class,
					exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
		verify(quotaCounterMapper, never()).deleteById(102L);
		verify(accountMapper, never()).deleteById(102L);
	}

	@Test
	void rejectsFiniteModeBelowUsedAndReservedTokens() {
		stubOperator();
		AiGatewayQuotaModeDTO dto = new AiGatewayQuotaModeDTO();
		dto.setPeriodType(AiGatewayConstants.PERIOD_DAILY);
		dto.setLimited(true);
		dto.setLimitTokens(100L);
		dto.setReason("收紧日额度限制");

		assertThatThrownBy(() -> service.changeQuotaMode(102L, dto))
			.isInstanceOfSatisfying(ResponseStatusException.class, exception -> {
				assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
				assertThat(exception.getReason()).contains("已用量与预占量");
			});
	}

	@Test
	void adjustmentUpdatesCounterAndAppendsAuditRow() {
		stubOperator();
		when(operator.getUsername()).thenReturn("admin");
		counter.setDailyTokenLimit(200L);
		AiGatewayAdjustmentDTO dto = new AiGatewayAdjustmentDTO();
		dto.setPeriodType(AiGatewayConstants.PERIOD_DAILY);
		dto.setAdjustmentTokens(50L);
		dto.setReason("临时增加测试额度");

		AiGatewayAccountEntity result = service.adjust(102L, dto);

		assertThat(result.getDailyTokenLimit()).isEqualTo(250L);
		ArgumentCaptor<AiGatewayAccountAuditEntity> auditCaptor = ArgumentCaptor
			.forClass(AiGatewayAccountAuditEntity.class);
		verify(auditMapper).insert(auditCaptor.capture());
		assertThat(auditCaptor.getValue().getActionType()).isEqualTo(AiGatewayConstants.AUDIT_ADJUST);
		assertThat(auditCaptor.getValue().getAdjustmentTokens()).isEqualTo(50L);
		assertThat(auditCaptor.getValue().getLimitAfter()).isEqualTo(250L);
		assertThat(auditCaptor.getValue().getChangeReason()).isEqualTo("临时增加测试额度");
		verify(quotaCounterMapper).updateById(counter);
	}

	@Test
	void tenantPolicyUpdateNormalizesAndPersistsAllowedIps() {
		account.setAccountType(AiGatewayConstants.ACCOUNT_TENANT);
		when(accessValidator.requireTenantUser()).thenReturn(operator);
		when(operator.getTenantId()).thenReturn(7L);
		when(accountMapper.selectOne(any())).thenReturn(account);
		when(operator.getUsername()).thenReturn("admin");
		AiGatewayAccountUpdateDTO dto = new AiGatewayAccountUpdateDTO();
		dto.setAllowedIps("192.168.1.*, 2001:0db8::1, 192.168.1.*");

		AiGatewayAccountEntity updated = service.updateAccount(102L, dto);

		assertThat(updated.getAllowedIps()).isEqualTo("192.168.1.0/24\n2001:db8::1");
		verify(accountMapper).updateById(account);
	}

	@Test
	void tenantMaskingPolicySavesNormalizesPreservesAndClearsWords() {
		account.setAccountType(AiGatewayConstants.ACCOUNT_TENANT);
		when(accessValidator.requireTenantUser()).thenReturn(operator);
		when(operator.getTenantId()).thenReturn(7L);
		when(accountMapper.selectOne(any())).thenReturn(account);
		when(operator.getUsername()).thenReturn("admin");
		assertThat(account.getGatewayMaskingEnabled()).isFalse();
		assertThat(account.getGatewayMaskingWords()).isEmpty();
		AiGatewayAccountUpdateDTO dto = new AiGatewayAccountUpdateDTO();
		dto.setGatewayMaskingEnabled(true);
		dto.setGatewayMaskingWords(List.of(" 内部项目 ", "内部项目"));

		AiGatewayAccountEntity saved = service.updateAccount(102L, dto);
		assertThat(saved.getGatewayMaskingEnabled()).isTrue();
		assertThat(saved.getGatewayMaskingWords()).containsExactly("内部项目");
		service.updateAccount(102L, new AiGatewayAccountUpdateDTO());
		assertThat(account.getGatewayMaskingEnabled()).isTrue();
		assertThat(account.getGatewayMaskingWords()).containsExactly("内部项目");

		dto.setGatewayMaskingEnabled(false);
		dto.setGatewayMaskingWords(List.of());
		service.updateAccount(102L, dto);
		assertThat(account.getGatewayMaskingEnabled()).isFalse();
		assertThat(account.getGatewayMaskingWords()).isEmpty();
	}

	@Test
	void userAccountCannotOverrideTenantMaskingPolicy() {
		when(accessValidator.requireTenantUser()).thenReturn(operator);
		when(operator.getTenantId()).thenReturn(7L);
		when(accountMapper.selectOne(any())).thenReturn(account);
		AiGatewayAccountUpdateDTO dto = new AiGatewayAccountUpdateDTO();
		dto.setGatewayMaskingEnabled(false);
		dto.setGatewayMaskingWords(List.of());

		assertThatThrownBy(() -> service.updateAccount(102L, dto))
				.isInstanceOf(ResponseStatusException.class).hasMessageContaining("仅租户默认策略支持配置网关脱敏");
		verify(accountMapper, never()).updateById(any(AiGatewayAccountEntity.class));
	}

	@Test
	void tenantPolicyUpdateCanClearAllowedIps() {
		account.setAccountType(AiGatewayConstants.ACCOUNT_TENANT);
		account.setAllowedIps("192.168.1.0/24");
		when(accessValidator.requireTenantUser()).thenReturn(operator);
		when(operator.getTenantId()).thenReturn(7L);
		when(accountMapper.selectOne(any())).thenReturn(account);
		AiGatewayAccountUpdateDTO dto = new AiGatewayAccountUpdateDTO();
		dto.setAllowedIps("  ");

		AiGatewayAccountEntity updated = service.updateAccount(102L, dto);

		assertThat(updated.getAllowedIps()).isEmpty();
		verify(accountMapper).updateById(account);
	}

	@Test
	void userAccountCannotDefineAllowedIps() {
		when(accessValidator.requireTenantUser()).thenReturn(operator);
		when(operator.getTenantId()).thenReturn(7L);
		when(accountMapper.selectOne(any())).thenReturn(account);
		AiGatewayAccountUpdateDTO dto = new AiGatewayAccountUpdateDTO();
		dto.setAllowedIps("192.168.1.1");

		assertThatThrownBy(() -> service.updateAccount(102L, dto))
			.isInstanceOfSatisfying(ResponseStatusException.class, exception -> {
				assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
				assertThat(exception.getReason()).contains("租户默认策略");
			});
	}

	@Test
	void rejectsRemovedWeeklyQuotaPeriod() {
		stubOperator();
		AiGatewayQuotaModeDTO dto = new AiGatewayQuotaModeDTO();
		dto.setPeriodType("WEEKLY");
		dto.setLimited(true);
		dto.setLimitTokens(200L);
		dto.setReason("旧周额度不再支持");

		assertThatThrownBy(() -> service.changeQuotaMode(102L, dto))
			.isInstanceOfSatisfying(ResponseStatusException.class, exception -> {
				assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
				assertThat(exception.getReason()).contains("额度周期不合法");
			});
	}

	@Test
	void eventPageMapsOneCallRowAndSupportsUsernamePrefix() {
		AiGatewayCallEntity call = new AiGatewayCallEntity();
		call.setId(1001L);
		call.setRequestId(AiGatewayBinary.uuid("00000000-0000-0000-0000-000000000001"));
		call.setUsername("frame");
		call.setTenantId(7L);
		call.setDeptId(3L);
		call.setCallStatus(AiGatewayConstants.CALL_STATUS_SUCCESS);
		call.setStreamFlag(0);
		call.setUsageSource(AiGatewayConstants.USAGE_SOURCE_ACTUAL);
		call.setCreateTime(LocalDateTime.now());
		when(callMapper.selectPageByScope(any(), any(), any())).thenAnswer(invocation -> {
			Page<AiGatewayCallEntity> source = invocation.getArgument(0);
			source.setRecords(List.of(call));
			source.setTotal(1);
			return source;
		});
		Page<AiGatewayEventEntity> page = new Page<>(1, 10);
		AiGatewayEventQueryDTO query = new AiGatewayEventQueryDTO();
		query.setUsername("leng");

		Page<AiGatewayEventEntity> result = service.eventPage(page, query);

		assertThat(result.getRecords()).hasSize(1);
		assertThat(result.getRecords().get(0)).satisfies(event -> {
			assertThat(event.getUsername()).isEqualTo("frame");
			assertThat(event.getEventType()).isEqualTo(AiGatewayConstants.EVENT_SETTLE);
		});
		verifyNoInteractions(accountMapper);
	}

	@Test
	void eventPageRejectsOversizedDetailPage() {
		Page<AiGatewayEventEntity> page = new Page<>(1, 201);

		assertThatThrownBy(() -> service.eventPage(page, new AiGatewayEventQueryDTO()))
			.isInstanceOfSatisfying(ResponseStatusException.class, exception -> {
				assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
				assertThat(exception.getReason()).contains("1 到 200");
			});
		verifyNoInteractions(callMapper, auditMapper);
	}

	@Test
	void dailyPageFiltersAndReturnsUsername() {
		AiGatewayUsageDailyEntity daily = new AiGatewayUsageDailyEntity();
		daily.setUsername("frame");
		Page<AiGatewayUsageDailyEntity> page = new Page<>(1, 10);
		page.setRecords(List.of(daily));
		AiGatewayDailyQueryDTO query = new AiGatewayDailyQueryDTO();
		query.setUsername("leng");
		when(usageDailyMapper.selectPageByScope(any(), any(), any())).thenReturn(page);

		Page<AiGatewayUsageDailyEntity> result = service.dailyPage(page, query);

		assertThat(result.getRecords()).extracting(AiGatewayUsageDailyEntity::getUsername).containsExactly("frame");
		verifyNoInteractions(accountMapper);
	}

	@Test
	void dailyPageAcceptsProfileActivityRangeUpTo366Days() {
		Page<AiGatewayUsageDailyEntity> page = new Page<>(1, 200);
		AiGatewayDailyQueryDTO query = new AiGatewayDailyQueryDTO();
		query.setStartDate(LocalDate.of(2025, 8, 17));
		query.setEndDate(LocalDate.of(2026, 8, 17));
		when(usageDailyMapper.selectPageByScope(any(), any(), any())).thenReturn(page);

		assertThat(service.dailyPage(page, query)).isSameAs(page);
	}

	@Test
	void dailyPageRejectsRangesLongerThan366Days() {
		Page<AiGatewayUsageDailyEntity> page = new Page<>(1, 200);
		AiGatewayDailyQueryDTO query = new AiGatewayDailyQueryDTO();
		query.setStartDate(LocalDate.of(2025, 8, 16));
		query.setEndDate(LocalDate.of(2026, 8, 17));

		assertThatThrownBy(() -> service.dailyPage(page, query))
			.isInstanceOfSatisfying(ResponseStatusException.class, exception -> {
				assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
				assertThat(exception.getReason()).contains("1 到 366");
			});
		verifyNoInteractions(usageDailyMapper);
	}

	@Test
	void createUserAccountRejectsBlankUsername() {
		when(accessValidator.requireTenantUser()).thenReturn(operator);
		when(operator.getTenantId()).thenReturn(7L);
		SysUser user = new SysUser();
		user.setUserId(11L);
		user.setTenantId(7L);
		user.setUsername("  ");
		when(remoteUserService.getUserById(List.of(11L))).thenReturn(R.ok(List.of(user)));

		assertThatThrownBy(() -> service.createUserAccount(11L)).isInstanceOfSatisfying(ResponseStatusException.class,
				exception -> {
					assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
					assertThat(exception.getReason()).contains("用户名为空");
				});
		verifyNoInteractions(governanceService);
	}

}
