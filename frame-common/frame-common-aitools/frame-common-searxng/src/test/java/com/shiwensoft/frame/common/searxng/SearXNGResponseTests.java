package com.shiwensoft.frame.common.searxng;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SearXNGResponseTests {

	private final ObjectMapper objectMapper = new ObjectMapper();

	@Test
	void shouldDeserializeSearchResponse() throws Exception {
		String json = """
				{
				  "query": "LangChain4j",
				  "number_of_results": 1,
				  "results": [{
				    "title": "LangChain4j",
				    "content": "Java AI toolkit",
				    "url": "https://docs.langchain4j.dev",
				    "engine": "google",
				    "score": 1.0,
				    "category": "general"
				  }]
				}
				""";

		SearXNGResponse response = objectMapper.readValue(json, SearXNGResponse.class);

		assertThat(response.getQuery()).isEqualTo("LangChain4j");
		assertThat(response.getNumberOfResults()).isEqualTo(1);
		assertThat(response.getResults()).hasSize(1);
		SearXNGResult result = response.getResults().get(0);
		assertThat(result.getTitle()).isEqualTo("LangChain4j");
		assertThat(result.getUrl()).isEqualTo("https://docs.langchain4j.dev");
	}

}
