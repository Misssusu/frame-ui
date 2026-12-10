package com.shiwensoft.frame.aigc.support.a2a;

import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.constant.PromptCodeConstants;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;

/** 渲染超级 Agent 指令，将用户输入作为待执行任务。 */
@Component
@RequiredArgsConstructor
class ScenarioInstructionRenderer {

	private final PromptBuilder promptBuilder;

	String render(AgentExecutionRequest request) {
		return promptBuilder.doRender(PromptCodeConstants.AGENT_SCENARIO_INSTRUCTION,
				Map.of("scenarioInstruction", StrUtil.nullToEmpty(request.getScenarioInstruction()),
						"userPrompt", StrUtil.nullToEmpty(request.getUserPrompt())));
	}
}
