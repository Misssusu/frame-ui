package com.shiwensoft.frame.aigc.support.aitender;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.aigc.support.exception.AiTenderBadRequestException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AiTenderStructuredOutputParserTests {

	private final AiTenderStructuredOutputParser parser = new AiTenderStructuredOutputParser(new ObjectMapper());

	@Test
	void repairsMarkdownWrappedInterpretationBeforeValidation() {
		AiTenderStructuredOutputParser.InterpretationResult result = parser.parseInterpretation("""
				```json
				{
				  "projectOverview":"智慧园区建设",
				  "keyDates":["2026-08-01"],
				  "qualifications":["具备有效资质"],
				  "deliveryScope":["平台建设"],
				  "responseStrategy":["逐条响应"]
				}
				```
				""");

		assertThat(result.projectOverview()).isEqualTo("智慧园区建设");
		assertThat(result.responseStrategy()).containsExactly("逐条响应");
	}

	@Test
	void rejectsUnknownFieldsAfterRepair() {
		assertThatThrownBy(() -> parser.parseRisks("""
				{"risks":[{"evidence":"条款原文","reason":"存在遗漏","suggestion":"补充响应","extra":"非法字段"}]}
				"""))
			.isInstanceOf(AiTenderBadRequestException.class)
			.hasMessageContaining("未定义字段");
	}

	@Test
	void retainsExtractionBatchWhenAuxiliaryFieldsAreMissing() {
		String item = """
				{"itemType":"REQUIREMENT","title":"交付要求","content":"按期交付",
				"extra":"模型附加说明"}
				""";
		AiTenderStructuredOutputParser.ExtractionResult result = parser.parseExtraction(
				"{\"extra\":\"提取完成\",\"items\":[" + String.join(",", java.util.Collections.nCopies(71, item)) + """
				,{"itemType":"SCORE","title":"方案评分","content":"按方案评分","mandatory":null},
				{"itemType":"DISQUALIFICATION","title":"无效投标","content":"未签章作废"},
				{"itemType":"REQUIREMENT","title":"可选功能","content":"建议提供","mandatory":false},
				{"itemType":"SCORE","title":"服务评分","content":"服务方案","mandatory":true,"maxScore":10}
				]}
				""");

		assertThat(result.items()).hasSize(75);
		assertThat(result.items().get(70).mandatory()).isTrue();
		assertThat(result.items().get(70).evidenceText()).isNull();
		assertThat(result.items().get(70).sourceLocator()).isNull();
		assertThat(result.items().get(71).mandatory()).isFalse();
		assertThat(result.items().get(71).maxScore()).isNull();
		assertThat(result.items().get(72).mandatory()).isTrue();
		assertThat(result.items().get(73).mandatory()).isFalse();
		assertThat(result.items().get(74).mandatory()).isTrue();
		assertThat(result.items().get(74).maxScore()).isEqualByComparingTo("10");
	}

	@Test
	void rejectsMissingBusinessRequiredExtractionField() {
		assertThatThrownBy(() -> parser.parseExtraction("""
				{"items":[{"itemType":"REQUIREMENT","title":"交付要求",
				"mandatory":true,"evidenceText":"须按期交付"}]}
				"""))
			.isInstanceOf(AiTenderBadRequestException.class)
			.hasMessageContaining("content");
	}

	@Test
	void infographicUsesSameRepairAndStrictParsingPath() {
		AiTenderStructuredOutputParser.InfographicOutput output = parser.parseInfographic("""
				```json
				{"eligible":false}
				```
				""");

		assertThat(output.eligible()).isFalse();
		assertThatThrownBy(() -> parser.parseInfographic("""
				{"eligible":false,"extra":"非法字段"}
				"""))
			.isInstanceOf(AiTenderBadRequestException.class)
			.hasMessageContaining("未定义字段");
		assertThatThrownBy(() -> parser.parseInfographic("{}"))
			.isInstanceOf(AiTenderBadRequestException.class)
			.hasMessageContaining("eligible");
	}

}
