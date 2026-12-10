package com.shiwensoft.frame.aigc.support.aitender;

import com.shiwensoft.frame.common.security.service.FrameUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AiTenderAccessContextTests {

	private final AiTenderAccessContext accessContext = new AiTenderAccessContext();

	@AfterEach
	void clearSecurityContext() {
		SecurityContextHolder.clearContext();
	}

	@Test
	void returnsCurrentUserDetails() {
		FrameUser user = new FrameUser(2L, "admin", List.of(10L, 20L), 30L, List.of(30L), List.of(), null,
				null, null, "管理员", null, 1L, "N/A", true, true, null, true, null, true, List.of());
		var authentication = UsernamePasswordAuthenticationToken.authenticated(user, "N/A", List.of());
		SecurityContextHolder.getContext().setAuthentication(authentication);

		assertThat(accessContext.user()).isSameAs(user);
	}

}
