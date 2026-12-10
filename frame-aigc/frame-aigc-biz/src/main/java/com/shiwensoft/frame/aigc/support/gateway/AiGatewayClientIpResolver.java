package com.shiwensoft.frame.aigc.support.gateway;

import cn.hutool.core.util.StrUtil;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

import java.util.Collections;

/**
 * 从 X-Forwarded-For 或直连地址解析 AI 网关客户端 IP。
 *
 * @author frame
 * @date 2026/08/18
 */
@Component
public class AiGatewayClientIpResolver {

	private static final String X_FORWARDED_FOR = "X-Forwarded-For";

	private static final int MAX_FORWARDED_HOPS = 32;

	/**
	 * 解析客户端 IP。优先取 X-Forwarded-For 最左侧合法 hop，否则使用直连地址。
	 * @param request 当前请求
	 * @return 规范化客户端 IP，无法解析时为 null
	 */
	public String resolve(HttpServletRequest request) {
		String forwardedFor = String.join(StrUtil.COMMA, Collections.list(request.getHeaders(X_FORWARDED_FOR)));
		if (StrUtil.isNotBlank(forwardedFor)) {
			String[] hops = forwardedFor.split(StrUtil.COMMA, -1);
			if (hops.length <= MAX_FORWARDED_HOPS) {
				for (String hop : hops) {
					try {
						return AiGatewayIpRules.normalizeAddress(hop);
					}
					catch (IllegalArgumentException ignored) {
						// 跳过 unknown、端口非法等 hop，继续看后续地址。
					}
				}
			}
		}
		try {
			return AiGatewayIpRules.normalizeAddress(request.getRemoteAddr());
		}
		catch (IllegalArgumentException exception) {
			return null;
		}
	}

}
