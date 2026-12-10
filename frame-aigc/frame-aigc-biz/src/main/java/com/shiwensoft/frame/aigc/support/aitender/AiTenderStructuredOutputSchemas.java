package com.shiwensoft.frame.aigc.support.aitender;

import dev.langchain4j.model.chat.request.json.JsonArraySchema;
import dev.langchain4j.model.chat.request.json.JsonBooleanSchema;
import dev.langchain4j.model.chat.request.json.JsonEnumSchema;
import dev.langchain4j.model.chat.request.json.JsonIntegerSchema;
import dev.langchain4j.model.chat.request.json.JsonNumberSchema;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import dev.langchain4j.model.chat.request.json.JsonReferenceSchema;
import dev.langchain4j.model.chat.request.json.JsonSchema;
import dev.langchain4j.model.chat.request.json.JsonStringSchema;
import lombok.experimental.UtilityClass;

import java.util.Map;

/**
 * AI 投标结构化输出 Schema。
 */
@UtilityClass
public class AiTenderStructuredOutputSchemas {

	public final JsonSchema INTERPRETATION = JsonSchema.builder()
		.name("AiTenderInterpretation")
		.rootElement(JsonObjectSchema.builder()
			.addStringProperty("projectOverview", "项目概况")
			.addProperty("keyDates", stringArray("关键时间节点"))
			.addProperty("qualifications", stringArray("资格条件"))
			.addProperty("deliveryScope", stringArray("交付范围"))
			.addProperty("responseStrategy", stringArray("响应策略"))
			.required("projectOverview", "keyDates", "qualifications", "deliveryScope", "responseStrategy")
			.additionalProperties(false)
			.build())
		.build();

	public final JsonSchema EXTRACTION = JsonSchema.builder()
		.name("AiTenderExtraction")
		.rootElement(JsonObjectSchema.builder()
			.addProperty("items",
					JsonArraySchema.builder()
						.description("招标条款列表")
						.items(JsonObjectSchema.builder()
							.addProperty("itemType",
									JsonEnumSchema.builder()
										.description("条款类型")
										.enumValues("REQUIREMENT", "SCORE", "DISQUALIFICATION")
										.build())
							.addStringProperty("itemCode", "原始条款编号")
							.addStringProperty("title", "条款标题")
							.addStringProperty("content", "条款内容")
							.addProperty("mandatory",
									JsonBooleanSchema.builder().description("是否为强制要求").build())
							.addProperty("maxScore",
									JsonNumberSchema.builder().description("评分项最高分").build())
							.addProperty("severity",
									JsonEnumSchema.builder()
										.description("风险级别")
										.enumValues("LOW", "MEDIUM", "HIGH", "CRITICAL")
										.build())
							.addStringProperty("evidenceText", "招标文件中的证据原文")
							.addStringProperty("sourceLocator", "证据所在页码、章节号或标题")
							.required("itemType", "title", "content", "mandatory", "evidenceText", "sourceLocator")
							.additionalProperties(false)
							.build())
						.build())
			.required("items")
			.additionalProperties(false)
			.build())
		.build();

	public final JsonSchema OUTLINE = JsonSchema.builder()
		.name("AiTenderOutline")
		.rootElement(outlineRootSchema())
		.build();

	public final JsonSchema RISKS = JsonSchema.builder()
		.name("AiTenderRisks")
		.rootElement(JsonObjectSchema.builder()
			.addProperty("risks",
					JsonArraySchema.builder()
						.description("合规风险列表")
						.items(JsonObjectSchema.builder()
							.addStringProperty("title", "风险标题")
							.addProperty("severity",
									JsonEnumSchema.builder()
										.description("风险级别")
										.enumValues("LOW", "MEDIUM", "HIGH", "CRITICAL")
										.build())
							.addStringProperty("evidence", "废标条款与正文中的直接证据")
							.addStringProperty("reason", "风险判定原因")
							.addStringProperty("suggestion", "整改建议")
							.addStringProperty("sourceLocator", "废标条款位置")
							.required("evidence", "reason", "suggestion")
							.additionalProperties(false)
							.build())
						.build())
			.required("risks")
			.additionalProperties(false)
			.build())
		.build();

	public final JsonSchema INFOGRAPHIC = JsonSchema.builder()
		.name("AiTenderInfographic")
		.rootElement(JsonObjectSchema.builder()
			.addProperty("eligible", JsonBooleanSchema.builder().description("当前正文是否适合生成信息图").build())
			.addStringProperty("title", "信息图标题")
			.addStringProperty("reason", "适合配图的结构类型")
			.addStringProperty("anchorText", "正文中逐字存在的插入锚点")
			.addStringProperty("syntax", "AntV Infographic 文本语法")
			.required("eligible")
			.additionalProperties(false)
			.build())
		.build();

	private JsonObjectSchema outlineRootSchema() {
		JsonReferenceSchema nodeReference = JsonReferenceSchema.builder().reference("node").build();
		JsonObjectSchema nodeSchema = JsonObjectSchema.builder()
			.addStringProperty("title", "章节标题")
			.addProperty("level", JsonIntegerSchema.builder().description("章节层级").build())
			.addProperty("sourceItemId", JsonIntegerSchema.builder().description("叶子章节关联的需求条目 ID").build())
			.addStringProperty("plan", "叶子章节写作计划")
			.addProperty("children",
					JsonArraySchema.builder().description("子章节").items(nodeReference).build())
			.required("title", "level")
			.additionalProperties(false)
			.build();
		return JsonObjectSchema.builder()
			.addProperty("nodes",
					JsonArraySchema.builder().description("投标响应目录").items(nodeReference).build())
			.required("nodes")
			.additionalProperties(false)
			.definitions(Map.of("node", nodeSchema))
			.build();
	}

	private JsonArraySchema stringArray(String description) {
		return JsonArraySchema.builder()
			.description(description)
			.items(JsonStringSchema.builder().description("单项内容").build())
			.build();
	}

}
