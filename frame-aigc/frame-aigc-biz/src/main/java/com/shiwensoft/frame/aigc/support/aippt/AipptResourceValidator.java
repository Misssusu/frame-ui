package com.shiwensoft.frame.aigc.support.aippt;

import com.fasterxml.jackson.databind.JsonNode;
import com.shiwensoft.frame.aigc.support.exception.AipptBadRequestException;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * AI 演示文稿 JSON、CSS 与 HTML/SVG 资源地址校验器。
 */
@Component
public class AipptResourceValidator {

	private static final Pattern CSS_URL = Pattern.compile("(?is)url\\s*\\(\\s*([^)]*?)\\s*\\)");

	private static final Pattern HTML_RESOURCE_ATTRIBUTE = Pattern.compile(
			"(?is)(?<![A-Za-z0-9_:-])(xlink:href|formaction|srcset|poster|action|data|src|href)\\s*=\\s*"
					+ "(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))");

	private static final Pattern DANGEROUS_HTML_TAG = Pattern
		.compile("(?is)^<\\s*/?\\s*(script|iframe|object|embed|style|link|meta|base)\\b");

	private static final Pattern DANGEROUS_CSS = Pattern
		.compile("(?is)(?:expression\\s*\\(|@import\\b|behavior\\s*:|-moz-binding\\s*:)");

	/**
	 * 递归校验 JSON 树中的直接资源字段和内嵌 CSS、HTML/SVG 资源。
	 * @param root JSON 根节点
	 */
	public void validateTree(JsonNode root) {
		validateTree(root, null, null);
	}

	/**
	 * 校验文本节点中的资源内容。
	 * @param value 文本值
	 * @param fieldName 当前字段名
	 * @param parentObject 当前字段所属对象
	 */
	public void validateText(String value, String fieldName, JsonNode parentObject) {
		validateEmbeddedResources(value);
		if (isResourceField(fieldName, parentObject)) {
			if ("srcset".equalsIgnoreCase(fieldName)) {
				validateSrcset(value);
			}
			else {
				validateAllowedResourceUri(value);
			}
		}
	}

	/**
	 * 校验单个资源地址，仅允许 HTTP、HTTPS 和平台绝对路径。
	 * @param value 资源地址
	 */
	public void validateAllowedResourceUri(String value) {
		String normalized = normalizeResource(value);
		boolean platformPath = normalized.startsWith("/") && !normalized.startsWith("//");
		if (!normalized.startsWith("http://") && !normalized.startsWith("https://") && !platformPath) {
			throw new AipptBadRequestException("资源地址必须使用HTTP、HTTPS或平台绝对路径");
		}
	}

	private void validateTree(JsonNode node, String fieldName, JsonNode parentObject) {
		if (node == null) {
			return;
		}
		if (node.isTextual()) {
			validateText(node.textValue(), fieldName, parentObject);
			return;
		}
		if (node.isObject()) {
			node.fields().forEachRemaining(entry -> validateTree(entry.getValue(), entry.getKey(), node));
		}
		else {
			node.elements().forEachRemaining(child -> validateTree(child, fieldName, parentObject));
		}
	}

	private boolean isResourceField(String fieldName, JsonNode parentObject) {
		if (fieldName == null) {
			return false;
		}
		String normalized = fieldName.toLowerCase(Locale.ROOT);
		if (normalized.equals("src") || normalized.equals("href") || normalized.equals("xlink:href")
				|| normalized.equals("srcset") || normalized.equals("poster") || normalized.equals("action")
				|| normalized.equals("formaction") || normalized.equals("url") || normalized.endsWith("url")
				|| normalized.equals("image") || normalized.equals("resource")) {
			return true;
		}
		return normalized.equals("target") && parentObject != null && parentObject.isObject()
				&& "web".equalsIgnoreCase(parentObject.path("type").asText());
	}

	private void validateEmbeddedResources(String value) {
		String decoded = HtmlUtils.htmlUnescape(value);
		if (DANGEROUS_CSS.matcher(decoded).find()) {
			throw new AipptBadRequestException("模板包含危险CSS表达式");
		}
		Matcher cssMatcher = CSS_URL.matcher(decoded);
		while (cssMatcher.find()) {
			validateAllowedResourceUri(stripOptionalQuotes(cssMatcher.group(1)));
		}

		int searchFrom = 0;
		while (searchFrom < decoded.length()) {
			int tagStart = decoded.indexOf('<', searchFrom);
			if (tagStart < 0) {
				break;
			}
			if (!isPotentialTagStart(decoded, tagStart)) {
				searchFrom = tagStart + 1;
				continue;
			}
			int tagEnd = findTagEnd(decoded, tagStart + 1);
			if (tagEnd < 0) {
				break;
			}
			if (!isHtmlTagStart(decoded, tagStart, tagEnd)) {
				searchFrom = tagStart + 1;
				continue;
			}
			if (decoded.charAt(tagStart + 1) != '/') {
				String tag = decoded.substring(tagStart, tagEnd + 1);
				validateHtmlSafety(tag);
				validateHtmlAttributes(tag);
			}
			searchFrom = tagEnd + 1;
		}
	}

	private void validateHtmlSafety(String tag) {
		if (DANGEROUS_HTML_TAG.matcher(tag).find()) {
			throw new AipptBadRequestException("模板包含不允许的HTML标签");
		}
		if (containsEventHandlerAttribute(tag)) {
			throw new AipptBadRequestException("模板包含不允许的事件属性");
		}
	}

	boolean containsEventHandlerAttribute(String tag) {
		int index = 1;
		while (index < tag.length() && isAsciiTagNamePart(tag.charAt(index))) {
			index++;
		}

		while (index < tag.length()) {
			index = skipWhitespace(tag, index);
			if (index >= tag.length() || tag.charAt(index) == '>') {
				return false;
			}
			if (tag.charAt(index) == '/') {
				index = skipWhitespace(tag, index + 1);
				if (index >= tag.length() || tag.charAt(index) == '>') {
					return false;
				}
			}

			int attributeStart = index;
			while (index < tag.length() && isHtmlAttributeNamePart(tag.charAt(index))) {
				index++;
			}
			if (attributeStart == index) {
				index++;
				continue;
			}
			String attributeName = tag.substring(attributeStart, index);
			if (attributeName.length() >= 2 && attributeName.regionMatches(true, 0, "on", 0, 2)) {
				return true;
			}

			index = skipWhitespace(tag, index);
			if (index >= tag.length() || tag.charAt(index) != '=') {
				continue;
			}
			index = skipWhitespace(tag, index + 1);
			if (index >= tag.length()) {
				return false;
			}
			char quote = tag.charAt(index);
			if (quote == '\'' || quote == '"') {
				index++;
				while (index < tag.length() && tag.charAt(index) != quote) {
					index++;
				}
				if (index < tag.length()) {
					index++;
				}
			}
			else {
				while (index < tag.length() && !Character.isWhitespace(tag.charAt(index))
						&& tag.charAt(index) != '>') {
					index++;
				}
			}
		}
		return false;
	}

	private int skipWhitespace(String value, int index) {
		while (index < value.length() && Character.isWhitespace(value.charAt(index))) {
			index++;
		}
		return index;
	}

	private boolean isHtmlAttributeNamePart(char value) {
		return !Character.isWhitespace(value) && value != '\0' && value != '"' && value != '\'' && value != '>'
				&& value != '/' && value != '=';
	}

	private boolean isPotentialTagStart(String value, int tagStart) {
		int index = tagStart + 1;
		if (index < value.length() && value.charAt(index) == '/') {
			index++;
		}
		if (index >= value.length() || !isAsciiLetter(value.charAt(index))) {
			return false;
		}
		index++;
		while (index < value.length() && isAsciiTagNamePart(value.charAt(index))) {
			index++;
		}
		if (index >= value.length()) {
			return false;
		}
		char delimiter = value.charAt(index);
		return Character.isWhitespace(delimiter) || delimiter == '/' || delimiter == '>';
	}

	private void validateHtmlAttributes(String tag) {
		Matcher attributeMatcher = HTML_RESOURCE_ATTRIBUTE.matcher(tag);
		int scannedTo = 0;
		char quote = 0;
		while (attributeMatcher.find()) {
			quote = scanQuoteState(tag, scannedTo, attributeMatcher.start(), quote);
			boolean outsideQuotedValue = quote == 0;
			quote = scanQuoteState(tag, attributeMatcher.start(), attributeMatcher.end(), quote);
			scannedTo = attributeMatcher.end();
			if (!outsideQuotedValue) {
				continue;
			}
			String attributeName = attributeMatcher.group(1);
			String attributeValue = firstNonNull(attributeMatcher.group(2), attributeMatcher.group(3),
					attributeMatcher.group(4));
			if ("srcset".equalsIgnoreCase(attributeName)) {
				validateSrcset(attributeValue);
			}
			else {
				validateAllowedResourceUri(attributeValue);
			}
		}
	}

	private char scanQuoteState(String value, int from, int to, char quote) {
		for (int index = from; index < to; index++) {
			char current = value.charAt(index);
			if (quote == 0 && (current == '\'' || current == '"')) {
				quote = current;
			}
			else if (current == quote) {
				quote = 0;
			}
		}
		return quote;
	}

	private void validateSrcset(String value) {
		String decoded = HtmlUtils.htmlUnescape(value).trim();
		if (hasDangerousPrefix(decoded)) {
			throw new AipptBadRequestException("资源地址必须使用HTTP、HTTPS或平台绝对路径");
		}
		for (String candidate : decoded.split(",", -1)) {
			String trimmed = candidate.trim();
			int descriptorStart = firstWhitespace(trimmed);
			String uri = descriptorStart < 0 ? trimmed : trimmed.substring(0, descriptorStart);
			validateAllowedResourceUri(uri);
		}
	}

	private boolean hasDangerousPrefix(String value) {
		String normalized = value.toLowerCase(Locale.ROOT);
		return normalized.startsWith("data:") || normalized.startsWith("blob:")
				|| normalized.startsWith("javascript:") || normalized.startsWith("base64:")
				|| normalized.startsWith("base64,");
	}

	private int firstWhitespace(String value) {
		for (int index = 0; index < value.length(); index++) {
			if (Character.isWhitespace(value.charAt(index))) {
				return index;
			}
		}
		return -1;
	}

	private boolean isHtmlTagStart(String value, int tagStart, int tagEnd) {
		int index = tagStart + 1;
		if (index < tagEnd && value.charAt(index) == '/') {
			index++;
		}
		if (index >= tagEnd || !isAsciiLetter(value.charAt(index))) {
			return false;
		}
		index++;
		while (index < tagEnd && isAsciiTagNamePart(value.charAt(index))) {
			index++;
		}
		char delimiter = value.charAt(index);
		return Character.isWhitespace(delimiter) || delimiter == '/' || delimiter == '>';
	}

	private boolean isAsciiLetter(char value) {
		return (value >= 'A' && value <= 'Z') || (value >= 'a' && value <= 'z');
	}

	private boolean isAsciiTagNamePart(char value) {
		return isAsciiLetter(value) || (value >= '0' && value <= '9') || value == ':' || value == '-';
	}

	private int findTagEnd(String value, int searchFrom) {
		char quote = 0;
		for (int index = searchFrom; index < value.length(); index++) {
			char current = value.charAt(index);
			if (quote == 0 && (current == '\'' || current == '"')) {
				quote = current;
			}
			else if (current == quote) {
				quote = 0;
			}
			else if (quote == 0 && current == '>') {
				return index;
			}
		}
		return -1;
	}

	private String normalizeResource(String value) {
		return HtmlUtils.htmlUnescape(value).trim().toLowerCase(Locale.ROOT);
	}

	private String stripOptionalQuotes(String value) {
		String stripped = value.trim();
		if (stripped.length() >= 2 && ((stripped.startsWith("\"") && stripped.endsWith("\""))
				|| (stripped.startsWith("'") && stripped.endsWith("'")))) {
			return stripped.substring(1, stripped.length() - 1).trim();
		}
		return stripped;
	}

	private String firstNonNull(String... values) {
		for (String value : values) {
			if (value != null) {
				return value;
			}
		}
		return "";
	}

}
