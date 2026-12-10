package com.shiwensoft.frame.aigc.support.datareport;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.dto.AiDataReportSource;
import com.shiwensoft.frame.common.core.exception.CheckedException;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Attribute;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;
import org.jsoup.parser.Tag;
import org.jsoup.parser.TagSet;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 规范大模型或编辑器提交的数据报告正文。
 */
@Component
public class AiDataReportBodyProcessor {

	private static final Set<String> ALLOWED_TAGS = Set.of(
			"section", "article", "div", "h2", "h3", "h4", "p", "span", "strong", "em", "small",
			"ul", "ol", "li", "blockquote", "hr", "br", "table", "thead", "tbody", "tfoot", "tr",
			"th", "td", "caption", "report-chart");

	private static final Set<String> ALLOWED_CLASSES = Set.of(
			"report-section", "section-title", "section-description", "kpi-grid", "kpi-card",
			"kpi-label", "kpi-value", "data-grid", "two-column", "three-column", "table-card",
			"data-table", "analysis-note", "highlight", "metric-positive", "metric-negative",
			"report-chart-placeholder", "mceNonEditable");

	private static final Set<String> FORBIDDEN_TAGS = Set.of(
			"script", "style", "link", "meta", "title", "iframe", "object", "embed", "form", "input", "button");

	private static final Set<String> URL_ATTRIBUTES = Set.of(
			"href", "src", "xlink:href", "cite", "action", "formaction", "poster");

	private static final Pattern ASCII_CONTROL_OR_SPACE = Pattern.compile("[\\x00-\\x20\\x7f]+");

	/**
	 * 对模型输出执行严格的正文协议规范化，并补回遗漏的原始图表。
	 * @param rawHtml 模型原始输出
	 * @param sources 冻结素材
	 * @return 可保存的正文 HTML
	 */
	public String normalizeGenerated(String rawHtml, List<AiDataReportSource> sources) {
		Document document = parseBody(rawHtml);
		Element body = document.body();
		body.select(CollUtil.join(FORBIDDEN_TAGS, StrUtil.COMMA)).remove();
		for (Element element : List.copyOf(body.getAllElements())) {
			if (element == body) {
				continue;
			}
			if (!ALLOWED_TAGS.contains(element.normalName())) {
				element.unwrap();
				continue;
			}
			normalizeGeneratedAttributes(element);
		}
		normalizeCharts(body, sources, true);
		return requireContent(body);
	}

	/**
	 * 编辑器只保存正文。保留用户的富文本样式，但清除可执行元素并规范图表引用。
	 * @param rawHtml 编辑器提交内容
	 * @param sources 冻结素材
	 * @return 可保存的正文 HTML
	 */
	public String normalizeEdited(String rawHtml, List<AiDataReportSource> sources) {
		Document document = parseBody(rawHtml);
		Element body = document.body();
		body.select(CollUtil.join(FORBIDDEN_TAGS, StrUtil.COMMA)).remove();
		for (Element element : body.getAllElements()) {
			for (Attribute attribute : List.copyOf(element.attributes().asList())) {
				String name = attribute.getKey().toLowerCase();
				if (name.startsWith("on") || "srcdoc".equals(name)
						|| hasUnsafeStyle(name, attribute.getValue())
						|| hasUnsafeUrl(name, attribute.getValue())) {
					element.removeAttr(attribute.getKey());
				}
			}
		}
		normalizeCharts(body, sources, false);
		return requireContent(body);
	}

	private boolean hasUnsafeStyle(String name, String value) {
		if (!"style".equals(name)) {
			return false;
		}
		String normalized = normalizeUrl(value);
		return StrUtil.containsAny(normalized, "expression(", "javascript:", "vbscript:",
				"data:text/html", "data:image/svg+xml");
	}

	private boolean hasUnsafeUrl(String name, String value) {
		if (!URL_ATTRIBUTES.contains(name)) {
			return false;
		}
		String normalized = normalizeUrl(value);
		if (StrUtil.startWithAny(normalized, "javascript:", "vbscript:", "file:")) {
			return true;
		}
		if (!StrUtil.startWith(normalized, "data:")) {
			return false;
		}
		return !"src".equals(name) || !StrUtil.startWithAny(normalized,
				"data:image/png;base64,", "data:image/jpeg;base64,", "data:image/gif;base64,",
				"data:image/webp;base64,");
	}

	private String normalizeUrl(String value) {
		String normalized = ASCII_CONTROL_OR_SPACE.matcher(StrUtil.trim(value)).replaceAll(StrUtil.EMPTY);
		return normalized.toLowerCase(Locale.ROOT);
	}

	private Document parseBody(String rawHtml) {
		String html = StrUtil.trim(rawHtml);
		html = html.replaceFirst("(?is)^```(?:html)?\\s*", "")
			.replaceFirst("(?is)\\s*```$", "");
		// 保留自闭合图表占位符之后的正文，同时支持显式结束标签。
		Parser parser = Parser.htmlParser().tagSet(TagSet.Html().add(new Tag("report-chart").set(Tag.SelfClose)));
		Document document = Jsoup.parse(html, parser);
		document.outputSettings().prettyPrint(false);
		return document;
	}

	private void normalizeGeneratedAttributes(Element element) {
		for (Attribute attribute : List.copyOf(element.attributes().asList())) {
			String name = attribute.getKey();
			boolean tableAttribute = ("th".equals(element.normalName()) || "td".equals(element.normalName()))
					&& Set.of("data-source-field", "colspan", "rowspan").contains(name);
			boolean chartAttribute = "report-chart".equals(element.normalName())
					&& Set.of("data-record-id", "data-chart-title", "contenteditable").contains(name);
			if (!"class".equals(name) && !tableAttribute && !chartAttribute) {
				element.removeAttr(name);
			}
		}
		Set<String> normalizedClasses = new HashSet<>(element.classNames());
		normalizedClasses.retainAll(ALLOWED_CLASSES);
		element.classNames(normalizedClasses);
	}

	private void normalizeCharts(Element body, List<AiDataReportSource> sources, boolean appendMissing) {
		Map<String, AiDataReportSource> chartSources = new LinkedHashMap<>();
		for (AiDataReportSource source : sources) {
			if (source.getRecordId() != null && MapUtil.isNotEmpty(source.getChartOption())) {
				chartSources.put(String.valueOf(source.getRecordId()), source);
			}
		}

		Set<String> used = new HashSet<>();
		for (Element placeholder : List.copyOf(body.select("report-chart"))) {
			String recordId = StrUtil.trim(placeholder.attr("data-record-id"));
			AiDataReportSource source = chartSources.get(recordId);
			if (source == null || !used.add(recordId)) {
				placeholder.remove();
				continue;
			}
			preparePlaceholder(placeholder, source);
		}

		if (!appendMissing || used.size() == chartSources.size()) {
			return;
		}
		Element recovery = body.appendElement("section").addClass("report-section");
		recovery.appendElement("h2").addClass("section-title").text("补充数据图表");
		for (Map.Entry<String, AiDataReportSource> entry : chartSources.entrySet()) {
			if (used.add(entry.getKey())) {
				Element placeholder = recovery.appendElement("report-chart");
				placeholder.attr("data-record-id", entry.getKey());
				preparePlaceholder(placeholder, entry.getValue());
			}
		}
	}

	private void preparePlaceholder(Element placeholder, AiDataReportSource source) {
		placeholder.clearAttributes();
		placeholder.attr("data-record-id", String.valueOf(source.getRecordId()));
		placeholder.attr("data-chart-title", StrUtil.blankToDefault(source.getQuestion(), "数据图表"));
		placeholder.attr("contenteditable", "false");
		placeholder.addClass("report-chart-placeholder");
		placeholder.addClass("mceNonEditable");
		placeholder.empty();
	}

	private String requireContent(Element body) {
		if (StrUtil.isBlank(body.text()) && CollUtil.isEmpty(body.select("report-chart"))) {
			throw new CheckedException("模型未生成有效的报告正文");
		}
		return body.html();
	}
}
