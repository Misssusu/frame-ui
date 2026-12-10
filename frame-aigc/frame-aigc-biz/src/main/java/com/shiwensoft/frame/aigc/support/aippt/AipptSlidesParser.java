package com.shiwensoft.frame.aigc.support.aippt;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import com.shiwensoft.frame.aigc.enums.AipptPageTypeEnum;
import com.shiwensoft.frame.aigc.enums.AipptVisualKindEnum;
import com.shiwensoft.frame.aigc.enums.AipptVisualReviewStatusEnum;
import com.shiwensoft.frame.aigc.support.exception.AipptBadRequestException;
import com.shiwensoft.frame.aigc.support.util.JSONRepairUtil;
import com.shiwensoft.frame.aigc.vo.AipptContentItemVO;
import com.shiwensoft.frame.aigc.vo.AipptSlideVO;
import com.shiwensoft.frame.aigc.vo.AipptVisualPlanVO;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/**
 * AI 演示文稿结构化输出解析器。
 */
@Component
public class AipptSlidesParser {

	private static final Set<String> CONTENT_OUTPUT_FIELDS = Set.of("items", "visual");

	private static final Set<String> ITEM_FIELDS = Set.of("title", "text");

	private static final Set<String> VISUAL_FIELDS = Set.of("kind", "reason", "data");

	private static final Set<String> DATA_FIELDS = Set.of("categories", "series", "nodes", "edges");

	private static final Set<String> CATEGORY_FIELDS = Set.of("label", "sourceRef");

	private static final Set<String> SERIES_FIELDS = Set.of("name", "values", "sourceRefs");

	private static final Set<String> NODE_FIELDS = Set.of("id", "label", "detail", "group", "sourceRef");

	private static final Set<String> EDGE_FIELDS = Set.of("from", "to", "label", "sourceRef");

	private final ObjectReader reader;

	private final ObjectMapper strictMapper;

	public AipptSlidesParser(ObjectMapper objectMapper) {
		this.strictMapper = objectMapper.copy()
			.enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
			.disable(MapperFeature.ALLOW_COERCION_OF_SCALARS);
		this.reader = strictMapper.readerFor(JsonNode.class)
			.with(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
			.with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
	}

	/**
	 * 修复并解析单个内容页模型输出。
	 * @param output 模型原始输出
	 * @return 内容页
	 */
	public AipptSlideVO parseContentOutput(String output) {
		JsonNode root = repairAndRead(output);
		rejectUndefinedFields(root, CONTENT_OUTPUT_FIELDS);
		AipptSlideVO slide = new AipptSlideVO();
		slide.setIndex(1);
		slide.setType(AipptPageTypeEnum.CONTENT);
		slide.setItems(parseItems(root.get("items")));
		try {
			slide.setVisual(parseVisual(root.get("visual")));
			return slide;
		}
		catch (JsonProcessingException exception) {
			throw invalid("可视化内容无法解析", exception);
		}
	}

	/**
	 * 修复并解析单页可视化模型输出。
	 * @param output 模型原始输出
	 * @return 可视化计划
	 */
	public AipptVisualPlanVO parseVisualOutput(String output) {
		JsonNode root = repairAndRead(output);
		try {
			return parseVisual(root);
		}
		catch (JsonProcessingException exception) {
			throw invalid("可视化内容无法解析", exception);
		}
	}

	private AipptVisualPlanVO parseVisual(JsonNode visual) throws JsonProcessingException {
		if (visual == null || !visual.isObject()) {
			throw invalid("CONTENT 页面 visual 必须是对象");
		}
		rejectUndefinedFields(visual, VISUAL_FIELDS);
		JsonNode kindNode = visual.get("kind");
		if (kindNode == null || !kindNode.isTextual()) {
			throw invalid("可视化 kind 必须是字符串");
		}
		AipptVisualKindEnum kind;
		try {
			kind = AipptVisualKindEnum.valueOf(kindNode.textValue());
		}
		catch (IllegalArgumentException exception) {
			throw invalid("可视化 kind 不受支持");
		}
		assertVisualData(visual.get("data"));
		AipptVisualPlanVO plan = strictMapper.treeToValue(visual, AipptVisualPlanVO.class);
		plan.setKind(kind);
		plan.setReviewStatus(kind.isInfographic()
				? AipptVisualReviewStatusEnum.PENDING : AipptVisualReviewStatusEnum.NOT_REQUIRED);
		plan.setSyntax(null);
		plan.setErrorMessage(null);
		return plan;
	}

	private void assertVisualData(JsonNode data) {
		if (data == null || data.isNull()) {
			return;
		}
		if (!data.isObject()) {
			throw invalid("可视化 data 必须是对象或 null");
		}
		rejectUndefinedFields(data, DATA_FIELDS);
		assertObjectArray(data.get("categories"), CATEGORY_FIELDS, "图表类别");
		assertObjectArray(data.get("series"), SERIES_FIELDS, "图表系列");
		assertObjectArray(data.get("nodes"), NODE_FIELDS, "可视化节点");
		assertObjectArray(data.get("edges"), EDGE_FIELDS, "可视化连线");
	}

	private void assertObjectArray(JsonNode node, Set<String> fields, String objectName) {
		if (node == null || node.isNull()) {
			return;
		}
		if (!node.isArray()) {
			throw invalid(StrUtil.format("{}必须是数组或 null", objectName));
		}
		for (JsonNode item : node) {
			if (!item.isObject()) {
				throw invalid(StrUtil.format("{}必须由对象组成", objectName));
			}
			rejectUndefinedFields(item, fields);
		}
	}

	private List<AipptContentItemVO> parseItems(JsonNode items) {
		if (items == null || !items.isArray()) {
			throw invalid("页面 items 必须是数组");
		}
		List<AipptContentItemVO> contentItems = new java.util.ArrayList<>();
		for (JsonNode item : items) {
			if (!item.isObject()) {
				throw invalid("内容项必须是 JSON 对象");
			}
			rejectUndefinedFields(item, ITEM_FIELDS);
			AipptContentItemVO contentItem = new AipptContentItemVO();
			contentItem.setTitle(optionalText(item, "title"));
			contentItem.setText(optionalText(item, "text"));
			contentItems.add(contentItem);
		}
		return contentItems;
	}

	private JsonNode repairAndRead(String output) {
		if (StrUtil.isBlank(output)) {
			throw invalid("结构化输出为空");
		}
		try {
			String repaired = StrUtil.trim(JSONRepairUtil.repair(StrUtil.trim(output)));
			if (StrUtil.isBlank(repaired)) {
				throw invalid("JSON 修复结果为空");
			}
			JsonNode root = reader.readValue(repaired);
			if (root == null || !root.isObject()) {
				throw invalid("模型输出必须是 JSON 对象");
			}
			return root;
		}
		catch (AipptBadRequestException exception) {
			throw exception;
		}
		catch (RuntimeException | JsonProcessingException exception) {
			throw invalid("JSON 无法修复或解析", exception);
		}
	}

	private String optionalText(JsonNode root, String field) {
		JsonNode node = root.get(field);
		if (node == null || node.isNull()) {
			return null;
		}
		if (!node.isTextual()) {
			throw invalid(StrUtil.format("字段 {} 必须是字符串或 null", field));
		}
		return node.textValue();
	}

	private void rejectUndefinedFields(JsonNode node, Set<String> allowed) {
		node.fieldNames().forEachRemaining(field -> {
			if (!allowed.contains(field)) {
				throw invalid(StrUtil.format("包含未定义字段 {}", field));
			}
		});
	}

	private AipptBadRequestException invalid(String detail) {
		return new AipptBadRequestException(StrUtil.format("生成的幻灯片格式无效：{}", detail));
	}

	private AipptBadRequestException invalid(String detail, Throwable cause) {
		return new AipptBadRequestException(StrUtil.format("生成的幻灯片格式无效：{}", detail), cause);
	}

}
