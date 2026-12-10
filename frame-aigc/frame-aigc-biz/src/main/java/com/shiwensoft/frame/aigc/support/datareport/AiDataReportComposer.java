package com.shiwensoft.frame.aigc.support.datareport;

import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.dto.AiDataReportSource;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.shiwensoft.frame.aigc.constant.PromptCodeConstants.AI_DATA_REPORT_SYSTEM;
import static com.shiwensoft.frame.aigc.constant.PromptCodeConstants.AI_DATA_REPORT_USER;

/**
 * 使用 AI 问数当前选择的聊天模型，将冻结的问数素材编排为报告正文 HTML。
 */
@Component
@RequiredArgsConstructor
public class AiDataReportComposer {

	private final ModelProvider modelProvider;

	private final AiDataReportBodyProcessor bodyProcessor;

	private final PromptBuilder promptBuilder;

	/**
	 * 调用指定聊天模型生成当前报告唯一的正文 HTML。
	 * @param modelName 模型引用
	 * @param title 报告主标题，仅作为分析上下文，不允许模型改写
	 * @param requirement 用户补充要求
	 * @param datasetName 数据集名称
	 * @param sources 冻结素材
	 * @return 规范后的正文 HTML
	 */
	public String compose(String modelName, String title, String requirement, String datasetName,
			List<AiDataReportSource> sources) {
		ChatModel chatModel = modelProvider.getAiAssistant(modelName).getKey();
		String systemPrompt = promptBuilder.doRender(AI_DATA_REPORT_SYSTEM, Map.of());
		String userPrompt = buildUserPrompt(title, requirement, datasetName, sources);
		String rawHtml = chatModel.chat(SystemMessage.from(systemPrompt), UserMessage.from(userPrompt))
			.aiMessage()
			.text();
		return bodyProcessor.normalizeGenerated(rawHtml, sources);
	}

	private String buildUserPrompt(String title, String requirement, String datasetName,
			List<AiDataReportSource> sources) {
		Map<String, Object> context = new LinkedHashMap<>();
		context.put("reportTitle", title);
		context.put("datasetName", datasetName);
		context.put("requirement", StrUtil.nullToEmpty(requirement));
		context.put("sources", sources.stream().map(this::modelSource).toList());
		return promptBuilder.doRender(AI_DATA_REPORT_USER,
				Map.of("reportData", JSONUtil.toJsonPrettyStr(context)));
	}

	private Map<String, Object> modelSource(AiDataReportSource source) {
		Map<String, Object> value = new LinkedHashMap<>();
		value.put("sourceId", source.getRecordId());
		value.put("question", source.getQuestion());
		value.put("rows", source.getRows());
		if (MapUtil.isNotEmpty(source.getChartOption())) {
			value.put("chartType", source.getChartType());
			value.put("chartPlaceholder", StrUtil.format(
					"<report-chart data-record-id=\"{}\"></report-chart>", source.getRecordId()));
		}
		return value;
	}
}
