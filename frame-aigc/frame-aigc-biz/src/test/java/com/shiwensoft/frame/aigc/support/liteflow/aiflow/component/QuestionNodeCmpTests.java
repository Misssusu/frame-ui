package com.shiwensoft.frame.aigc.support.liteflow.aiflow.component;

import com.shiwensoft.frame.aigc.constant.PromptCodeConstants;
import com.shiwensoft.frame.aigc.entity.AiPromptTemplateEntity;
import com.shiwensoft.frame.aigc.service.AiPromptTemplateService;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import com.shiwensoft.frame.aigc.support.aippt.AipptPromptContract;

import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.service.AiDatasetService;
import com.shiwensoft.frame.aigc.service.AiModelService;
import com.shiwensoft.frame.aigc.service.AiSkillsService;
import com.shiwensoft.frame.aigc.support.systemone.DecisionRoutingService;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.ExecutionStatusEnums;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.constants.FlowConstant;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.AiFlowContext;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.core.FlowException;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiNodeDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.AiParamDefinition;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.nodes.AiQuestionNode;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class QuestionNodeCmpTests {
	private final AiPromptTemplateService templates = mock(AiPromptTemplateService.class);
	private final PromptBuilder prompts = new PromptBuilder(templates, new AipptPromptContract());
	private final AiModelService models = mock(AiModelService.class);
	private final ModelProvider chatModels = mock(ModelProvider.class);
	private final AtomicReference<String> response = new AtomicReference<>();
	private final AtomicReference<String> request = new AtomicReference<>();
	private HttpServer server;
	private AiModelEntity decision;
	private int status = 200;
	private AiFlowContext context;
	private AiNodeDefinition node;
	private QuestionNodeCmp component;

	@BeforeEach
	void setUp() throws Exception {
		when(templates.getByCode(anyString())).thenAnswer(invocation -> {
			String code = invocation.getArgument(0);
			AiPromptTemplateEntity template = new AiPromptTemplateEntity();
			template.setCode(code);
			template.setStatus("1");
			template.setTemplateType("STRING_TEMPLATE");
			template.setContent(switch (code) {
				case PromptCodeConstants.DECISION_DATASET -> "Configured dataset instruction";
				case PromptCodeConstants.DECISION_SKILL -> "Configured skill instruction: {skillDescription}";
				case PromptCodeConstants.DECISION_WORKFLOW -> "Configured workflow instruction";
				default -> throw new AssertionError("Unexpected prompt code: " + code);
			});
			return template;
		});
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/v1/systemone", exchange -> {
			request.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
			byte[] body = response.get().getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(status, body.length);
			exchange.getResponseBody().write(body);
			exchange.close();
		});
		server.start();
		decision = new AiModelEntity();
		decision.setId(1L);
		decision.setApiKey("local-test");
		decision.setModelName("jev-1.13.0");
		decision.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
		decision.setExtData("{\"scenes\":[\"workflow\"]}");
		newExecution();
	}

	private void newExecution() {
		context = new AiFlowContext(1L, "workflow");
		context.setVariable("start", "question", "我要退款");
		node = new AiNodeDefinition();
		node.setId("intent");
		AiQuestionNode config = new AiQuestionNode();
		config.setCategories(List.of(category("咨询", "询问商品"), category("售后", "退款退货")));
		node.setQuestionParams(config);
		AiParamDefinition input = new AiParamDefinition();
		input.setName("question");
		input.setType("start.question");
		node.setInputParams(List.of(input));
		context.getNodeDefinitionMap().put(node.getId(), node);
		component = spy(new QuestionNodeCmp(chatModels,
				new DecisionRoutingService(models, mock(AiDatasetService.class), mock(AiSkillsService.class), prompts, mock(com.shiwensoft.frame.aigc.service.AiDataService.class), new com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties())));
		doReturn(context).when(component).getContextBean(AiFlowContext.class);
		doReturn("intent").when(component).getTag();
	}

	@AfterEach
	void tearDown() {
		server.stop(0);
	}

	@Test
	void preservesLegacyWhenUnconfiguredAndRoutesConfiguredDecisionByBranchIndex() throws Exception {
		doReturn("咨询").when(component).classifyWithChatModel(any(), any(), any());
		assertThat(component.processSwitch()).isEqualTo("branch_0");
		assertThat(request.get()).isNull();
		when(models.resolveDefaultDecisionModel()).thenReturn(decision);
		decision.setExtData("{\"scenes\":[\"dataset\",\"skills\"]}");
		assertThat(component.processSwitch()).isEqualTo("branch_0");
		assertThat(request.get()).isNull();
		decision.setExtData("{\"scenes\":[\"workflow\"]}");
		newExecution();
		response.set(answer("branch_1", 0.95));
		assertThat(component.processSwitch()).isEqualTo("branch_1");
		assertThat(context.getBranchSelection("intent")).isEqualTo(1);
		assertThat(node.getOutput().get(FlowConstant.RESULT)).isEqualTo("售后");
		assertThat(node.getStatus()).isEqualTo(ExecutionStatusEnums.SUCCESS.getValue());
		assertThat(request.get()).contains("退款退货", "我要退款", "NONE");
		assertThat(cn.hutool.json.JSONUtil.parseObj(request.get()).getByPath("questions.intent.instructions"))
				.isEqualTo("Configured workflow instruction");
		verify(component, never()).classifyWithChatModel(any(), any(), any());
		verifyNoInteractions(chatModels);
	}

	@Test
	void rejectionNeverSelectsBranchAndHttpFailureHonorsFallbackPolicy() throws Exception {
		when(models.resolveDefaultDecisionModel()).thenReturn(decision);
		for (String body : List.of(answer("NONE", 0.99), answer("branch_1", 0.1))) {
			newExecution();
			response.set(body);
			assertThatThrownBy(() -> component.processSwitch()).isInstanceOf(FlowException.class);
			assertThat(context.getBranchSelection("intent")).isNull();
			assertThat(node.getStatus()).isEqualTo(ExecutionStatusEnums.ERROR.getValue());
			verify(component, never()).classifyWithChatModel(any(), any(), any());
		}
		newExecution();
		status = 503;
		response.set("{}");
		doReturn("咨询").when(component).classifyWithChatModel(any(), any(), any());
		assertThat(component.processSwitch()).isEqualTo("branch_0");
		verify(component).classifyWithChatModel(any(), any(), any());
		newExecution();
		decision.setExtData("{\"scenes\":[\"workflow\"],\"fallbackOnError\":false}");
		assertThatThrownBy(() -> component.processSwitch()).isInstanceOf(FlowException.class);
		assertThat(context.getBranchSelection("intent")).isNull();
		verify(component, never()).classifyWithChatModel(any(), any(), any());
	}

	private String answer(String choice, double confidence) {
		return "{\"answers\":{\"intent\":{\"type\":\"choice\",\"choice\":\"" + choice
				+ "\",\"confidence\":" + confidence + "}}}";
	}

	private AiQuestionNode.Category category(String name, String value) {
		AiQuestionNode.Category category = new AiQuestionNode.Category();
		category.setName(name);
		category.setValue(value);
		return category;
	}
}
