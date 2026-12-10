package com.shiwensoft.frame.aigc.controller;

import com.shiwensoft.frame.aigc.service.AiGatewayGovernanceService.RequestMetadata;
import com.shiwensoft.frame.aigc.service.OpenAIProxyService;
import com.shiwensoft.frame.aigc.support.gateway.AiGatewayClientIpResolver;
import com.shiwensoft.frame.common.api.encrypt.annotation.NoEncrypt;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.async.DeferredResult;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitter;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

/**
 * PigWork 使用的标准 OpenAI 协议反向代理。
 *
 * @author frame
 * @date 2026/08/14
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/openai/v1")
@Tag(description = "OpenAIProxy", name = "OpenAI协议代理")
@SecurityRequirement(name = HttpHeaders.AUTHORIZATION)
public class OpenAIProxyController {

	static final long IMAGE_GENERATION_ASYNC_TIMEOUT_MILLIS = 5 * 60 * 1000L;

	/** 脱敏的非流式响应须完整还原后才提交响应头，默认 30 秒 Servlet 异步超时会中断长回答。 */
	static final long CHAT_COMPLETIONS_ASYNC_TIMEOUT_MILLIS = 10 * 60 * 1000L;

	private static final byte[] TIMEOUT_BODY = ("{\"error\":{\"message\":\"模型服务响应超时\",\"type\":\"api_error\","
			+ "\"param\":null,\"code\":\"upstream_timeout\"}}").getBytes(StandardCharsets.UTF_8);

	private final OpenAIProxyService openAIProxyService;

	private final AiGatewayClientIpResolver clientIpResolver;

	/**
	 * 透明代理 OpenAI Chat Completions，支持普通 JSON 与 SSE 流式响应。
	 * @param requestBody 原始请求体
	 * @param request 当前 HTTP 请求，用于记录客户端 IP 与 User-Agent
	 * @return 上游或网关错误响应
	 */
	@PostMapping(value = "/chat/completions", consumes = "application/json")
	@NoEncrypt
	@Operation(summary = "代理 Chat Completions", description = "使用当前租户服务端维护的模型厂商凭据转发请求")
	public DeferredResult<ResponseEntity<ResponseBodyEmitter>> chatCompletions(@RequestBody byte[] requestBody,
			HttpServletRequest request) {
		RequestMetadata metadata = new RequestMetadata(clientIpResolver.resolve(request),
				request.getHeader(HttpHeaders.USER_AGENT));
		return deferred(openAIProxyService.chatCompletions(requestBody, metadata), CHAT_COMPLETIONS_ASYNC_TIMEOUT_MILLIS);
	}

	/**
	 * 代理统一 OpenAI 超集图片请求；image 参考图由网关按厂商协议转换，未传 model 时解析当前租户默认图片模型。
	 * @param requestBody 原始请求体，model 可省略
	 * @param request 当前 HTTP 请求
	 * @return 上游或网关错误响应
	 */
	@PostMapping(value = "/images/generations", consumes = "application/json")
	@NoEncrypt
	@Operation(summary = "代理 Image Generations", description = "使用当前租户服务端维护的图片模型凭据转发请求，未指定 model 时使用默认图片模型")
	public DeferredResult<ResponseEntity<ResponseBodyEmitter>> imageGenerations(@RequestBody byte[] requestBody,
			HttpServletRequest request) {
		RequestMetadata metadata = new RequestMetadata(clientIpResolver.resolve(request),
				request.getHeader(HttpHeaders.USER_AGENT));
		return deferred(openAIProxyService.imageGenerations(requestBody, metadata), IMAGE_GENERATION_ASYNC_TIMEOUT_MILLIS);
	}

	/**
	 * 订阅代理响应并设置异步超时；超时取消上游订阅以释放额度，返回 OpenAI 格式的 504，而非全局 500。
	 * @param response 代理服务返回的响应
	 * @param timeoutMillis 等待响应头的最长毫秒数
	 * @return 交给 Spring MVC 的异步结果
	 */
	private DeferredResult<ResponseEntity<ResponseBodyEmitter>> deferred(Mono<ResponseEntity<Flux<byte[]>>> response,
			long timeoutMillis) {
		DeferredResult<ResponseEntity<ResponseBodyEmitter>> result = new DeferredResult<>(timeoutMillis,
				() -> toResponseBodyEmitter(ResponseEntity.status(HttpStatus.GATEWAY_TIMEOUT)
						.contentType(MediaType.APPLICATION_JSON)
						.body(Flux.just(TIMEOUT_BODY))));
		Disposable subscription = response.map(this::toResponseBodyEmitter)
				.subscribe(result::setResult, result::setErrorResult);
		result.onCompletion(subscription::dispose);
		result.onTimeout(subscription::dispose);
		return result;
	}

	private ResponseEntity<ResponseBodyEmitter> toResponseBodyEmitter(ResponseEntity<Flux<byte[]>> response) {
		ResponseBodyEmitter emitter = new ResponseBodyEmitter(0L);
		AtomicReference<Disposable> subscriptionRef = new AtomicReference<>();
		MediaType contentType = Objects.requireNonNullElse(response.getHeaders().getContentType(),
				MediaType.APPLICATION_OCTET_STREAM);
		Disposable subscription = Objects.requireNonNull(response.getBody()).subscribe(bytes -> {
			try {
				emitter.send(bytes, contentType);
			}
			catch (IOException exception) {
				log.warn("OpenAI 代理响应写入失败", exception);
				Disposable current = subscriptionRef.get();
				if (current != null) {
					current.dispose();
				}
				emitter.completeWithError(exception);
			}
		}, emitter::completeWithError, emitter::complete);
		subscriptionRef.set(subscription);
		emitter.onCompletion(subscription::dispose);
		emitter.onError(error -> subscription.dispose());
		emitter.onTimeout(subscription::dispose);
		return ResponseEntity.status(response.getStatusCode()).headers(response.getHeaders()).body(emitter);
	}

}
