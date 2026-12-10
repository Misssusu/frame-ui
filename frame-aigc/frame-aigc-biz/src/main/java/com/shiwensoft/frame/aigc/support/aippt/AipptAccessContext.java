package com.shiwensoft.frame.aigc.support.aippt;

import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import com.shiwensoft.frame.common.security.util.SecurityUtils;
import org.springframework.stereotype.Component;

/**
 * AI 演示文稿可信访问上下文。
 */
@Component
public class AipptAccessContext {

	public Long tenantId() {
		return TenantContextHolder.getTenantId();
	}

	public Long userId() {
		return SecurityUtils.getUser().getId();
	}

	public Long deptId() {
		return SecurityUtils.getUser().getDeptId();
	}

	public String username() {
		return SecurityUtils.getUser().getUsername();
	}

}
