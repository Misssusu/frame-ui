package com.shiwensoft.frame.aigc.service.impl;

import com.shiwensoft.frame.aigc.dto.AiImageCompletionsDTO;
import com.shiwensoft.frame.common.core.exception.CheckedException;
import com.sun.net.httpserver.HttpServer;
import dev.langchain4j.data.image.Image;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AiCompletionsServiceImplTests {

	@Test
	void openAiImageBase64ReadsFirstImage() {
		String responseBody = "{\"data\":[{\"b64_json\":\"aGVsbG8=\"}]}";

		assertThat(AiCompletionsServiceImpl.openAiImageBase64(responseBody)).isEqualTo("aGVsbG8=");
	}

	@Test
	void openAiImageBase64RejectsEmptyData() {
		String responseBody = "{\"data\":[{\"url\":\"https://example.com/image.png\"}]}";

		assertThatThrownBy(() -> AiCompletionsServiceImpl.openAiImageBase64(responseBody))
				.isInstanceOf(CheckedException.class)
				.hasMessageContaining("未返回图像结果");
	}

	@Test
	void openAiImageBase64ReadsImageBase64Data() {
		Image image = Image.builder().base64Data("aGVsbG8=").build();

		assertThat(AiCompletionsServiceImpl.openAiImageBase64(image, 1000)).isEqualTo("aGVsbG8=");
	}

	@Test
	void openAiImageBase64RejectsEmptyImage() {
		assertThatThrownBy(() -> AiCompletionsServiceImpl.openAiImageBase64(null, 1000))
				.isInstanceOf(CheckedException.class)
				.hasMessageContaining("未返回图像结果");
		assertThatThrownBy(() -> AiCompletionsServiceImpl.openAiImageBase64(Image.builder().build(), 1000))
				.isInstanceOf(CheckedException.class)
				.hasMessageContaining("未返回图像结果");
	}

	@Test
	void openAiImageBase64DownloadsImageUrl() throws Exception {
		byte[] payload = "hello".getBytes(StandardCharsets.UTF_8);
		HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/image.png", exchange -> {
			exchange.sendResponseHeaders(200, payload.length);
			exchange.getResponseBody().write(payload);
			exchange.close();
		});
		server.start();
		try {
			String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/image.png";
			Image image = Image.builder().url(url).build();

			assertThat(AiCompletionsServiceImpl.decodeOpenAiImageBytes(
					AiCompletionsServiceImpl.openAiImageBase64(image, 2000))).isEqualTo(payload);
		}
		finally {
			server.stop(0);
		}
	}

	@Test
	void openAiImageBase64RejectsFailedImageUrl() throws Exception {
		HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/missing.png", exchange -> {
			exchange.sendResponseHeaders(404, -1);
			exchange.close();
		});
		server.start();
		try {
			String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/missing.png";
			Image image = Image.builder().url(url).build();

			assertThatThrownBy(() -> AiCompletionsServiceImpl.openAiImageBase64(image, 2000))
					.isInstanceOf(CheckedException.class)
					.hasMessageContaining("未返回图像结果");
		}
		finally {
			server.stop(0);
		}
	}

	@Test
	void openAiImageBase64TimesOutImageUrl() throws Exception {
		HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/slow.png", exchange -> {
			try {
				Thread.sleep(2000);
			}
			catch (InterruptedException exception) {
				Thread.currentThread().interrupt();
			}
			finally {
				exchange.close();
			}
		});
		server.start();
		try {
			String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/slow.png";
			Image image = Image.builder().url(url).build();

			assertThatThrownBy(() -> AiCompletionsServiceImpl.openAiImageBase64(image, 200))
					.isInstanceOf(CheckedException.class)
					.hasMessageContaining("未返回图像结果");
		}
		finally {
			server.stop(0);
		}
	}

	@Test
	void decodeOpenAiImageBytesAcceptsDataUrl() {
		assertThat(AiCompletionsServiceImpl.decodeOpenAiImageBytes("data:image/png;base64,aGVsbG8="))
				.isEqualTo("hello".getBytes(StandardCharsets.UTF_8));
	}

	@Test
	void resolveOpenAiImageSizeDefaultsTo1024Square() {
		assertThat(AiCompletionsServiceImpl.resolveOpenAiImageSize(new AiImageCompletionsDTO())).isEqualTo("1024x1024");
	}

}
