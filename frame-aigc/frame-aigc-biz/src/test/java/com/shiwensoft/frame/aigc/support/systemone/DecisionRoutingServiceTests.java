package com.shiwensoft.frame.aigc.support.systemone;

import com.shiwensoft.frame.aigc.constant.PromptCodeConstants;
import com.shiwensoft.frame.aigc.entity.AiPromptTemplateEntity;
import com.shiwensoft.frame.aigc.service.AiPromptTemplateService;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import com.shiwensoft.frame.aigc.support.aippt.AipptPromptContract;

import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.entity.AiSkillsEntity;
import com.shiwensoft.frame.aigc.service.AiDatasetService;
import com.shiwensoft.frame.aigc.service.AiModelService;
import com.shiwensoft.frame.aigc.service.AiSkillsService;
import com.shiwensoft.frame.common.security.service.FrameUser;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static com.shiwensoft.frame.aigc.support.systemone.DecisionRoutingService.Status.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class DecisionRoutingServiceTests {

	private final AiPromptTemplateService templates = mock(AiPromptTemplateService.class);

	private final PromptBuilder prompts = new PromptBuilder(templates, new AipptPromptContract());

	private final AiModelService models = mock(AiModelService.class);

	private final AiDatasetService datasets = mock(AiDatasetService.class);

	private final com.shiwensoft.frame.aigc.service.AiDataService data = mock(
			com.shiwensoft.frame.aigc.service.AiDataService.class);

	private final AiSkillsService skills = mock(AiSkillsService.class);

	private final DecisionRoutingService service = new DecisionRoutingService(models, datasets, skills, prompts, data,
			new com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties());

	private final AtomicReference<String> response = new AtomicReference<>();

	private final AtomicReference<String> request = new AtomicReference<>();

	private HttpServer server;

	private AiModelEntity config;

	private int status = 200;

	private ChatMessageDTO message;

	@BeforeEach
	void setUp() throws Exception {
		when(templates.getByCode(anyString())).thenAnswer(invocation -> {
			String code = invocation.getArgument(0);
			AiPromptTemplateEntity template = new AiPromptTemplateEntity();
			template.setCode(code);
			template.setStatus("1");
			template.setTemplateType("STRING_TEMPLATE");
			template.setContent(switch (code) {
				case PromptCodeConstants.DECISION_CHAT2SQL -> "Configured data instruction";
				case PromptCodeConstants.DECISION_DATASET -> "Configured dataset instruction";
				case PromptCodeConstants.DECISION_SKILL -> "Configured skill instruction: {skillDescription}";
				case PromptCodeConstants.DECISION_WORKFLOW -> "Configured workflow instruction";
				default -> throw new AssertionError("Unexpected prompt code: " + code);
			});
			return template;
		});
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		var context = server.createContext("/v1/systemone", exchange -> {
			request.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
			byte[] body = response.get().getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().set("Content-Type", "application/json");
			exchange.sendResponseHeaders(status, body.length);
			exchange.getResponseBody().write(body);
			exchange.close();
		});
		server.createContext("/compatible-mode/v1/systemone", context.getHandler());
		server.start();
		config = new AiModelEntity();
		config.setId(1L);
		config.setApiKey("local-test-key");
		config.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
		config.setModelName("jev-1.13.0");
		message = new ChatMessageDTO();
		message.setContent("查询报销制度");
	}

	@Test
	void securityUsesOnlyTypeSafeAndReturnsHighestPresentRiskWithMatchingBox() {
		var image = new com.shiwensoft.frame.aigc.dto.AiImageVisionDTO();
		image.setImageBase64("data:image/png;base64,aGVsbG8=");
		image.setSecurityLevel(1);
		when(models.resolveDefaultDecisionModel()).thenReturn(config);
		config.setExtData("{\"scenes\":[\"security\"]}");
		config.setProvider("Siliconflow");
		assertThat(service.analyzeSecurity(image)).isNull();
		assertThat(request.get()).isNull();
		config.setProvider("TypeSafe");
		config.setExtData("{\"scenes\":[]}");
		assertThat(service.analyzeSecurity(image)).isNull();
		config.setExtData("{\"scenes\":[\"security\"]}");
		securityTemplate();
		response.set("""
				{"answers":{
				"construction":{"type":"noul","noul":0.9},
				"check_0":{"type":"noul","noul":0.9},
				"check_0_severity":{"type":"choice","choice":"LOW"},
				"check_0_box":{"type":"box","box":{"left":0.1,"top":0.2,"right":0.4,"bottom":0.5}},
				"check_1":{"type":"noul","noul":0.9},
				"check_1_severity":{"type":"choice","choice":"HIGH"},
				"check_1_box":{"type":"box","box":{"left":0.2,"top":0.3,"right":0.8,"bottom":0.9}},
				"check_2":{"type":"noul","noul":0.1},
				"check_2_severity":{"type":"choice","choice":"HIGH"},
				"check_2_box":{"type":"box","box":{"left":0.1,"top":0.1,"right":0.9,"bottom":0.9}}
				}}
				""");
		var result = cn.hutool.json.JSONUtil.parseObj(service.analyzeSecurity(image));
		assertThat(result.getBool("isConstructionScene")).isTrue();
		assertThat(result.getJSONArray("hazards")).hasSize(1);
		assertThat(result.getByPath("hazards[0].id")).isEqualTo("H1");
		assertThat(result.getByPath("hazards[0].risk.severity")).isEqualTo("HIGH");
		assertThat(result.getByPath("hazards[0].risk.reason")).isEqualTo("高风险理由");
		assertThat(result.getJSONArray("regions")).hasSize(1);
		assertThat(result.getByPath("regions[0].id")).isEqualTo("H1");
		assertThat(result.getByPath("regions[0].w", Double.class)).isCloseTo(0.6,
				org.assertj.core.data.Offset.offset(0.00001));
		assertThat(result.getByPath("regions[0].h", Double.class)).isCloseTo(0.6,
				org.assertj.core.data.Offset.offset(0.00001));
		assertThat(request.get()).contains("aGVsbG8=", "\"format\":\"png\"").doesNotContain("data:image");

		// 数量不再限定为 1/3/5，图片也不再受本方法的 5MB 限制。
		image.setSecurityLevel(2);
		image.setImageBase64("data:image/png;base64,"
				+ java.util.Base64.getEncoder().encodeToString(new byte[5 * 1024 * 1024 + 1]));
		var expanded = cn.hutool.json.JSONUtil.parseObj(service.analyzeSecurity(image));
		assertThat(expanded.getJSONArray("hazards")).hasSize(2);
		assertThat(expanded.getByPath("hazards[1].risk.severity")).isEqualTo("LOW");
		assertThat(expanded.getByPath("regions[1].id")).isEqualTo("H2");
	}

	@Test
	void securityCallFailurePropagatesEvenWhenResourceFallbackIsEnabled() {
		when(models.resolveDefaultDecisionModel()).thenReturn(config);
		config.setProvider("TypeSafe");
		config.setExtData("{\"scenes\":[\"security\"],\"fallbackOnError\":true}");
		securityTemplate();
		status = 500;
		response.set("{}");
		var image = new com.shiwensoft.frame.aigc.dto.AiImageVisionDTO();
		image.setImageBase64("data:image/jpeg;base64,aGVsbG8=");
		image.setSecurityLevel(3);
		org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.analyzeSecurity(image))
			.isInstanceOf(RuntimeException.class);
		assertThat(request.get()).contains("\"format\":\"jpeg\"");
	}

	private void securityTemplate() {
		var template = new AiPromptTemplateEntity();
		template.setTemplateType("FREEMARKER");
		String check = """
				{"question":"现场存在风险？","boxQuestion":"最明显风险的位置","hazard":"防护不足",
				"reasons":{"LOW":"低风险理由","MEDIUM":"中风险理由","HIGH":"高风险理由"},"controls":["补齐防护"]}
				""";
		template.setContent(
				"""
						{"constructionQuestion":"是否工地？","constructionCaption":"工地安全检查","otherCaption":"工作场所安全检查",
						"severityQuestion":"选择风险等级","severityOptions":{"LOW":"轻微","MEDIUM":"中等","HIGH":"严重"},"checks":[%s,%s,%s]}
						"""
					.formatted(check, check, check));
		doReturn(template).when(templates).getByCode(PromptCodeConstants.DECISION_SECURITY);
	}

	@AfterEach
	void tearDown() {
		server.stop(0);
		SecurityContextHolder.clearContext();
	}

	@org.junit.jupiter.params.ParameterizedTest
	@org.junit.jupiter.params.provider.CsvSource({ "TypeSafe,jev-1.13.0,/", "Siliconflow,diffusiongemma,/v1",
			"Aliyun,decision-model-preview,/compatible-mode/v1", "Siliconflow,Kev-4b,/v1/", "Siliconflow,SemIf,/", "Ollama,tev1:0.8b,/v1" })
	void activatesOnlyForConfiguredScenesAndSelectsAccessibleResourcesThroughHttp(String provider, String modelName,
			String basePath) {
		assertThat(DecisionModelOptions.supportsProvider(provider)).isTrue();
		config.setProvider(provider);
		if ("Ollama".equals(provider))
			config.setApiKey(null);
		config.setModelName(modelName);
		config.setBaseUrl(config.getBaseUrl() + basePath);
		assertThat(service.selectDataset(message).status()).isEqualTo(LEGACY);
		assertThat(service.selectSkills(message, List.of()).status()).isEqualTo(LEGACY);
		verifyNoInteractions(datasets, skills);
		assertThat(request.get()).isNull();
		when(models.resolveDefaultDecisionModel()).thenReturn(config);
		config.setExtData("{\"scenes\":[\"skills\"]}");
		assertThat(service.selectDataset(message).status()).isEqualTo(LEGACY);
		config.setExtData("{}");
		AiDatasetEntity dataset = new AiDatasetEntity();
		dataset.setId(10L);
		dataset.setName("财务制度");
		var user = mock(FrameUser.class);
		when(user.getId()).thenReturn(7L);
		when(datasets.listAccessibleDatasets(7L)).thenReturn(List.of(dataset));
		response.set("{\"answers\":{\"dataset\":{\"type\":\"choice\",\"choice\":\"10\",\"confidence\":0.95}}}");
		SecurityContextHolder.getContext()
			.setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
		assertThat(service.selectDataset(message).items()).containsExactly(dataset);
		assertThat(request.get()).contains("\"model\":\"" + modelName + "\"", "\"choice\"", "NONE");
		if ("Ollama".equals(provider)) {
			assertThat(cn.hutool.json.JSONUtil.parseObj(request.get()).getByPath("questions.dataset.criteria.NONE"))
				.isInstanceOf(String.class);
		}
		verify(datasets, times(2)).listAccessibleDatasets(7L);
		assertThat(cn.hutool.json.JSONUtil.parseObj(request.get()).getByPath("questions.dataset.instructions"))
			.isEqualTo("Configured dataset instruction");
		AiSkillsEntity skill = new AiSkillsEntity();
		skill.setSkillId(20L);
		skill.setName("报销助手");
		skill.setSkillEnabled("1");
		AiSkillsEntity manual = new AiSkillsEntity();
		manual.setSkillId(21L);
		manual.setSkillEnabled("1");
		manual.setDisableModelInvocation("1");
		response.set("{\"answers\":{\"20\":{\"type\":\"noul\",\"noul\":0.92}}}");
		when(skills.listByIds(List.of(20L))).thenReturn(List.of(skill));
		assertThat(service.selectSkills(message, List.of(skill, manual)).items()).containsExactly(skill);
		assertThat(request.get()).contains("\"noul\"").doesNotContain("\"21\"");
		if ("Ollama".equals(provider)) {
			assertThat(cn.hutool.json.JSONUtil.parseObj(request.get()).getByPath("questions.20.criteria"))
				.isInstanceOf(java.util.Map.class);
		}
		assertThat(cn.hutool.json.JSONUtil.parseObj(request.get()).getByPath("questions.20.instructions"))
			.isEqualTo("Configured skill instruction: 报销助手: ");
	}

	@Test
	void ollamaRejectsTooManyChoiceCandidatesBeforeSendingRequest() {
		config.setProvider("Ollama");
		config.setApiKey(null);
		when(models.resolveDefaultDecisionModel()).thenReturn(config);
		var categories = java.util.stream.IntStream.range(0, 26).mapToObj(i -> "category " + i).toList();
		assertThat(service.selectWorkflowIntent("classify", categories).status()).isEqualTo(UNCERTAIN);
		assertThat(request.get()).isNull();
	}

	@org.junit.jupiter.params.ParameterizedTest
	@org.junit.jupiter.params.provider.CsvSource({ "26,50,true", "64,100,true", "65,100,false", "26,25,false" })
	void ollamaSkillQuestionsRespectConfiguredAndProtocolLimits(int count, int configuredMax, boolean accepted) {
		config.setProvider("Ollama");
		config.setApiKey(null);
		config.setExtData("{\"maxCandidates\":" + configuredMax + "}");
		when(models.resolveDefaultDecisionModel()).thenReturn(config);
		var candidates = new java.util.ArrayList<AiSkillsEntity>();
		var answers = new cn.hutool.json.JSONObject();
		for (long id = 1; id <= count; id++) {
			var skill = new AiSkillsEntity();
			skill.setSkillId(id);
			skill.setName("skill " + id);
			skill.setSkillEnabled("1");
			candidates.add(skill);
			answers.set(Long.toString(id), java.util.Map.of("type", "noul", "noul", id == 1 ? 0.95 : 0.1));
		}
		response.set(cn.hutool.json.JSONUtil.toJsonStr(java.util.Map.of("answers", answers)));
		if (accepted) {
			when(skills.listByIds(List.of(1L))).thenReturn(List.of(candidates.get(0)));
		}
		var selection = service.selectSkills(message, candidates);
		if (accepted) {
			assertThat(selection.status()).isEqualTo(MATCH);
			assertThat(selection.items()).containsExactly(candidates.get(0));
			assertThat(cn.hutool.json.JSONUtil.parseObj(request.get()).getJSONObject("questions").size())
				.isEqualTo(count);
		}
		else {
			assertThat(selection.status()).isEqualTo(UNCERTAIN);
			assertThat(request.get()).isNull();
			verifyNoInteractions(skills);
		}
	}

	@Test
	void rejectionDoesNotFallbackButInvalidResponseAndHttpFailureRespectPolicy() {
		when(models.resolveDefaultDecisionModel()).thenReturn(config);
		AiSkillsEntity skill = new AiSkillsEntity();
		skill.setSkillId(20L);
		skill.setName("报销助手");
		skill.setSkillEnabled("1");
		response.set("{\"answers\":{\"20\":{\"type\":\"noul\",\"noul\":0.1}}}");
		var rejected = service.selectSkills(message, List.of(skill));
		assertThat(rejected.status()).isEqualTo(NO_MATCH);
		assertThat(rejected.useLegacy()).isFalse();
		response.set("{\"answers\":{\"unexpected\":{\"type\":\"noul\",\"noul\":0.9}}}");
		var invalid = service.selectSkills(message, List.of(skill));
		assertThat(invalid.status()).isEqualTo(UNAVAILABLE);
		assertThat(invalid.useLegacy()).isTrue();
		status = 503;
		response.set("{}");
		config.setExtData("{\"fallbackOnError\":false}");
		var failed = service.selectSkills(message, List.of(skill));
		assertThat(failed.status()).isEqualTo(UNAVAILABLE);
		assertThat(failed.useLegacy()).isFalse();
		verifyNoInteractions(skills);
	}

	@Test
	void dataDecisionUsesHttpAndRuleKeepsExplicitSelectionAndInitializesDetails() {
		assertThat(service.selectData(message).status()).isEqualTo(LEGACY);
		verifyNoInteractions(data);
		when(models.resolveDefaultDecisionModel()).thenReturn(config);
		config.setExtData("{\"scenes\":[\"dataset\"]}");
		assertThat(service.selectData(message).status()).isEqualTo(LEGACY);
		verifyNoInteractions(data);
		config.setExtData("{\"scenes\":[\"chat2sql\"]}");
		var candidate = new com.shiwensoft.frame.aigc.entity.AiDataEntity();
		candidate.setDataId(30L);
		candidate.setDatasetName("销售统计");
		candidate.setDescription("订单销售额");
		when(data.list()).thenReturn(List.of(candidate));
		response.set("{\"answers\":{\"data\":{\"type\":\"choice\",\"choice\":\"30\",\"confidence\":0.95}}}");
		var rule = new com.shiwensoft.frame.aigc.support.rule.DatabaseChatRule(null, null, null, data, null, service,
				null, null);
		// 在 SQL 生成前停止，验证自动选库及 DTO 写入，不执行任何 SQL。
		when(data.queryDataSchema(anyLong())).thenThrow(new IllegalStateException("stop-before-sql"));
		message.setExtDetails(null);
		org.assertj.core.api.Assertions.assertThatThrownBy(() -> rule.process(message)).hasMessage("stop-before-sql");
		assertThat(message.getExtDetails().getDataId()).isEqualTo(30L);
		assertThat(request.get()).contains("销售统计", "Configured data instruction");
		verify(data, times(2)).list();
		clearInvocations(models, data);
		message.getExtDetails().setDataId(99L);
		org.assertj.core.api.Assertions.assertThatThrownBy(() -> rule.process(message)).hasMessage("stop-before-sql");
		verifyNoInteractions(models);
		verify(data, never()).list();
		verify(data).queryDataSchema(99L);
	}

	@Test
	void dataRejectionDoesNotFallbackAndServiceFailureRespectsPolicy() {
		when(models.resolveDefaultDecisionModel()).thenReturn(config);
		var candidate = new com.shiwensoft.frame.aigc.entity.AiDataEntity();
		candidate.setDataId(30L);
		candidate.setDatasetName("销售统计");
		when(data.list()).thenReturn(List.of(candidate));
		for (String answer : List.of("\"choice\":\"NONE\",\"confidence\":0.99",
				"\"choice\":\"30\",\"confidence\":0.1")) {
			response.set("{\"answers\":{\"data\":{\"type\":\"choice\"," + answer + "}}}");
			assertThat(service.selectData(message).useLegacy()).isFalse();
		}
		// 官方 ChoiceAnswer 允许缺失 confidence，业务仍必须按故障策略处理。
		response.set("{\"answers\":{\"data\":{\"type\":\"choice\",\"choice\":\"30\"}}}");
		var missingConfidence = service.selectData(message);
		assertThat(missingConfidence.status()).isEqualTo(UNAVAILABLE);
		assertThat(missingConfidence.useLegacy()).isTrue();
		config.setExtData("{\"fallbackOnError\":false}");
		assertThat(service.selectData(message).useLegacy()).isFalse();
		config.setExtData("{}");
		status = 503;
		response.set("{}");
		assertThat(service.selectData(message).useLegacy()).isTrue();
		config.setExtData("{\"fallbackOnError\":false}");
		var failed = service.selectData(message);
		assertThat(failed.status()).isEqualTo(UNAVAILABLE);
		assertThat(failed.useLegacy()).isFalse();
	}

}
