package com.shiwensoft.frame.common.searxng;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SearXNGClientTests {

	@Test
	void shouldBuildQueryPath() {
		Map<String, Object> params = new LinkedHashMap<>();
		params.put("q", "AI");
		params.put("safesearch", 2);

		assertThat(SearXNGClient.pathWithQuery("search", params)).isEqualTo("search?q=AI&safesearch=2");
	}

	@Test
	void shouldEncodeSpacesAndQuestionMarks() {
		Map<String, Object> params = new LinkedHashMap<>();
		params.put("q", "What is LangChain4j?");
		params.put("safesearch", 2);

		assertThat(SearXNGClient.pathWithQuery("search", params))
			.isEqualTo("search?q=What%20is%20LangChain4j%3F&safesearch=2");
	}

	@Test
	void shouldRejectNullParams() {
		assertThatThrownBy(() -> SearXNGClient.pathWithQuery("search", null))
			.isInstanceOf(IllegalArgumentException.class);
	}

}
