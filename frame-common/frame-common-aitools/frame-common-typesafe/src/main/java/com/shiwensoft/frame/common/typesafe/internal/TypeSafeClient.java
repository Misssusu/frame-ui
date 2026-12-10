/*
 * Adapted from LangChain4j 1.22.0-beta32 and PR #6754 (0501981).
 * Copyright LangChain4j contributors. Licensed under Apache License 2.0.
 * See src/main/resources/META-INF/LICENSE and NOTICE in this module.
 */
package com.shiwensoft.frame.common.typesafe.internal;

import dev.langchain4j.Internal;
import static dev.langchain4j.http.client.HttpMethod.POST;
import static dev.langchain4j.internal.CompletableFutureUtils.propagateCancellation;
import static dev.langchain4j.internal.Utils.ensureTrailingForwardSlash;
import static dev.langchain4j.internal.Utils.getOrDefault;
import static dev.langchain4j.internal.ValidationUtils.ensureNotBlank;
import static java.time.Duration.ofSeconds;

import dev.langchain4j.http.client.HttpClient;
import dev.langchain4j.http.client.HttpClientBuilder;
import dev.langchain4j.http.client.HttpClientBuilderLoader;
import dev.langchain4j.http.client.HttpRequest;
import dev.langchain4j.http.client.SuccessfulHttpResponse;
import dev.langchain4j.http.client.log.LoggingHttpClient;
import dev.langchain4j.internal.Json;
import dev.langchain4j.internal.ProviderJson;
import dev.langchain4j.internal.ProviderJsonSpec;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import org.slf4j.Logger;

/**
 * System One 协议传输客户端，负责 JSON 编解码、图片实验性请求头及异步取消传播。 不校验业务答案，也不执行重试；这些职责由模型与映射器承担。
 */
@Internal
public class TypeSafeClient {

	private static final Json.JsonCodec CODEC = ProviderJson
		.codec(ProviderJsonSpec.builder().propertyNaming(ProviderJsonSpec.PropertyNaming.SNAKE_CASE).build());

	private final HttpClient httpClient;

	private final String baseUrl;

	private final String authorizationHeader;

	private final Supplier<Map<String, String>> customHeadersSupplier;

	private TypeSafeClient(Builder builder) {
		HttpClientBuilder httpClientBuilder = getOrDefault(builder.httpClientBuilder,
				HttpClientBuilderLoader::loadHttpClientBuilder);
		HttpClient httpClient = httpClientBuilder
			.connectTimeout(
					getOrDefault(getOrDefault(builder.timeout, httpClientBuilder.connectTimeout()), ofSeconds(15)))
			.readTimeout(getOrDefault(getOrDefault(builder.timeout, httpClientBuilder.readTimeout()), ofSeconds(60)))
			.build();
		if (builder.logRequests || builder.logResponses) {
			this.httpClient = new LoggingHttpClient(httpClient, builder.logRequests, builder.logResponses,
					builder.logger);
		}
		else {
			this.httpClient = httpClient;
		}
		this.baseUrl = ensureTrailingForwardSlash(ensureNotBlank(builder.baseUrl, "baseUrl"));
		this.authorizationHeader = Objects.isNull(builder.apiKey) ? null : "Bearer " + builder.apiKey;
		this.customHeadersSupplier = getOrDefault(builder.customHeadersSupplier, () -> Map::of);
	}

	/**
	 * 创建未设置服务地址的客户端构建器。
	 * @return 新的非 null 构建器
	 */
	public static Builder builder() {
		return new Builder();
	}

	/**
	 * 发送一次同步决策请求并解码响应，不执行答案语义校验。
	 * @param request 非 null 协议请求，其 questions 必须为非 null
	 * @return 解码后的响应；服务端返回 JSON null 时可能为 null
	 * @throws RuntimeException 序列化、供应器、HTTP 传输或响应解码失败时抛出
	 */
	public TypeSafeResponse decide(TypeSafeRequest request) {
		SuccessfulHttpResponse response = httpClient.execute(toHttpRequest(request));
		return CODEC.fromJson(response.body(), TypeSafeResponse.class);
	}

	/**
	 * 异步发送一次决策请求；取消返回的 future 会向底层 HTTP future 传播。
	 * @param request 非 null 协议请求，其 questions 必须为非 null
	 * @return 非 null future；成功值为解码响应，JSON null 对应 null，异步失败则异常完成
	 * @throws RuntimeException 请求构造、供应器或 HTTP 客户端同步启动失败时抛出
	 */
	public CompletableFuture<TypeSafeResponse> decideAsync(TypeSafeRequest request) {
		CompletableFuture<SuccessfulHttpResponse> httpFuture = httpClient.executeAsync(toHttpRequest(request));
		CompletableFuture<TypeSafeResponse> result = httpFuture
			.thenApply(response -> CODEC.fromJson(response.body(), TypeSafeResponse.class));
		propagateCancellation(result, httpFuture);
		return result;
	}

	private HttpRequest toHttpRequest(TypeSafeRequest request) {
		HttpRequest.Builder builder = HttpRequest.builder()
			.method(POST)
			.url(baseUrl + "v1/systemone")
			.addHeader("Content-Type", "application/json")
			.body(CODEC.toJson(request));
		if (Objects.nonNull(authorizationHeader)) {
			builder.addHeader("Authorization", authorizationHeader);
		}
		if (Objects.nonNull(request.assets)
				|| request.questions.values().stream().anyMatch(q -> "box".equals(q.type))) {
			builder.addHeader("TypeSafe-Danger-Zone-Images", "true");
		}
		Map<String, String> customHeaders = customHeadersSupplier.get();
		if (Objects.nonNull(customHeaders)) {
			customHeaders.forEach(builder::addHeader);
		}
		return builder.build();
	}

	/**
	 * 传输客户端配置；服务地址必填，其他配置允许使用默认值。
	 */
	public static class Builder {

		private HttpClientBuilder httpClientBuilder;

		private String baseUrl;

		private String apiKey;

		private Duration timeout;

		private boolean logRequests;

		private boolean logResponses;

		private Logger logger;

		private Supplier<Map<String, String>> customHeadersSupplier;

		/**
		 * 设置 HTTP 客户端构建器。
		 * @param httpClientBuilder 可选构建器；null 时通过 LangChain4j SPI 加载
		 * @return 当前构建器
		 */
		public Builder httpClientBuilder(HttpClientBuilder httpClientBuilder) {
			this.httpClientBuilder = httpClientBuilder;
			return this;
		}

		/**
		 * 设置 System One 服务根地址。
		 * @param baseUrl 非空白服务根地址，客户端会补齐末尾斜杠
		 * @return 当前构建器
		 */
		public Builder baseUrl(String baseUrl) {
			this.baseUrl = baseUrl;
			return this;
		}

		/**
		 * 设置 Bearer 鉴权凭据。
		 * @param apiKey 可选 API key；null 时省略 Authorization 头
		 * @return 当前构建器
		 */
		public Builder apiKey(String apiKey) {
			this.apiKey = apiKey;
			return this;
		}

		/**
		 * 设置连接和读取超时。
		 * @param timeout 可选超时；null 沿用 HTTP 构建器设置，再回退到连接 15 秒、读取 60 秒
		 * @return 当前构建器
		 */
		public Builder timeout(Duration timeout) {
			this.timeout = timeout;
			return this;
		}

		/**
		 * 设置是否记录 HTTP 请求。
		 * @param logRequests true 开启请求日志，默认 false
		 * @return 当前构建器
		 */
		public Builder logRequests(boolean logRequests) {
			this.logRequests = logRequests;
			return this;
		}

		/**
		 * 设置是否记录 HTTP 响应。
		 * @param logResponses true 开启响应日志，默认 false
		 * @return 当前构建器
		 */
		public Builder logResponses(boolean logResponses) {
			this.logResponses = logResponses;
			return this;
		}

		/**
		 * 设置 HTTP 请求与响应的日志器。
		 * @param logger 可选日志器；null 使用 LangChain4j 默认日志器
		 * @return 当前构建器
		 */
		public Builder logger(Logger logger) {
			this.logger = logger;
			return this;
		}

		/**
		 * 设置每次请求调用的自定义请求头供应器。
		 * @param customHeadersSupplier 可选供应器；供应器或其结果为 null 时不添加自定义头，头的键和值不得为 null
		 * @return 当前构建器
		 */
		public Builder customHeaders(Supplier<Map<String, String>> customHeadersSupplier) {
			this.customHeadersSupplier = customHeadersSupplier;
			return this;
		}

		/**
		 * 初始化 HTTP 客户端及协议配置，不发起远端请求。
		 * @return 新的非 null 客户端
		 * @throws IllegalArgumentException 服务地址为空白，或 HTTP 客户端配置无效时抛出
		 * @throws RuntimeException HTTP 客户端无法初始化时抛出
		 */
		public TypeSafeClient build() {
			return new TypeSafeClient(this);
		}

	}

}
