package com.shiwensoft.frame.aigc.support;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.aigc.support.aippt.AipptSlidesParser;
import com.shiwensoft.frame.aigc.support.exception.AipptBadRequestException;
import com.shiwensoft.frame.aigc.vo.AipptSlideVO;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AipptSlidesParserTests {

	private final AipptSlidesParser parser = new AipptSlidesParser(new ObjectMapper());

	@Test
	void repairsMarkdownWrappedContentJson() {
		AipptSlideVO slide = parser.parseContentOutput("""
				```json
				{
				  "items":[{"title":"季度收入","text":"Q1收入2600万元"}],
				  "visual":{"kind":"TREND","reason":"趋势更清晰","data":{
				    "categories":[{"label":"Q1","sourceRef":"Q1 2600"}],
				    "series":[{"name":"收入","values":[2600],"sourceRefs":["Q1 2600"]}]
				  }}
				}
				```
				""");

		assertThat(slide.getItems()).hasSize(1);
		assertThat(slide.getVisual().getData().getCategories().get(0).getSourceRef()).isEqualTo("Q1 2600");
	}

	@Test
	void rejectsUnknownFieldsAfterRepair() {
		assertThatThrownBy(() -> parser.parseContentOutput("""
				{"items":[{"title":"标题","text":"正文","extra":"非法字段"}],
				"visual":{"kind":"TEXT","reason":"无需可视化","data":null}}
				"""))
			.isInstanceOf(AipptBadRequestException.class)
			.hasMessageContaining("未定义字段");
	}

	@Test
	void rejectsMissingBusinessRequiredItems() {
		assertThatThrownBy(() -> parser.parseContentOutput("""
				{"visual":{"kind":"TEXT","reason":"无需可视化","data":null}}
				"""))
			.isInstanceOf(AipptBadRequestException.class)
			.hasMessageContaining("items 必须是数组");
	}

	@Test
	void acceptsValidOutputLargerThanFormerSinglePageLimit() {
		String output = """
				{"items":[{"title":"标题","text":"%s"}],
				"visual":{"kind":"TEXT","reason":"无需可视化","data":null}}
				""".formatted("中".repeat(45_000));

		assertThatCode(() -> parser.parseContentOutput(output)).doesNotThrowAnyException();
	}

	@Test
	void preservesCauseWhenJsonCannotBeRepairedOrParsed() {
		assertThatThrownBy(() -> parser.parseContentOutput("not-json"))
			.isInstanceOf(AipptBadRequestException.class)
			.hasMessageContaining("JSON 无法修复或解析")
			.hasCauseInstanceOf(Exception.class);
	}

}
