package com.shiwensoft.frame.aigc.support.datareport;

import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.EscapeUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.dto.AiDataReportSource;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;
import org.jsoup.parser.Tag;
import org.jsoup.parser.TagSet;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 将正文 HTML、后台外壳模板和冻结图表渲染为完整报告。
 */
@Component
public class AiDataReportRenderer {

	private static final Set<String> THEMES = Set.of("tech-blue", "business-gray", "fresh-green");

	private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

	private static final String TEMPLATE_PATH = "static/ai-data-report/report-template.html";

	private static final String BASE_STYLE_PATH = "static/ai-data-report/report-base.css";

	private static final String CHART_TEMPLATE_PATH = "static/ai-data-report/chart-template.html";

	private static final String CHART_INITIALIZER_PATH = "static/ai-data-report/chart-initializer.js";

	private static final String ECHARTS_PATH =
			"META-INF/resources/webjars/echarts/6.1.0/dist/echarts.min.js";

	private static final Pattern PLACEHOLDER_PATTERN =
			Pattern.compile("\\{\\{([A-Za-z][A-Za-z0-9]*)}}");

	public String normalizeTheme(String themeCode) {
		return themeCode != null && THEMES.contains(themeCode) ? themeCode : "business-gray";
	}

	/**
	 * 使用最新后台模板渲染当前正文。图表只读取报告冻结快照，不查询聊天记录。
	 * @param bodyHtml 正文 HTML
	 * @param title 后台主标题
	 * @param datasetName 数据集名称
	 * @param themeCode 主题
	 * @param generatedTime 生成时间
	 * @param sources 冻结素材
	 * @return 完整 HTML
	 */
	public String render(String bodyHtml, String title, String datasetName, String themeCode,
			LocalDateTime generatedTime, List<AiDataReportSource> sources) {
		String theme = normalizeTheme(themeCode);
		String renderedBody = renderCharts(bodyHtml, sources);
		Map<String, String> values = new LinkedHashMap<>();
		values.put("title", escape(title));
		values.put("datasetName", escape(datasetName));
		values.put("generatedTime",
				escape(generatedTime == null ? StrUtil.EMPTY : TIME_FORMATTER.format(generatedTime)));
		values.put("echartsJs", inlineScript(loadResource(ECHARTS_PATH)));
		values.put("baseCss", loadResource(BASE_STYLE_PATH));
		values.put("themeCss", loadResource("static/ai-data-report/templates/" + theme + ".css"));
		values.put("bodyHtml", renderedBody);
		values.put("chartInitializer", inlineScript(loadResource(CHART_INITIALIZER_PATH)));
		return renderTemplate(loadResource(TEMPLATE_PATH), values);
	}

	private String renderCharts(String bodyHtml, List<AiDataReportSource> sources) {
		Map<String, AiDataReportSource> sourceMap = new LinkedHashMap<>();
		for (AiDataReportSource source : sources) {
			if (source.getRecordId() != null && MapUtil.isNotEmpty(source.getChartOption())) {
				sourceMap.put(String.valueOf(source.getRecordId()), source);
			}
		}

		// 保留自闭合图表占位符之后的正文，同时支持显式结束标签。
		Parser parser = Parser.htmlParser().tagSet(TagSet.Html().add(new Tag("report-chart").set(Tag.SelfClose)));
		Document document = Document.createShell(StrUtil.EMPTY);
		document.parser(parser);
		document.body().insertChildren(0,
				parser.parseFragmentInput(StrUtil.nullToEmpty(bodyHtml), document.body(), StrUtil.EMPTY));
		document.outputSettings().prettyPrint(false);
		int index = 0;
		for (Element placeholder : List.copyOf(document.body().select("report-chart"))) {
			AiDataReportSource source = sourceMap.get(placeholder.attr("data-record-id"));
			if (source == null) {
				placeholder.remove();
				continue;
			}
			placeholder.before(chart(source, ++index));
			placeholder.remove();
		}
		return document.body().html();
	}

	private String chart(AiDataReportSource source, int index) {
		String recordId = String.valueOf(source.getRecordId());
		String containerId = "report-echart-" + recordId + "-" + index;
		String optionId = containerId + "-option";
		String title = StrUtil.blankToDefault(source.getQuestion(), "数据图表");
		Map<String, String> values = new LinkedHashMap<>();
		values.put("recordId", recordId);
		values.put("containerId", containerId);
		values.put("optionId", optionId);
		values.put("chartTitle", escape(title));
		values.put("chartOption", safeJson(source.getChartOption()));
		return renderTemplate(loadResource(CHART_TEMPLATE_PATH), values);
	}

	private String safeJson(LinkedHashMap<String, Object> option) {
		return JSONUtil.toJsonStr(option)
			.replace("<", "\\u003c")
			.replace(">", "\\u003e")
			.replace("&", "\\u0026")
			.replace("\u2028", "\\u2028")
			.replace("\u2029", "\\u2029");
	}

	private String loadResource(String path) {
		ClassPathResource resource = new ClassPathResource(path);
		try {
			return resource.getContentAsString(StandardCharsets.UTF_8);
		}
		catch (IOException exception) {
			throw new IllegalStateException("数据报告模板加载失败: " + path, exception);
		}
	}

	private String renderTemplate(String template, Map<String, String> values) {
		Matcher matcher = PLACEHOLDER_PATTERN.matcher(template);
		StringBuilder result = new StringBuilder();
		while (matcher.find()) {
			String value = values.get(matcher.group(1));
			matcher.appendReplacement(result,
					Matcher.quoteReplacement(value == null ? matcher.group() : value));
		}
		matcher.appendTail(result);
		return result.toString();
	}

	private String inlineScript(String script) {
		return StrUtil.replaceIgnoreCase(script, "</script", "<\\/script");
	}

	private String escape(Object value) {
		return EscapeUtil.escapeHtml4(value == null ? StrUtil.EMPTY : String.valueOf(value));
	}
}
