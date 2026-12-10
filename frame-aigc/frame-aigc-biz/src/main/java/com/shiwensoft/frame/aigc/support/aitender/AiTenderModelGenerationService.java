package com.shiwensoft.frame.aigc.support.aitender;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.aigc.constant.PromptCodeConstants;
import com.shiwensoft.frame.aigc.entity.AiTenderItemEntity;
import com.shiwensoft.frame.aigc.entity.AiTenderProjectEntity;
import com.shiwensoft.frame.aigc.entity.AiTenderSectionEntity;
import com.shiwensoft.frame.aigc.entity.AiTenderSourceEntity;
import com.shiwensoft.frame.aigc.enums.AiTenderItemTypeEnum;
import com.shiwensoft.frame.aigc.enums.AiTenderRiskSeverityEnum;
import com.shiwensoft.frame.aigc.service.AiAssistantService;
import com.shiwensoft.frame.aigc.service.AiNoMemoryStreamAssistantService;
import com.shiwensoft.frame.aigc.support.exception.AiTenderBadRequestException;
import com.shiwensoft.frame.aigc.support.exception.AiTenderDataException;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.structured.StructuredOutputRequestBuilder;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.json.JsonSchema;
import dev.langchain4j.model.chat.response.ChatResponse;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.tuple.Triple;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AI 投标模型调用边界。
 * <p>
 * 系统/业务提示词统一经 {@link PromptBuilder} 从提示词管理（{@code ai_prompt_template}）加载并渲染，
 * 编码见 {@link PromptCodeConstants} 的 AI_TENDER_* 常量。
 * </p>
 */
@Component
@RequiredArgsConstructor
public class AiTenderModelGenerationService {

	private static final int MAX_MODEL_INPUT_CHARS = 2_000_000;

	private static final int MAX_MODEL_DATA_CHARS = 1_500_000;

	private static final int MAX_SECTION_OUTPUT_CHARS = 500_000;

	private static final int MAX_SECTION_OUTPUT_BYTES = 2 * 1024 * 1024;

	private static final Duration WRITE_TIMEOUT = Duration.ofMinutes(10);

	/** 招标源文件解析正文 */
	private static final String VAR_SOURCE_TEXT = "sourceText";

	/** 已有解读内容 */
	private static final String VAR_INTERPRETATION_CONTENT = "interpretationContent";

	/** 结构化条目 JSON */
	private static final String VAR_REQUIREMENT_ITEMS = "requirementItems";

	/** 当前任务临时召回的引用资料 */
	private static final String VAR_REFERENCE_CONTEXT = "referenceContext";

	/** 章节上下文 JSON */
	private static final String VAR_SECTION_CONTEXT = "sectionContext";

	/** 合规检查输入 JSON */
	private static final String VAR_CHECK_INPUT = "checkInput";

	/** 信息图输入 JSON */
	private static final String VAR_INFOGRAPHIC_INPUT = "infographicInput";

	private final ModelProvider modelProvider;

	private final AiTenderStructuredOutputParser outputParser;

	private final ObjectMapper objectMapper;

	private final StructuredOutputRequestBuilder structuredOutputRequestBuilder;

	/**
	 * 解读招标文件。
	 * @param modelName 模型名称
	 * @param source 招标源文件
	 * @return 结构化解读
	 */
	public AiTenderStructuredOutputParser.InterpretationResult interpret(String modelName,
			AiTenderSourceEntity source) {
		addToInputBudget(0, sourceText(source));
		String systemPrompt = PromptBuilder.render(PromptCodeConstants.AI_TENDER_INTERPRET_SYSTEM);
		String userPrompt = PromptBuilder.render(PromptCodeConstants.AI_TENDER_INTERPRET_USER,
				Map.of(VAR_SOURCE_TEXT, sourceText(source)));
		return outputParser.parseInterpretation(
				structured(modelName, systemPrompt, userPrompt, AiTenderStructuredOutputSchemas.INTERPRETATION));
	}

	/**
	 * 提取招标要求、评分项与废标项。
	 * @param modelName 模型名称
	 * @param source 招标源文件
	 * @param interpretationContent 已有解读
	 * @return 结构化条目
	 */
	public AiTenderStructuredOutputParser.ExtractionResult extract(String modelName, AiTenderSourceEntity source,
			String interpretationContent) {
		long inputChars = addToInputBudget(0, interpretationContent);
		addToInputBudget(inputChars, sourceText(source));
		String systemPrompt = PromptBuilder.render(PromptCodeConstants.AI_TENDER_EXTRACT_SYSTEM);
		String userPrompt = PromptBuilder.render(PromptCodeConstants.AI_TENDER_EXTRACT_USER,
				Map.of(VAR_INTERPRETATION_CONTENT, StrUtil.nullToEmpty(interpretationContent), VAR_SOURCE_TEXT,
						sourceText(source)));
		return outputParser.parseExtraction(structured(modelName, systemPrompt, bounded(userPrompt),
				AiTenderStructuredOutputSchemas.EXTRACTION));
	}

	/**
	 * 根据结构化条目生成标书大纲。
	 * @param modelName 模型名称
	 * @param requirementItems 招标条目
	 * @return 标书大纲
	 */
	public AiTenderStructuredOutputParser.OutlineResult outline(String modelName,
			List<AiTenderItemEntity> requirementItems, String referenceContext) {
		addItemsToInputBudget(0, requirementItems);
		String systemPrompt = PromptBuilder.render(PromptCodeConstants.AI_TENDER_OUTLINE_SYSTEM);
		String userPrompt = PromptBuilder.render(PromptCodeConstants.AI_TENDER_OUTLINE_USER,
				Map.of(VAR_REQUIREMENT_ITEMS, writeJson(modelItems(requirementItems), "招标要求"),
						VAR_REFERENCE_CONTEXT, StrUtil.nullToEmpty(referenceContext)));
		return outputParser.parseOutline(
				structured(modelName, systemPrompt, bounded(userPrompt), AiTenderStructuredOutputSchemas.OUTLINE));
	}

	/**
	 * 撰写单个叶子章节。
	 * @param modelName 模型名称
	 * @param project 项目
	 * @param source 招标源文件
	 * @param requirementItems 招标条目
	 * @param section 目标章节
	 * @param outline 完整大纲
	 * @return Markdown 正文
	 */
	public String writeSection(String modelName, AiTenderProjectEntity project, AiTenderSourceEntity source,
			List<AiTenderItemEntity> requirementItems, AiTenderSectionEntity section,
			List<AiTenderSectionEntity> outline, String referenceContext) {
		long inputChars = addItemsToInputBudget(0, requirementItems);
		inputChars = addToInputBudget(inputChars, project.getProjectName());
		inputChars = addToInputBudget(inputChars, sourceText(source));
		inputChars = addToInputBudget(inputChars, section.getSectionNo());
		inputChars = addToInputBudget(inputChars, section.getTitle());
		inputChars = addToInputBudget(inputChars, section.getPlanJson());
		for (AiTenderSectionEntity outlineSection : outline) {
			inputChars = addToInputBudget(inputChars, outlineSection.getSectionNo());
			inputChars = addToInputBudget(inputChars, outlineSection.getTitle());
		}
		Map<String, Object> context = new LinkedHashMap<>();
		context.put("projectName", project.getProjectName());
		context.put("sectionNo", section.getSectionNo());
		context.put("sectionTitle", section.getTitle());
		context.put("planJson", section.getPlanJson());
		context.put("sourceItemId", section.getSourceItemId());
		context.put("outline", outline.stream().map(ModelSectionOutline::from).toList());
		context.put("requirements", modelItems(requirementItems));
		String systemPrompt = PromptBuilder.render(PromptCodeConstants.AI_TENDER_WRITE_SECTION_SYSTEM);
		String userPrompt = PromptBuilder.render(PromptCodeConstants.AI_TENDER_WRITE_SECTION_USER,
				Map.of(VAR_SECTION_CONTEXT, writeJson(context, "章节上下文"), VAR_SOURCE_TEXT, sourceText(source),
						VAR_REFERENCE_CONTEXT, StrUtil.nullToEmpty(referenceContext)));
		return streamText(modelName, systemPrompt, bounded(userPrompt));
	}

	/**
	 * 检查正文与废标条款之间的合规风险。
	 * @param modelName 模型名称
	 * @param disqualificationItems 废标条目
	 * @param sections 标书章节
	 * @return 风险列表
	 */
	public AiTenderStructuredOutputParser.RiskResult check(String modelName,
			List<AiTenderItemEntity> disqualificationItems, List<AiTenderSectionEntity> sections) {
		long inputChars = addItemsToInputBudget(0, disqualificationItems);
		for (AiTenderSectionEntity section : sections) {
			inputChars = addToInputBudget(inputChars, section.getSectionNo());
			inputChars = addToInputBudget(inputChars, section.getTitle());
			inputChars = addToInputBudget(inputChars, section.getContentMd());
		}
		String systemPrompt = PromptBuilder.render(PromptCodeConstants.AI_TENDER_CHECK_SYSTEM);
		Map<String, Object> input = new LinkedHashMap<>();
		input.put("disqualificationItems", modelItems(disqualificationItems));
		input.put("writtenSections", sections.stream()
			.filter(section -> StrUtil.isNotBlank(section.getContentMd()))
			.map(WrittenSectionPayload::from)
			.toList());
		String userPrompt = PromptBuilder.render(PromptCodeConstants.AI_TENDER_CHECK_USER,
				Map.of(VAR_CHECK_INPUT, writeJson(input, "合规检查输入")));
		return outputParser.parseRisks(
				structured(modelName, systemPrompt, bounded(userPrompt), AiTenderStructuredOutputSchemas.RISKS));
	}

	/**
	 * 根据当前章节标题与正文判断并生成标书信息图语法。
	 * @param modelName 模型名称
	 * @param section 当前章节
	 * @return 信息图计划；不适合配图时 eligible 为 false
	 */
	public InfographicResult infographic(String modelName, AiTenderSectionEntity section) {
		Map<String, Object> input = new LinkedHashMap<>();
		input.put("sectionNo", section.getSectionNo());
		input.put("sectionTitle", section.getTitle());
		input.put("contentMd", section.getContentMd());
		String systemPrompt = PromptBuilder.render(PromptCodeConstants.AI_TENDER_INFOGRAPHIC_SYSTEM);
		String userPrompt = PromptBuilder.render(PromptCodeConstants.AI_TENDER_INFOGRAPHIC_USER,
				Map.of(VAR_INFOGRAPHIC_INPUT, writeJson(input, "信息图输入")));
		String output = structured(modelName, systemPrompt, bounded(userPrompt),
				AiTenderStructuredOutputSchemas.INFOGRAPHIC);
		AiTenderStructuredOutputParser.InfographicOutput result = outputParser.parseInfographic(output);
		if (!result.eligible()) {
			return new InfographicResult(false, null, null, null, null);
		}
		if (StrUtil.isBlank(result.title()) || StrUtil.isBlank(result.syntax())
				|| !StrUtil.startWith(StrUtil.trim(result.syntax()), "infographic ")
				|| containsExternalResource(result.syntax())) {
			throw new AiTenderDataException("模型返回的信息图语法无效");
		}
		return new InfographicResult(true, StrUtil.trim(result.title()), StrUtil.trim(result.reason()),
				StrUtil.trim(result.anchorText()), StrUtil.trim(result.syntax()));
	}

	private String structured(String modelName, String systemPrompt, String userPrompt, JsonSchema schema) {
		Triple<ChatModel, AiAssistantService, String> assistant = modelProvider.getAiJSONAssistant(modelName);
		ChatRequest request = structuredOutputRequestBuilder.build(assistant.getRight(), systemPrompt,
				bounded(userPrompt), schema);
		ChatResponse response = assistant.getLeft().chat(request);
		if (response == null || response.aiMessage() == null) {
			throw new AiTenderDataException("模型未返回结构化结果");
		}
		String text = response.aiMessage().text();
		if (StrUtil.isBlank(text)) {
			throw new AiTenderDataException("模型返回的结构化结果为空");
		}
		return text;
	}

	private String streamText(String modelName, String systemPrompt, String userPrompt) {
		AiNoMemoryStreamAssistantService assistant = modelProvider.getAiNoMemoryStreamAssistant(modelName).getValue();
		BoundedText output = assistant.chat(systemPrompt, bounded(userPrompt))
			.reduce(new BoundedText(), BoundedText::append)
			.block(WRITE_TIMEOUT);
		if (output == null || StrUtil.isBlank(output.value())) {
			throw new AiTenderDataException("模型返回的章节正文为空");
		}
		return StrUtil.trim(output.value());
	}

	private List<ModelItemPayload> modelItems(List<AiTenderItemEntity> items) {
		if (CollUtil.isEmpty(items)) {
			return List.of();
		}
		return items.stream().map(ModelItemPayload::from).toList();
	}

	private long addItemsToInputBudget(long total, List<AiTenderItemEntity> items) {
		if (CollUtil.isEmpty(items)) {
			return total;
		}
		long inputChars = total;
		for (AiTenderItemEntity item : items) {
			inputChars = addToInputBudget(inputChars, item.getTitle());
			inputChars = addToInputBudget(inputChars, item.getContent());
			inputChars = addToInputBudget(inputChars,
					item.getSeverity() == null ? null : item.getSeverity().name());
			inputChars = addToInputBudget(inputChars, item.getEvidenceText());
			inputChars = addToInputBudget(inputChars, item.getSourceLocator());
		}
		return inputChars;
	}

	private long addToInputBudget(long total, String value) {
		long updated = total + StrUtil.length(value);
		if (updated > MAX_MODEL_DATA_CHARS) {
			throw new AiTenderBadRequestException(
					"模型业务输入内容超过 " + MAX_MODEL_DATA_CHARS + " 个字符，请精简后重试");
		}
		return updated;
	}

	private String sourceText(AiTenderSourceEntity source) {
		if (source == null || StrUtil.isBlank(source.getParsedContent())) {
			throw new AiTenderDataException("招标源文件解析正文不存在");
		}
		return bounded(source.getParsedContent());
	}

	private String bounded(String value) {
		if (value == null) {
			return StrUtil.EMPTY;
		}
		if (value.length() > MAX_MODEL_INPUT_CHARS) {
			throw new AiTenderBadRequestException("模型输入内容超过 " + MAX_MODEL_INPUT_CHARS + " 个字符，请精简后重试");
		}
		return value;
	}

	private String writeJson(Object value, String name) {
		try {
			return objectMapper.writeValueAsString(value);
		}
		catch (JsonProcessingException exception) {
			throw new AiTenderDataException(name + "序列化失败", exception);
		}
	}

	private boolean containsExternalResource(String syntax) {
		String lower = syntax.toLowerCase(java.util.Locale.ROOT);
		return StrUtil.containsAny(lower, "http://", "https://", "javascript:", "<script", "<iframe", "@import");
	}

	private static final class BoundedText {
		private final StringBuilder value = new StringBuilder();
		private long bytes;

		private BoundedText append(String chunk) {
			if (StrUtil.isEmpty(chunk)) {
				return this;
			}
			bytes += chunk.getBytes(StandardCharsets.UTF_8).length;
			if (bytes > MAX_SECTION_OUTPUT_BYTES || (long) value.length() + chunk.length() > MAX_SECTION_OUTPUT_CHARS) {
				throw new AiTenderBadRequestException("模型生成的章节正文超过大小限制");
			}
			value.append(chunk);
			return this;
		}

		private String value() {
			return value.toString();
		}
	}

	private record ModelItemPayload(Long id, AiTenderItemTypeEnum itemType, String title, String content,
			Boolean mandatory, BigDecimal maxScore, AiTenderRiskSeverityEnum severity, String evidenceText,
			String sourceLocator) {

		private static ModelItemPayload from(AiTenderItemEntity item) {
			return new ModelItemPayload(item.getId(), item.getItemType(), item.getTitle(), item.getContent(),
					item.getMandatory(), item.getMaxScore(), item.getSeverity(), item.getEvidenceText(),
					item.getSourceLocator());
		}

	}

	private record ModelSectionOutline(String sectionNo, String title, Integer level) {

		private static ModelSectionOutline from(AiTenderSectionEntity section) {
			return new ModelSectionOutline(section.getSectionNo(), section.getTitle(), section.getLevel());
		}

	}

	private record WrittenSectionPayload(String sectionNo, String title, String contentMd) {

		private static WrittenSectionPayload from(AiTenderSectionEntity section) {
			return new WrittenSectionPayload(section.getSectionNo(), section.getTitle(), section.getContentMd());
		}

	}

	/**
	 * 标书信息图生成结果。
	 */
	public record InfographicResult(boolean eligible, String title, String reason, String anchorText,
			String syntax) {
	}

}
