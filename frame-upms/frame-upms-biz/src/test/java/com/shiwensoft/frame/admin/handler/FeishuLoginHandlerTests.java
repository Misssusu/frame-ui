package com.shiwensoft.frame.admin.handler;

import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.shiwensoft.frame.admin.api.dto.UserDTO;
import com.shiwensoft.frame.admin.api.dto.UserInfo;
import com.shiwensoft.frame.admin.api.entity.SysSocialDetails;
import com.shiwensoft.frame.admin.mapper.SysSocialDetailsMapper;
import com.shiwensoft.frame.admin.mapper.SysUserSocialMapper;
import com.shiwensoft.frame.admin.service.SysUserService;
import com.shiwensoft.frame.common.core.util.R;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class FeishuLoginHandlerTests {

	private final SysSocialDetailsMapper configMapper = mock(SysSocialDetailsMapper.class);

	private final SysUserService users = mock(SysUserService.class);

	private final SysUserSocialMapper bindings = mock(SysUserSocialMapper.class);

	private FeishuLoginHandler handler() {
		SysSocialDetails config = new SysSocialDetails();
		config.setAppId("cli_test");
		config.setAppSecret("test-secret");
		config.setRedirectUrl("https://example.com/#/authredirect");
		when(configMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(config);
		return spy(new FeishuLoginHandler(users, configMapper, bindings));
	}

	@Test
	void exchangesCodeAndLooksUpBoundFeishuIdentity() {
		FeishuLoginHandler handler = handler();
		UserInfo expected = new UserInfo();
		when(users.getUserInfo(any(UserDTO.class))).thenReturn(R.ok(expected));
		doAnswer(invocation -> {
			HttpRequest request = invocation.getArgument(0);
			if (request.getUrl().equals("https://accounts.feishu.cn/oauth/v3/token")) {
				assertThat(request.form()).containsEntry("grant_type", "authorization_code")
					.containsEntry("client_id", "cli_test")
					.containsEntry("client_secret", "test-secret")
					.containsEntry("code", "test-code")
					.containsEntry("redirect_uri", "https://example.com/#/authredirect");
				return JSONUtil.parseObj("{\"code\":0,\"access_token\":\"test-token\"}");
			}
			assertThat(request.getUrl()).isEqualTo("https://open.feishu.cn/open-apis/authen/v1/user_info");
			assertThat(request.header("Authorization")).isEqualTo("Bearer test-token");
			return JSONUtil.parseObj("{\"code\":0,\"data\":{\"open_id\":\"ou_test\"}}");
		}).when(handler).request(any(HttpRequest.class));
		assertThat(handler.handle("test-code")).isSameAs(expected);
		verify(handler, times(2)).request(any(HttpRequest.class));
		ArgumentCaptor<UserDTO> query = ArgumentCaptor.forClass(UserDTO.class);
		verify(users).getUserInfo(query.capture());
		assertThat(query.getValue().getFeishuOpenid()).isEqualTo("ou_test");
	}

	@Test
	void rejectedAuthorizationCannotQueryOrBindUser() {
		FeishuLoginHandler handler = handler();
		HttpRequest request = mock(HttpRequest.class, RETURNS_SELF);
		HttpResponse response = mock(HttpResponse.class);
		when(request.execute()).thenReturn(response);
		when(response.isOk()).thenReturn(true);
		when(response.body()).thenReturn("{\"code\":20004}");
		FeishuLoginHandler transport = new FeishuLoginHandler(users, configMapper, bindings);
		doAnswer(invocation -> transport.request(request)).when(handler).request(any(HttpRequest.class));
		assertThatThrownBy(() -> handler.handle("expired-code")).isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("20004");
		verifyNoInteractions(users, bindings);
		verify(response).close();
	}

}
