package com.shiwensoft.frame.aigc.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.aigc.config.properties.AipptOnlyOfficeProperties;
import com.shiwensoft.frame.aigc.support.aippt.AipptDocumentFileStore;
import com.shiwensoft.frame.aigc.support.aippt.AipptOnlyOfficeCoverGenerator;
import com.shiwensoft.frame.aigc.support.exception.AipptDataException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AipptOnlyOfficeCoverGeneratorTests {

	private static final byte[] JPEG = new byte[] { (byte) 0xFF, (byte) 0xD8, 1, 2, 3, (byte) 0xFF, (byte) 0xD9 };

	@Mock
	private AipptDocumentFileStore fileStore;

	private final ObjectMapper objectMapper = new ObjectMapper();
	private final AtomicReference<String> converterRequest = new AtomicReference<>();
	private HttpServer server;
	private String serverUrl;

	@BeforeEach
	void setUp() throws IOException {
		server = HttpServer.create(new InetSocketAddress(0), 0);
		serverUrl = "http://localhost:" + server.getAddress().getPort();
		server.createContext("/converter", this::convert);
		server.createContext("/converted.jpg", exchange -> respond(exchange, 200, "image/jpeg", JPEG));
		server.start();
	}

	@AfterEach
	void tearDown() {
		server.stop(0);
	}

	@Test
	void convertsOnlyFirstSlideToWideJpegAndUploadsIt() throws Exception {
		when(fileStore.readBounded(any())).thenAnswer(invocation -> invocation.getArgument(0, java.io.InputStream.class).readAllBytes());
		when(fileStore.uploadCover(10L, "doc-key", JPEG)).thenReturn("/files/cover.jpg");
		AipptOnlyOfficeProperties properties = properties();
		AipptOnlyOfficeCoverGenerator generator = new AipptOnlyOfficeCoverGenerator(fileStore, objectMapper, properties);

		String result = generator.generate(10L, "doc-key", "/admin/sys-file/oss/file?fileName=deck.pptx");

		assertThat(result).isEqualTo("/files/cover.jpg");
		JsonNode request = objectMapper.readTree(converterRequest.get());
		assertThat(request.path("async").asBoolean()).isFalse();
		assertThat(request.path("filetype").asText()).isEqualTo("pptx");
		assertThat(request.path("key").asText()).startsWith("doc-key-").isNotEqualTo("doc-key");
		assertThat(request.path("outputtype").asText()).isEqualTo("jpg");
		assertThat(request.path("url").asText()).isEqualTo(serverUrl + "/admin/sys-file/oss/file?fileName=deck.pptx");
		assertThat(request.path("thumbnail").path("first").asBoolean()).isTrue();
		assertThat(request.path("thumbnail").path("aspect").asInt()).isEqualTo(1);
		assertThat(request.path("thumbnail").path("width").asInt()).isEqualTo(960);
		assertThat(request.path("thumbnail").path("height").asInt()).isEqualTo(540);
		verify(fileStore).uploadCover(10L, "doc-key", JPEG);
	}

	@Test
	void rejectsNonJpegConversionResult() throws Exception {
		server.removeContext("/converted.jpg");
		server.createContext("/converted.jpg", exchange -> respond(exchange, 200, "image/jpeg", new byte[] { 1, 2, 3 }));
		when(fileStore.readBounded(any())).thenAnswer(invocation -> invocation.getArgument(0, java.io.InputStream.class).readAllBytes());
		AipptOnlyOfficeCoverGenerator generator = new AipptOnlyOfficeCoverGenerator(fileStore, objectMapper, properties());

		assertThatThrownBy(() -> generator.generate(10L, "doc-key", "/admin/files/deck.pptx"))
			.isInstanceOf(AipptDataException.class)
			.hasMessageContaining("JPG");
	}

	@Test
	void rejectsUntrustedDocumentSources() {
		AipptOnlyOfficeCoverGenerator generator = new AipptOnlyOfficeCoverGenerator(fileStore, objectMapper, properties());

		assertThatThrownBy(() -> generator.generate(10L, "doc-key", "https://example.com/deck.pptx"))
			.isInstanceOf(AipptDataException.class)
			.hasMessageContaining("来源不可信");
		assertThatThrownBy(() -> generator.generate(10L, "doc-key", "file:///tmp/deck.pptx"))
			.isInstanceOf(AipptDataException.class)
			.hasMessageContaining("无效");
	}

	private AipptOnlyOfficeProperties properties() {
		AipptOnlyOfficeProperties properties = new AipptOnlyOfficeProperties();
		properties.setUrl(serverUrl);
		properties.setPigApiUrl(serverUrl + "/admin");
		return properties;
	}

	private void convert(HttpExchange exchange) throws IOException {
		converterRequest.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
		String body = objectMapper.writeValueAsString(new ConversionResponse(true, serverUrl + "/converted.jpg"));
		respond(exchange, 200, "application/json", body.getBytes(StandardCharsets.UTF_8));
	}

	private void respond(HttpExchange exchange, int status, String contentType, byte[] body) throws IOException {
		exchange.getResponseHeaders().set("Content-Type", contentType);
		exchange.sendResponseHeaders(status, body.length);
		exchange.getResponseBody().write(body);
		exchange.close();
	}

	private record ConversionResponse(boolean endConvert, String fileUrl) {
	}
}
