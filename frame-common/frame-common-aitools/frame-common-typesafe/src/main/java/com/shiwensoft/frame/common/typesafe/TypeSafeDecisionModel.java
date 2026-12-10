/*
 * Adapted from LangChain4j 1.22.0-beta32 and PR #6754 (0501981).
 * Copyright LangChain4j contributors. Licensed under Apache License 2.0.
 * See src/main/resources/META-INF/LICENSE and NOTICE in this module.
 */
package com.shiwensoft.frame.common.typesafe;

import static dev.langchain4j.internal.CompletableFutureUtils.propagateCancellation;
import static dev.langchain4j.internal.RetryUtils.withRetryMappingExceptions;
import static dev.langchain4j.internal.RetryUtils.withRetryMappingExceptionsAsync;
import static dev.langchain4j.internal.Utils.copy;
import static dev.langchain4j.internal.Utils.getOrDefault;
import static dev.langchain4j.internal.Utils.isNullOrBlank;
import static dev.langchain4j.internal.ValidationUtils.ensureNotBlank;
import static dev.langchain4j.model.ModelProvider.TYPESAFE;

import dev.langchain4j.Experimental;
import dev.langchain4j.http.client.HttpClientBuilder;
import dev.langchain4j.model.ModelProvider;
import dev.langchain4j.model.decision.DecisionModel;
import dev.langchain4j.model.decision.listener.DecisionModelListener;
import dev.langchain4j.model.decision.request.DecisionRequest;
import dev.langchain4j.model.decision.request.DecisionRequestParameters;
import dev.langchain4j.model.decision.response.DecisionResponse;
import com.shiwensoft.frame.common.typesafe.internal.TypeSafeClient;
import com.shiwensoft.frame.common.typesafe.internal.TypeSafeMapper;
import com.shiwensoft.frame.common.typesafe.internal.TypeSafeRequest;
import com.shiwensoft.frame.common.typesafe.internal.TypeSafeResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import org.slf4j.Logger;

/**
 * A {@link DecisionModel} backed by the <a href="https://docs.typesafe.ai">TypeSafe
 * System One API</a> ({@code POST /v1/systemone}), which serves decision models such as
 * Jev.
 * <p>
 * Other servers that implement the same API (for example OpenRouter, or self-hosted open
 * models) can be used by setting {@link TypeSafeDecisionModelBuilder#baseUrl(String)}.
 * <pre>{@code
 * DecisionModel model = TypeSafeDecisionModel.builder()
 *         .apiKey(System.getenv("TYPESAFE_API_KEY"))
 *         .modelName("jev-latest")
 *         .build();
 * }</pre>
 *
 * @since 6.4.1
 */
@Experimental
public class TypeSafeDecisionModel implements DecisionModel {

	private static final String DEFAULT_BASE_URL = "https://api.typesafe.ai";

	private final TypeSafeClient client;

	private final Integer maxRetries;

	private final DecisionRequestParameters defaultRequestParameters;

	private final List<DecisionModelListener> listeners;

	/**
	 * 根据配置创建 System One 模型，复用 LangChain4j 的 HTTP、重试和监听器机制。
	 * @param builder 非 null 配置；默认服务地址必须提供非空 API key
	 * @throws IllegalArgumentException 默认服务地址缺少 API key，或客户端配置无效时抛出
	 * @throws RuntimeException HTTP 客户端无法初始化时抛出
	 */
	public TypeSafeDecisionModel(TypeSafeDecisionModelBuilder builder) {
		this.client = TypeSafeClient.builder()
			.httpClientBuilder(builder.httpClientBuilder)
			.baseUrl(getOrDefault(builder.baseUrl, DEFAULT_BASE_URL))
			.apiKey(apiKey(builder))
			.customHeaders(builder.customHeadersSupplier)
			.timeout(builder.timeout)
			.logRequests(getOrDefault(builder.logRequests, false))
			.logResponses(getOrDefault(builder.logResponses, false))
			.logger(builder.logger)
			.build();
		this.maxRetries = getOrDefault(builder.maxRetries, 2);
		this.defaultRequestParameters = DecisionRequestParameters.builder().modelName(builder.modelName).build();
		this.listeners = copy(builder.listeners);
	}

	private static String apiKey(TypeSafeDecisionModelBuilder builder) {
		boolean defaultBaseUrl = Objects.isNull(builder.baseUrl)
				|| DEFAULT_BASE_URL.equals(builder.baseUrl.replaceAll("/+$", ""));
		if (defaultBaseUrl) {
			return ensureNotBlank(builder.apiKey, "apiKey");
		}
		return isNullOrBlank(builder.apiKey) ? null : builder.apiKey;
	}

	/**
	 * 创建尚未配置凭据和模型名称的构建器。
	 * @return 新的非 null 构建器
	 */
	public static TypeSafeDecisionModelBuilder builder() {
		return new TypeSafeDecisionModelBuilder();
	}

	/**
	 * 执行同步决策，包括配置的重试和协议映射；由 DecisionModel 负责监听器与标准回答校验。
	 * @param request 已合并默认参数的非 null 请求，必须指定模型名称
	 * @return 非 null 决策响应，按原问题名称返回答案
	 * @throws IllegalArgumentException 请求缺少模型名称时抛出
	 * @throws RuntimeException 输入不支持、传输失败或响应无效时抛出
	 */
	@Override
	public DecisionResponse doDecide(DecisionRequest request) {
		TypeSafeRequest typeSafeRequest = TypeSafeMapper.toTypeSafeRequest(request);
		TypeSafeResponse response = withRetryMappingExceptions(() -> client.decide(typeSafeRequest), maxRetries);
		return TypeSafeMapper.toDecisionResponse(response, request);
	}

	/**
	 * 异步执行决策并传播取消；由 DecisionModel 负责监听器与标准回答校验。
	 * @param request 已合并默认参数的非 null 请求，必须指定模型名称
	 * @return 非 null future；成功时包含决策响应，传输或响应校验失败时异常完成
	 * @throws IllegalArgumentException 请求缺少模型名称时抛出
	 * @throws RuntimeException 输入映射或异步调用同步启动失败时抛出
	 */
	@Override
	public CompletableFuture<DecisionResponse> doDecideAsync(DecisionRequest request) {
		TypeSafeRequest typeSafeRequest = TypeSafeMapper.toTypeSafeRequest(request);
		CompletableFuture<TypeSafeResponse> responseFuture = withRetryMappingExceptionsAsync(
				() -> client.decideAsync(typeSafeRequest), maxRetries);
		CompletableFuture<DecisionResponse> result = responseFuture
			.thenApply(response -> TypeSafeMapper.toDecisionResponse(response, request));
		propagateCancellation(result, responseFuture);
		return result;
	}

	/**
	 * 返回供每次决策合并使用的默认模型参数。
	 * @return 非 null 参数，未配置时 modelName 可为 null
	 */
	@Override
	public DecisionRequestParameters defaultRequestParameters() {
		return defaultRequestParameters;
	}

	/**
	 * 返回构建时保存的请求、响应和错误监听器。
	 * @return 非 null 监听器列表；未配置时为空
	 */
	@Override
	public List<DecisionModelListener> listeners() {
		return listeners;
	}

	/**
	 * 标识该实现使用 TypeSafe 协议。
	 * @return 固定的 TYPESAFE 提供商标识
	 */
	@Override
	public ModelProvider provider() {
		return TYPESAFE;
	}

	/**
	 * System One 模型配置构建器；仅保存配置，调用 {@link #build()} 时初始化客户端。
	 */
	public static class TypeSafeDecisionModelBuilder {

		private HttpClientBuilder httpClientBuilder;

		private String baseUrl;

		private String apiKey;

		private String modelName;

		private Duration timeout;

		private Integer maxRetries;

		private Boolean logRequests;

		private Boolean logResponses;

		private Logger logger;

		private Supplier<Map<String, String>> customHeadersSupplier;

		private List<DecisionModelListener> listeners;

		/**
		 * Sets a custom HTTP client builder, allowing fine-grained control over the HTTP
		 * client configuration such as timeouts and proxy settings.
		 * @param httpClientBuilder 可选 HTTP 客户端构建器；null 时通过 LangChain4j SPI 加载
		 * @return 当前构建器
		 */
		public TypeSafeDecisionModelBuilder httpClientBuilder(HttpClientBuilder httpClientBuilder) {
			this.httpClientBuilder = httpClientBuilder;
			return this;
		}

		/**
		 * The base URL of the API. Defaults to {@code https://api.typesafe.ai}. Set it to
		 * use another server that implements the System One API.
		 * @param baseUrl 可选服务根地址；null 使用 TypeSafe 官方地址，非 null 时不得为空白
		 * @return 当前构建器
		 */
		public TypeSafeDecisionModelBuilder baseUrl(String baseUrl) {
			this.baseUrl = baseUrl;
			return this;
		}

		/**
		 * The API key. Required when using the default base URL; optional for other
		 * servers.
		 * @param apiKey API key；官方服务必填，其他服务允许 null 或空白以省略鉴权头
		 * @return 当前构建器
		 */
		public TypeSafeDecisionModelBuilder apiKey(String apiKey) {
			this.apiKey = apiKey;
			return this;
		}

		/**
		 * The model to use when a request does not specify one, for example
		 * {@code jev-latest}. The model name must be set either here or on each request.
		 * @param modelName 可选默认模型名称；null 时必须由每个请求指定
		 * @return 当前构建器
		 */
		public TypeSafeDecisionModelBuilder modelName(String modelName) {
			this.modelName = modelName;
			return this;
		}

		/**
		 * The connect and read timeout. When not set, the timeouts of the
		 * {@link #httpClientBuilder(HttpClientBuilder)} are used, or 15 seconds (connect)
		 * and 60 seconds (read).
		 * @param timeout 可选连接及读取超时；null 时沿用客户端配置或默认值
		 * @return 当前构建器
		 */
		public TypeSafeDecisionModelBuilder timeout(Duration timeout) {
			this.timeout = timeout;
			return this;
		}

		/**
		 * The number of retries after the first attempt, for transient errors such as
		 * timeouts, rate limits and server errors. Default value is 2.
		 * @param maxRetries 非负重试次数；null 使用 2，0 表示不重试
		 * @return 当前构建器
		 */
		public TypeSafeDecisionModelBuilder maxRetries(Integer maxRetries) {
			this.maxRetries = maxRetries;
			return this;
		}

		/**
		 * Whether to log requests. Default value is {@code false}.
		 * @param logRequests 是否记录请求；null 或 false 表示关闭
		 * @return 当前构建器
		 */
		public TypeSafeDecisionModelBuilder logRequests(Boolean logRequests) {
			this.logRequests = logRequests;
			return this;
		}

		/**
		 * Whether to log responses. Default value is {@code false}.
		 * @param logResponses 是否记录响应；null 或 false 表示关闭
		 * @return 当前构建器
		 */
		public TypeSafeDecisionModelBuilder logResponses(Boolean logResponses) {
			this.logResponses = logResponses;
			return this;
		}

		/**
		 * An alternate {@link Logger} to be used instead of the default one for logging
		 * requests and responses.
		 * @param logger 可选日志器；null 时使用 LangChain4j 默认日志器
		 * @return 当前构建器
		 */
		public TypeSafeDecisionModelBuilder logger(Logger logger) {
			this.logger = logger;
			return this;
		}

		/**
		 * Sets custom HTTP headers.
		 * @param customHeaders 可选请求头；null 表示不添加自定义头，键和值不得为 null
		 * @return 当前构建器
		 */
		public TypeSafeDecisionModelBuilder customHeaders(Map<String, String> customHeaders) {
			this.customHeadersSupplier = () -> customHeaders;
			return this;
		}

		/**
		 * Sets a supplier for custom HTTP headers. The supplier is called before each
		 * request, allowing dynamic header values, for example OAuth2 tokens that expire
		 * and need refreshing.
		 * @param customHeadersSupplier 可选请求头供应器，每次请求调用；供应器或其结果为 null 时不添加自定义头
		 * @return 当前构建器
		 */
		public TypeSafeDecisionModelBuilder customHeaders(Supplier<Map<String, String>> customHeadersSupplier) {
			this.customHeadersSupplier = customHeadersSupplier;
			return this;
		}

		/**
		 * Sets the listeners that are notified of every request, response and error.
		 * @param listeners 可选监听器列表；null 表示没有监听器，元素不得为 null
		 * @return 当前构建器
		 */
		public TypeSafeDecisionModelBuilder listeners(List<DecisionModelListener> listeners) {
			this.listeners = listeners;
			return this;
		}

		/**
		 * 设置请求、响应和失败事件的监听器。
		 * @param listeners 非 null 监听器数组，元素不得为 null；空数组表示没有监听器
		 * @return 当前构建器
		 * @throws NullPointerException 数组或元素为 null 时抛出
		 */
		public TypeSafeDecisionModelBuilder listeners(DecisionModelListener... listeners) {
			return listeners(List.of(listeners));
		}

		/**
		 * 初始化 HTTP 客户端并创建决策模型，不在此处发起远端请求。
		 * @return 新的非 null 决策模型
		 * @throws IllegalArgumentException 默认服务地址缺少 API key，或客户端配置无效时抛出
		 * @throws RuntimeException HTTP 客户端无法初始化时抛出
		 */
		public TypeSafeDecisionModel build() {
			return new TypeSafeDecisionModel(this);
		}

	}

}
