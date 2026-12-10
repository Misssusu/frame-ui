package com.shiwensoft.frame.aigc.support.a2a;

import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;

/**
 * A2A 事件的厂商无关表示。
 *
 * @param type 事件类型
 * @param content 文本内容
 * @param toolCallId A2A 工具调用 ID
 * @param toolName 工具名称
 * @param agentInfo Agent 执行信息
 */
public record AgentExecutionEvent(AgentEventType type, String content, String toolCallId, String toolName,
		AiMessageResultDTO.AgentInfo agentInfo) {

	public static AgentExecutionEvent of(AgentEventType type, String content) {
		return new AgentExecutionEvent(type, content, null, null, null);
	}

	public static AgentExecutionEvent tool(AgentEventType type, String id, String name, String content) {
		return new AgentExecutionEvent(type, content, id, name, null);
	}

	public static AgentExecutionEvent terminal(AgentEventType type, AiMessageResultDTO.AgentInfo info) {
		return new AgentExecutionEvent(type, null, null, null, info);
	}
}
