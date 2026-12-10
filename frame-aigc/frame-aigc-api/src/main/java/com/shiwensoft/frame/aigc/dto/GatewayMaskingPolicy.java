package com.shiwensoft.frame.aigc.dto;

import cn.hutool.core.util.StrUtil;

import java.util.List;
import java.util.Objects;

/**
 * 网关在可信请求线程取得的租户脱敏快照；与聊天风控、用户账户覆盖和白名单无关。
 * @param tenantId 已校验的租户 ID，不能为 null
 * @param accountId 租户策略账户 ID，不能为 null，用于审计定位
 * @param enabled 租户是否开启网关脱敏
 * @param words 自定义词表，空列表表示只使用内置规则，不得包含空词
 */
public record GatewayMaskingPolicy(Long tenantId, Long accountId, boolean enabled, List<String> words) {

	/**
	 * 校验并复制词表，避免异步请求期间被可变配置修改；异常不包含词值。
	 * @throws NullPointerException 租户、账户或词表为 null
	 * @throws IllegalArgumentException 词数或词长超限，或者包含空词
	 */
	public GatewayMaskingPolicy {
		Objects.requireNonNull(tenantId);
		Objects.requireNonNull(accountId);
		Objects.requireNonNull(words);
		if (words.size() > 200 || words.stream().anyMatch(word -> StrUtil.isBlank(word) || word.length() > 256)) {
			throw new IllegalArgumentException("网关脱敏策略不可用");
		}
		words = List.copyOf(words);
	}

	/**
	 * 返回不含词表的审计摘要。
	 * @return 仅含租户、账户和启用状态的摘要
	 */
	@Override
	public String toString() {
		return "GatewayMaskingPolicy[tenantId=" + tenantId + ", accountId=" + accountId + ", enabled=" + enabled + "]";
	}

}
