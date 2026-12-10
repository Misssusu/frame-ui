package com.shiwensoft.frame.aigc.service;

import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.dto.AiVoiceCompletionsDTO;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.service.impl.DeepSeekVoiceServiceImpl;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DeepSeekVoiceServiceTests {

	@Test
	void uploadsRecordingAndSynthesizesUsingProviderCredentialAndConfiguredVoice() throws Exception {
		HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		AtomicReference<String> authorization = new AtomicReference<>();
		AtomicReference<String> multipart = new AtomicReference<>();
		AtomicReference<String> synthesis = new AtomicReference<>();
		byte[] wav = wav();
		server.createContext("/v1/tools/asr", exchange -> {
			authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
			multipart.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.ISO_8859_1));
			byte[] response = "{\"text\":\"你好\",\"duration_ms\":1}".getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(200, response.length);
			exchange.getResponseBody().write(response);
			exchange.close();
		});
		server.createContext("/v1/tools/tts", exchange -> {
			synthesis.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
			exchange.sendResponseHeaders(200, wav.length);
			exchange.getResponseBody().write(wav);
			exchange.close();
		});
		server.start();
		try {
			AiModelEntity model = model(server);
			DeepSeekVoiceService service = new DeepSeekVoiceServiceImpl();
			assertThat(JSONUtil.parseObj(service.transcribe(model, wav)).getStr("text")).isEqualTo("你好");
			assertThat(authorization.get()).isEqualTo("Bearer test-key");
			assertThat(multipart.get()).contains("name=\"file\"", "filename=\"recording.wav\"", "RIFF")
				.doesNotContain("name=\"model\"");
			model.setBaseUrl(model.getBaseUrl() + "/v1/");
			model.setExtData("{\"timbre\":\"tide\"}");
			AiVoiceCompletionsDTO input = new AiVoiceCompletionsDTO();
			input.setInput("你好");
			assertThat(service.synthesize(model, input)).isEqualTo(wav);
			assertThat(JSONUtil.parseObj(synthesis.get()).getRaw()).containsEntry("voice_id", "tide")
				.containsEntry("filter_markdown", true)
				.containsEntry("format", "wav")
				.doesNotContainKeys("model", "speed", "gain");
		}
		finally {
			server.stop(0);
		}
	}

	@Test
	void rejectsUpstreamFailureWithoutReturningItAsPlayableAudio() throws Exception {
		HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/v1/tools/tts", exchange -> {
			exchange.getRequestBody().readAllBytes();
			exchange.sendResponseHeaders(429, -1);
			exchange.close();
		});
		server.start();
		try {
			AiVoiceCompletionsDTO input = new AiVoiceCompletionsDTO();
			input.setInput("你好");
			assertThatThrownBy(() -> new DeepSeekVoiceServiceImpl().synthesize(model(server), input))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("HTTP 429");
		}
		finally {
			server.stop(0);
		}
	}

	@Test
	void rejectsOversizedChunkedResponse() throws Exception {
		HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/v1/tools/asr", exchange -> {
			try (exchange) {
				exchange.getRequestBody().readAllBytes();
				// 分块响应不声明 Content-Length，必须在实际读取时限制大小。
				exchange.sendResponseHeaders(200, 0);
				exchange.getResponseBody().write(new byte[1024 * 1024 + 1]);
			}
		});
		server.start();
		try {
			assertThatThrownBy(() -> new DeepSeekVoiceServiceImpl().transcribe(model(server), wav()))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("响应超过大小限制");
		}
		finally {
			server.stop(0);
		}
	}

	private AiModelEntity model(HttpServer server) {
		AiModelEntity model = new AiModelEntity();
		model.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
		model.setApiKey("test-key");
		return model;
	}

	private byte[] wav() {
		return ByteBuffer.allocate(46)
			.order(ByteOrder.LITTLE_ENDIAN)
			.put("RIFF".getBytes(StandardCharsets.US_ASCII))
			.putInt(38)
			.put("WAVEfmt ".getBytes(StandardCharsets.US_ASCII))
			.putInt(16)
			.putShort((short) 1)
			.putShort((short) 1)
			.putInt(16000)
			.putInt(32000)
			.putShort((short) 2)
			.putShort((short) 16)
			.put("data".getBytes(StandardCharsets.US_ASCII))
			.putInt(2)
			.putShort((short) 0)
			.array();
	}

}
