package com.shiwensoft.frame.aigc.support.aippt;

import dev.langchain4j.model.chat.request.json.JsonArraySchema;
import dev.langchain4j.model.chat.request.json.JsonEnumSchema;
import dev.langchain4j.model.chat.request.json.JsonNumberSchema;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import dev.langchain4j.model.chat.request.json.JsonSchema;
import dev.langchain4j.model.chat.request.json.JsonStringSchema;
import lombok.experimental.UtilityClass;

import java.util.List;

/**
 * AI 演示文稿结构化输出 Schema。
 */
@UtilityClass
public class AipptStructuredOutputSchemas {

	private final List<String> VISUAL_KINDS = List.of("TEXT", "CATEGORY_COMPARISON", "TREND", "PROPORTION",
			"SEQUENCE_FLOW", "BRANCH_FLOW", "CYCLE_FLOW", "TIMELINE", "HIERARCHY", "RELATION_NETWORK",
			"MULTI_DIMENSION_COMPARISON");

	public final JsonSchema OUTLINE = JsonSchema.builder()
		.name("AipptOutline")
		.rootElement(JsonObjectSchema.builder()
			.addProperty("sections",
					JsonArraySchema.builder()
						.description("演示文稿章节列表")
						.items(JsonObjectSchema.builder()
							.addStringProperty("title", "章节标题")
							.addStringProperty("description", "章节说明")
							.addProperty("pages",
									JsonArraySchema.builder()
										.description("章节下的内容页列表")
										.items(JsonObjectSchema.builder()
											.addStringProperty("title", "内容页标题")
											.addProperty("points",
													JsonArraySchema.builder()
														.description("内容页要点")
														.items(JsonStringSchema.builder().description("单个内容要点").build())
														.build())
											.required("title", "points")
											.additionalProperties(false)
											.build())
										.build())
							.required("title", "pages")
							.additionalProperties(false)
							.build())
						.build())
			.required("sections")
			.additionalProperties(false)
			.build())
		.build();

	public final JsonSchema CONTENT_PAGE = JsonSchema.builder()
		.name("AipptContentPage")
		.rootElement(JsonObjectSchema.builder()
			.addProperty("items",
					JsonArraySchema.builder()
						.description("当前页面的内容项")
						.items(JsonObjectSchema.builder()
							.addStringProperty("title", "内容项标题")
							.addStringProperty("text", "内容项正文")
							.required("title", "text")
							.additionalProperties(false)
							.build())
						.build())
			.addProperty("visual", visualSchema())
			.required("items", "visual")
			.additionalProperties(false)
			.build())
		.build();

	public final JsonSchema VISUAL = JsonSchema.builder().name("AipptVisual").rootElement(visualSchema()).build();

	private JsonObjectSchema visualSchema() {
		return JsonObjectSchema.builder()
			.addProperty("kind",
					JsonEnumSchema.builder().description("主可视化类型").enumValues(VISUAL_KINDS).build())
			.addStringProperty("reason", "选择该可视化类型的原因")
			.addProperty("data", visualDataSchema())
			.required("kind", "reason")
			.additionalProperties(false)
			.build();
	}

	private JsonObjectSchema visualDataSchema() {
		return JsonObjectSchema.builder()
			.description("非文本可视化的数据；TEXT 类型不提供")
			.addProperty("categories",
					JsonArraySchema.builder()
						.description("图表分类")
						.items(JsonObjectSchema.builder()
							.addStringProperty("label", "分类名称")
							.addStringProperty("sourceRef", "可追溯的原始材料")
							.required("label", "sourceRef")
							.additionalProperties(false)
							.build())
						.build())
			.addProperty("series",
					JsonArraySchema.builder()
						.description("图表系列")
						.items(JsonObjectSchema.builder()
							.addStringProperty("name", "系列名称")
							.addProperty("values",
									JsonArraySchema.builder()
										.description("系列数值")
										.items(JsonNumberSchema.builder().description("单个数值").build())
										.build())
							.addProperty("sourceRefs",
									JsonArraySchema.builder()
										.description("各数值对应的原始材料")
										.items(JsonStringSchema.builder().description("可追溯的原始材料").build())
										.build())
							.required("name", "values", "sourceRefs")
							.additionalProperties(false)
							.build())
						.build())
			.addProperty("nodes",
					JsonArraySchema.builder()
						.description("流程、层级或关系节点")
						.items(JsonObjectSchema.builder()
							.addStringProperty("id", "节点唯一标识")
							.addStringProperty("label", "节点名称")
							.addStringProperty("detail", "节点详情")
							.addStringProperty("group", "节点分组")
							.addStringProperty("sourceRef", "可追溯的原始材料")
							.required("id", "label", "sourceRef")
							.additionalProperties(false)
							.build())
						.build())
			.addProperty("edges",
					JsonArraySchema.builder()
						.description("节点之间的连线")
						.items(JsonObjectSchema.builder()
							.addStringProperty("from", "起始节点 ID")
							.addStringProperty("to", "目标节点 ID")
							.addStringProperty("label", "连线说明")
							.addStringProperty("sourceRef", "可追溯的原始材料")
							.required("from", "to", "sourceRef")
							.additionalProperties(false)
							.build())
						.build())
			.additionalProperties(false)
			.build();
	}

}
