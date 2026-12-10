package com.shiwensoft.frame.aigc.support.proxy;

import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import com.shiwensoft.frame.common.core.constant.SecurityConstants;
import com.shiwensoft.frame.common.security.service.FrameUser;
import com.shiwensoft.frame.common.security.util.SecurityUtils;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.Objects;

/**
 * OpenAI 代理与运行时模型目录的用户、租户访问校验。
 *
 * @author frame
 * @date 2026/08/14
 */
@Component
public class OpenAIProxyAccessValidator {

	/**
	 * 要求当前认证主体为真实 PIGX 用户，且请求租户与用户租户一致。
	 * @return 当前用户
	 */
	public FrameUser requireTenantUser() {
		FrameUser user = SecurityUtils.getUser();
		if (Objects.isNull(user)) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "需要用户登录");
		}
		if ("apikey".equals(user.getAttributes().get(SecurityConstants.CLIENT_ID))) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "模型网关不接受 API Key");
		}
		Long requestTenantId = TenantContextHolder.getTenantId();
		if (Objects.isNull(requestTenantId) || !Objects.equals(user.getTenantId(), requestTenantId)) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "租户与登录用户不匹配");
		}
		return user;
	}

}
