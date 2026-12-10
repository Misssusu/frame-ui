package com.shiwensoft.frame.aigc.support.a2a;

/** 业务层可消费的 Agent 统一事件类型。 */
public enum AgentEventType {

	MESSAGE, THOUGHT, STATUS, PLAN, TOOL_CALL, TOOL_UPDATE, PERMISSION, QUESTION, USAGE, COMPLETED, ERROR,

	/** 模型调用失败后 OpenCode 正在退避重试，内容为打码后的错误摘要。 */
	MODEL_RETRY
}
