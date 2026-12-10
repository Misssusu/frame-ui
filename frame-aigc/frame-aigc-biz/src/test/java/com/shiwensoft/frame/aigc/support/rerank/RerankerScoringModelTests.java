package com.shiwensoft.frame.aigc.support.rerank;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import dev.langchain4j.data.segment.TextSegment;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class RerankerScoringModelTests {

	@Test
	void vllmCompatibleRerankPreservesBasePathAndRestoresInputOrder() throws Exception {
		ObjectMapper mapper = new ObjectMapper();
		AtomicReference<JsonNode> request = new AtomicReference<>();
		AtomicReference<String> authorization = new AtomicReference<>();
		HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/v1/rerank", exchange -> {
			request.set(mapper.readTree(exchange.getRequestBody()));
			authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
			byte[] response = """
					{"id":"rerank-test","model":"BAAI/bge-reranker-v2-m3",
					 "results":[{"index":1,"relevance_score":0.9,"document":{"text":"相关文档"}},
					            {"index":0,"relevance_score":0.1,"document":{"text":"无关文档"}}],
					 "usage":{"total_tokens":12}}
					""".getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().set("Content-Type", "application/json");
			exchange.sendResponseHeaders(200, response.length);
			try (var body = exchange.getResponseBody()) {
				body.write(response);
			}
		});
		server.start();
		try {
			var model = RerankerScoringModel.builder()
				.baseUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/v1")
				.apiKey("test-key")
				.modelName("BAAI/bge-reranker-v2-m3")
				.timeout(Duration.ofSeconds(5))
				.maxRetries(0)
				.build();
			var result = model.scoreAll(List.of(TextSegment.from("无关文档"), TextSegment.from("相关文档")), "查询");
			assertThat(result.content()).containsExactly(0.1, 0.9);
			assertThat(result.tokenUsage().totalTokenCount()).isEqualTo(12);
			assertThat(authorization.get()).isEqualTo("Bearer test-key");
			assertThat(request.get().get("model").asText()).isEqualTo("BAAI/bge-reranker-v2-m3");
			assertThat(request.get().get("query").asText()).isEqualTo("查询");
			assertThat(request.get().get("documents")).isEqualTo(mapper.readTree("[\"无关文档\",\"相关文档\"]"));
		}
		finally {
			server.stop(0);
		}
	}

}
