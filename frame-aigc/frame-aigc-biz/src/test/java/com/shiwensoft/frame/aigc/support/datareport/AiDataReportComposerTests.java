package com.shiwensoft.frame.aigc.support.datareport;

import cn.hutool.core.lang.Pair;
import com.shiwensoft.frame.aigc.dto.AiDataReportSource;
import com.shiwensoft.frame.aigc.service.AiAssistantService;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.response.ChatResponse;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AiDataReportComposerTests {

	@Test
	void composeLetsModelArrangeBodyWithoutSendingChartOption() {
		ModelProvider modelProvider = mock(ModelProvider.class);
		ChatModel chatModel = mock(ChatModel.class);
		when(modelProvider.getAiAssistant("chat-model-ref"))
			.thenReturn(new Pair<>(chatModel, mock(AiAssistantService.class)));
		when(chatModel.chat(any(ChatMessage[].class))).thenReturn(ChatResponse.builder()
			.aiMessage(AiMessage.from("""
					```html
					<section class="report-section">
						<h2 class="section-title">区域销售表现</h2>
						<report-chart data-record-id="10"></report-chart>
					</section>
					```
					"""))
			.build());
		PromptBuilder promptBuilder = mock(PromptBuilder.class);
		when(promptBuilder.doRender(eq("ai-data-report-system.st"), any()))
			.thenReturn("数据库系统提示词");
		when(promptBuilder.doRender(eq("ai-data-report-user.st"), any()))
			.thenAnswer(invocation -> {
				Map<String, Object> variables = invocation.getArgument(1);
				return "数据库用户提示词\n" + variables.get("reportData");
			});
		AiDataReportSource source = chartSource();
		AiDataReportComposer composer =
				new AiDataReportComposer(modelProvider, new AiDataReportBodyProcessor(), promptBuilder);

		String bodyHtml = composer.compose("chat-model-ref", "销售报告", "重点关注区域差异", "销售数据",
				List.of(source));

		assertThat(bodyHtml)
			.contains("区域销售表现")
			.contains("data-record-id=\"10\"")
			.doesNotContain("```");
		ArgumentCaptor<ChatMessage[]> messages = ArgumentCaptor.forClass(ChatMessage[].class);
		verify(modelProvider).getAiAssistant("chat-model-ref");
		verify(chatModel).chat(messages.capture());
		assertThat(((SystemMessage) messages.getValue()[0]).text()).isEqualTo("数据库系统提示词");
		String userPrompt = ((UserMessage) messages.getValue()[1]).singleText();
		assertThat(userPrompt)
			.contains("\"sourceId\": 10")
			.contains("\"region_code\": \"华东\"")
			.contains("\"sale_amt\": 120")
			.contains("report-chart")
			.doesNotContain("\"answer\"")
			.doesNotContain("错误覆盖值")
			.doesNotContain("999")
			.doesNotContain("机密图表标题")
			.doesNotContain("\"series\"");
	}

	@Test
	void generatedBodyRemovesExecutableContentAndRestoresMissingCharts() {
		AiDataReportBodyProcessor processor = new AiDataReportBodyProcessor();
		String bodyHtml = processor.normalizeGenerated("""
				<html><head><style>body{display:none}</style></head><body>
				<main><section class="report-section unknown" style="color:red" onclick="alert(1)">
					<h2 class="section-title">经营分析</h2>
					<script>alert(1)</script>
				</section></main>
				</body></html>
				""", List.of(chartSource()));

		assertThat(bodyHtml)
			.contains("经营分析")
			.contains("补充数据图表")
			.contains("data-record-id=\"10\"")
			.doesNotContain("script")
			.doesNotContain("style=")
			.doesNotContain("onclick")
			.doesNotContain("unknown");
	}

	@Test
	void editedBodyMayDeleteOriginalChartWithoutItBeingRestored() {
		AiDataReportBodyProcessor processor = new AiDataReportBodyProcessor();

		String bodyHtml = processor.normalizeEdited(
				"<section class=\"report-section\"><h2>仅保留正文</h2></section>",
				List.of(chartSource()));

		assertThat(bodyHtml)
			.contains("仅保留正文")
				.doesNotContain("report-chart");
	}

	@Test
	void editedBodyRemovesExecutableUrlsAndKeepsSafeFormatting() {
		AiDataReportBodyProcessor processor = new AiDataReportBodyProcessor();

		String bodyHtml = processor.normalizeEdited("""
				<section style="color: red" onclick="alert(1)">
					<a href="java&#x09;script:alert(1)">危险链接</a>
					<a href="https://example.com/report">安全链接</a>
					<img src="data:image/svg+xml;base64,PHN2Zz48L3N2Zz4=">
					<img src="data:image/png;base64,iVBORw0KGgo=">
				</section>
				""", List.of());

		assertThat(bodyHtml)
			.contains("style=\"color: red\"", "href=\"https://example.com/report\"",
					"src=\"data:image/png;base64,iVBORw0KGgo=\"")
			.doesNotContain("onclick", "javascript:", "data:image/svg+xml");
	}

	@Test
	void reportChartClosingSyntaxPreservesFollowingContent() {
		AiDataReportBodyProcessor processor = new AiDataReportBodyProcessor();
		AiDataReportRenderer renderer = new AiDataReportRenderer();
		List<AiDataReportSource> sources = List.of(chartSource());
		for (String ending : List.of(" />", "></report-chart>")) {
			String body = "<section><report-chart data-record-id=\"10\"" + ending
					+ "<p>图表之后的分析</p><table><tbody><tr><td>120</td></tr></tbody></table></section>";
			String generated = processor.normalizeGenerated(body, sources);
			String edited = processor.normalizeEdited(body, sources);
			for (String candidate : List.of(body, generated, edited)) {
				assertThat(candidate).contains("<p>图表之后的分析</p>", "<td>120</td>");
				String rendered = renderer.render(candidate, "报告", "数据", "tech-blue", null, sources);
				assertThat(rendered).contains("<p>图表之后的分析</p>", "<td>120</td>", "report-echart-10-1")
					.doesNotContain("<report-chart");
			}
		}
	}

	@Test
	void rendererUsesLatestShellAndFrozenEchartsOption() {
		AiDataReportSource source = chartSource();
		String bodyHtml = """
				<section class="report-section">
					<h2 class="section-title">区域销售表现</h2>
					<report-chart data-record-id="10"></report-chart>
				</section>
				""";

		String html = new AiDataReportRenderer().render(bodyHtml, "销售报告", "销售数据",
				"tech-blue", LocalDateTime.of(2026, 7, 24, 9, 0), List.of(source));

		assertThat(html)
			.contains("<h1>销售报告</h1>")
			.contains("PIGX AI 数据报告")
			.contains("t.version=\"6.1.0\"")
			.contains("window.echarts")
			.contains("class=\"report-echart\"")
			.contains("\"name\":\"收入\"")
			.contains("width: 210mm")
			.contains("size: A4 portrait")
			.contains("\\u003c/script\\u003e")
			.doesNotContain("src=\"http")
			.doesNotContain("<report-chart")
			.doesNotContain("{{");
		assertThat(org.jsoup.Jsoup.parse(html)
			.select("script[src^=http],link[href^=http],img[src^=http]")).isEmpty();
	}

	@Test
	void rendererDoesNotReinterpretPlaceholderTextFromChartTitle() {
		AiDataReportSource source = chartSource();
		source.setQuestion("标题 {{chartOption}}");

		String html = new AiDataReportRenderer().render(
				"<report-chart data-record-id=\"10\"></report-chart>",
				"销售报告", "销售数据", "tech-blue",
				LocalDateTime.of(2026, 7, 24, 9, 0), List.of(source));

		org.jsoup.nodes.Document document = org.jsoup.Jsoup.parse(html);
		assertThat(document.selectFirst(".report-echart").attr("aria-label"))
			.isEqualTo("标题 {{chartOption}}");
		assertThat(document.selectFirst(".report-echart").hasAttr("onmouseover")).isFalse();
		assertThat(html).doesNotContain("onmouseover=");
	}

	private static AiDataReportSource chartSource() {
		AiDataReportSource source = new AiDataReportSource();
		source.setRecordId(10L);
		source.setQuestion("各区域销售额");
		source.setAnswer("""
				| 区域 | 销售额 |
				| --- | --- |
				| 错误覆盖值 | 999 |
				""");
		source.setChartType("1");
		LinkedHashMap<String, Object> row = new LinkedHashMap<>();
		row.put("region_code", "华东");
		row.put("sale_amt", 120);
		source.setRows(List.of(row));
		LinkedHashMap<String, Object> option = new LinkedHashMap<>();
		option.put("title", Map.of("text", "机密图表标题</script>"));
		option.put("xAxis", Map.of("data", List.of("华东", "华南")));
		option.put("series", List.of(Map.of("name", "收入", "type", "line", "data", List.of(120, 80))));
		source.setChartOption(option);
		return source;
	}
}
