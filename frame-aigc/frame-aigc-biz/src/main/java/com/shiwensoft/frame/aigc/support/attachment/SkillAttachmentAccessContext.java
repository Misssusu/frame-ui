package com.shiwensoft.frame.aigc.support.attachment;

import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import com.shiwensoft.frame.common.security.service.FrameUser;
import com.shiwensoft.frame.common.security.util.SecurityUtils;
import org.springframework.stereotype.Component;

/**
 * 提供 Skills 会话附件授权所需的当前租户和登录用户信息。
 */
@Component
public class SkillAttachmentAccessContext {

	/**
	 * 获取当前请求租户。
	 *
	 * @return 当前租户 ID；无租户上下文时返回 {@code null}
	 */
	public Long tenantId() {
		return TenantContextHolder.getTenantId();
	}

	/**
	 * 获取当前登录用户名。
	 *
	 * @return 当前用户名；匿名请求返回 {@code null}
	 */
	public String username() {
		FrameUser user = SecurityUtils.getUser();
		return user == null ? null : user.getUsername();
	}

}
