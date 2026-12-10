package com.shiwensoft.frame.aigc.config.properties;

/**
 * 场景对应的 Agent 原生会话访问策略。
 * <p>
 * PIGX 不维护独立工具权限策略，安全边界由 ACP Agent 的会话模式或权限配置项决定。
 */
public enum AgentAccessMode {

	/** 映射为 Agent 默认/受限访问策略。 */
	DEFAULT,

	/** 映射为 Agent 完整访问策略（如 full-access / bypassPermissions / danger-full-access）。 */
	FULL_ACCESS

}
