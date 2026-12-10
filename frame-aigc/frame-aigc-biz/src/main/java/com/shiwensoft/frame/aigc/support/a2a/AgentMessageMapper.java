package com.shiwensoft.frame.aigc.support.a2a;

import com.shiwensoft.frame.aigc.dto.AiMessageResultDTO;
import org.springframework.stereotype.Component;

/** 将统一 Agent 事件映射为现有聊天/SSE DTO；只搬运字段，不改写事件内容，脱敏由事件产生方负责。 */
@Component
public class AgentMessageMapper {

	/**
	 * 把一个 Agent 事件转换为一条聊天流消息。
	 * <p>
	 * MESSAGE、THOUGHT 分别写入正文和思考内容；STATUS 写入阶段；MODEL_RETRY 同时写入阶段和工具轨迹；
	 * 计划、工具、权限和用量写入工具信息；QUESTION 解析为交互问题；COMPLETED 带上终态；ERROR 写入错误。
	 * @param event 统一 Agent 事件，不可为 null
	 * @return 只填充对应字段的 DTO
	 * @throws cn.hutool.json.JSONException QUESTION 事件内容不是合法 JSON
	 */
	public AiMessageResultDTO toDto(AgentExecutionEvent event) {
		AiMessageResultDTO dto = new AiMessageResultDTO();
		switch (event.type()) {
			case MESSAGE -> dto.setMessage(event.content());
			case THOUGHT -> dto.setReasoningContent(event.content());
			case STATUS -> {
				AiMessageResultDTO.AgentInfo info = new AiMessageResultDTO.AgentInfo();
				info.setPhase(event.content());
				dto.setAgentInfo(info);
			}
			case MODEL_RETRY -> {
				// 阶段提示只在尚无正文和工具时显示；同时写入工具轨迹，回合中途重试也能看到。
				AiMessageResultDTO.AgentInfo info = new AiMessageResultDTO.AgentInfo();
				info.setPhase("MODEL_RETRYING");
				dto.setAgentInfo(info);
				AiMessageResultDTO.ToolInfo toolInfo = new AiMessageResultDTO.ToolInfo();
				toolInfo.setName(event.type().name());
				toolInfo.setParams(event.content());
				dto.setToolInfo(toolInfo);
			}
			case PLAN, TOOL_CALL, TOOL_UPDATE, PERMISSION, USAGE -> {
				AiMessageResultDTO.ToolInfo toolInfo = new AiMessageResultDTO.ToolInfo();
				toolInfo.setName(event.toolName() == null ? event.type().name() : event.toolName());
				toolInfo.setParams(event.content());
				dto.setToolInfo(toolInfo);
			}
			case QUESTION -> dto.setQuestionInfo(cn.hutool.json.JSONUtil.toBean(event.content(), AiMessageResultDTO.QuestionInfo.class));
			case COMPLETED -> {
				dto.setFinish(true);
				dto.setAgentInfo(event.agentInfo());
			}
			case ERROR -> {
				AiMessageResultDTO.AgentInfo info = new AiMessageResultDTO.AgentInfo();
				info.setError(event.content());
				dto.setAgentInfo(info);
			}
		}
		return dto;
	}
}
