package com.shiwensoft.frame.aigc.service;

import com.shiwensoft.frame.aigc.support.chatrisk.ChatRiskConfigService;

import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.admin.api.entity.SysUser;
import com.shiwensoft.frame.admin.api.feign.RemoteUserService;
import com.shiwensoft.frame.aigc.dto.*;
import com.shiwensoft.frame.aigc.entity.AiChatRiskConfigEntity;
import com.shiwensoft.frame.aigc.mapper.AiChatRiskConfigMapper;
import com.shiwensoft.frame.aigc.support.visibility.VisibilitySubjectResolver;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import com.shiwensoft.frame.common.security.service.FrameUser;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ChatRiskConfigServiceTests {

	private final AiChatRiskConfigMapper mapper = mock(AiChatRiskConfigMapper.class);
	private final RemoteUserService users = mock(RemoteUserService.class);
	private final VisibilitySubjectResolver subjects = mock(VisibilitySubjectResolver.class);
	private final Map<Long, AiChatRiskConfigEntity> rows = new HashMap<>();
	private ValidatorFactory factory;
	private ChatRiskConfigService service;
	private final VisibilitySubject subject = new VisibilitySubject(10L, List.of(20L), List.of(30L), List.of(40L));

	@BeforeEach
	void setup() {
		factory = Validation.buildDefaultValidatorFactory();
		service = new ChatRiskConfigService(mapper, subjects, users, factory.getValidator());
		when(mapper.find(anyLong())).thenAnswer(call -> rows.get(call.<Long>getArgument(0)));
		when(mapper.create(anyLong(), anyString(), anyString())).thenAnswer(call -> {
			Long tenant = call.getArgument(0);
			if (rows.containsKey(tenant)) throw new DuplicateKeyException("existing tenant config");
			var row = new AiChatRiskConfigEntity();
			row.setTenantId(tenant);
			row.setConfigJson(call.getArgument(1));
			row.setVersion(1);
			rows.put(tenant, row);
			return 1;
		});
		when(mapper.update(anyLong(), anyInt(), anyString(), anyString())).thenAnswer(call -> {
			var row = rows.get(call.<Long>getArgument(0));
			if (row == null || !row.getVersion().equals(call.getArgument(1))) return 0;
			row.setConfigJson(call.getArgument(2));
			row.setVersion(row.getVersion() + 1);
			return 1;
		});
		when(subjects.current()).thenReturn(subject);
		when(subjects.forUser(10L)).thenReturn(subject);
		var user = new SysUser();
		user.setUserId(10L);
		user.setUsername("demo");
		user.setTenantId(1L);
		when(users.getUserById(List.of(10L))).thenReturn(R.ok(List.of(user)));
		login(1L);
	}

	@AfterEach
	void cleanup() {
		SecurityContextHolder.clearContext();
		TenantContextHolder.clear();
		factory.close();
	}

	@Test
	void savedTenantConfigMatchesAllFourSubjectsAndDrivesPreview() {
		ChatRiskConfigDTO config = service.current();
		assertThat(config.getVersion()).isZero();
		assertThat(config.getEnabled()).isFalse();
		assertThat(config.getNoLimitUsernames()).isEmpty();
		assertThat(config.getTimes()).isNull();
		assertThat(config.getErrorMsg()).isNull();
		assertThat(config.getSensitiveMsg()).isNull();
		config.setEnabled(true);
		config.setErrorMsg("请求次数超限");
		config.setSensitiveWord(true);
		config.setSensitiveMsg("敏感词提示");
		config.setTimes(3);
		config = service.save(config);
		for (var entry : Map.of("user", 10L, "dept", 20L, "post", 30L, "role", 40L).entrySet()) {
			config.setWhitelist(List.of(entry(entry.getKey(), entry.getValue())));
			config = service.save(config);
			assertThat(service.isWhitelisted(service.current(), new ChatMessageContext())).isTrue();
			var request = preview(service.current());
			var result = service.preview(request);
			assertThat(result.allowed()).isTrue();
			assertThat(result.path()).containsExactly("request", "whitelist", "allow");
			assertThat(result.reason()).contains("测试对象");
		}
		// 新服务实例读取相同持久化配置，不依赖进程内缓存。
		var restarted = new ChatRiskConfigService(mapper, subjects, users, factory.getValidator());
		assertThat(restarted.current().getTimes()).isEqualTo(3);
		assertThat(restarted.current().getEnabled()).isTrue();
		login(2L);
		assertThat(service.current().getVersion()).isZero();
		assertThat(service.current().getTimes()).isNull();
		assertThat(service.current().getWhitelist()).isEmpty();
		assertThat(rows).containsOnlyKeys(1L);
	}

	@Test
	void staleOrCrossTenantWritesFailAndUnmatchedRequestsStillRunRiskChecks() {
		var original = service.current();
		original.setEnabled(true);
		original.setTimes(20);
		original.setErrorMsg("请求次数超限");
		original.setSensitiveWord(true);
		original.setSensitiveMsg("敏感词提示");
		var config = service.save(original);
		assertThatThrownBy(() -> service.save(original)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("409");
		var stale = JSONUtil.toBean(JSONUtil.toJsonStr(config), ChatRiskConfigDTO.class);
		config = service.save(config);
		assertThatThrownBy(() -> service.save(stale)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("409");
		// 仅属于子部门 20 的用户不会命中父部门 2；同数值但不同类型也不能匹配。
		config.setWhitelist(List.of(entry("dept", 2L), entry("role", 10L)));
		assertThat(service.isWhitelisted(config, new ChatMessageContext())).isFalse();
		var request = preview(config);
		assertThat(service.preview(request).path()).containsExactly("request", "whitelist", "sensitive");
		request.setSensitiveHit(false);
		assertThat(service.preview(request).path()).containsExactly("request", "whitelist", "sensitive", "source", "user");
		request.setSource("external");
		assertThat(service.preview(request).path()).containsExactly("request", "whitelist", "sensitive", "source", "ip");
		request.setCount(config.getTimes());
		assertThat(service.preview(request).allowed()).isTrue();
		config.setWhitelist(List.of(entry("user", 10L)));
		SecurityContextHolder.clearContext();
		assertThat(service.isWhitelisted(config, new ChatMessageContext())).isFalse();
		login(2L);
		assertThatThrownBy(() -> service.save(stale)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("租户已切换");
		assertThatThrownBy(() -> service.preview(request)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("租户已切换");
		assertThat(rows).containsOnlyKeys(1L);
	}

	@Test
	void disabledConfigCanBeSavedWithoutRulesButEnablingRequiresThem() {
		var config = service.save(service.current());
		assertThat(service.current().getTimes()).isNull();
		assertThat(service.preview(preview(service.current())).allowed()).isTrue();
		config.setEnabled(true);
		var missingRules = config;
		assertThatThrownBy(() -> service.save(missingRules)).isInstanceOf(jakarta.validation.ConstraintViolationException.class);
		config.setTimes(20);
		config.setErrorMsg("请求次数超限");
		config = service.save(config);
		assertThat(config.getSensitiveMsg()).isNull();
		config.setSensitiveWord(true);
		var incomplete = config;
		assertThatThrownBy(() -> service.save(incomplete)).isInstanceOf(jakarta.validation.ConstraintViolationException.class);
	}

	private ChatRiskConfigDTO.WhitelistEntry entry(String type, Long id) {
		var entry = new ChatRiskConfigDTO.WhitelistEntry();
		entry.setType(type);
		entry.setId(id);
		entry.setName("测试对象");
		return entry;
	}

	private ChatRiskPreviewDTO preview(ChatRiskConfigDTO config) {
		var request = new ChatRiskPreviewDTO();
		request.setConfig(config);
		request.setSource("internal");
		request.setUserId(10L);
		request.setCount(99);
		request.setSensitiveHit(true);
		return request;
	}

	private void login(Long tenantId) {
		var user = mock(FrameUser.class);
		when(user.getId()).thenReturn(10L);
		when(user.getTenantId()).thenReturn(tenantId);
		when(user.getUsername()).thenReturn("demo");
		SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(user, null, "ROLE_40"));
		TenantContextHolder.setTenantId(tenantId);
	}

}
