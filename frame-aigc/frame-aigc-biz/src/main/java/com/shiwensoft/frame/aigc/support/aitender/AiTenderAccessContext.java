package com.shiwensoft.frame.aigc.support.aitender;

import com.shiwensoft.frame.common.security.service.FrameUser;
import com.shiwensoft.frame.common.security.util.SecurityUtils;
import org.springframework.stereotype.Component;

/**
 * AI 投标可信访问上下文。
 */
@Component
public class AiTenderAccessContext {

	/**
	 * 获取当前登录用户详情。
	 * @return 当前登录用户
	 */
	public FrameUser user() {
		return SecurityUtils.getUser();
	}

}
