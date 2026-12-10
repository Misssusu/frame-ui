package com.shiwensoft.frame.aigc.support.handler.websearch;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import dev.langchain4j.web.search.WebSearchRequest;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DeepSeekWebSearchEngineTests {

	@Test
	void sendsSearchRequestAndConvertsResults() throws Exception {
		HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		AtomicReference<String> authorization = new AtomicReference<>();
		AtomicReference<String> requestBody = new AtomicReference<>();
		AtomicReference<String> method = new AtomicReference<>();
		AtomicReference<String> responseBody = new AtomicReference<>("""
				{"results":[{"title":"示例标题","url":"https://example.com/article",
				"snippet":"短摘要","summary":"长摘要","content":"网页正文","rerank_score":2.4}]}
				""");
		server.createContext("/v1/tools/search", exchange -> {
			authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
			method.set(exchange.getRequestMethod());
			requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
			byte[] response = responseBody.get().getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(200, response.length);
			exchange.getResponseBody().write(response);
			exchange.close();
		});
		server.start();
		try {
			String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
			DeepSeekWebSearchEngine engine = new DeepSeekWebSearchEngine(baseUrl + "/v1/", "test-key",
					Duration.ofSeconds(5));
			var results = engine.search(WebSearchRequest.builder().searchTerms("搜索示例").maxResults(5).build());
			assertThat(method.get()).isEqualTo("POST");
			assertThat(authorization.get()).isEqualTo("Bearer test-key");
			var payload = new ObjectMapper().readTree(requestBody.get());
			assertThat(payload.path("query").asText()).isEqualTo("搜索示例");
			assertThat(payload.path("count").asInt()).isEqualTo(5);
			assertThat(payload.path("need_content").asBoolean()).isTrue();
			assertThat(results.toDocuments()).hasSize(1);
			assertThat(results.toDocuments().get(0).text()).contains("网页正文");
			String longQuestion = "😀".repeat(129) + "请分析最新进展";
			var longRequest = WebSearchRequest.builder().searchTerms(longQuestion).maxResults(5).build();
			assertThat(engine.search(longRequest).toDocuments()).hasSize(1);
			String sentQuery = new ObjectMapper().readTree(requestBody.get()).path("query").asText();
			assertThat(sentQuery).isEqualTo("😀".repeat(128));
			assertThat(longRequest.searchTerms()).isEqualTo(longQuestion);
			responseBody.set("{\"results\":[]}");
			assertThat(
					new DeepSeekWebSearchEngine(baseUrl, "test-key", Duration.ofSeconds(5)).search("无结果").toDocuments())
				.isEmpty();
		}
		finally {
			server.stop(0);
		}
	}

	@Test
	void normalizesMalformedSearchResultUrlsAndSkipsUnusableLinks() throws Exception {
		String url = "http://pc.weathercn.com/weather/60642/?partner=&p_source=%d0%93%d2%93%d0%96"
				+ "\\u2019%d0%93%d3%ae%d0%96\\u2019%d0%93%d2%93%d0%b2%d2%96%c2%a0"
				+ "%d0%93%d3%ae%d0%b2%d2%96%d2%b7&p_type=jump&areatype=";
		ObjectMapper mapper = new ObjectMapper();
		var body = mapper.createObjectNode();
		var entries = body.putArray("results");
		entries.addObject().put("title", "天气").put("url", url).put("content", "天气正文");
		entries.addObject().put("url", "not a URL");
		entries.addObject().put("title", "锚点").put("url", "https://example.com/article#2#2#2").put("content", "锚点正文");
		entries.addObject().put("url", "");
		entries.addObject().put("url", "javascript:alert(1)");
		entries.addObject().put("title", "正常").put("url", "https://example.com/a%20b?q=%E4%B8%AD").put("content", "正常正文");
		HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/v1/tools/search", exchange -> {
			byte[] response = body.toString().getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(200, response.length);
			exchange.getResponseBody().write(response);
			exchange.close();
		});
		server.start();
		try {
			DeepSeekWebSearchEngine engine = new DeepSeekWebSearchEngine(
					"http://127.0.0.1:" + server.getAddress().getPort(), "test-key", Duration.ofSeconds(5));
			var results = engine.search("天气");
			assertThat(results.results()).hasSize(3);
			assertThat(results.results().get(0).url().toString()).isEqualTo(url.replace("\\", "%5C"));
			assertThat(results.results().get(1).url().toString()).isEqualTo("https://example.com/article#2%232%232");
			assertThat(results.results().get(2).url().toString()).isEqualTo("https://example.com/a%20b?q=%E4%B8%AD");
			assertThat(results.toDocuments().get(0).text()).contains("天气正文");
			assertThat(results.toDocuments().get(1).text()).contains("锚点正文");
			assertThat(results.toDocuments().get(2).text()).contains("正常正文");
			body.putArray("results").addObject().put("url", "not a URL");
			assertThat(engine.search("无有效链接").toDocuments()).isEmpty();
		}
		finally {
			server.stop(0);
		}
	}

	@Test
	void reportsAuthenticationFailure() throws Exception {
		HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/v1/tools/search", exchange -> {
			exchange.sendResponseHeaders(401, -1);
			exchange.close();
		});
		server.start();
		try {
			DeepSeekWebSearchEngine engine = new DeepSeekWebSearchEngine(
					"http://127.0.0.1:" + server.getAddress().getPort(), "invalid", Duration.ofSeconds(5));
			assertThatThrownBy(() -> engine.search("搜索示例")).isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("HTTP 401");
		}
		finally {
			server.stop(0);
		}
	}

}
