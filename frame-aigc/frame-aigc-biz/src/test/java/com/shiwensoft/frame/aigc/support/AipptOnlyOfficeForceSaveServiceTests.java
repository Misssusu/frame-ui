package com.shiwensoft.frame.aigc.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.aigc.config.properties.AipptOnlyOfficeProperties;
import com.shiwensoft.frame.aigc.support.aippt.AipptOnlyOfficeForceSaveService;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class AipptOnlyOfficeForceSaveServiceTests {

	private HttpServer server;

	@AfterEach
	void stopServer() {
		if (server != null) {
			server.stop(0);
		}
	}

	@Test
	void waitsForForceSaveCallbackBeforeReportingUpdated() throws Exception {
		AtomicReference<String> requestBody = new AtomicReference<>();
		CountDownLatch commandReceived = new CountDownLatch(1);
		server = HttpServer.create(new InetSocketAddress(0), 0);
		server.createContext("/command", exchange -> {
			requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
			byte[] response = "{\"error\":0,\"key\":\"doc-key\"}".getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().set("Content-Type", "application/json");
			exchange.sendResponseHeaders(200, response.length);
			exchange.getResponseBody().write(response);
			exchange.close();
			commandReceived.countDown();
		});
		server.start();

		AipptOnlyOfficeProperties properties = new AipptOnlyOfficeProperties();
		properties.setUrl("http://localhost:" + server.getAddress().getPort());
		properties.setDownloadTimeout(Duration.ofSeconds(2));
		AipptOnlyOfficeForceSaveService service = new AipptOnlyOfficeForceSaveService(new ObjectMapper(), properties);

		CompletableFuture<AipptOnlyOfficeForceSaveService.Result> result = CompletableFuture
			.supplyAsync(() -> service.forceSaveAndWait("doc-key"));
		assertThat(commandReceived.await(1, TimeUnit.SECONDS)).isTrue();
		service.complete("doc-key");

		assertThat(result.get(2, TimeUnit.SECONDS)).isEqualTo(AipptOnlyOfficeForceSaveService.Result.UPDATED);
		JsonNode payload = new ObjectMapper().readTree(requestBody.get());
		assertThat(payload.path("c").asText()).isEqualTo("forcesave");
		assertThat(payload.path("key").asText()).isEqualTo("doc-key");
	}

	@Test
	void reportsUnchangedWhenDocumentServerHasNoPendingChanges() throws Exception {
		server = HttpServer.create(new InetSocketAddress(0), 0);
		server.createContext("/command", exchange -> {
			byte[] response = "{\"error\":4,\"key\":\"doc-key\"}".getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(200, response.length);
			exchange.getResponseBody().write(response);
			exchange.close();
		});
		server.start();

		AipptOnlyOfficeProperties properties = new AipptOnlyOfficeProperties();
		properties.setUrl("http://localhost:" + server.getAddress().getPort());
		AipptOnlyOfficeForceSaveService service = new AipptOnlyOfficeForceSaveService(new ObjectMapper(), properties);

		assertThat(service.forceSaveAndWait("doc-key")).isEqualTo(AipptOnlyOfficeForceSaveService.Result.UNCHANGED);
	}
}
