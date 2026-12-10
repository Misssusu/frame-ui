package com.shiwensoft.frame.aigc.support.aitender;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.shiwensoft.frame.aigc.enums.AiTenderItemTypeEnum;
import com.shiwensoft.frame.aigc.enums.AiTenderRiskSeverityEnum;
import com.shiwensoft.frame.aigc.support.exception.AiTenderBadRequestException;
import com.shiwensoft.frame.aigc.support.util.JSONRepairUtil;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * AI 投标大模型结构化输出解析器。
 */
@Component
public class AiTenderStructuredOutputParser {

	/** 模型结构化输出最大字节数 */
	public static final int MAX_OUTPUT_BYTES = 2 * 1024 * 1024;

	/** 条目编码最大字符数 */
	public static final int MAX_ITEM_CODE_CHARS = 64;

	/** 短文本最大字符数 */
	public static final int MAX_SHORT_TEXT_CHARS = 255;

	private static final int MAX_TEXT_CHARS = 16_000;

	private static final int MAX_SOURCE_LOCATOR_CHARS = MAX_SHORT_TEXT_CHARS;

	private static final int MAX_PLAN_CHARS = 50_000;

	private static final int MAX_OUTLINE_DEPTH = 8;

	private static final int MAX_OUTLINE_NODES = 1_000;

	private static final int MAX_LIST_ITEMS = 1_000;

	private static final BigDecimal MAX_SCORE = new BigDecimal("99999999.99");

	private static final Set<AiTenderItemTypeEnum> EXTRACTION_ITEM_TYPES = Collections.unmodifiableSet(EnumSet
		.of(AiTenderItemTypeEnum.REQUIREMENT, AiTenderItemTypeEnum.SCORE, AiTenderItemTypeEnum.DISQUALIFICATION));

	private final ObjectMapper strictMapper;

	/**
	 * 创建严格 JSON 输出解析器。
	 * @param objectMapper 项目统一 Jackson 映射器
	 */
	public AiTenderStructuredOutputParser(ObjectMapper objectMapper) {
		this.strictMapper = Objects.requireNonNull(objectMapper, "objectMapper").copy()
			.enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
			.enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
			.disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
			.disable(MapperFeature.ALLOW_COERCION_OF_SCALARS);
	}

	/**
	 * 解析招标文件解读结果。
	 * @param output 模型输出
	 * @return 结构化解读
	 */
	public InterpretationResult parseInterpretation(String output) {
		InterpretationResult result = read(output, InterpretationResult.class, "项目解读");
		if (result == null) {
			throw invalid("项目解读结果不能为空");
		}
		return new InterpretationResult(requiredLimited(result.projectOverview(), "项目概况", MAX_TEXT_CHARS),
				textList(result.keyDates(), "关键时间"), textList(result.qualifications(), "资格条件"),
				textList(result.deliveryScope(), "交付范围"), textList(result.responseStrategy(), "响应策略"));
	}

	/**
	 * 解析招标条目提取结果。
	 * @param output 模型输出
	 * @return 结构化条目
	 */
	public ExtractionResult parseExtraction(String output) {
		ExtractionResult result = read(output, ExtractionResult.class, "需求提取");
		if (result == null || CollUtil.isEmpty(result.items())) {
			throw invalid("需求提取 items 不能为空");
		}
		validateListSize(result.items(), "需求提取 items");
		List<ExtractionItem> items = new ArrayList<>(result.items().size());
		for (int index = 0; index < result.items().size(); index++) {
			ExtractionItem item = result.items().get(index);
			String prefix = "需求提取 items[" + index + "]";
			if (item == null) {
				throw invalid(prefix + " 不能为空");
			}
			AiTenderItemTypeEnum itemType = parseItemType(item.itemType(), prefix + ".itemType");
			BigDecimal maxScore = item.maxScore();
			if (itemType == AiTenderItemTypeEnum.SCORE && maxScore != null) {
				if (maxScore.compareTo(BigDecimal.ZERO) <= 0) {
					throw invalid(prefix + ".maxScore 必须是大于 0 的数值");
				}
				if (maxScore.scale() > 2 || maxScore.compareTo(MAX_SCORE) > 0) {
					throw invalid(prefix + ".maxScore 最多支持 8 位整数和 2 位小数");
				}
			}
			else if (maxScore != null && maxScore.compareTo(BigDecimal.ZERO) == 0) {
				maxScore = null;
			}
			else if (maxScore != null) {
				throw invalid(prefix + ".maxScore 仅评分项可以填写");
			}
			// 缺失标记时保守保留需求约束，避免将潜在强制条款降级；明确返回的值保持不变。
			boolean mandatory = item.mandatory() != null ? item.mandatory()
					: itemType != AiTenderItemTypeEnum.SCORE;
			items.add(new ExtractionItem(itemType.name(),
					optionalLimited(item.itemCode(), prefix + ".itemCode", MAX_ITEM_CODE_CHARS),
					requiredLimited(item.title(), prefix + ".title", MAX_SHORT_TEXT_CHARS),
					requiredLimited(item.content(), prefix + ".content", MAX_TEXT_CHARS), mandatory, maxScore,
					optionalSeverity(item.severity(), prefix + ".severity"),
					optionalLimited(item.evidenceText(), prefix + ".evidenceText", MAX_TEXT_CHARS),
					optionalLimited(item.sourceLocator(), prefix + ".sourceLocator", MAX_SOURCE_LOCATOR_CHARS)));
		}
		return new ExtractionResult(List.copyOf(items));
	}

	/**
	 * 解析标书大纲结果。
	 * @param output 模型输出
	 * @return 标书大纲
	 */
	public OutlineResult parseOutline(String output) {
		OutlineResult result = read(output, OutlineResult.class, "响应大纲");
		if (result == null || CollUtil.isEmpty(result.nodes())) {
			throw invalid("响应大纲 nodes 不能为空");
		}
		List<OutlineNode> nodes = new ArrayList<>(result.nodes().size());
		OutlineCounter counter = new OutlineCounter();
		for (int index = 0; index < result.nodes().size(); index++) {
			nodes.add(validateOutlineNode(result.nodes().get(index), 1, "响应大纲 nodes[" + index + "]", counter));
		}
		return new OutlineResult(List.copyOf(nodes));
	}

	/**
	 * 解析废标风险检查结果。
	 * @param output 模型输出
	 * @return 风险列表
	 */
	public RiskResult parseRisks(String output) {
		RiskResult result = read(output, RiskResult.class, "风险检查");
		if (result == null || result.risks() == null) {
			throw invalid("风险检查 risks 不能为空");
		}
		validateListSize(result.risks(), "风险检查 risks");
		List<RiskItem> risks = new ArrayList<>(result.risks().size());
		for (int index = 0; index < result.risks().size(); index++) {
			RiskItem risk = result.risks().get(index);
			String prefix = "风险检查 risks[" + index + "]";
			if (risk == null) {
				throw invalid(prefix + " 不能为空");
			}
			risks.add(new RiskItem(optionalLimited(risk.title(), prefix + ".title", MAX_SHORT_TEXT_CHARS),
					optionalSeverity(risk.severity(), prefix + ".severity"),
					requiredLimited(risk.evidence(), prefix + ".evidence", MAX_TEXT_CHARS),
					requiredLimited(risk.reason(), prefix + ".reason", MAX_TEXT_CHARS),
					requiredLimited(risk.suggestion(), prefix + ".suggestion", MAX_TEXT_CHARS),
					optionalLimited(risk.sourceLocator(), prefix + ".sourceLocator", MAX_SOURCE_LOCATOR_CHARS)));
		}
		return new RiskResult(List.copyOf(risks));
	}

	/**
	 * 解析标书信息图生成结果。
	 * @param output 模型输出
	 * @return 信息图结果
	 */
	public InfographicOutput parseInfographic(String output) {
		InfographicOutput result = read(output, InfographicOutput.class, "信息图");
		if (result == null || result.eligible() == null) {
			throw invalid("信息图 eligible 不能为空");
		}
		return result;
	}

	private OutlineNode validateOutlineNode(OutlineNode node, int expectedLevel, String path, OutlineCounter counter) {
		if (expectedLevel > MAX_OUTLINE_DEPTH) {
			throw invalid("响应大纲层级不能超过 " + MAX_OUTLINE_DEPTH + " 级");
		}
		incrementOutlineCounter(counter);
		if (node == null) {
			throw invalid(path + " 不能为空");
		}
		if (node.level() == null || node.level() != expectedLevel) {
			throw invalid(path + ".level 必须与大纲层级一致");
		}
		String title = requiredLimited(node.title(), path + ".title", MAX_SHORT_TEXT_CHARS);
		List<OutlineNode> children = CollUtil.emptyIfNull(node.children());
		if (CollUtil.isEmpty(children)) {
			if (node.sourceItemId() == null || node.sourceItemId() <= 0) {
				throw invalid(path + ".sourceItemId 必须是有效的需求条目 ID");
			}
			String plan = requiredLimited(node.plan(), path + ".plan", MAX_PLAN_CHARS);
			if (expectedLevel < 3) {
				return padShallowOutlineLeaf(title, expectedLevel, node.sourceItemId(), plan, counter);
			}
			return new OutlineNode(title, expectedLevel, node.sourceItemId(), plan, List.of());
		}
		List<OutlineNode> normalizedChildren = new ArrayList<>(children.size());
		for (int index = 0; index < children.size(); index++) {
			normalizedChildren.add(validateOutlineNode(children.get(index), expectedLevel + 1,
					path + ".children[" + index + "]", counter));
		}
		return new OutlineNode(title, expectedLevel, node.sourceItemId(),
				optionalLimited(node.plan(), path + ".plan", MAX_PLAN_CHARS),
				List.copyOf(normalizedChildren));
	}

	private OutlineNode padShallowOutlineLeaf(String title, int level, Long sourceItemId, String plan,
			OutlineCounter counter) {
		incrementOutlineCounter(counter);
		OutlineNode child = new OutlineNode(derivedOutlineTitle(title, "响应说明"), 3, sourceItemId, plan, List.of());
		if (level == 1) {
			incrementOutlineCounter(counter);
			child = new OutlineNode(derivedOutlineTitle(title, "响应"), 2, null, null, List.of(child));
		}
		return new OutlineNode(title, level, null, null, List.of(child));
	}

	private String derivedOutlineTitle(String title, String suffix) {
		int titleLimit = MAX_SHORT_TEXT_CHARS - suffix.length();
		return title.substring(0, Math.min(title.length(), titleLimit)) + suffix;
	}

	private void incrementOutlineCounter(OutlineCounter counter) {
		counter.nodes++;
		if (counter.nodes > MAX_OUTLINE_NODES) {
			throw invalid("响应大纲节点不能超过 " + MAX_OUTLINE_NODES + " 个");
		}
	}

	private <T> T read(String output, Class<T> type, String resultName) {
		String json = normalizeOutput(output);
		ObjectReader reader = strictMapper.readerFor(type)
			.with(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
			.with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
		try {
			return reader.readValue(json);
		}
		catch (JsonProcessingException exception) {
			throw invalid(resultName + " JSON 无法解析或包含未定义字段", exception);
		}
	}

	private String normalizeOutput(String output) {
		if (StrUtil.isBlank(output)) {
			throw invalid("结构化输出不能为空");
		}
		validateOutputSize(output);
		try {
			String repaired = StrUtil.trim(JSONRepairUtil.repair(StrUtil.trim(output)));
			if (StrUtil.isEmpty(repaired)) {
				throw invalid("JSON 修复结果为空");
			}
			validateOutputSize(repaired);
			return repaired;
		}
		catch (AiTenderBadRequestException exception) {
			throw exception;
		}
		catch (RuntimeException exception) {
			throw invalid("JSON 无法修复 " + output, exception);
		}
	}

	private void validateOutputSize(String output) {
		if (output.length() > MAX_OUTPUT_BYTES
				|| output.getBytes(StandardCharsets.UTF_8).length > MAX_OUTPUT_BYTES) {
			throw invalid("结构化输出大小超限");
		}
	}

	private List<String> textList(List<String> values, String fieldName) {
		if (CollUtil.isEmpty(values)) {
			throw invalid(fieldName + "不能为空");
		}
		validateListSize(values, fieldName);
		List<String> normalized = new ArrayList<>(values.size());
		for (int index = 0; index < values.size(); index++) {
			normalized.add(requiredLimited(values.get(index), fieldName + "[" + index + "]", MAX_TEXT_CHARS));
		}
		return List.copyOf(normalized);
	}

	private String requiredLimited(String value, String fieldName, int maxChars) {
		if (StrUtil.isBlank(value)) {
			throw invalid(fieldName + "不能为空");
		}
		String normalized = StrUtil.trim(value);
		if (normalized.length() > maxChars) {
			throw invalid(fieldName + "长度不能超过 " + maxChars + " 个字符");
		}
		return normalized;
	}

	private String optionalLimited(String value, String fieldName, int maxChars) {
		if (StrUtil.isBlank(value)) {
			return null;
		}
		String normalized = StrUtil.trim(value);
		if (normalized.length() > maxChars) {
			throw invalid(fieldName + "长度不能超过 " + maxChars + " 个字符");
		}
		return normalized;
	}

	private AiTenderItemTypeEnum parseItemType(String value, String fieldName) {
		String itemType = requiredLimited(value, fieldName, 32);
		try {
			AiTenderItemTypeEnum parsed = AiTenderItemTypeEnum.valueOf(itemType);
			if (!EXTRACTION_ITEM_TYPES.contains(parsed)) {
				throw invalid(fieldName + " 仅允许 REQUIREMENT、SCORE、DISQUALIFICATION");
			}
			return parsed;
		}
		catch (IllegalArgumentException exception) {
			throw invalid(fieldName + " 仅允许 REQUIREMENT、SCORE、DISQUALIFICATION");
		}
	}

	private String optionalSeverity(String value, String fieldName) {
		String severity = optionalLimited(value, fieldName, 32);
		if (severity == null) {
			return null;
		}
		try {
			return AiTenderRiskSeverityEnum.valueOf(severity).name();
		}
		catch (IllegalArgumentException exception) {
			throw invalid(fieldName + " 仅允许 LOW、MEDIUM、HIGH、CRITICAL");
		}
	}

	private void validateListSize(List<?> values, String fieldName) {
		if (values.size() > MAX_LIST_ITEMS) {
			throw invalid(fieldName + "不能超过 " + MAX_LIST_ITEMS + " 项");
		}
	}

	private AiTenderBadRequestException invalid(String detail) {
		return new AiTenderBadRequestException("AI 结构化输出格式无效：" + detail);
	}

	private AiTenderBadRequestException invalid(String detail, Throwable cause) {
		return new AiTenderBadRequestException("AI 结构化输出格式无效：" + detail, cause);
	}

	/**
	 * 招标文件解读结果。
	 * @param projectOverview 项目概况
	 * @param keyDates 关键时间
	 * @param qualifications 资格条件
	 * @param deliveryScope 交付范围
	 * @param responseStrategy 响应策略
	 */
	public record InterpretationResult(String projectOverview, List<String> keyDates, List<String> qualifications,
			List<String> deliveryScope, List<String> responseStrategy) {
	}

	/**
	 * 招标条目提取结果。
	 * @param items 招标条目
	 */
	@JsonIgnoreProperties(ignoreUnknown = true)
	public record ExtractionResult(List<ExtractionItem> items) {
	}

	/**
	 * 招标条目。
	 * @param itemType 条目类型
	 * @param itemCode 条目编码
	 * @param title 标题
	 * @param content 内容
	 * @param mandatory 是否强制
	 * @param maxScore 最高分
	 * @param severity 严重程度
	 * @param evidenceText 原文证据
	 * @param sourceLocator 来源定位
	 */
	@JsonIgnoreProperties(ignoreUnknown = true)
	public record ExtractionItem(String itemType, String itemCode, String title, String content, Boolean mandatory,
			BigDecimal maxScore, String severity, String evidenceText, String sourceLocator) {
	}

	/**
	 * 标书大纲结果。
	 * @param nodes 大纲节点
	 */
	public record OutlineResult(List<OutlineNode> nodes) {
	}

	/**
	 * 标书大纲节点。
	 * @param title 标题
	 * @param level 层级
	 * @param sourceItemId 来源条目 ID
	 * @param plan 撰写规划
	 * @param children 子节点
	 */
	public record OutlineNode(String title, Integer level,
			@JsonDeserialize(using = OutlineSourceItemIdDeserializer.class) Long sourceItemId, String plan,
			List<OutlineNode> children) {
	}

	/**
	 * 废标风险检查结果。
	 * @param risks 风险列表
	 */
	public record RiskResult(List<RiskItem> risks) {
	}

	/**
	 * 废标风险条目。
	 * @param title 标题
	 * @param severity 严重程度
	 * @param evidence 证据
	 * @param reason 原因
	 * @param suggestion 建议
	 * @param sourceLocator 来源定位
	 */
	public record RiskItem(String title, String severity, String evidence, String reason, String suggestion,
			String sourceLocator) {
	}

	/**
	 * 标书信息图结构化输出。
	 * @param eligible 是否适合生成信息图
	 * @param title 信息图标题
	 * @param reason 生成原因
	 * @param anchorText 插入锚点
	 * @param syntax 信息图语法
	 */
	public record InfographicOutput(Boolean eligible, String title, String reason, String anchorText,
			String syntax) {
	}

	private static final class OutlineCounter {

		private int nodes;

	}

	private static final class OutlineSourceItemIdDeserializer extends StdDeserializer<Long> {

		private OutlineSourceItemIdDeserializer() {
			super(Long.class);
		}

		@Override
		public Long deserialize(JsonParser parser, DeserializationContext context) throws IOException {
			if (parser.currentToken() == JsonToken.VALUE_NUMBER_INT) {
				return parser.getLongValue();
			}
			if (parser.currentToken() != JsonToken.VALUE_STRING) {
				return (Long) context.handleUnexpectedToken(Long.class, parser);
			}
			String value = parser.getText();
			if (StrUtil.isEmpty(value)
					|| !value.chars().allMatch(character -> character >= '0' && character <= '9')) {
				throw context.weirdStringException(value, Long.class, "sourceItemId 必须是十进制整数");
			}
			try {
				return Long.parseLong(value);
			}
			catch (NumberFormatException exception) {
				throw context.weirdStringException(value, Long.class, "sourceItemId 超出 Long 范围");
			}
		}

	}

}
