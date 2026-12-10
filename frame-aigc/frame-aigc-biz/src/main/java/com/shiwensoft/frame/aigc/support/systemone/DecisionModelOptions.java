package com.shiwensoft.frame.aigc.support.systemone;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;

import java.util.List;

/**
 * 决策模型的本地路由参数，不发送给远端模型；持久化参数须经 parse 校验。
 *
 * @param scenes 资源路由启用场景；兼容旧 rag 值，但 RAG 开关由知识库 decisionModel 控制
 * @param timeoutMs 连接与读取超时，200–30000 毫秒
 * @param minConfidence 单选最低置信度，0–1
 * @param skillThreshold 技能最低适配概率，0–1
 * @param maxCandidates 候选上限，1–254；超过时拒识而非截断
 * @param maxSkills 最多选择技能数，1–20
 * @param fallbackOnError 调用故障是否允许沿用原识别路径
 * @param rag RAG 切片过滤阈值与预算
 */
public record DecisionModelOptions(List<String> scenes, int timeoutMs, double minConfidence, double skillThreshold,
		int maxCandidates, int maxSkills, boolean fallbackOnError, RagOptions rag) {

	/**
	 * RAG 参数独立于资源选择，概率阈值需按实际模型校准；持久化输入由 parse 统一校验。
	 *
	 * @param injectionThreshold 注入风险剔除阈值，0–1
	 * @param conflictThreshold 冲突证据保留阈值，0–1
	 * @param relevanceThreshold 最低相关性，0–1
	 * @param evidenceThreshold 答案证据保留阈值，0–1
	 * @param maxCandidates 单轮最多评估的切片数，1–100
	 * @param maxInputChars 全部切片输入及题目合计字符预算，1000–24000
	 */
	public record RagOptions(double injectionThreshold, double conflictThreshold, double relevanceThreshold,
			double evidenceThreshold, int maxCandidates, int maxInputChars) {
	}

	/** TypeSafe 厂商编码。 */
	public static final String PROVIDER = "TypeSafe";

	/**
	 * 判断厂商编码是否属于已适配的 System One 决策服务，不校验连接配置或模型可用性。
	 * @param provider 区分大小写的厂商编码，可为 null
	 * @return TypeSafe、Aliyun、Siliconflow 或 Ollama 返回 true；null、空白或未知编码返回 false
	 */
	public static boolean supportsProvider(String provider) {
		return PROVIDER.equals(provider) || "Aliyun".equals(provider) || "Siliconflow".equals(provider)
				|| "Ollama".equals(provider);
	}

	/** 知识库自动选择场景。 */
	public static final String DATASET = "dataset";

	/** 普通技能自动发现场景。 */
	public static final String SKILLS = "skills";

	/** 工作流意图分类场景。 */
	public static final String WORKFLOW = "workflow";

	/** AI 问数数据集自动选择场景。 */
	public static final String CHAT2SQL = "chat2sql";

	/** TypeSafe 图片安全分析场景。 */
	public static final String SECURITY = "security";

	/** 普通单库、多库向量问答的召回后过滤。 */
	public static final String RAG = "rag";

	/**
	 * 解析并校验模型扩展参数，缺省字段使用内置默认值。
	 * @param extData JSON 对象文本；null 或空白按空对象处理
	 * @return 场景列表不可变的有效路由参数
	 * @throws IllegalArgumentException JSON 格式、场景、字段类型或数值范围不合法时
	 */
	public static DecisionModelOptions parse(String extData) {
		if (StrUtil.isNotBlank(extData) && !JSONUtil.isTypeJSONObject(extData)) {
			throw new IllegalArgumentException("决策参数必须是 JSON 对象");
		}
		JSONObject json = StrUtil.isBlank(extData) ? new JSONObject() : JSONUtil.parseObj(extData);
		List<String> scenes = List.of(DATASET, SKILLS, WORKFLOW, CHAT2SQL);
		if (json.containsKey("scenes")) {
			if (!(json.get("scenes") instanceof cn.hutool.json.JSONArray array)) {
				throw new IllegalArgumentException("适用场景必须是数组");
			}
			scenes = array.toList(String.class);
		}
		// 旧配置中的 rag 不再控制开关；空数组表示不启用资源路由，仍可由知识库选择该模型。
		scenes = scenes.stream().filter(scene -> !RAG.equals(scene)).toList();
		if (!List.of(DATASET, SKILLS, WORKFLOW, CHAT2SQL, SECURITY).containsAll(scenes)) {
			throw new IllegalArgumentException("适用场景只能包含 dataset、skills、workflow、chat2sql、security；RAG 请在知识库中配置");
		}
		Object fallback = json.getOrDefault("fallbackOnError", Boolean.TRUE);
		if (!(fallback instanceof Boolean)) {
			throw new IllegalArgumentException("故障回退必须是布尔值");
		}
		return new DecisionModelOptions(List.copyOf(scenes), integer(json, "timeoutMs", 3000, 200, 30000),
				number(json, "minConfidence", 0.6, 0, 1), number(json, "skillThreshold", 0.7, 0, 1),
				integer(json, "maxCandidates", 50, 1, 254), integer(json, "maxSkills", 3, 1, 20), (Boolean) fallback,
				new RagOptions(number(json, "ragInjectionThreshold", 0.7, 0, 1),
						number(json, "ragConflictThreshold", 0.7, 0, 1),
						number(json, "ragRelevanceThreshold", 0.45, 0, 1),
						number(json, "ragEvidenceThreshold", 0.55, 0, 1), integer(json, "ragMaxCandidates", 20, 1, 100),
						integer(json, "ragMaxInputChars", 24000, 1000, 24000)));
	}

	private static int integer(JSONObject json, String key, int defaultValue, int min, int max) {
		double value = number(json, key, defaultValue, min, max);
		if (value != Math.rint(value)) {
			throw new IllegalArgumentException(key + " 必须是整数");
		}
		return (int) value;
	}

	private static double number(JSONObject json, String key, double defaultValue, double min, double max) {
		Object raw = json.getOrDefault(key, defaultValue);
		if (!(raw instanceof Number value) || !Double.isFinite(value.doubleValue()) || value.doubleValue() < min
				|| value.doubleValue() > max) {
			throw new IllegalArgumentException(key + " 必须在 " + min + " 到 " + max + " 之间");
		}
		return value.doubleValue();
	}

}
