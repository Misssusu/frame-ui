package com.shiwensoft.frame.aigc.constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 专家目录类型。
 * <p>
 * {@code agent} 为可独立启用的专家；{@code team} 为引用专家的专家团，不复制成员角色配置。
 *
 * @author frame
 * @date 2026-09-11
 */
@Getter
@RequiredArgsConstructor
public enum AiExpertKindEnums {

	/**
	 * 单个专家
	 */
	AGENT("agent", "专家"),

	/**
	 * 专家团，必须指定主专家和至少一个参与成员
	 */
	TEAM("team", "专家团");

	/**
	 * 校验注解可用的类型正则，对应 {@link #AGENT} 与 {@link #TEAM} 的存储值。
	 */
	public static final String REGEXP = "agent|team";

	/**
	 * 持久化编码，写入 {@code ai_expert.kind}
	 */
	private final String type;

	/**
	 * 管理端展示名称
	 */
	private final String desc;

}
