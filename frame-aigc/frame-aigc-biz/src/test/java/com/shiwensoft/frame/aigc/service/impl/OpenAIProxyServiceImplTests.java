package com.shiwensoft.frame.aigc.service.impl;

import com.fasterxml.jackson.databind.JsonMappingException;
import com.shiwensoft.frame.aigc.dto.GatewayMaskingPolicy;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.constant.ModelTypeEnums;
import com.shiwensoft.frame.aigc.service.AiGatewayGovernanceService;
import com.shiwensoft.frame.aigc.service.AiGatewayGovernanceService.PreparedAccounts;
import com.shiwensoft.frame.aigc.service.AiGatewayGovernanceService.RequestMetadata;
import com.shiwensoft.frame.aigc.service.AiGatewayGovernanceService.Reservation;
import com.shiwensoft.frame.aigc.support.gateway.AiGatewayException;
import com.shiwensoft.frame.aigc.support.gateway.AiGatewayRateLimiter;
import com.shiwensoft.frame.aigc.support.gateway.AiGatewayTokenEstimator;
import com.shiwensoft.frame.aigc.support.proxy.OpenAIProxyAccessValidator;
import com.shiwensoft.frame.aigc.support.proxy.OpenAIProxyModelResolver;
import com.shiwensoft.frame.aigc.support.proxy.OpenAIProxyModelResolver.ProxyTarget;
import com.shiwensoft.frame.aigc.support.proxy.OpenAIProxyModelResolver.Resolution;
import com.shiwensoft.frame.aigc.support.proxy.OpenAIProxyModelResolver.ResolutionStatus;
import com.shiwensoft.frame.aigc.support.proxy.BailianImageProfile;
import com.shiwensoft.frame.aigc.support.proxy.ImageProxyProfile;
import com.shiwensoft.frame.aigc.support.proxy.OpenAiImageProfile;
import com.shiwensoft.frame.aigc.support.proxy.SeedreamImageProfile;
import com.shiwensoft.frame.common.security.service.FrameUser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link OpenAIProxyServiceImpl} 协议代理测试。
 *
 * @author frame
 * @date 2026/08/14
 */
@ExtendWith(MockitoExtension.class)
class OpenAIProxyServiceImplTests {

	@Mock
	private OpenAIProxyModelResolver modelResolver;

	@Mock
	private OpenAIProxyAccessValidator accessValidator;

	@Mock
	private ObjectProvider<MeterRegistry> meterRegistries;

	@Mock
	private AiGatewayGovernanceService governanceService;

	@Mock
	private AiGatewayRateLimiter rateLimiter;

	@Mock
	private AiGatewayTokenEstimator tokenEstimator;

	@Mock
	private FrameUser user;

	private final ObjectMapper objectMapper = new ObjectMapper();

	private final AiKnowledgeProperties aiKnowledgeProperties = new AiKnowledgeProperties();

	private HttpServer upstream;

	private OpenAIProxyServiceImpl service;

	private final RequestMetadata metadata = new RequestMetadata("127.0.0.1", "test");

	private PreparedAccounts accounts = new PreparedAccounts(7L, "tester", 3L, 101L, 102L,
			true, true, null, null, null, null, new GatewayMaskingPolicy(7L, 101L, false, java.util.List.of()));

	@BeforeEach
	void setUp() throws IOException {
		when(meterRegistries.orderedStream()).thenAnswer(invocation -> Stream.empty());
		createService();
		lenient().when(tokenEstimator.estimate(any(), any(), any()))
				.thenReturn(new AiGatewayTokenEstimator.Estimate(10L, "test-estimator", "1"));
		lenient().when(governanceService.prepare(any(FrameUser.class))).thenAnswer(invocation -> accounts);
		lenient().when(governanceService.reserve(any(PreparedAccounts.class), any())).thenAnswer(invocation -> {
			AiGatewayGovernanceService.CallContext call = invocation.getArgument(1);
			return new Reservation(accounts, call, 1001L, java.time.LocalDate.now(), java.time.LocalDate.now());
		});
		upstream = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
	}

	@AfterEach
	void tearDown() {
		upstream.stop(0);
	}

	@Test
	void masksUpstreamAndRestoresSplitSseTextAndInterleavedToolArguments() throws Exception {
		setMaskingPolicy(true, java.util.List.of("内部项目"));
		String phone = "13800138000";
		String email = "fixture@example.test";
		var request = objectMapper.createObjectNode().put("model", "qwen-plus").put("stream", true);
		var messages = request.putArray("messages");
		messages.addObject().put("role", "user").put("content", "联系 " + phone + " " + email + " 内部项目");
		var history = messages.addObject().put("role", "assistant").putArray("tool_calls").addObject();
		history.put("id", "call-history").put("type", "function").putObject("function")
				.put("name", "lookup").put("arguments", "{\"email\":\"" + email + "\"}");
		messages.addObject().put("role", "tool").put("tool_call_id", "call-history").put("content", phone);
		AtomicReference<JsonNode> sent = new AtomicReference<>();
		AtomicReference<String> authorization = new AtomicReference<>();
		upstream.createContext("/v1/chat/completions", exchange -> {
			JsonNode masked = objectMapper.readTree(exchange.getRequestBody().readAllBytes());
			sent.set(masked);
			authorization.set(exchange.getRequestHeaders().getFirst(HttpHeaders.AUTHORIZATION));
			String text = masked.path("messages").get(0).path("content").asText();
			String arguments = masked.path("messages").get(1).path("tool_calls").get(0)
					.path("function").path("arguments").asText();
			int cut = text.indexOf("PIGX_") + 8;
			StringBuilder events = new StringBuilder(": heartbeat\r\n\r\n");
			events.append(maskingEvent(objectMapper.createObjectNode().put("content", text.substring(0, cut)), null));
			for (int index : new int[] { 1, 0 }) {
				var delta = objectMapper.createObjectNode();
				delta.putArray("tool_calls").addObject().put("index", index).put("id", "call-" + index)
						.put("type", "function").putObject("function").put("name", "lookup")
						.put("arguments", arguments.substring(0, arguments.length() / 2));
				events.append(maskingEvent(delta, null));
			}
			events.append(maskingEvent(objectMapper.createObjectNode().put("content", text.substring(cut)), null));
			for (int index : new int[] { 0, 1 }) {
				var delta = objectMapper.createObjectNode();
				delta.putArray("tool_calls").addObject().put("index", index).putObject("function")
						.put("arguments", arguments.substring(arguments.length() / 2));
				events.append(maskingEvent(delta, null));
			}
			events.append(maskingEvent(objectMapper.createObjectNode(), "tool_calls"));
			events.append("data: {\"choices\":[],\"usage\":{\"prompt_tokens\":4,\"completion_tokens\":5,\"total_tokens\":9}}\n\n");
			events.append("data: [DONE]\n\n");
			exchange.getResponseHeaders().set(HttpHeaders.CONTENT_TYPE, MediaType.TEXT_EVENT_STREAM_VALUE);
			exchange.sendResponseHeaders(200, 0);
			byte[] bytes = events.toString().getBytes(StandardCharsets.UTF_8);
			// 在网络写入边界切分 UTF-8、SSE 与占位符，接收端不能依赖这些边界。
			for (int offset = 0; offset < bytes.length; offset += 7) {
				exchange.getResponseBody().write(bytes, offset, Math.min(7, bytes.length - offset));
				exchange.getResponseBody().flush();
			}
			exchange.close();
		});
		upstream.start();
		stubRuntimeModel("qwen-plus");
		var response = service.chatCompletions(objectMapper.writeValueAsBytes(request), metadata).block();
		String output = readBody(response);
		assertThat(sent.get().toString()).doesNotContain(phone, email, "内部项目");
		assertThat(sent.get().path("messages").get(1).path("tool_calls").get(0).path("id").asText())
				.isEqualTo("call-history");
		assertThat(authorization.get()).isEqualTo("Bearer upstream-secret");
		assertThat(output).doesNotContain("PIGX_", "masking_").contains("data: [DONE]");
		StringBuilder restoredText = new StringBuilder();
		int tools = 0;
		for (String line : output.split("\n")) {
			if (!line.startsWith("data: {")) continue;
			JsonNode event = objectMapper.readTree(line.substring(6));
			for (JsonNode choice : event.path("choices")) {
				restoredText.append(choice.path("delta").path("content").asText(""));
				for (JsonNode tool : choice.path("delta").path("tool_calls")) {
					assertThat(choice.path("finish_reason").asText()).isEqualTo("tool_calls");
					assertThat(objectMapper.readTree(tool.path("function").path("arguments").asText()).path("email").asText())
							.isEqualTo(email);
					tools++;
				}
			}
		}
		assertThat(tools).isEqualTo(2);
		assertThat(restoredText.toString()).isEqualTo("联系 " + phone + " " + email + " 内部项目");
		var completion = ArgumentCaptor.forClass(AiGatewayGovernanceService.Completion.class);
		verify(governanceService, timeout(1000)).settle(any(), completion.capture());
		assertThat(completion.getValue().usage().totalTokens()).isEqualTo(9L);
		verify(rateLimiter, timeout(1000)).releaseUpstream(accounts);
	}

	@ParameterizedTest
	@org.junit.jupiter.params.provider.CsvSource({ "false,json_object", "true,json_object", "false,json_schema", "true,json_schema" })
	void restoresStructuredContentWithEscapedSensitiveWords(boolean stream, String format) throws Exception {
		String secret = "内部\"项目\\目录\n第二行";
		setMaskingPolicy(true, java.util.List.of(secret));
		AtomicReference<String> sent = new AtomicReference<>();
		upstream.createContext("/v1/chat/completions", exchange -> {
			JsonNode request = objectMapper.readTree(exchange.getRequestBody().readAllBytes());
			String token = request.path("messages").get(0).path("content").asText();
			sent.set(token);
			String content = objectMapper.createObjectNode().put("company", token).toString();
			if (stream) {
				int cut = content.length() / 2;
				String events = maskingEvent(objectMapper.createObjectNode().put("content", content.substring(0, cut)), null)
						+ maskingEvent(objectMapper.createObjectNode().put("content", content.substring(cut)), null)
						+ maskingEvent(objectMapper.createObjectNode(), "stop") + "data: [DONE]\n\n";
				respond(exchange, 200, MediaType.TEXT_EVENT_STREAM_VALUE, events);
			}
			else {
				var result = objectMapper.createObjectNode();
				result.putArray("choices").addObject().put("finish_reason", "stop")
						.putObject("message").put("role", "assistant").put("content", content);
				respond(exchange, 200, MediaType.APPLICATION_JSON_VALUE, result.toString());
			}
		});
		upstream.start();
		stubRuntimeModel("qwen-plus");
		var request = objectMapper.createObjectNode().put("model", "qwen-plus").put("stream", stream);
		request.putArray("messages").addObject().put("role", "user").put("content", secret);
		var responseFormat = request.putObject("response_format").put("type", format);
		if ("json_schema".equals(format)) {
			var schema = responseFormat.putObject("json_schema").put("name", "result").put("strict", true)
					.putObject("schema").put("type", "object").put("additionalProperties", false);
			schema.putObject("properties").putObject("company").put("type", "string");
			schema.putArray("required").add("company");
		}
		var response = service.chatCompletions(objectMapper.writeValueAsBytes(request), metadata).block();
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		String body = readBody(response);
		assertThat(sent.get()).startsWith("PIGX_").doesNotContain(secret);
		StringBuilder content = new StringBuilder();
		if (stream) {
			assertThat(body).contains("data: [DONE]").doesNotContain("masking_");
			for (String line : body.split("\n")) {
				if (!line.startsWith("data: {")) continue;
				JsonNode choice = objectMapper.readTree(line.substring(6)).path("choices").get(0);
				String fragment = choice.path("delta").path("content").asText("");
				// 完整结构化内容在验证完成前不可交付。
				if (!fragment.isEmpty()) assertThat(choice.path("finish_reason").asText()).isEqualTo("stop");
				content.append(fragment);
			}
		}
		else content.append(objectMapper.readTree(body).path("choices").get(0).path("message").path("content").asText());
		assertThat(objectMapper.readTree(content.toString()).path("company").asText()).isEqualTo(secret);
		verify(governanceService, timeout(1000)).settle(any(), any());
	}

	@ParameterizedTest
	@ValueSource(booleans = { false, true })
	void blocksSensitiveInputWithoutSendingOrReservingAndDoesNotEchoIt(boolean sensitiveKey) throws Exception {
		String secret = sensitiveKey ? "内部\"项目" : "synthetic-credential-not-real";
		setMaskingPolicy(true, sensitiveKey ? java.util.List.of(secret) : java.util.List.of());
		java.util.concurrent.atomic.AtomicInteger sent = new java.util.concurrent.atomic.AtomicInteger();
		upstream.createContext("/v1/chat/completions", exchange -> {
			sent.incrementAndGet();
			respond(exchange, 200, MediaType.APPLICATION_JSON_VALUE, "{}");
		});
		upstream.start();
		when(accessValidator.requireTenantUser()).thenReturn(user);
		var request = objectMapper.createObjectNode().put("model", "qwen-plus");
		var message = request.putArray("messages").addObject();
		if (sensitiveKey) {
			message.put("role", "assistant").putArray("tool_calls").addObject().put("id", "call_1")
					.put("type", "function").putObject("function").put("name", "lookup")
					.put("arguments", objectMapper.createObjectNode().put(secret, "value").toString());
		}
		else message.put("role", "user").put("content", "password: " + secret);
		String errorCode = sensitiveKey ? "masking_sensitive_protocol_field" : "masking_credential_blocked";
		var response = service.chatCompletions(objectMapper.writeValueAsBytes(request), metadata).block();
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(readBody(response)).contains(errorCode).doesNotContain(secret);
		assertThat(sent.get()).isZero();
		verify(governanceService, never()).reserve(any(), any());
		verify(rateLimiter, never()).acquireUpstream(any(), org.mockito.ArgumentMatchers.anyLong());
		var completion = ArgumentCaptor.forClass(AiGatewayGovernanceService.Completion.class);
		verify(governanceService).reject(eq(accounts), any(), completion.capture());
		assertThat(completion.getValue().errorCode()).isEqualTo(errorCode);
	}

	private String maskingEvent(com.fasterxml.jackson.databind.node.ObjectNode delta, String reason) {
		var event = objectMapper.createObjectNode();
		var choice = event.putArray("choices").addObject().put("index", 0);
		choice.set("delta", delta);
		if (reason == null) choice.putNull("finish_reason");
		else choice.put("finish_reason", reason);
		return "data: " + event + "\n\n";
	}

	@Test
	void forwardsAccountAliasAsOriginalModelName() throws Exception {
		String body = "{\"model\":\"account-two:qwen-plus\",\"messages\":[{\"role\":\"user\",\"content\":\"hello\"}],\"custom\":{\"enabled\":true}}";
		AtomicReference<byte[]> receivedBody = new AtomicReference<>();
		AtomicReference<String> receivedAuthorization = new AtomicReference<>();
		upstream.createContext("/v1/chat/completions", exchange -> {
			receivedBody.set(exchange.getRequestBody().readAllBytes());
			receivedAuthorization.set(exchange.getRequestHeaders().getFirst(HttpHeaders.AUTHORIZATION));
			respond(exchange, 200, MediaType.APPLICATION_JSON_VALUE,
					"{\"id\":\"chatcmpl-alias\",\"usage\":{\"prompt_tokens\":1,\"completion_tokens\":2,\"total_tokens\":3}}");
		});
		upstream.start();
		when(accessValidator.requireTenantUser()).thenReturn(user);
		when(modelResolver.resolve("account-two:qwen-plus")).thenReturn(resolvedTarget("qwen-plus", ModelTypeEnums.CHAT,
				"http://127.0.0.1:" + upstream.getAddress().getPort() + "/v1", 100));

		ResponseEntity<Flux<byte[]>> response = service.chatCompletions(body.getBytes(StandardCharsets.UTF_8), metadata).block();

		assertThat(response).isNotNull();
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(readBody(response)).contains("chatcmpl-alias");
		assertThat(objectMapper.readTree(receivedBody.get()))
				.isEqualTo(objectMapper.readTree(body.replace("account-two:qwen-plus", "qwen-plus")));
		assertThat(receivedAuthorization.get()).isEqualTo("Bearer upstream-secret");
	}

	@Test
	void forwardsOriginalJsonWithServerCredential() throws Exception {
		byte[] requestBody = "{\"model\":\"qwen-plus\",\"messages\":[{\"role\":\"user\",\"content\":\"hello\"}]}"
				.getBytes(StandardCharsets.UTF_8);
		AtomicReference<byte[]> receivedBody = new AtomicReference<>();
		AtomicReference<String> receivedAuthorization = new AtomicReference<>();
		upstream.createContext("/v1/chat/completions", exchange -> {
			receivedBody.set(exchange.getRequestBody().readAllBytes());
			receivedAuthorization.set(exchange.getRequestHeaders().getFirst(HttpHeaders.AUTHORIZATION));
			respond(exchange, 200, MediaType.APPLICATION_JSON_VALUE,
					"{\"id\":\"chatcmpl-1\",\"usage\":{\"prompt_tokens\":1,\"completion_tokens\":2,\"total_tokens\":3}}");
		});
		upstream.start();
		stubRuntimeModel("qwen-plus");

		ResponseEntity<Flux<byte[]>> response = service.chatCompletions(requestBody, metadata).block();

		assertThat(response).isNotNull();
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(readBody(response)).contains("chatcmpl-1");
		assertThat(receivedBody.get()).isEqualTo(requestBody);
		assertThat(receivedAuthorization.get()).isEqualTo("Bearer upstream-secret");
		ArgumentCaptor<AiGatewayGovernanceService.Completion> completionCaptor = ArgumentCaptor
				.forClass(AiGatewayGovernanceService.Completion.class);
		verify(governanceService).settle(any(), completionCaptor.capture());
		assertThat(completionCaptor.getValue().usage().totalTokens()).isEqualTo(3L);
		assertThat(completionCaptor.getValue().usage().source()).isEqualTo("ACTUAL");
	}

	@Test
	void preservesSseBody() throws Exception {
		String sse = "data: {\"choices\":[{\"delta\":{\"content\":\"hi\"}}]}\n\n"
				+ "data: {\"choices\":[],\"usage\":{\"total_tokens\":4}}\n\n"
				+ "data: [DONE]\n\n";
		upstream.createContext("/v1/chat/completions", exchange ->
				respond(exchange, 200, MediaType.TEXT_EVENT_STREAM_VALUE, sse));
		upstream.start();
		stubRuntimeModel("qwen-stream");

		ResponseEntity<Flux<byte[]>> response = service.chatCompletions(
				"{\"model\":\"qwen-stream\",\"stream\":true}".getBytes(StandardCharsets.UTF_8), metadata).block();

		assertThat(response).isNotNull();
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.TEXT_EVENT_STREAM);
		assertThat(readBody(response)).isEqualTo(sse);
	}

	@Test
	void preservesUpstreamOpenAiErrorStatusAndBody() throws Exception {
		String errorBody = "{\"error\":{\"message\":\"quota exceeded\",\"type\":\"insufficient_quota\",\"code\":\"quota\"}}";
		upstream.createContext("/v1/chat/completions", exchange -> {
			exchange.getResponseHeaders().set(HttpHeaders.RETRY_AFTER, "3");
			respond(exchange, 429, MediaType.APPLICATION_JSON_VALUE, errorBody);
		});
		upstream.start();
		stubRuntimeModel("qwen-quota");

		ResponseEntity<Flux<byte[]>> response = service.chatCompletions(
				"{\"model\":\"qwen-quota\"}".getBytes(StandardCharsets.UTF_8), metadata).block();

		assertThat(response).isNotNull();
		assertThat(response.getStatusCode().value()).isEqualTo(429);
		assertThat(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("3");
		assertThat(readBody(response)).isEqualTo(errorBody);
	}

	@Test
	void appliesConfiguredReadTimeout() throws Exception {
		aiKnowledgeProperties.setReadTimeout(1);
		createService();
		upstream.createContext("/v1/chat/completions", exchange -> {
			try {
				Thread.sleep(1500);
			}
			catch (InterruptedException exception) {
				Thread.currentThread().interrupt();
			}
			respond(exchange, 200, MediaType.APPLICATION_JSON_VALUE, "{\"id\":\"too-late\"}");
		});
		upstream.start();
		stubRuntimeModel("qwen-timeout");

		long startedAt = System.nanoTime();
		ResponseEntity<Flux<byte[]>> response = service.chatCompletions(
				"{\"model\":\"qwen-timeout\"}".getBytes(StandardCharsets.UTF_8), metadata).block();

		assertThat(response).isNotNull();
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.GATEWAY_TIMEOUT);
		assertThat(readBody(response)).contains("upstream_timeout");
		assertThat(System.nanoTime() - startedAt).isLessThan(java.time.Duration.ofSeconds(5).toNanos());
		verify(governanceService).release(any(), any());
	}

	@Test
	void rejectsAmbiguousModelWithoutSelectingFirst() {
		when(accessValidator.requireTenantUser()).thenReturn(user);
		when(modelResolver.resolve("duplicate"))
				.thenReturn(failedResolution(ResolutionStatus.AMBIGUOUS, null, null));

		ResponseEntity<Flux<byte[]>> response = service.chatCompletions(
				"{\"model\":\"duplicate\"}".getBytes(StandardCharsets.UTF_8), metadata).block();

		assertThat(response).isNotNull();
		assertThat(response.getStatusCode().value()).isEqualTo(409);
		assertThat(readBody(response)).contains("model_ambiguous");
	}

	@Test
	void returnsStorageErrorWhenModelResolutionFails() {
		when(accessValidator.requireTenantUser()).thenReturn(user);
		when(modelResolver.resolve("qwen-vl-plus")).thenThrow(new IllegalStateException("database unavailable"));

		ResponseEntity<Flux<byte[]>> response = service.chatCompletions(
				"{\"model\":\"qwen-vl-plus\"}".getBytes(StandardCharsets.UTF_8), metadata).block();

		assertThat(response).isNotNull();
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
		assertThat(readBody(response)).contains("gateway_state_unavailable");
	}

	@Test
    void forwardsResolvedVisionCapableChatTarget() throws Exception {
		byte[] requestBody = "{\"model\":\"kimi-k3\",\"messages\":[{\"role\":\"user\",\"content\":\"hello\"}]}"
				.getBytes(StandardCharsets.UTF_8);
		upstream.createContext("/v1/chat/completions", exchange -> respond(exchange, 200,
				MediaType.APPLICATION_JSON_VALUE, "{\"id\":\"chatcmpl-vision\"}"));
		upstream.start();
        stubRuntimeModel("kimi-k3", ModelTypeEnums.CHAT);

		ResponseEntity<Flux<byte[]>> response = service.chatCompletions(requestBody, metadata).block();

		assertThat(response).isNotNull();
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(readBody(response)).contains("chatcmpl-vision");
	}

	@Test
	void forwardsImageRequestAndCapturesArkUsage() throws Exception {
		byte[] requestBody = ("{\"model\":\"doubao-seedream-5-0-260128\",\"prompt\":\"海边日落\","
				+ "\"response_format\":\"b64_json\",\"stream\":false}")
				.getBytes(StandardCharsets.UTF_8);
		AtomicReference<byte[]> receivedBody = new AtomicReference<>();
		upstream.createContext("/v1/images/generations", exchange -> {
			receivedBody.set(exchange.getRequestBody().readAllBytes());
			respond(exchange, 200, MediaType.APPLICATION_JSON_VALUE,
					"{\"data\":[{\"b64_json\":\"aW1hZ2U=\"}],"
							+ "\"usage\":{\"input_tokens\":11,\"output_tokens\":22,\"total_tokens\":33}}");
		});
		upstream.start();
		stubImageModel("doubao-seedream-5-0-260128", SeedreamImageProfile.SEEDREAM_5_PRO);

		ResponseEntity<Flux<byte[]>> response = service.imageGenerations(requestBody, metadata).block();

		assertThat(response).isNotNull();
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		JsonNode forwarded = objectMapper.readTree(receivedBody.get());
		assertThat(forwarded.path("model").asText()).isEqualTo("doubao-seedream-5-0-260128");
		assertThat(forwarded.path("prompt").asText()).isEqualTo("海边日落");
		assertThat(forwarded.path("response_format").asText()).isEqualTo("b64_json");
		assertThat(forwarded.path("stream").asBoolean()).isFalse();
		assertThat(forwarded.path("watermark").asBoolean()).isFalse();
		assertThat(forwarded.has("sequential_image_generation")).isFalse();
		assertThat(readBody(response)).contains("b64_json");
		ArgumentCaptor<AiGatewayGovernanceService.Completion> completionCaptor = ArgumentCaptor
				.forClass(AiGatewayGovernanceService.Completion.class);
		verify(governanceService).settle(any(), completionCaptor.capture());
		assertThat(completionCaptor.getValue().usage().totalTokens()).isEqualTo(33L);
		assertThat(completionCaptor.getValue().usage().source()).isEqualTo("ACTUAL");
	}

	@Test
	void forwardsBailianImageRequestAsNativeProtocol() throws Exception {
		aiKnowledgeProperties.setReadTimeout(1);
		createService();
		byte[] requestBody = ("{\"model\":\"qwen-image-3.0\",\"prompt\":\"海边日落，尺寸 2048x2048\","
				+ "\"image\":[\"https://example.test/ref.png\"],\"watermark\":false}")
				.getBytes(StandardCharsets.UTF_8);
		AtomicReference<byte[]> receivedBody = new AtomicReference<>();
		AtomicReference<String> receivedAccept = new AtomicReference<>();
		upstream.createContext("/api/v1/services/aigc/multimodal-generation/generation", exchange -> {
			receivedBody.set(exchange.getRequestBody().readAllBytes());
			receivedAccept.set(exchange.getRequestHeaders().getFirst(HttpHeaders.ACCEPT));
			try {
				Thread.sleep(1500);
			}
			catch (InterruptedException exception) {
				Thread.currentThread().interrupt();
			}
			respond(exchange, 200, MediaType.APPLICATION_JSON_VALUE,
					"{\"output\":{\"choices\":[{\"message\":{\"content\":[{\"image\":\"https://example.test/image.png\"}]}}]},"
							+ "\"usage\":{\"output_image_count\":1}}");
		});
		upstream.start();
		when(accessValidator.requireTenantUser()).thenReturn(user);
		BailianImageProfile profile = BailianImageProfile.QWEN_IMAGE;
		when(modelResolver.resolveImage("qwen-image-3.0"))
				.thenReturn(resolvedImageTarget("qwen-image-3.0", profile,
						"http://127.0.0.1:" + upstream.getAddress().getPort(),
						"/api/v1/services/aigc/multimodal-generation/generation"));

		ResponseEntity<Flux<byte[]>> response = service.imageGenerations(requestBody, metadata).block();

		assertThat(response).isNotNull();
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		JsonNode forwarded = objectMapper.readTree(receivedBody.get());
		assertThat(forwarded.path("model").asText()).isEqualTo("qwen-image-3.0");
		JsonNode content = forwarded.path("input").path("messages").path(0).path("content");
		assertThat(content.path(0).path("image").asText()).isEqualTo("https://example.test/ref.png");
		assertThat(content.path(1).path("text").asText()).isEqualTo("海边日落，尺寸 2048x2048");
		assertThat(forwarded.path("parameters").path("n").asInt()).isEqualTo(1);
		assertThat(forwarded.path("parameters").path("watermark").asBoolean()).isFalse();
		assertThat(receivedAccept.get()).isEqualTo(MediaType.APPLICATION_JSON_VALUE);
		JsonNode mapped = objectMapper.readTree(readBody(response));
		assertThat(mapped.path("data").path(0).path("url").asText())
				.isEqualTo("https://example.test/image.png");
		assertThat(mapped.path("usage").path("output_image_count").asInt()).isEqualTo(1);
	}

	@Test
	void rejectsEmptySuccessfulImageResponse() throws Exception {
		upstream.createContext("/v1/images/generations", exchange ->
				respond(exchange, 200, MediaType.APPLICATION_JSON_VALUE, ""));
		upstream.start();
		stubImageModel("doubao-seedream-5-0-260128", SeedreamImageProfile.SEEDREAM_5_PRO);

		ResponseEntity<Flux<byte[]>> response = service.imageGenerations(
				("{\"model\":\"doubao-seedream-5-0-260128\",\"prompt\":\"海边日落\"}")
						.getBytes(StandardCharsets.UTF_8), metadata).block();

		assertThat(response).isNotNull();
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
		assertThat(readBody(response)).contains("upstream_invalid_response");
		verify(governanceService).release(any(), any());
	}

	@Test
	void resolvesAndForwardsDefaultImageModelWhenRequestOmitsModel() throws Exception {
		AtomicReference<byte[]> receivedBody = new AtomicReference<>();
		upstream.createContext("/v1/images/generations", exchange -> {
			receivedBody.set(exchange.getRequestBody().readAllBytes());
			respond(exchange, 200, MediaType.APPLICATION_JSON_VALUE,
					"{\"data\":[{\"b64_json\":\"aW1hZ2U=\"}],\"usage\":{\"total_tokens\":33}}");
		});
		upstream.start();
		when(accessValidator.requireTenantUser()).thenReturn(user);
		when(modelResolver.resolveImage("")).thenReturn(resolvedImageTarget("doubao-seedream-5-0-260128",
				SeedreamImageProfile.SEEDREAM_5_PRO,
				"http://127.0.0.1:" + upstream.getAddress().getPort() + "/v1"));

		ResponseEntity<Flux<byte[]>> response = service.imageGenerations(
				"{\"prompt\":\"海边日落\"}".getBytes(StandardCharsets.UTF_8), metadata).block();

		assertThat(response).isNotNull();
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getHeaders().getFirst("x-frame-model"))
				.isEqualTo("doubao-seedream-5-0-260128");
		assertThat(objectMapper.readTree(receivedBody.get()).path("model").asText())
				.isEqualTo("doubao-seedream-5-0-260128");
	}

	@Test
	void forwardsGptImageReferenceAsMultipartEditAndCapturesUsage() throws Exception {
		AtomicReference<byte[]> receivedBody = new AtomicReference<>();
		AtomicReference<String> receivedContentType = new AtomicReference<>();
		upstream.createContext("/v1/images/edits", exchange -> {
			receivedContentType.set(exchange.getRequestHeaders().getFirst(HttpHeaders.CONTENT_TYPE));
			receivedBody.set(exchange.getRequestBody().readAllBytes());
			respond(exchange, 200, MediaType.APPLICATION_JSON_VALUE,
					"{\"data\":[{\"b64_json\":\"ZWRpdGVk\"}],"
							+ "\"usage\":{\"input_tokens\":11,\"output_tokens\":22,\"total_tokens\":33}}");
		});
		upstream.start();
		when(accessValidator.requireTenantUser()).thenReturn(user);
		when(modelResolver.resolveImage("gpt-image-2"))
				.thenReturn(resolvedImageTarget("gpt-image-2", OpenAiImageProfile.GPT_IMAGE_2,
						"http://127.0.0.1:" + upstream.getAddress().getPort() + "/v1"));
		String reference = "data:image/png;base64,"
				+ java.util.Base64.getEncoder().encodeToString("image-bytes".getBytes(StandardCharsets.UTF_8));
		byte[] requestBody = ("{\"model\":\"gpt-image-2\",\"prompt\":\"保持主体，改成雨夜\","
				+ "\"output_format\":\"png\",\"watermark\":false,\"image\":[\"" + reference + "\"]}")
				.getBytes(StandardCharsets.UTF_8);

		ResponseEntity<Flux<byte[]>> response = service.imageGenerations(requestBody, metadata).block();

		assertThat(response).isNotNull();
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(receivedContentType.get()).startsWith(MediaType.MULTIPART_FORM_DATA_VALUE + ";boundary=");
		String multipart = new String(receivedBody.get(), StandardCharsets.ISO_8859_1);
		assertThat(multipart).contains("name=\"model\"", "gpt-image-2", "name=\"image[]\"", "image-bytes");
		assertThat(multipart).doesNotContain("name=\"watermark\"");
		assertThat(readBody(response)).contains("ZWRpdGVk");
		ArgumentCaptor<AiGatewayGovernanceService.Completion> completionCaptor = ArgumentCaptor
				.forClass(AiGatewayGovernanceService.Completion.class);
		verify(governanceService).settle(any(), completionCaptor.capture());
		assertThat(completionCaptor.getValue().usage().totalTokens()).isEqualTo(33L);
	}

	@Test
	void resolvesAndForwardsDefaultImageModelWhenImageEditOmitsModel() throws Exception {
		AtomicReference<byte[]> receivedBody = new AtomicReference<>();
		upstream.createContext("/v1/images/edits", exchange -> {
			receivedBody.set(exchange.getRequestBody().readAllBytes());
			respond(exchange, 200, MediaType.APPLICATION_JSON_VALUE,
					"{\"data\":[{\"b64_json\":\"ZWRpdGVk\"}],\"usage\":{\"total_tokens\":33}}");
		});
		upstream.start();
		when(accessValidator.requireTenantUser()).thenReturn(user);
		when(modelResolver.resolveImage("")).thenReturn(resolvedImageTarget("gpt-image-2",
				OpenAiImageProfile.GPT_IMAGE_2,
				"http://127.0.0.1:" + upstream.getAddress().getPort() + "/v1"));
		String reference = "data:image/png;base64,"
				+ java.util.Base64.getEncoder().encodeToString("image-bytes".getBytes(StandardCharsets.UTF_8));
		byte[] requestBody = ("{\"prompt\":\"保持主体，改成雨夜\",\"image\":\"" + reference + "\"}")
				.getBytes(StandardCharsets.UTF_8);

		ResponseEntity<Flux<byte[]>> response = service.imageGenerations(requestBody, metadata).block();

		assertThat(response).isNotNull();
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getHeaders().getFirst("x-frame-model")).isEqualTo("gpt-image-2");
		String multipart = new String(receivedBody.get(), StandardCharsets.ISO_8859_1);
		assertThat(multipart).contains("name=\"model\"", "gpt-image-2", "name=\"image[]\"");
	}

	@Test
	void rejectsUnsupportedImageParameterBeforeUpstream() {
		when(accessValidator.requireTenantUser()).thenReturn(user);
		when(modelResolver.resolveImage("gpt-image-2"))
				.thenReturn(resolvedImageTarget("gpt-image-2", OpenAiImageProfile.GPT_IMAGE_2,
						"http://127.0.0.1:1/v1"));

		ResponseEntity<Flux<byte[]>> response = service.imageGenerations(
				"{\"model\":\"gpt-image-2\",\"prompt\":\"test\",\"input_fidelity\":\"high\"}"
						.getBytes(StandardCharsets.UTF_8), metadata).block();

		assertThat(response).isNotNull();
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(readBody(response)).contains("image_parameter_not_supported");
		verify(governanceService).reject(eq(accounts), any(), any());
	}

	@Test
	void rejectsGptImageHttpReferenceUrl() {
		when(accessValidator.requireTenantUser()).thenReturn(user);
		when(modelResolver.resolveImage("gpt-image-2"))
				.thenReturn(resolvedImageTarget("gpt-image-2", OpenAiImageProfile.GPT_IMAGE_2,
						"http://127.0.0.1:1/v1"));

		ResponseEntity<Flux<byte[]>> response = service.imageGenerations(
				"{\"model\":\"gpt-image-2\",\"prompt\":\"test\",\"image\":[\"https://example.test/ref.png\"]}"
						.getBytes(StandardCharsets.UTF_8), metadata).block();

		assertThat(response).isNotNull();
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(readBody(response)).contains("reference_image_url_unsupported");
		verify(governanceService).reject(eq(accounts), any(), any());
	}

	@Test
	void rejectsUnsupportedSequentialParameterForSeedreamPro() {
		when(accessValidator.requireTenantUser()).thenReturn(user);
		when(modelResolver.resolveImage("doubao-seedream-5-0-260128"))
				.thenReturn(resolvedImageTarget("doubao-seedream-5-0-260128", SeedreamImageProfile.SEEDREAM_5_PRO,
						"http://127.0.0.1:1/v1"));

		ResponseEntity<Flux<byte[]>> response = service.imageGenerations(("{\"model\":"
				+ "\"doubao-seedream-5-0-260128\",\"prompt\":\"test\","
				+ "\"sequential_image_generation\":\"disabled\"}").getBytes(StandardCharsets.UTF_8), metadata).block();

		assertThat(response).isNotNull();
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(readBody(response)).contains("sequential_parameter_not_supported");
		verify(governanceService).reject(eq(accounts), any(), any());
	}

	@Test
	void returnsOpenAiErrorForNonUserAuthentication() {
		when(accessValidator.requireTenantUser())
				.thenThrow(new ResponseStatusException(HttpStatus.UNAUTHORIZED, "需要用户登录"));

		ResponseEntity<Flux<byte[]>> response = service.chatCompletions(
				"{\"model\":\"qwen\"}".getBytes(StandardCharsets.UTF_8), metadata).block();

		assertThat(response).isNotNull();
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
		assertThat(readBody(response)).contains("authentication_error", "unauthorized");
	}

	@ParameterizedTest
	@ValueSource(booleans = { false, true })
	void releasesReservationWhenClientCancelsStream(boolean masking) throws Exception {
		setMaskingPolicy(masking, java.util.List.of());
		String sse = "data: {\"choices\":[{\"index\":0,\"delta\":{\"content\":\"hi\"}}]}\n\n";
		upstream.createContext("/v1/chat/completions",
				exchange -> respond(exchange, 200, MediaType.TEXT_EVENT_STREAM_VALUE, sse));
		upstream.start();
		stubRuntimeModel("qwen-cancel");

		ResponseEntity<Flux<byte[]>> response = service
				.chatCompletions("{\"model\":\"qwen-cancel\",\"stream\":true,\"messages\":[{\"role\":\"user\",\"content\":\"13800138000\"}]}".getBytes(StandardCharsets.UTF_8),
						metadata)
				.block();
		assertThat(response).isNotNull();
		byte[] first = response.getBody().take(1).blockLast();
		assertThat(new String(first, StandardCharsets.UTF_8)).contains("hi").doesNotContain("masking_");

		verify(governanceService, timeout(2000)).release(any(), any());
		verify(governanceService, never()).settle(any(), any());
	}

	@ParameterizedTest
	@ValueSource(booleans = { false, true })
	void releasesReservationWhenCancelledBeforeUpstreamResponds(boolean masking) throws Exception {
		setMaskingPolicy(masking, java.util.List.of());
		CountDownLatch upstreamReceived = new CountDownLatch(1);
		upstream.createContext("/v1/chat/completions", exchange -> {
			upstreamReceived.countDown();
			try {
				Thread.sleep(3000);
			}
			catch (InterruptedException exception) {
				Thread.currentThread().interrupt();
			}
			respond(exchange, 200, MediaType.APPLICATION_JSON_VALUE, "{\"id\":\"too-late\"}");
		});
		upstream.start();
		stubRuntimeModel("qwen-cancel-early");

		Disposable subscription = service
				.chatCompletions("{\"model\":\"qwen-cancel-early\",\"messages\":[{\"role\":\"user\",\"content\":\"13800138000\"}]}".getBytes(StandardCharsets.UTF_8), metadata)
				.subscribe();
		assertThat(upstreamReceived.await(2, TimeUnit.SECONDS)).isTrue();
		subscription.dispose();

		ArgumentCaptor<AiGatewayGovernanceService.Completion> completionCaptor = ArgumentCaptor
				.forClass(AiGatewayGovernanceService.Completion.class);
		verify(governanceService, timeout(2000)).release(any(), completionCaptor.capture());
		assertThat(completionCaptor.getValue().callStatus()).isEqualTo("CANCELLED");
		verify(rateLimiter, timeout(2000)).releaseUpstream(accounts);
		verify(governanceService, never()).settle(any(), any());
	}

	@Test
	void capturesTrailingUsageAfterLargeSsePayload() throws Exception {
		String padding = "data: {\"choices\":[{\"delta\":{\"content\":\"" + "x".repeat(400) + "\"}}]}\n\n";
		StringBuilder sse = new StringBuilder();
		while (sse.length() < 20_000) {
			sse.append(padding);
		}
		sse.append("data: {\"choices\":[],\"usage\":{\"prompt_tokens\":1,\"completion_tokens\":2,\"total_tokens\":9}}\n\n");
		sse.append("data: [DONE]\n\n");
		upstream.createContext("/v1/chat/completions",
				exchange -> respond(exchange, 200, MediaType.TEXT_EVENT_STREAM_VALUE, sse.toString()));
		upstream.start();
		stubRuntimeModel("qwen-large");

		ResponseEntity<Flux<byte[]>> response = service
				.chatCompletions("{\"model\":\"qwen-large\",\"stream\":true}".getBytes(StandardCharsets.UTF_8),
						metadata)
				.block();
		assertThat(readBody(response)).contains("total_tokens");
		ArgumentCaptor<AiGatewayGovernanceService.Completion> completionCaptor = ArgumentCaptor
				.forClass(AiGatewayGovernanceService.Completion.class);
		verify(governanceService, timeout(2000)).settle(any(), completionCaptor.capture());
		assertThat(completionCaptor.getValue().usage().totalTokens()).isEqualTo(9L);
		assertThat(completionCaptor.getValue().usage().source()).isEqualTo("ACTUAL");
	}

	@Test
	void capturesTrailingUsageAfterLargeJsonPayload() throws Exception {
		String body = "{\"id\":\"chatcmpl-large\",\"choices\":[{\"message\":{\"content\":\""
				+ "x".repeat(20_000)
				+ "\"}}],\"usage\":{\"prompt_tokens\":3,\"completion_tokens\":5,\"total_tokens\":8}}";
		upstream.createContext("/v1/chat/completions",
				exchange -> respond(exchange, 200, MediaType.APPLICATION_JSON_VALUE, body));
		upstream.start();
		stubRuntimeModel("qwen-large-json");

		ResponseEntity<Flux<byte[]>> response = service.chatCompletions(
				"{\"model\":\"qwen-large-json\"}".getBytes(StandardCharsets.UTF_8), metadata).block();

		assertThat(response).isNotNull();
		assertThat(readBody(response)).contains("chatcmpl-large", "total_tokens");
		ArgumentCaptor<AiGatewayGovernanceService.Completion> completionCaptor = ArgumentCaptor
				.forClass(AiGatewayGovernanceService.Completion.class);
		verify(governanceService, timeout(2000)).settle(any(), completionCaptor.capture());
		assertThat(completionCaptor.getValue().usage().totalTokens()).isEqualTo(8L);
		assertThat(completionCaptor.getValue().usage().source()).isEqualTo("ACTUAL");
	}

	@Test
	void preservesUtf8AcrossObserverChunks() {
		String error = "{\"error\":{\"message\":\"调用失败\",\"type\":\"api_error\",\"code\":\"额度不足\"}}";
		byte[] bytes = error.getBytes(StandardCharsets.UTF_8);
		byte[] marker = "额".getBytes(StandardCharsets.UTF_8);
		int markerStart = indexOf(bytes, marker);
		assertThat(markerStart).isGreaterThanOrEqualTo(0);
		OpenAIProxyServiceImpl.UsageObserver observer = new OpenAIProxyServiceImpl.UsageObserver(objectMapper);

		observer.accept(java.util.Arrays.copyOfRange(bytes, 0, markerStart + 1));
		observer.accept(java.util.Arrays.copyOfRange(bytes, markerStart + 1, bytes.length));

		assertThat(observer.usage().errorCode()).isEqualTo("额度不足");
	}

	@Test
	void returnsValidJsonWhenJacksonErrorSerializationFails() throws Exception {
		ObjectMapper fallbackMapper = spy(new ObjectMapper());
		doThrow(JsonMappingException.fromUnexpectedIOE(new IOException("serialization failed")))
				.when(fallbackMapper).writeValueAsBytes(any());
		createService(fallbackMapper);
		String message = "需要\"登录\n请重试";
		when(accessValidator.requireTenantUser())
				.thenThrow(new ResponseStatusException(HttpStatus.UNAUTHORIZED, message));

		ResponseEntity<Flux<byte[]>> response = service.chatCompletions(
				"{\"model\":\"qwen\"}".getBytes(StandardCharsets.UTF_8), metadata).block();

		assertThat(response).isNotNull();
		JsonNode error = objectMapper.readTree(readBody(response)).path("error");
		assertThat(error.path("message").asText()).isEqualTo(message);
		assertThat(error.path("code").asText()).isEqualTo("unauthorized");
	}

	@Test
	void recordsUpstreamConnectionFailureOnce() {
		SimpleMeterRegistry registry = new SimpleMeterRegistry();
		when(meterRegistries.orderedStream()).thenAnswer(invocation -> Stream.of(registry));
		createService();
		when(accessValidator.requireTenantUser()).thenReturn(user);
		when(modelResolver.resolve("qwen-offline"))
				.thenReturn(resolvedTarget("qwen-offline", ModelTypeEnums.CHAT, "http://127.0.0.1:1/v1", 100));

		ResponseEntity<Flux<byte[]>> response = service.chatCompletions(
				"{\"model\":\"qwen-offline\"}".getBytes(StandardCharsets.UTF_8), metadata).block();

		assertThat(response).isNotNull();
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
		assertThat(readBody(response)).contains("upstream_unavailable");
		double requestCount = registry.find("frame.openai.proxy.requests")
				.counters()
				.stream()
				.mapToDouble(counter -> counter.count())
				.sum();
		assertThat(requestCount).isEqualTo(1D);
	}

	@Test
	void recordsRequestRateLimitRejection() {
		when(accessValidator.requireTenantUser()).thenReturn(user);
		doThrow(AiGatewayException.rate("rpm_limit_exceeded", "请求频率超过限制")).when(rateLimiter)
				.checkRequestRate(accounts);

		ResponseEntity<Flux<byte[]>> response = service.chatCompletions(
				"{\"model\":\"qwen\"}".getBytes(StandardCharsets.UTF_8), metadata).block();

		assertThat(response).isNotNull();
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
		assertThat(readBody(response)).contains("rate_limit_error", "rpm_limit_exceeded");
		verify(governanceService).reject(eq(accounts), any(), any());
	}

	@Test
	void rejectsDisallowedIpBeforeRateLimitingOrParsingRequest() {
		PreparedAccounts restricted = new PreparedAccounts(7L, "tester", 3L, 101L, 102L, true, true, null, null,
				null, "192.168.1.0/24", accounts.maskingPolicy());
		when(accessValidator.requireTenantUser()).thenReturn(user);
		when(governanceService.prepare(user)).thenReturn(restricted);

		ResponseEntity<Flux<byte[]>> response = service.chatCompletions("not-json".getBytes(StandardCharsets.UTF_8),
				new RequestMetadata("203.0.113.9", "test")).block();

		assertThat(response).isNotNull();
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
		assertThat(readBody(response)).contains("permission_error", "ip_not_allowed");
		verify(governanceService).reject(eq(restricted), any(), any());
		verify(rateLimiter, never()).checkRequestRate(any());
		verify(modelResolver, never()).resolve(any());
	}

	@Test
	void rejectsUnavailableClientIpWhenTenantHasRules() {
		PreparedAccounts restricted = new PreparedAccounts(7L, "tester", 3L, 101L, 102L, true, true, null, null,
				null, "192.168.1.0/24", accounts.maskingPolicy());
		when(accessValidator.requireTenantUser()).thenReturn(user);
		when(governanceService.prepare(user)).thenReturn(restricted);

		ResponseEntity<Flux<byte[]>> response = service.chatCompletions("{}".getBytes(StandardCharsets.UTF_8),
				new RequestMetadata(null, "test")).block();

		assertThat(response).isNotNull();
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
		assertThat(readBody(response)).contains("client_ip_unavailable");
		verify(governanceService).reject(eq(restricted), any(), any());
		verify(rateLimiter, never()).checkRequestRate(any());
	}

	@Test
	void rejectsModelWithoutResponseLimitBeforeCallingProvider() {
		when(accessValidator.requireTenantUser()).thenReturn(user);
		when(modelResolver.resolve("qwen-no-limit"))
				.thenReturn(failedResolution(ResolutionStatus.RESPONSE_LIMIT_REQUIRED, 1L, 10L));

		ResponseEntity<Flux<byte[]>> response = service.chatCompletions(
				"{\"model\":\"qwen-no-limit\"}".getBytes(StandardCharsets.UTF_8), metadata).block();

		assertThat(response).isNotNull();
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(readBody(response)).contains("response_limit_required");
		verify(governanceService).reject(eq(accounts), any(), any());
	}

	private void stubRuntimeModel(String modelName) {
		stubRuntimeModel(modelName, ModelTypeEnums.CHAT);
	}

	private void stubRuntimeModel(String modelName, ModelTypeEnums modelType) {
		when(accessValidator.requireTenantUser()).thenReturn(user);
		when(modelResolver.resolve(modelName)).thenReturn(resolvedTarget(modelName, modelType,
				"http://127.0.0.1:" + upstream.getAddress().getPort() + "/v1", 100));
	}

	private void stubImageModel(String modelName, SeedreamImageProfile profile) {
		when(accessValidator.requireTenantUser()).thenReturn(user);
		when(modelResolver.resolveImage(modelName)).thenReturn(resolvedImageTarget(modelName, profile,
				"http://127.0.0.1:" + upstream.getAddress().getPort() + "/v1"));
	}

	private void setMaskingPolicy(boolean enabled, java.util.List<String> words) {
		accounts = new PreparedAccounts(accounts.tenantId(), accounts.username(), accounts.deptId(),
				accounts.tenantAccountId(), accounts.userAccountId(), accounts.tenantEnabled(), accounts.userEnabled(),
				accounts.userRpm(), accounts.userTpm(), accounts.userConcurrency(), accounts.tenantAllowedIps(),
				new GatewayMaskingPolicy(accounts.tenantId(), accounts.tenantAccountId(), enabled, words));
	}

	private void createService() {
		createService(objectMapper);
	}

	private void createService(ObjectMapper mapper) {
		service = new OpenAIProxyServiceImpl(modelResolver, mapper, accessValidator,
				governanceService, rateLimiter, tokenEstimator, aiKnowledgeProperties, meterRegistries);
	}

	private Resolution resolvedTarget(String modelName, ModelTypeEnums modelType, String baseUrl, int responseLimit) {
		ProxyTarget target = new ProxyTarget(1L, 10L, "OpenAI Compatible", modelName, modelType.getType(),
				responseLimit, URI.create(baseUrl + "/chat/completions"), "upstream-secret", null);
		return new Resolution(ResolutionStatus.OK, target.modelId(), target.providerId(), target);
	}

	private Resolution failedResolution(ResolutionStatus status, Long modelId, Long providerId) {
		return new Resolution(status, modelId, providerId, null);
	}

	private Resolution resolvedImageTarget(String modelName, ImageProxyProfile profile, String baseUrl) {
		return resolvedImageTarget(modelName, profile, baseUrl, "/images/generations");
	}

	private Resolution resolvedImageTarget(String modelName, ImageProxyProfile profile, String baseUrl,
			String endpointPath) {
		ProxyTarget target = new ProxyTarget(1L, 10L, "Volcano Ark", modelName, ModelTypeEnums.IMAGE.getType(),
				null, URI.create(baseUrl + endpointPath), "upstream-secret", profile);
		return new Resolution(ResolutionStatus.OK, target.modelId(), target.providerId(), target);
	}

	private String readBody(ResponseEntity<Flux<byte[]>> response) {
		byte[] bytes = response.getBody().reduce(new byte[0], (previous, next) -> {
			byte[] combined = new byte[previous.length + next.length];
			System.arraycopy(previous, 0, combined, 0, previous.length);
			System.arraycopy(next, 0, combined, previous.length, next.length);
			return combined;
		}).block();
		return new String(bytes, StandardCharsets.UTF_8);
	}

	private int indexOf(byte[] source, byte[] target) {
		for (int index = 0; index <= source.length - target.length; index++) {
			boolean matches = true;
			for (int targetIndex = 0; targetIndex < target.length; targetIndex++) {
				if (source[index + targetIndex] != target[targetIndex]) {
					matches = false;
					break;
				}
			}
			if (matches) {
				return index;
			}
		}
		return -1;
	}

	private void respond(HttpExchange exchange, int status, String contentType, String body) throws IOException {
		byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().set(HttpHeaders.CONTENT_TYPE, contentType);
		exchange.sendResponseHeaders(status, bytes.length);
		exchange.getResponseBody().write(bytes);
		exchange.close();
	}

}
