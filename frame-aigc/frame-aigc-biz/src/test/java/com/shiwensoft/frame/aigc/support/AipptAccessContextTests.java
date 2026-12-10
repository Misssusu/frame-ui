package com.shiwensoft.frame.aigc.support;

import com.shiwensoft.frame.aigc.support.aippt.AipptAccessContext;
import com.shiwensoft.frame.common.security.service.FrameUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AipptAccessContextTests {

	private final AipptAccessContext accessContext = new AipptAccessContext();

	@AfterEach
	void clearSecurityContext() {
		SecurityContextHolder.clearContext();
	}

	@Test
	void exposesCurrentUserIdentityAndMainDepartmentForProjectOwnership() {
		FrameUser user = new FrameUser(2L, "admin", List.of(), 20L, List.of(20L), List.of(), null, null, null,
				"管理员", null, 1L, "N/A", true, true, null, true, null, true, List.of());
		var authentication = UsernamePasswordAuthenticationToken.authenticated(user, "N/A", List.of());
		SecurityContextHolder.getContext().setAuthentication(authentication);

		assertThat(accessContext.userId()).isEqualTo(2L);
		assertThat(accessContext.deptId()).isEqualTo(20L);
		assertThat(accessContext.username()).isEqualTo("admin");
	}

}
