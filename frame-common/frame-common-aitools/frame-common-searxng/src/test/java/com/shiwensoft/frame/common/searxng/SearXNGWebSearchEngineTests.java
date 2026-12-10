package com.shiwensoft.frame.common.searxng;

import org.junit.jupiter.api.Test;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SearXNGWebSearchEngineTests {

	private static void testURI(String uriString) {
		assertThatCode(() -> SearXNGWebSearchEngine.makeURI(uriString)).doesNotThrowAnyException();
		URI uri = SearXNGWebSearchEngine.makeURI(uriString);
		assertThat(uri).isNotNull();
		if (uriString.matches(".*\\s+.*")) {
			assertThat(uri.toString()).isNotEqualTo(uriString);
		}
		else {
			assertThat(uri.toString()).isEqualTo(uriString);
		}
	}

	@Test
	void shouldRejectNullOrBlankUrl() {
		assertThatThrownBy(() -> SearXNGWebSearchEngine.makeURI(null)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> SearXNGWebSearchEngine.makeURI("")).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> SearXNGWebSearchEngine.makeURI("  \t"))
			.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void shouldEncodeWhitespaceInUrl() {
		testURI(
				"https://www.linkedin.com/pulse/introduction-langchain4j-supercharging-java-llms-ibrahim-jimoh-kyj4f#:~:text=LangChain4j");
		testURI(
				"https://www.linkedin.com/pulse/introduction-langchain4j-supercharging-java-llms-ibrahim-jimoh-kyj4f#:~:text=LangChain4j is a groundbreaking Java,by Python and JavaScript libraries.");
	}

	@Test
	void shouldRequireBaseUrl() {
		assertThatThrownBy(() -> SearXNGWebSearchEngine.builder().build()).isInstanceOf(IllegalArgumentException.class);
	}

}
