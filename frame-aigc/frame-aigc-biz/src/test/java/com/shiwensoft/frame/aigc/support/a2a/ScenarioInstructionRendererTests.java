package com.shiwensoft.frame.aigc.support.a2a;

import com.shiwensoft.frame.aigc.constant.PromptCodeConstants;
import com.shiwensoft.frame.aigc.constant.TemplateTypeEnum;
import com.shiwensoft.frame.aigc.entity.AiPromptTemplateEntity;
import com.shiwensoft.frame.aigc.service.AiPromptTemplateService;
import com.shiwensoft.frame.aigc.support.aippt.AipptPromptContract;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ScenarioInstructionRendererTests {

	private final AiPromptTemplateService service = mock(AiPromptTemplateService.class);

	private final ScenarioInstructionRenderer renderer = new ScenarioInstructionRenderer(
			new PromptBuilder(service, new AipptPromptContract()));

	@Test
	void superAgentRendersDatabaseTemplateWithUserTask() {
		AiPromptTemplateEntity template = new AiPromptTemplateEntity();
		template.setTemplateType(TemplateTypeEnum.STRING_TEMPLATE.getCode());
		template.setContent("数据库维护的规则：{scenarioInstruction}\n请执行以下用户任务：\n{userPrompt}");
		when(service.getByCode(PromptCodeConstants.AGENT_SCENARIO_INSTRUCTION)).thenReturn(template);

		String rendered = renderer.render(AgentExecutionRequest.builder()
			.scenario(AgentScenario.SUPER_AGENT)
			.scenarioInstruction("允许完整访问")
			.userPrompt("执行命令，保留 {value} 和 100%")
			.build());

		assertThat(rendered).isEqualTo("数据库维护的规则：允许完整访问\n请执行以下用户任务：\n执行命令，保留 {value} 和 100%");
	}

	@Test
	void missingInstructionAndPromptRenderAsEmptyStrings() {
		AiPromptTemplateEntity template = new AiPromptTemplateEntity();
		template.setTemplateType(TemplateTypeEnum.STRING_TEMPLATE.getCode());
		template.setContent("[{scenarioInstruction}][{userPrompt}]");
		when(service.getByCode(PromptCodeConstants.AGENT_SCENARIO_INSTRUCTION)).thenReturn(template);

		assertThat(renderer.render(AgentExecutionRequest.builder().scenario(AgentScenario.SUPER_AGENT).build()))
			.isEqualTo("[][]");
	}

}
