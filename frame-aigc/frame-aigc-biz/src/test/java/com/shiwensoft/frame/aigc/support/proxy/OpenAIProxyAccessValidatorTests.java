package com.shiwensoft.frame.aigc.support.proxy;

import com.shiwensoft.frame.common.core.constant.SecurityConstants;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import com.shiwensoft.frame.common.security.service.FrameUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.HashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link OpenAIProxyAccessValidator} 访问校验测试。
 *
 * @author frame
 * @date 2026/08/14
 */
class OpenAIProxyAccessValidatorTests {

	private final OpenAIProxyAccessValidator validator = new OpenAIProxyAccessValidator();

	@AfterEach
	void tearDown() {
		SecurityContextHolder.clearContext();
		TenantContextHolder.clear();
	}

	@Test
	void acceptsUserWhoseTenantMatchesRequest() {
		FrameUser user = authenticateUser(7L);
		TenantContextHolder.setTenantId(7L);

		assertThat(validator.requireTenantUser()).isSameAs(user);
	}

	@Test
	void rejectsClientCredentialPrincipal() {
		SecurityContextHolder.getContext().setAuthentication(
				new UsernamePasswordAuthenticationToken("client", "token", List.of()));

		assertThatThrownBy(validator::requireTenantUser)
				.isInstanceOfSatisfying(ResponseStatusException.class,
						exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED));
	}

	@Test
	void rejectsTenantHeaderMismatch() {
		authenticateUser(7L);
		TenantContextHolder.setTenantId(8L);

		assertThatThrownBy(validator::requireTenantUser)
				.isInstanceOfSatisfying(ResponseStatusException.class,
						exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
	}

	@Test
	void rejectsApiKeyPrincipal() {
		FrameUser user = authenticateUser(7L);
		user.getAttributes().put(SecurityConstants.CLIENT_ID, "apikey");
		TenantContextHolder.setTenantId(7L);

		assertThatThrownBy(validator::requireTenantUser)
				.isInstanceOfSatisfying(ResponseStatusException.class,
						exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED));
	}

	private FrameUser authenticateUser(Long tenantId) {
		FrameUser user = mock(FrameUser.class);
		when(user.getTenantId()).thenReturn(tenantId);
		when(user.getAttributes()).thenReturn(new HashMap<>());
		SecurityContextHolder.getContext().setAuthentication(
				new UsernamePasswordAuthenticationToken(user, "token", List.of()));
		return user;
	}

}
