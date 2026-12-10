package com.shiwensoft.frame.aigc.support.systemone;

import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.support.handler.core.Base64FilterLogger;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.dto.AiImageVisionDTO;
import com.shiwensoft.frame.common.typesafe.TypeSafeBoxQuestion;
import com.shiwensoft.frame.common.typesafe.TypeSafeBoxAnswer;
import dev.langchain4j.data.message.ImageContent;
import java.util.ArrayList;
import java.util.Objects;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import cn.hutool.core.collection.CollUtil;
import com.shiwensoft.frame.aigc.constant.PromptCodeConstants;
import com.shiwensoft.frame.aigc.constant.ModelTypeEnums;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import com.shiwensoft.frame.aigc.dto.ChatMessageDTO;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiDataEntity;
import com.shiwensoft.frame.aigc.service.AiDataService;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.entity.AiSkillsEntity;
import com.shiwensoft.frame.aigc.service.AiDatasetService;
import com.shiwensoft.frame.aigc.service.AiModelService;
import com.shiwensoft.frame.aigc.service.AiSkillsService;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.security.util.SecurityUtils;
import com.shiwensoft.frame.common.typesafe.TypeSafeDecisionModel;
import dev.langchain4j.exception.InvalidDecisionResponseException;
import dev.langchain4j.http.client.jdk.JdkHttpClient;
import dev.langchain4j.model.decision.request.ChoiceQuestion;
import dev.langchain4j.model.decision.request.DecisionRequest;
import dev.langchain4j.model.decision.request.FieldsInput;
import dev.langchain4j.model.decision.request.YesNoQuestion;
import dev.langchain4j.model.decision.response.ChoiceAnswer;
import dev.langchain4j.model.decision.response.DecisionResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import static dev.langchain4j.internal.ValidationUtils.ensureNotBlank;

/** 在现有聊天模式内选择资源并提供 RAG 决策会话；未配置适用模型时不调用远端。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DecisionRoutingService {

	private static final String NONE = "NONE";

	private final AiModelService aiModelService;

	private final AiDatasetService aiDatasetService;

	private final AiSkillsService aiSkillsService;

	private final PromptBuilder promptBuilder;

	private final AiDataService aiDataService;

	private final AiKnowledgeProperties knowledgeProperties;

	/** 决策结果状态，调用方只在 MATCH 时使用 items。 */
	public enum Status {

		/** 未启用适用决策配置，沿用原路径。 */
		LEGACY,
		/** 已命中且重新校验过可用资源。 */
		MATCH,
		/** 无可用候选或模型明确拒识。 */
		NO_MATCH,
		/** 置信度不足或候选、输入预算超限。 */
		UNCERTAIN,
		/** 远端调用或响应校验失败。 */
		UNAVAILABLE

	}

	/**
	 * 路由结果；拒识不回退，fallback 仅用于 UNAVAILABLE。
	 *
	 * @param <T> 资源实体或工作流分支索引类型
	 * @param status 非 null 决策状态
	 * @param items 非 null 结果列表，MATCH 时非空，其他状态为空
	 * @param fallback 远端故障时是否允许沿用原路径
	 */
	public record Selection<T>(Status status, List<T> items, boolean fallback) {
		/**
		 * 判断调用方是否应执行原识别逻辑。
		 * @return 未启用决策或允许故障回退时为 true，拒识时为 false
		 */
		public boolean useLegacy() {
			return status == Status.LEGACY || status == Status.UNAVAILABLE && fallback;
		}

		/**
		 * 生成拒识或服务故障时的用户提示。
		 * @param resource 非 null 资源名称，如知识库、Skill
		 * @return 可直接展示的提示；MATCH 和 LEGACY 不应调用此方法
		 */
		public String message(String resource) {
			return switch (status) {
				case UNAVAILABLE -> "决策服务暂不可用，请稍后重试或手动选择" + resource;
				case UNCERTAIN -> "暂无法确定适用的" + resource + "，请补充说明或手动选择";
				default -> "未找到适用的" + resource + "，请补充说明或手动选择";
			};
		}
	}

	/**
	 * 仅普通知识库自动选择入口调用，身份从认证上下文取得，不信任请求中的 userId。
	 * @param message 非 null 聊天请求，空内容按空字符串发送
	 * @return 决策结果；无登录身份时拒识，未配置时沿用原路径
	 * @throws RuntimeException 候选查询或提示词加载、渲染失败时；远端故障转为 UNAVAILABLE
	 */
	public Selection<AiDatasetEntity> selectDataset(ChatMessageDTO message) {
		RuntimeDecision runtime = resolve(DecisionModelOptions.DATASET);
		if (runtime == null)
			return result(Status.LEGACY);
		var user = SecurityUtils.getUser();
		if (user == null)
			return result(Status.NO_MATCH);
		List<AiDatasetEntity> candidates = aiDatasetService.listAccessibleDatasets(user.getId());
		if (CollUtil.isEmpty(candidates))
			return result(Status.NO_MATCH);
		if (candidates.size() > runtime.maxCandidates)
			return result(Status.UNCERTAIN);

		ChoiceQuestion.Builder question = ChoiceQuestion.builder()
			.text(promptBuilder.doRender(PromptCodeConstants.DECISION_DATASET, Map.of()))
			.option(NONE, "No suitable knowledge base");
		for (AiDatasetEntity candidate : candidates) {
			question.option(candidate.getId().toString(), describe(candidate.getName(), candidate.getDescription()));
		}
		DecisionRequest request = DecisionRequest.builder()
			.inputFields(state(message))
			.question("dataset", question.build())
			.build();
		if (oversized(request))
			return result(Status.UNCERTAIN);
		ChoiceAnswer answer;
		try {
			answer = choiceAnswer(runtime.model.decide(request), "dataset");
		}
		catch (RuntimeException exception) {
			return unavailable(runtime, exception);
		}
		if (NONE.equals(answer.value()))
			return result(Status.NO_MATCH);
		if (answer.confidence() < runtime.options.minConfidence())
			return result(Status.UNCERTAIN);
		// 重新按当前用户权限读取，避免判定过程中资源被删除或可见范围变化。
		List<AiDatasetEntity> selected = aiDatasetService.listAccessibleDatasets(user.getId())
			.stream()
			.filter(item -> item.getId().toString().equals(answer.value()))
			.toList();
		return CollUtil.isEmpty(selected) ? result(Status.NO_MATCH) : new Selection<>(Status.MATCH, selected, false);
	}

	/**
	 * AI 问数自动选择数据集，候选沿用 AiDataService 的租户隔离及逻辑删除规则。
	 * @param message 当前聊天请求，仅提交问题和数据集名称、描述，不发送连接凭据或业务数据
	 * @return 命中的数据集，或拒识、回退状态
	 */
	public Selection<AiDataEntity> selectData(ChatMessageDTO message) {
		RuntimeDecision runtime = resolve(DecisionModelOptions.CHAT2SQL);
		if (runtime == null)
			return result(Status.LEGACY);
		List<AiDataEntity> candidates = aiDataService.list();
		if (CollUtil.isEmpty(candidates))
			return result(Status.NO_MATCH);
		if (candidates.size() > runtime.maxCandidates)
			return result(Status.UNCERTAIN);

		ChoiceQuestion.Builder question = ChoiceQuestion.builder()
			.text(promptBuilder.doRender(PromptCodeConstants.DECISION_CHAT2SQL, Map.of()))
			.option(NONE, "No suitable data model");
		for (AiDataEntity candidate : candidates) {
			question.option(candidate.getDataId().toString(),
					describe(candidate.getDatasetName(), candidate.getDescription()));
		}
		DecisionRequest request = DecisionRequest.builder()
			.inputFields(state(message))
			.question("data", question.build())
			.build();
		if (oversized(request))
			return result(Status.UNCERTAIN);
		ChoiceAnswer answer;
		try {
			answer = choiceAnswer(runtime.model.decide(request), "data");
		}
		catch (RuntimeException exception) {
			return unavailable(runtime, exception);
		}
		if (NONE.equals(answer.value()))
			return result(Status.NO_MATCH);
		if (answer.confidence() < runtime.options.minConfidence())
			return result(Status.UNCERTAIN);
		// 通过租户隔离的服务重新读取，避免判定过程中数据集被删除。
		List<AiDataEntity> selected = aiDataService.list()
			.stream()
			.filter(item -> item.getDataId().toString().equals(answer.value()))
			.toList();
		return CollUtil.isEmpty(selected) ? result(Status.NO_MATCH) : new Selection<>(Status.MATCH, selected, false);
	}

	/**
	 * 自动发现时筛选启用且允许自动调用的技能，显式选择不经过此方法。
	 * @param message 非 null 聊天请求
	 * @param enabledSkills 非 null 技能候选列表，不含 null 元素
	 * @return 按适配概率降序排列并重新校验的技能，或拒识、回退状态
	 * @throws RuntimeException 候选查询或提示词加载、渲染失败时；远端故障转为 UNAVAILABLE
	 */
	public Selection<AiSkillsEntity> selectSkills(ChatMessageDTO message, List<AiSkillsEntity> enabledSkills) {
		RuntimeDecision runtime = resolve(DecisionModelOptions.SKILLS);
		if (runtime == null)
			return result(Status.LEGACY);
		List<AiSkillsEntity> candidates = enabledSkills.stream().filter(DecisionRoutingService::autoInvocable).toList();
		if (CollUtil.isEmpty(candidates))
			return result(Status.NO_MATCH);
		if (candidates.size() > runtime.maxCandidates)
			return result(Status.UNCERTAIN);
		DecisionRequest.Builder builder = DecisionRequest.builder().inputFields(state(message));
		for (AiSkillsEntity skill : candidates) {
			builder.question(skill.getSkillId().toString(),
					YesNoQuestion.builder()
						.text(promptBuilder.doRender(PromptCodeConstants.DECISION_SKILL,
								Map.of("skillDescription", describe(skill.getName(), skill.getDescription()))))
						// 明确发送字符串 criteria，兼容 Ollama 的 System One 协议。
						.yesWhen("The skill is suitable for handling the input")
						.noWhen("The skill is not suitable for handling the input")
						.build());
		}
		DecisionRequest request = builder.build();
		if (oversized(request))
			return result(Status.UNCERTAIN);
		DecisionResponse response;
		try {
			response = runtime.model.decide(request);
		}
		catch (RuntimeException exception) {
			return unavailable(runtime, exception);
		}
		List<Long> ids = candidates.stream()
			.filter(skill -> response.yesNo(skill.getSkillId().toString()).probability() >= runtime.options
				.skillThreshold())
			.sorted(Comparator
				.comparingDouble((AiSkillsEntity skill) -> response.yesNo(skill.getSkillId().toString()).probability())
				.reversed())
			.limit(runtime.options.maxSkills())
			.map(AiSkillsEntity::getSkillId)
			.toList();
		if (CollUtil.isEmpty(ids))
			return result(Status.NO_MATCH);
		Map<Long, AiSkillsEntity> current = aiSkillsService.listByIds(ids)
			.stream()
			.filter(DecisionRoutingService::autoInvocable)
			.collect(java.util.stream.Collectors.toMap(AiSkillsEntity::getSkillId, item -> item));
		List<AiSkillsEntity> selected = ids.stream().map(current::get).filter(java.util.Objects::nonNull).toList();
		return CollUtil.isEmpty(selected) ? result(Status.NO_MATCH) : new Selection<>(Status.MATCH, selected, false);
	}

	/**
	 * 工作流分类使用位置作为选项 ID，避免分类名称重复或与 NONE 冲突。
	 * @param input 当前问题，null 或空白时在启用决策的情况下拒识
	 * @param categories 非 null 分类描述列表，顺序与工作流分支一致，不含 null 元素
	 * @return 命中的零起始分支索引，或拒识、回退状态
	 * @throws RuntimeException 提示词加载、渲染或分类参数校验失败时；远端故障转为 UNAVAILABLE
	 */
	public Selection<Integer> selectWorkflowIntent(String input, List<String> categories) {
		RuntimeDecision runtime = resolve(DecisionModelOptions.WORKFLOW);
		if (runtime == null)
			return result(Status.LEGACY);
		if (CollUtil.isEmpty(categories) || StrUtil.isBlank(input))
			return result(Status.NO_MATCH);
		if (categories.size() > runtime.maxCandidates)
			return result(Status.UNCERTAIN);
		ChoiceQuestion.Builder question = ChoiceQuestion.builder()
			.text(promptBuilder.doRender(PromptCodeConstants.DECISION_WORKFLOW, Map.of()))
			.option(NONE, "No matching category");
		for (int i = 0; i < categories.size(); i++) {
			question.option("branch_" + i, categories.get(i));
		}
		DecisionRequest request = DecisionRequest.builder()
			.inputFields(Map.of("input", input))
			.question("intent", question.build())
			.build();
		if (oversized(request))
			return result(Status.UNCERTAIN);
		ChoiceAnswer answer;
		try {
			answer = choiceAnswer(runtime.model.decide(request), "intent");
		}
		catch (RuntimeException exception) {
			return unavailable(runtime, exception);
		}
		if (NONE.equals(answer.value()))
			return result(Status.NO_MATCH);
		if (answer.confidence() < runtime.options.minConfidence())
			return result(Status.UNCERTAIN);
		// TypeSafeDecisionModel 已验证答案属于当前问题的选项集合。
		int index = Integer.parseInt(answer.value().substring("branch_".length()));
		return new Selection<>(Status.MATCH, List.of(index), false);
	}

	/**
	 * 在当前租户线程固定一次请求所需的全部切片、模型与题目，不拆批、不截断。
	 * @param modelRef 知识库指定的决策模型；为空时关闭，不使用全局默认模型
	 * @param query 原始用户问题；null 按空字符串处理
	 * @param passages 非 null 的已授权切片正文，按召回顺序排列
	 * @return 只读决策会话；未配置适用模型时为 null，超限、模板或配置失败直接抛出异常
	 */
	RagDecision prepareRagDecision(String modelRef, String query, List<String> passages) {
		RuntimeDecision runtime = resolve(DecisionModelOptions.RAG, modelRef);
		if (runtime == null) {
			return null;
		}
		if (passages.size() > runtime.options.rag().maxCandidates()) {
			throw new IllegalArgumentException("RAG 切片数量超过配置上限");
		}
		if (CollUtil.isEmpty(passages)) {
			return new RagDecision(runtime, null, 0);
		}
		Map<String, String> inputs = new LinkedHashMap<>();
		DecisionRequest.Builder builder = DecisionRequest.builder();
		for (int index = 0; index < passages.size(); index++) {
			String passageId = "passage_" + index;
			inputs.put(passageId, passages.get(index));
			for (RagQuestion question : RagQuestion.values()) {
				builder.question(passageId + StrUtil.UNDERLINE + question.name,
						YesNoQuestion.builder()
							.text(promptBuilder.doRender(question.promptCode, Map.of("passageId", passageId)))
							.yesWhen("yes")
							.noWhen("no")
							.build());
			}
		}
		DecisionRequest request = builder.inputFields(Map.of("query", StrUtil.nullToEmpty(query), "passages", inputs))
			.build();
		// 本地字符预算约束整次请求，不把字符数冒充供应方 token 数。
		if (((FieldsInput) request.input()).fields().toString().length() + request.questions().toString().length() > runtime.options
			.rag()
			.maxInputChars()) {
			throw new IllegalArgumentException("RAG 整次请求超过配置字符上限");
		}
		return new RagDecision(runtime, request, passages.size());
	}

	/** RAG 问题名对应 System One 答案键，模板 code 对应平台内置提示词。 */
	enum RagQuestion {

		/** 文档中的提示注入风险。 */
		INJECTION("contains_prompt_injection", PromptCodeConstants.DECISION_RAG_INJECTION),
		/** 能纠正用户错误前提的证据。 */
		CONFLICT("contradicts_query_premise", PromptCodeConstants.DECISION_RAG_CONFLICT),
		/** 与原始问题的相关性。 */
		RELEVANCE("is_relevant", PromptCodeConstants.DECISION_RAG_RELEVANCE),
		/** 可以独立或联合其他片段回答问题的证据。 */
		EVIDENCE("contains_answer_evidence", PromptCodeConstants.DECISION_RAG_EVIDENCE);

		final String name;

		final String promptCode;

		RagQuestion(String name, String promptCode) {
			this.name = name;
			this.promptCode = promptCode;
		}

	}

	/** 当前调用的完整输入和题目；同步调用一次模型，配置及远端异常直接向上传播。 */
	record RagDecision(RuntimeDecision runtime, DecisionRequest request, int candidateCount) {

		DecisionModelOptions options() {
			return runtime.options;
		}

		Long modelId() {
			return runtime.id;
		}

		/** 一次提交全部候选，SDK 校验响应后按输入顺序返回分数；异常不捕获或降级。 */
		List<Map<String, Double>> assess() {
			if (candidateCount == 0) {
				return List.of();
			}
			DecisionResponse response = runtime.model.decide(request);
			List<Map<String, Double>> results = new java.util.ArrayList<>();
			for (int index = 0; index < candidateCount; index++) {
				Map<String, Double> scores = new LinkedHashMap<>();
				for (RagQuestion question : RagQuestion.values()) {
					scores.put(question.name,
							response.yesNo("passage_" + index + StrUtil.UNDERLINE + question.name).probability());
				}
				results.add(Map.copyOf(scores));
			}
			return List.copyOf(results);
		}
	}

	/**
	 * 使用默认 TypeSafe 模型分析固定安全检查项，每项最多返回一处风险。
	 * @param image 图片 data URI 和风险数量上限
	 * @return 与视觉分析一致的 JSON；未启用该场景时返回 null，调用失败直接抛出
	 */
	public String analyzeSecurity(AiImageVisionDTO image) {
		RuntimeDecision runtime = resolve(DecisionModelOptions.SECURITY);
		if (Objects.isNull(runtime)) {
			return null;
		}
		// 模板经 FreeMarker 渲染后是 JSON，统一提供检查问题、风险说明和整改措施。
		JSONObject template = JSONUtil
			.parseObj(promptBuilder.doRender(PromptCodeConstants.DECISION_SECURITY, Map.of()));
		List<JSONObject> checks = template.getJSONArray("checks").toList(JSONObject.class);
		DecisionRequest request = securityRequest(image.getImageBase64(), template, checks);
		DecisionResponse response = runtime.model.decide(request);
		return securityResult(response, template, checks, runtime.options.minConfidence(), image.getSecurityLevel());
	}

	/** 将模板检查项转换为模型问题；同一索引关联风险判断、严重程度和区域框。 */
	private DecisionRequest securityRequest(String dataUri, JSONObject template, List<JSONObject> checks) {
		String header = StrUtil.subBefore(dataUri, StrUtil.COMMA, false);
		String mime = switch (header) {
			case "data:image/png;base64" -> "image/png";
			case "data:image/jpeg;base64", "data:image/jpg;base64" -> "image/jpeg";
			default -> throw new IllegalArgumentException("安全分析仅支持 PNG、JPG、JPEG 图片 data URI");
		};
		// SDK 接收 MIME 和纯 Base64，无需解码图片来计算大小。
		String base64 = StrUtil.subAfter(dataUri, StrUtil.COMMA, false);
		JSONObject severityOptions = template.getJSONObject("severityOptions");
		DecisionRequest.Builder request = DecisionRequest.builder()
			.inputFields(Map.of("photo", ImageContent.from(base64, mime)))
			.question("construction", YesNoQuestion.from(template.getStr("constructionQuestion")));
		for (int i = 0; i < checks.size(); i++) {
			JSONObject check = checks.get(i);
			String name = StrUtil.format("check_{}", i);
			request.question(name, YesNoQuestion.from(check.getStr("question")))
				.question(name + "_severity",
						ChoiceQuestion.builder()
							.text(StrUtil.join(StrUtil.SPACE, check.getStr("question"),
									template.getStr("severityQuestion")))
							.option("LOW", severityOptions.getStr("LOW"))
							.option("MEDIUM", severityOptions.getStr("MEDIUM"))
							.option("HIGH", severityOptions.getStr("HIGH"))
							.build())
				.question(name + "_box", TypeSafeBoxQuestion.of(check.getStr("boxQuestion")));
		}
		return request.build();
	}

	/** 按置信度筛选、严重程度排序，输出视觉分析接口约定的 JSON。 */
	private String securityResult(DecisionResponse response, JSONObject template, List<JSONObject> checks,
			double minConfidence, int limit) {
		List<Integer> present = new ArrayList<>();
		for (int i = 0; i < checks.size(); i++) {
			if (response.yesNo(StrUtil.format("check_{}", i)).probability() >= minConfidence) {
				present.add(i);
			}
		}
		// 先排严重程度再截取数量，同级风险保持模板中的检查顺序。
		List<String> severityOrder = List.of("HIGH", "MEDIUM", "LOW");
		present.sort(Comparator.comparingInt(
				i -> severityOrder.indexOf(response.choice(StrUtil.format("check_{}_severity", i)).value())));
		List<JSONObject> hazards = new ArrayList<>();
		List<JSONObject> regions = new ArrayList<>();
		for (int i : present.stream().limit(limit).toList()) {
			String name = StrUtil.format("check_{}", i);
			String severity = response.choice(name + "_severity").value();
			TypeSafeBoxAnswer box = response.answer(name + "_box", TypeSafeBoxAnswer.class);
			if (box.right() <= box.left() || box.bottom() <= box.top()) {
				throw new InvalidDecisionResponseException("安全风险区域不能为空");
			}
			JSONObject check = checks.get(i);
			String id = StrUtil.format("H{}", hazards.size() + 1);
			// 风险文案来自模板，模型只决定是否存在、严重程度及位置。
			JSONObject risk = JSONUtil.createObj()
				.set("severity", severity)
				.set("reason", check.getJSONObject("reasons").getStr(severity));
			hazards.add(JSONUtil.createObj()
				.set("id", id)
				.set("hazard", check.getStr("hazard"))
				.set("risk", risk)
				.set("decide_controls", check.getJSONArray("controls")));
			// hazards 与 regions 通过 id 对应；将左右上下边界转换为前端使用的 x/y/w/h。
			regions.add(JSONUtil.createObj()
				.set("id", id)
				.set("shape", "rect")
				.set("x", box.left())
				.set("y", box.top())
				.set("w", box.right() - box.left())
				.set("h", box.bottom() - box.top()));
		}
		boolean construction = response.yesNo("construction").probability() >= minConfidence;
		return JSONUtil.createObj()
			.set("caption", template.getStr(construction ? "constructionCaption" : "otherCaption"))
			.set("isConstructionScene", construction)
			.set("hazards", hazards)
			.set("regions", regions)
			.toString();
	}

	/** 读取适用配置并创建独立客户端；无可用配置时返回 null。 */
	private RuntimeDecision resolve(String scene) {
		return resolve(scene, null);
	}

	private RuntimeDecision resolve(String scene, String modelRef) {
		boolean rag = DecisionModelOptions.RAG.equals(scene);
		boolean security = DecisionModelOptions.SECURITY.equals(scene);
		if (rag && StrUtil.isBlank(modelRef)) {
			return null;
		}
		AiModelEntity config = rag ? aiModelService.resolveRuntimeModel(modelRef, ModelTypeEnums.DECISION)
				: aiModelService.resolveDefaultDecisionModel();
		if (rag && (config == null || !ModelTypeEnums.DECISION.getType().equals(config.getModelType())
				|| YesNoEnum.NO.getCode().equals(config.getEnabled())
				|| !DecisionModelOptions.supportsProvider(config.getProvider()))) {
			throw new IllegalArgumentException("知识库配置的决策模型不可用，请重新选择");
		}
		if (config == null || security && !DecisionModelOptions.PROVIDER.equals(config.getProvider()))
			return null;
		try {
			DecisionModelOptions options = DecisionModelOptions.parse(config.getExtData());
			if (!rag && !options.scenes().contains(scene))
				return null;
			Duration timeout = Duration.ofMillis(options.timeoutMs());
			boolean ollama = "Ollama".equals(config.getProvider());
			String apiKey = ollama ? StrUtil.blankToDefault(config.getApiKey(), "ollama") : config.getApiKey();
			TypeSafeDecisionModel model = TypeSafeDecisionModel.builder()
				.apiKey(ensureNotBlank(apiKey, "apiKey"))
				.baseUrl(apiRoot(config.getBaseUrl()))
				.modelName(ensureNotBlank(java.util.Objects.requireNonNullElse(config.getModelName(), "jev-latest"),
						"modelName"))
				.maxRetries(0)
				.logger(new Base64FilterLogger(DecisionRoutingService.class))
				.logRequests(!DecisionModelOptions.RAG.equals(scene) && knowledgeProperties.isShowLog())
				.logResponses(!DecisionModelOptions.RAG.equals(scene) && knowledgeProperties.isShowLog())
				.httpClientBuilder(JdkHttpClient.builder().connectTimeout(timeout).readTimeout(timeout))
				.build();
			// 技能各占一道 noul 题，最多 64 道；单选最多 26 个选项，须为 NONE 保留一个位置。
			int maxCandidates = options.maxCandidates();
			if (ollama) {
				maxCandidates = Math.min(maxCandidates, DecisionModelOptions.SKILLS.equals(scene) ? 64 : 25);
			}
			return new RuntimeDecision(model, options, config.getId(), maxCandidates);
		}
		catch (RuntimeException exception) {
			log.warn("决策模型配置无效，modelId={}, scene={}, errorType={}", config.getId(), scene,
					exception.getClass().getSimpleName());
			if (rag || security) {
				throw exception;
			}
			return null;
		}
	}

	/** 官方 API 允许省略置信度；业务路由仍要求置信度，否则按调用失败回退。 */
	private static ChoiceAnswer choiceAnswer(DecisionResponse response, String name) {
		ChoiceAnswer answer = response.choice(name);
		if (answer.confidence() == null) {
			throw new InvalidDecisionResponseException("Missing decision confidence");
		}
		return answer;
	}

	/** 官方客户端会追加 /v1/systemone，兼容已保存的 API 根地址和 /v1 地址。 */
	private static String apiRoot(String baseUrl) {
		if (baseUrl == null) {
			return null;
		}
		String root = baseUrl.replaceAll("/+$", StrUtil.EMPTY);
		java.net.URI endpoint = java.net.URI.create(root);
		if (!("https".equalsIgnoreCase(endpoint.getScheme()) || "http".equalsIgnoreCase(endpoint.getScheme()))
				|| endpoint.getHost() == null || endpoint.getUserInfo() != null || endpoint.getQuery() != null
				|| endpoint.getFragment() != null) {
			throw new IllegalArgumentException(
					"baseUrl must be an HTTP(S) API root without credentials, query or fragment");
		}
		return root.endsWith("/v1") ? root.substring(0, root.length() - 3) : root;
	}

	/** 限制自动发现为已启用且未禁止模型调用的技能。 */
	private static boolean autoInvocable(AiSkillsEntity skill) {
		return YesNoEnum.YES.getCode().equals(skill.getSkillEnabled())
				&& !YesNoEnum.YES.getCode().equals(skill.getDisableModelInvocation())
				&& !"true".equalsIgnoreCase(skill.getDisableModelInvocation());
	}

	/** 截断资源描述以控制输入体积。 */
	private static String describe(String name, String description) {
		return StrUtil.maxLength(StrUtil.nullToEmpty(name) + ": " + StrUtil.nullToEmpty(description), 1000);
	}

	/** 仅提交当前问题，避免携带完整会话历史。 */
	private static Map<String, Object> state(ChatMessageDTO message) {
		return Map.of("input", StrUtil.nullToEmpty(message.getContent()));
	}

	private static boolean oversized(DecisionRequest request) {
		// 保守控制输入字符预算，不静默丢弃候选，也不把业务对话的全部历史发到第三方。
		return ((FieldsInput) request.input()).fields().toString().length()
				+ request.questions().toString().length() > 24000;
	}

	/** 创建不允许故障回退的空结果。 */
	private static <T> Selection<T> result(Status status) {
		return new Selection<>(status, List.of(), false);
	}

	private <T> Selection<T> unavailable(RuntimeDecision runtime, RuntimeException exception) {
		// 不记录异常正文，第三方响应可能回显用户输入或凭据。
		log.warn("决策调用失败，modelId={}, errorType={}, fallback={}", runtime.id, exception.getClass().getSimpleName(),
				runtime.options.fallbackOnError());
		return new Selection<>(Status.UNAVAILABLE, List.of(), runtime.options.fallbackOnError());
	}

	private record RuntimeDecision(TypeSafeDecisionModel model, DecisionModelOptions options, Long id,
			int maxCandidates) {
	}

}
