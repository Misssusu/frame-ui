package com.shiwensoft.frame.aigc.support.aippt;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.aigc.constant.AipptConstants;
import com.shiwensoft.frame.aigc.enums.AipptPageTypeEnum;
import com.shiwensoft.frame.aigc.support.exception.AipptBadRequestException;
import com.shiwensoft.frame.aigc.vo.AipptTemplateLayoutVO;
import com.shiwensoft.frame.aigc.vo.AipptTemplateManifestVO;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** ONLYOFFICE 初始 PPTX 编译所用的平台模板校验器。 */
public class AipptTemplateValidator {

	private static final Set<String> ELEMENT_TYPES = Set.of("text", "shape", "line", "image", "visual");
	private static final Pattern BINDING = Pattern.compile("title|text|pageNumber|itemsSummary|items\\[\\d+](?:\\.(?:title|text))?");
	private final ObjectMapper objectMapper;
	private final AipptResourceValidator resourceValidator;

	public AipptTemplateValidator(ObjectMapper objectMapper, AipptResourceValidator resourceValidator) {
		this.objectMapper = objectMapper;
		this.resourceValidator = resourceValidator;
	}

	public AipptTemplateValidationResult validate(byte[] json) {
		JsonNode root = parse(json);
		validateTreeSafety(root, 1, null, null);
		if (root.path("schemaVersion").asInt() != 2) throw new AipptBadRequestException("模板 schemaVersion 必须为2");
		if (root.path("width").asDouble() != 1000D || root.path("height").asDouble() != 562.5D) {
			throw new AipptBadRequestException("模板画布必须为1000×562.5");
		}
		if (!root.path("palette").isObject()) throw new AipptBadRequestException("模板 palette 必须是对象");
		List<AipptTemplateLayoutVO> layouts = validateLayouts(root.path("layouts"));
		try {
			byte[] normalized = objectMapper.writeValueAsBytes(root);
			return new AipptTemplateValidationResult(normalized, new AipptTemplateManifestVO(2, layouts), sha256(normalized));
		}
		catch (JsonProcessingException exception) {
			throw new AipptBadRequestException("模板 JSON 无法规范化");
		}
	}

	private JsonNode parse(byte[] json) {
		try {
			JsonNode root = objectMapper.readTree(json);
			if (root == null || !root.isObject()) throw new AipptBadRequestException("模板 JSON 根节点必须是对象");
			return root;
		}
		catch (IOException exception) {
			throw new AipptBadRequestException("模板文件不是有效的 JSON");
		}
	}

	private List<AipptTemplateLayoutVO> validateLayouts(JsonNode nodes) {
		if (!nodes.isArray() || nodes.size() != AipptConstants.TEMPLATE_LAYOUT_COUNT) {
			throw new AipptBadRequestException("模板必须包含9个版式");
		}
		Set<String> ids = new HashSet<>();
		EnumSet<AipptPageTypeEnum> types = EnumSet.noneOf(AipptPageTypeEnum.class);
		Set<Integer> capacities = new HashSet<>();
		int visualLayouts = 0;
		List<AipptTemplateLayoutVO> result = new ArrayList<>(AipptConstants.TEMPLATE_LAYOUT_COUNT);
		for (JsonNode node : nodes) {
			String id = requiredText(node, "id");
			if (!ids.add(id)) throw new AipptBadRequestException("模板版式 id 不能重复");
			AipptPageTypeEnum type;
			try { type = AipptPageTypeEnum.valueOf(requiredText(node, "type").toUpperCase(Locale.ROOT)); }
			catch (IllegalArgumentException exception) { throw new AipptBadRequestException("模板版式类型不受支持"); }
			String variant = requiredText(node, "variant").toUpperCase(Locale.ROOT);
			if (!Set.of("STANDARD", "TEXT", "VISUAL").contains(variant)) throw new AipptBadRequestException("模板版式 variant 不受支持");
			if (!node.path("capacity").isIntegralNumber()) throw new AipptBadRequestException("模板版式 capacity 必须是整数");
			int capacity = node.path("capacity").asInt();
			boolean validContent = type == AipptPageTypeEnum.CONTENT
					&& (("TEXT".equals(variant) && capacity >= 1 && capacity <= 4) || ("VISUAL".equals(variant) && capacity == 0));
			boolean validFixed = type != AipptPageTypeEnum.CONTENT && "STANDARD".equals(variant) && capacity == 0;
			if (!validContent && !validFixed) {
				throw new AipptBadRequestException("模板版式容量与页面类型不匹配");
			}
			validateElements(node.path("elements"), "VISUAL".equals(variant));
			types.add(type);
			if ("TEXT".equals(variant)) capacities.add(capacity);
			if ("VISUAL".equals(variant)) visualLayouts++;
			result.add(new AipptTemplateLayoutVO(id, type, capacity, variant));
		}
		if (!types.containsAll(EnumSet.allOf(AipptPageTypeEnum.class)) || !capacities.containsAll(Set.of(1, 2, 3, 4)) || visualLayouts != 1) {
			throw new AipptBadRequestException("模板必须覆盖五种页面类型、1到4容量纯文字页及一个主可视化页");
		}
		return result;
	}

	private void validateElements(JsonNode elements, boolean visualLayout) {
		if (!elements.isArray() || elements.isEmpty()) throw new AipptBadRequestException("每个版式必须包含 elements");
		int visualElements = 0;
		for (JsonNode element : elements) {
			String type = requiredText(element, "type");
			if (!ELEMENT_TYPES.contains(type)) throw new AipptBadRequestException("模板元素仅支持 text、shape、line、image、visual");
			for (String field : List.of("x", "y", "w", "h")) {
				if (!element.path(field).isNumber()) throw new AipptBadRequestException("模板元素坐标必须是数字");
			}
			if ("visual".equals(type)) {
				visualElements++;
				if (!"visual".equals(element.path("binding").asText())) throw new AipptBadRequestException("主可视化元素 binding 必须为visual");
			}
			else if (element.has("binding")) {
				if (!"text".equals(type) || !element.path("binding").isTextual() || !BINDING.matcher(element.path("binding").asText()).matches()) {
					throw new AipptBadRequestException("模板元素 binding 不受支持");
				}
				validateTextCapacity(element);
			}
			if ("image".equals(type)) requiredText(element, "src");
		}
		if (visualLayout != (visualElements == 1)) throw new AipptBadRequestException("仅主可视化版式必须且只能包含一个visual元素");
	}

	private void validateTextCapacity(JsonNode element) {
		if (!element.path("fontSize").isNumber() || !element.path("maxChars").isIntegralNumber()
				|| !element.path("minFontSize").isNumber()) {
			throw new AipptBadRequestException("模板动态文本必须声明 fontSize、maxChars 和 minFontSize");
		}
		int maxChars = element.path("maxChars").asInt();
		double fontSize = element.path("fontSize").asDouble();
		double minFontSize = element.path("minFontSize").asDouble();
		if (maxChars < 1 || minFontSize <= 0D || minFontSize > fontSize) {
			throw new AipptBadRequestException("模板动态文本容量约束无效");
		}
	}

	private void validateTreeSafety(JsonNode node, int depth, String fieldName, JsonNode parent) {
		if (depth > AipptConstants.TEMPLATE_JSON_MAX_DEPTH) throw new AipptBadRequestException("模板 JSON 嵌套深度超限");
		if (node.isTextual()) {
			String value = node.textValue();
			if (value.length() > AipptConstants.TEMPLATE_JSON_MAX_STRING_LENGTH) throw new AipptBadRequestException("模板 JSON 字符串超限");
			String lower = value.toLowerCase(Locale.ROOT);
			if (lower.contains("<script") || lower.contains("javascript:") || lower.contains("pptxgen")
					|| lower.startsWith("data:") || lower.startsWith("blob:") || lower.startsWith("base64")
					|| lower.startsWith("ftp:") || lower.startsWith("http:") || lower.startsWith("https:")
					|| lower.startsWith("//")) {
				throw new AipptBadRequestException("模板不得包含 HTML、脚本或编译器方法名");
			}
			resourceValidator.validateText(value, fieldName, parent);
		}
		else if (node.isObject()) {
			node.fields().forEachRemaining(entry -> validateTreeSafety(entry.getValue(), depth + 1, entry.getKey(), node));
		}
		else if (node.isArray()) {
			node.elements().forEachRemaining(child -> validateTreeSafety(child, depth + 1, fieldName, parent));
		}
	}

	private String requiredText(JsonNode node, String field) {
		String value = node.path(field).isTextual() ? node.path(field).asText() : null;
		if (StrUtil.isBlank(value)) throw new AipptBadRequestException("模板字段 " + field + " 不能为空");
		return value;
	}

	private String sha256(byte[] normalized) {
		try { return java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(normalized)); }
		catch (NoSuchAlgorithmException exception) { throw new IllegalStateException("JDK 不支持 SHA-256", exception); }
	}
}
