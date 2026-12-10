package com.shiwensoft.frame.aigc.controller;

import com.shiwensoft.frame.aigc.service.OpenAIProxyService;
import com.shiwensoft.frame.aigc.service.AiGatewayGovernanceService.RequestMetadata;
import com.shiwensoft.frame.aigc.support.gateway.AiGatewayClientIpResolver;
import com.shiwensoft.frame.common.api.encrypt.annotation.NoEncrypt;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link OpenAIProxyController} MVC 流式响应适配测试。
 *
 * @author frame
 * @date 2026/08/14
 */
class OpenAIProxyControllerTests {

	private MockMvc mockMvc;

	private OpenAIProxyService service;

	private AiGatewayClientIpResolver clientIpResolver;

	@BeforeEach
	void setUp() {
		service = mock(OpenAIProxyService.class);
		clientIpResolver = mock(AiGatewayClientIpResolver.class);
		byte[] sse = "data: {\"choices\":[]}\n\ndata: [DONE]\n\n".getBytes(StandardCharsets.UTF_8);
		when(service.chatCompletions(any(), any())).thenReturn(Mono.just(ResponseEntity.ok()
				.contentType(MediaType.TEXT_EVENT_STREAM)
				.body(Flux.just(sse))));
		when(service.imageGenerations(any(), any())).thenReturn(Mono.just(ResponseEntity.ok()
				.contentType(MediaType.APPLICATION_JSON)
				.body(Flux.just("{\"data\":[{\"b64_json\":\"aW1hZ2U=\"}]}".getBytes(StandardCharsets.UTF_8)))));
		when(clientIpResolver.resolve(any())).thenReturn("198.51.100.7");
		mockMvc = MockMvcBuilders.standaloneSetup(new OpenAIProxyController(service, clientIpResolver)).build();
	}

	@Test
	void streamsRawResponseWithoutWrappingProtocolBody() throws Exception {
		assertThat(Arrays.stream(OpenAIProxyController.class.getDeclaredMethods())
				.filter(method -> method.getName().equals("chatCompletions"))
				.findFirst()
				.orElseThrow()
				.isAnnotationPresent(NoEncrypt.class)).isTrue();
		MvcResult pending = mockMvc.perform(post("/openai/v1/chat/completions")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"model\":\"qwen\",\"stream\":true}"))
				.andExpect(request().asyncStarted())
				.andReturn();

		assertThat(pending.getRequest().getAsyncContext().getTimeout())
				.isEqualTo(OpenAIProxyController.CHAT_COMPLETIONS_ASYNC_TIMEOUT_MILLIS);

		mockMvc.perform(asyncDispatch(pending))
				.andExpect(status().isOk())
				.andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM))
				.andExpect(content().string("data: {\"choices\":[]}\n\ndata: [DONE]\n\n"));
	}

	@Test
	void passesResolverResultToProxyService() throws Exception {
		MvcResult pending = mockMvc.perform(post("/openai/v1/chat/completions")
				.contentType(MediaType.APPLICATION_JSON)
				.header("X-Forwarded-For", "203.0.113.9")
				.content("{\"model\":\"qwen\"}"))
			.andExpect(request().asyncStarted())
			.andReturn();
		mockMvc.perform(asyncDispatch(pending)).andExpect(status().isOk());

		ArgumentCaptor<RequestMetadata> metadataCaptor = ArgumentCaptor.forClass(RequestMetadata.class);
		verify(service).chatCompletions(any(), metadataCaptor.capture());
		assertThat(metadataCaptor.getValue().clientIp()).isEqualTo("198.51.100.7");
	}

	@Test
	void returnsGatewayTimeoutAndCancelsUpstreamWhenNoResponseArrives() throws Exception {
		java.util.concurrent.atomic.AtomicBoolean cancelled = new java.util.concurrent.atomic.AtomicBoolean();
		when(service.chatCompletions(any(), any())).thenReturn(Mono.<ResponseEntity<Flux<byte[]>>>never()
				.doOnCancel(() -> cancelled.set(true)));
		MvcResult pending = mockMvc.perform(post("/openai/v1/chat/completions")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"model\":\"qwen\"}"))
			.andExpect(request().asyncStarted())
			.andReturn();
		var asyncContext = (org.springframework.mock.web.MockAsyncContext) pending.getRequest().getAsyncContext();
		for (var listener : asyncContext.getListeners()) listener.onTimeout(null);

		mockMvc.perform(asyncDispatch(pending))
				.andExpect(status().isGatewayTimeout())
				.andExpect(content().json("{\"error\":{\"code\":\"upstream_timeout\"}}"));
		assertThat(cancelled).isTrue();
	}

	@Test
	void proxiesImageGenerationsWithoutChangingTheResponseBody() throws Exception {
		assertThat(Arrays.stream(OpenAIProxyController.class.getDeclaredMethods())
				.filter(method -> method.getName().equals("imageGenerations"))
				.findFirst()
				.orElseThrow()
				.isAnnotationPresent(NoEncrypt.class)).isTrue();
		MvcResult pending = mockMvc.perform(post("/openai/v1/images/generations")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"model\":\"doubao-seedream-5-0-260128\",\"prompt\":\"test\"}"))
				.andExpect(request().asyncStarted())
				.andReturn();
		assertThat(pending.getRequest().getAsyncContext().getTimeout())
				.isEqualTo(OpenAIProxyController.IMAGE_GENERATION_ASYNC_TIMEOUT_MILLIS);

		mockMvc.perform(asyncDispatch(pending))
				.andExpect(status().isOk())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
				.andExpect(content().json("{\"data\":[{\"b64_json\":\"aW1hZ2U=\"}]}"));
		verify(service).imageGenerations(any(), any());
	}

}
