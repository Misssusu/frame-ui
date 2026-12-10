package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.constant.AiGatewayConstants;
import com.shiwensoft.frame.aigc.service.AiGatewayGovernanceService;
import com.shiwensoft.frame.aigc.service.AiGatewayGovernanceService.CallContext;
import com.shiwensoft.frame.aigc.service.AiGatewayGovernanceService.Completion;
import com.shiwensoft.frame.aigc.service.AiGatewayGovernanceService.PreparedAccounts;
import com.shiwensoft.frame.aigc.service.AiGatewayGovernanceService.RequestMetadata;
import com.shiwensoft.frame.aigc.service.AiGatewayGovernanceService.Reservation;
import com.shiwensoft.frame.aigc.service.AiGatewayGovernanceService.TokenUsage;
import com.shiwensoft.frame.aigc.service.OpenAIProxyService;
import com.shiwensoft.frame.aigc.support.gateway.masking.GatewayMaskingSession;
import com.shiwensoft.frame.aigc.support.gateway.masking.GatewayMaskingSession.MaskingException;
import com.shiwensoft.frame.aigc.support.gateway.masking.GatewayMaskingResponse;
import com.shiwensoft.frame.aigc.support.gateway.AiGatewayException;
import com.shiwensoft.frame.aigc.support.gateway.AiGatewayIpRules;
import com.shiwensoft.frame.aigc.support.gateway.AiGatewayRateLimiter;
import com.shiwensoft.frame.aigc.support.gateway.AiGatewayTokenEstimator;
import com.shiwensoft.frame.aigc.support.gateway.AiGatewayTokenEstimator.Estimate;
import com.shiwensoft.frame.aigc.support.proxy.OpenAIProxyAccessValidator;
import com.shiwensoft.frame.aigc.support.proxy.OpenAIProxyModelResolver;
import com.shiwensoft.frame.aigc.support.proxy.OpenAIProxyModelResolver.ProxyTarget;
import com.shiwensoft.frame.aigc.support.proxy.OpenAIProxyModelResolver.Resolution;
import com.shiwensoft.frame.aigc.support.proxy.OpenAIProxyModelResolver.ResolutionStatus;
import com.shiwensoft.frame.aigc.support.proxy.ImageProxyProfile;
import com.shiwensoft.frame.aigc.support.proxy.ImageProxyProtocol;
import com.shiwensoft.frame.common.security.service.FrameUser;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.reactive.JdkClientHttpConnector;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.SignalType;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 标准 OpenAI Chat Completions 反向代理与网关治理实现。
 *
 * @author frame
 * @date 2026/08/15
 */
@Slf4j
@Service
public class OpenAIProxyServiceImpl implements OpenAIProxyService {

	private static final List<String> RESPONSE_HEADERS = List.of(HttpHeaders.CONTENT_TYPE, HttpHeaders.CACHE_CONTROL,
			HttpHeaders.RETRY_AFTER, "x-request-id", "request-id");

	private static final int USAGE_WINDOW_LIMIT = 16 * 1024;

	private static final Duration IMAGE_READ_TIMEOUT = Duration.ofMinutes(4);

	/**
	 * 客户端在上游响应前主动断开，沿用 nginx 499 语义写入调用账目。
	 */
	private static final int CLIENT_CLOSED_REQUEST_STATUS = 499;

	private static final long MAX_REFERENCE_IMAGE_BYTES = 10L * 1024 * 1024;

	private static final long MAX_TOTAL_REFERENCE_IMAGE_BYTES = 60L * 1024 * 1024;

	private static final Set<String> IMAGE_REQUEST_FIELDS = Set.of("model", "prompt", "n", "output_format", "stream",
			"background", "watermark", "seed", "image", "sequential_image_generation", "response_format");

	private static final Set<String> IMAGE_RESPONSE_FORMATS = Set.of("b64_json", "url");

	private static final Set<String> IMAGE_INPUT_MEDIA_TYPES = Set.of(MediaType.IMAGE_JPEG_VALUE,
			MediaType.IMAGE_PNG_VALUE, "image/webp");

	private static final String DATA_URL_PREFIX = "data:";

	private static final String BASE64_MARKER = ";base64,";

	private final OpenAIProxyModelResolver modelResolver;

	private final ObjectMapper objectMapper;

	private final OpenAIProxyAccessValidator accessValidator;

	private final AiGatewayGovernanceService governanceService;

	private final AiGatewayRateLimiter rateLimiter;

	private final AiGatewayTokenEstimator tokenEstimator;

	private final Optional<MeterRegistry> meterRegistry;

	private final WebClient webClient;

	private final WebClient imageWebClient;

	/**
	 * 使用现有模型解析和网关租户策略创建代理，HTTP 客户端沿用服务配置的超时。
	 * @param modelResolver 非空，解析租户可用的模型与上游凭据
	 * @param objectMapper 非空，解析请求与响应的 JSON
	 * @param accessValidator 非空，校验认证用户与租户
	 * @param governanceService 非空，负责账户、额度预占与结算
	 * @param rateLimiter 非空，限制请求速率与上游并发
	 * @param tokenEstimator 非空，估算出站请求的 token
	 * @param aiKnowledgeProperties 非空，提供连接及读取超时
	 * @param meterRegistries 非空，允许没有可用的指标注册器
	 */
	public OpenAIProxyServiceImpl(OpenAIProxyModelResolver modelResolver, ObjectMapper objectMapper,
			OpenAIProxyAccessValidator accessValidator,
			AiGatewayGovernanceService governanceService, AiGatewayRateLimiter rateLimiter,
			AiGatewayTokenEstimator tokenEstimator, AiKnowledgeProperties aiKnowledgeProperties,
			ObjectProvider<MeterRegistry> meterRegistries) {
		this.modelResolver = modelResolver;
		this.objectMapper = objectMapper;
		this.accessValidator = accessValidator;
		this.governanceService = governanceService;
		this.rateLimiter = rateLimiter;
		this.tokenEstimator = tokenEstimator;
		this.meterRegistry = meterRegistries.orderedStream().findFirst();
		HttpClient httpClient = HttpClient.newBuilder()
				.connectTimeout(Duration.ofSeconds(aiKnowledgeProperties.getConnectTimeout()))
				.followRedirects(HttpClient.Redirect.NEVER)
				.build();
		JdkClientHttpConnector connector = new JdkClientHttpConnector(httpClient);
		connector.setReadTimeout(Duration.ofSeconds(aiKnowledgeProperties.getReadTimeout()));
		this.webClient = WebClient.builder().clientConnector(connector).build();
		JdkClientHttpConnector imageConnector = new JdkClientHttpConnector(httpClient);
		imageConnector.setReadTimeout(IMAGE_READ_TIMEOUT);
		this.imageWebClient = WebClient.builder().clientConnector(imageConnector).build();
	}

	/**
	 * 校验登录用户与网关账户后转发 Chat Completions，并在结束时结算或释放预占。
	 * @param requestBody 原始 JSON 请求体
	 * @param metadata 客户端 IP 与 User-Agent，允许字段为 null
	 * @return 上游或网关错误响应流
	 */
	@Override
	public Mono<ResponseEntity<Flux<byte[]>>> chatCompletions(byte[] requestBody, RequestMetadata metadata) {
		return proxy(requestBody, metadata, ProxyMode.CHAT);
	}

	@Override
	public Mono<ResponseEntity<Flux<byte[]>>> imageGenerations(byte[] requestBody, RequestMetadata metadata) {
		return proxy(requestBody, metadata, ProxyMode.IMAGE_GENERATION);
	}

	private Mono<ResponseEntity<Flux<byte[]>>> proxy(byte[] requestBody, RequestMetadata metadata, ProxyMode mode) {
		long startedAt = System.nanoTime();
		String requestId = UUID.randomUUID().toString();
		FrameUser user;
		try {
			user = accessValidator.requireTenantUser();
		}
		catch (ResponseStatusException exception) {
			return Mono.just(errorResponse(exception.getStatusCode(), "authentication_error",
					exception.getStatusCode().value() == HttpStatus.UNAUTHORIZED.value() ? "unauthorized" : "tenant_mismatch",
					exception.getReason(), requestId, startedAt, null, null));
		}

		PreparedAccounts accounts;
		try {
			accounts = governanceService.prepare(user);
		}
		catch (AiGatewayException exception) {
			return Mono.just(errorResponse(exception.getStatus(), exception.getType(), exception.getCode(),
					exception.getMessage(), requestId, startedAt, user, null));
		}
		catch (Exception exception) {
			log.error("AI 网关准备账户失败 requestId={} error={}", requestId, exception.getClass().getSimpleName());
			return Mono.just(errorResponse(HttpStatus.SERVICE_UNAVAILABLE, "api_error", "gateway_state_unavailable",
					"网关状态暂时不可用", requestId, startedAt, user, null));
		}
		if (!accounts.tenantEnabled() || !accounts.userEnabled()) {
			AiGatewayException exception = AiGatewayException.disabled("模型调用账户已停用");
			return Mono.just(rejectedResponse(accounts, emptyCall(requestId, metadata), exception, startedAt));
		}
		if (StrUtil.isNotBlank(accounts.tenantAllowedIps())) {
			if (metadata == null || StrUtil.isBlank(metadata.clientIp())) {
				return Mono.just(rejectedResponse(accounts, emptyCall(requestId, metadata),
						AiGatewayException.clientIpUnavailable(), startedAt));
			}
			String clientIp;
			try {
				clientIp = AiGatewayIpRules.normalizeAddress(metadata.clientIp());
			}
			catch (IllegalArgumentException exception) {
				return Mono.just(rejectedResponse(accounts, emptyCall(requestId, withoutClientIp(metadata)),
						AiGatewayException.clientIpUnavailable(), startedAt));
			}
			try {
				if (!AiGatewayIpRules.matchesAny(accounts.tenantAllowedIps(), clientIp)) {
					return Mono.just(rejectedResponse(accounts, emptyCall(requestId, metadata),
							AiGatewayException.ipNotAllowed(), startedAt));
				}
			}
			catch (IllegalArgumentException exception) {
				log.error("AI 网关租户 IP 规则不可用 requestId={}", requestId, exception);
				return Mono.just(rejectedResponse(accounts, emptyCall(requestId, metadata),
						AiGatewayException.storage("租户 IP 策略状态不可用", exception), startedAt));
			}
		}
		try {
			rateLimiter.checkRequestRate(accounts);
		}
		catch (AiGatewayException exception) {
			return Mono.just(rejectedResponse(accounts, emptyCall(requestId, metadata), exception, startedAt));
		}
		catch (Exception exception) {
			log.error("AI 网关请求限流失败 requestId={}", requestId, exception);
			return Mono.just(rejectedResponse(accounts, emptyCall(requestId, metadata), HttpStatus.SERVICE_UNAVAILABLE,
					"api_error", "gateway_state_unavailable", "网关状态暂时不可用", startedAt));
		}

		JsonNode request;
		String modelName;
		boolean stream;
		try {
			request = objectMapper.reader().with(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
					.readTree(requestBody);
			modelName = request != null && request.isObject() ? StrUtil.trim(request.path("model").asText()) : null;
			stream = request != null && booleanValue(request.get("stream"));
		}
		catch (Exception exception) {
			log.warn("AI 网关请求体解析失败 requestId={}", requestId);
			return Mono.just(rejectedResponse(accounts, emptyCall(requestId, metadata), HttpStatus.BAD_REQUEST,
					"invalid_request_error", "invalid_json", "请求体必须是合法 JSON", startedAt));
		}
		if (StrUtil.isBlank(modelName) && (mode == ProxyMode.CHAT || request == null || !request.isObject())) {
			return Mono.just(rejectedResponse(accounts, emptyCall(requestId, metadata), HttpStatus.BAD_REQUEST,
					"invalid_request_error", "model_required", "model 不能为空", startedAt));
		}

		GatewayMaskingSession masking = null;
		try {
			if (mode == ProxyMode.CHAT) {
				var policy = accounts.maskingPolicy();
				if (policy.enabled()) {
					masking = new GatewayMaskingSession(objectMapper, policy, requestId);
					request = masking.mask(request);
					requestBody = request.toString().getBytes(StandardCharsets.UTF_8);
				}
			}
			GatewayMaskingSession session = masking;
			return resolveAndForward(requestBody, request, metadata, mode, user, accounts, modelName,
					stream, requestId, startedAt, session)
					.doOnNext(response -> {
						if (Objects.nonNull(session) && response.getStatusCode().isError()) session.close();
					})
					.doOnError(error -> { if (Objects.nonNull(session)) session.close(); })
					.doOnCancel(() -> { if (Objects.nonNull(session)) { session.outcome("cancelled"); session.close(); } });
		}
		catch (MaskingException exception) {
			if (Objects.nonNull(masking)) { masking.outcome(exception.getMessage()); masking.close(); }
			return Mono.just(rejectedResponse(accounts, emptyCall(requestId, metadata), HttpStatus.BAD_REQUEST, "invalid_request_error",
					exception.getMessage(), "请求已被脱敏策略阻断", startedAt));
		}
		catch (Exception exception) {
			if (Objects.nonNull(masking)) masking.close();
			log.warn("AI 网关脱敏策略或请求准备失败 requestId={}", requestId);
			return Mono.just(rejectedResponse(accounts, emptyCall(requestId, metadata), HttpStatus.SERVICE_UNAVAILABLE, "api_error",
					"masking_unavailable", "脱敏处理暂时不可用", startedAt));
		}
	}

	private Mono<ResponseEntity<Flux<byte[]>>> resolveAndForward(byte[] requestBody, JsonNode request,
			RequestMetadata metadata, ProxyMode mode, FrameUser user, PreparedAccounts accounts, String modelName,
			boolean stream, String requestId, long startedAt, GatewayMaskingSession masking) {

		Resolution resolution;
		try {
			resolution = mode == ProxyMode.CHAT ? modelResolver.resolve(modelName)
					: modelResolver.resolveImage(modelName);
		}
		catch (Exception exception) {
			log.error("AI 网关查询模型失败 requestId={} model={}", requestId, modelName, exception);
			return Mono.just(rejectedResponse(accounts, call(requestId, null, null, modelName, stream, metadata),
					AiGatewayException.storage("模型配置状态不可用", exception), startedAt));
		}
		String effectiveModelName = resolution.isResolved() ? resolution.target().modelName() : modelName;
		CallContext modelCall = call(requestId, resolution.modelId(), resolution.providerId(), effectiveModelName, stream,
				metadata);
		if (!resolution.isResolved()) {
			ResolutionStatus status = resolution.status();
			return Mono.just(rejectedResponse(accounts, modelCall, status.httpStatus(), "invalid_request_error",
					status.code(), status.message(), startedAt));
		}
		ProxyTarget target = resolution.target();
		if (!StrUtil.equals(request.path("model").asText(), effectiveModelName)) {
			((ObjectNode) request).put("model", effectiveModelName);
			requestBody = request.toString().getBytes(StandardCharsets.UTF_8);
		}
		PreparedImageCall imageCall = null;
		if (mode != ProxyMode.CHAT) {
			try {
				imageCall = prepareImageCall((ObjectNode) request, target);
			}
			catch (ImageRequestException exception) {
				return Mono.just(rejectedResponse(accounts, modelCall, HttpStatus.BAD_REQUEST, "invalid_request_error",
						exception.code(), exception.getMessage(), startedAt));
			}
		}
		else {
			Long requestedOutput = requestedOutputTokens(request);
			if (requestedOutput != null && (requestedOutput <= 0 || requestedOutput > target.responseLimit())) {
				return Mono.just(rejectedResponse(accounts, modelCall, HttpStatus.BAD_REQUEST, "invalid_request_error",
						"response_limit_exceeded", "请求的输出 Token 上限超过模型配置", startedAt));
			}
		}

		return forward(requestBody, request, metadata, mode, user, accounts, target, imageCall, modelCall,
				stream, startedAt, masking);
	}

	private Mono<ResponseEntity<Flux<byte[]>>> forward(byte[] requestBody, JsonNode request,
			RequestMetadata metadata, ProxyMode mode, FrameUser user, PreparedAccounts accounts, ProxyTarget target,
			PreparedImageCall imageCall, CallContext modelCall, boolean stream, long startedAt,
			GatewayMaskingSession masking) {
		String requestId = modelCall.requestId();
		String effectiveModelName = target.modelName();
		Estimate estimate = mode != ProxyMode.CHAT
				? new Estimate(0L, target.imageProfile().protocol().id() + "-upper-bound", "1")
				: tokenEstimator.estimate(request, requestBody, effectiveModelName);
		long reservedTokens;
		try {
			long outputLimit = mode != ProxyMode.CHAT ? target.imageProfile().maxOutputTokens()
					: target.responseLimit().longValue();
			reservedTokens = Math.addExact(estimate.promptTokens(), outputLimit);
		}
		catch (ArithmeticException exception) {
			return Mono.just(rejectedResponse(accounts, modelCall, HttpStatus.BAD_REQUEST, "invalid_request_error",
					"token_estimate_overflow", "Token 估算超出支持范围", startedAt));
		}
		CallContext governedCall = new CallContext(requestId, target.modelId(), target.providerId(), target.providerName(),
				effectiveModelName, stream, estimate.promptTokens(), reservedTokens, estimate.name(), estimate.version(),
				metadata);
		boolean limiterAcquired = false;
		Reservation reservation;
		try {
			rateLimiter.acquireUpstream(accounts, reservedTokens);
			limiterAcquired = true;
			reservation = governanceService.reserve(accounts, governedCall);
		}
		catch (AiGatewayException exception) {
			if (limiterAcquired) {
				rateLimiter.releaseUpstream(accounts);
			}
			if (!exception.getCode().startsWith("quota_") && !"gateway_account_disabled".equals(exception.getCode())) {
				return Mono.just(rejectedResponse(accounts, governedCall, exception, startedAt));
			}
			return Mono.just(errorResponse(exception.getStatus(), exception.getType(), exception.getCode(),
					exception.getMessage(), requestId, startedAt, user, effectiveModelName));
		}
		catch (Exception exception) {
			log.error("AI 网关额度预占失败 requestId={}", requestId, exception);
			if (limiterAcquired) {
				rateLimiter.releaseUpstream(accounts);
			}
			return Mono.just(rejectedResponse(accounts, governedCall,
					AiGatewayException.storage("额度状态不可用", exception), startedAt));
		}

		WebClient client = mode == ProxyMode.CHAT ? webClient : imageWebClient;
		WebClient.RequestBodySpec requestSpec = client.post()
				.uri(mode == ProxyMode.CHAT ? target.upstreamUri() : imageCall.uri())
				.header("x-request-id", requestId);
		if (mode == ProxyMode.CHAT) {
			requestSpec.accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM);
		}
		else {
			requestSpec.accept(MediaType.APPLICATION_JSON);
		}
		if (StrUtil.isNotBlank(target.apiKey())) {
			requestSpec.header(HttpHeaders.AUTHORIZATION, "Bearer " + target.apiKey());
		}
		AtomicBoolean completed = new AtomicBoolean();
		WebClient.RequestHeadersSpec<?> upstreamRequest;
		if (mode == ProxyMode.CHAT) {
			upstreamRequest = requestSpec.contentType(MediaType.APPLICATION_JSON).bodyValue(requestBody);
		}
		else if (imageCall.multipart()) {
			upstreamRequest = multipartRequest(requestSpec, imageCall);
		}
		else {
			upstreamRequest = requestSpec.contentType(MediaType.APPLICATION_JSON).bodyValue(imageCall.jsonBody());
		}
		ImageProxyProtocol imageProtocol = mode == ProxyMode.CHAT ? null : target.imageProfile().protocol();
		return upstreamRequest
				.retrieve()
				.onStatus(HttpStatusCode::isError, response -> Mono.empty())
				.toEntityFlux(DataBuffer.class)
				.flatMap(response -> mode == ProxyMode.CHAT
						? Objects.isNull(masking) ? Mono.just(proxyResponse(response, reservation, completed, startedAt))
								: maskedProxyResponse(response, reservation, completed, startedAt, masking)
						: proxyImageResponse(response, reservation, completed, startedAt, imageProtocol))
				.doOnCancel(() -> completeFailedAttempt(reservation, completed, startedAt,
						AiGatewayConstants.CALL_CANCELLED, CLIENT_CLOSED_REQUEST_STATUS, null, null))
				.onErrorResume(exception -> {
					if (exception instanceof MaskingException masked) {
						log.warn("AI 网关脱敏响应处理失败 requestId={} model={} code={}", requestId, effectiveModelName,
								masked.getMessage());
						completeFailedAttempt(reservation, completed, startedAt, AiGatewayConstants.CALL_UPSTREAM_ERROR,
								HttpStatus.BAD_GATEWAY.value(), "api_error", masked.getMessage());
						return Mono.just(errorResponse(HttpStatus.BAD_GATEWAY, "api_error", masked.getMessage(),
								"脱敏响应处理失败", requestId, startedAt, user, effectiveModelName, false));
					}
					boolean invalidResponse = isInvalidUpstreamResponse(exception);
					boolean timeout = !invalidResponse && isUpstreamTimeout(exception);
					HttpStatus status = timeout ? HttpStatus.GATEWAY_TIMEOUT : HttpStatus.BAD_GATEWAY;
					String code = invalidResponse ? "upstream_invalid_response"
							: timeout ? "upstream_timeout" : "upstream_unavailable";
					if (invalidResponse) {
						log.warn("AI 网关上游返回无效响应 requestId={} model={}", requestId, effectiveModelName);
					}
					else {
						log.warn("AI 网关上游调用失败 requestId={} model={} error={}", requestId, effectiveModelName,
								exception.getClass().getSimpleName());
					}
					completeFailedAttempt(reservation, completed, startedAt, AiGatewayConstants.CALL_UPSTREAM_ERROR,
							status.value(), "api_error", code);
					return Mono.just(errorResponse(status, "api_error", code,
							invalidResponse ? "模型服务返回无效响应"
									: timeout ? "模型服务响应超时" : "模型服务暂时不可用",
							requestId, startedAt, user,
							effectiveModelName, false));
				});
	}

	/**
	 * 校验统一的 OpenAI 超集图片请求，并按厂商协议构造上游调用。
	 * @param request 已回填 model 的请求体
	 * @param target 已解析的图片模型目标
	 * @return 上游 URI 与请求体
	 */
	private PreparedImageCall prepareImageCall(ObjectNode request, ProxyTarget target) {
		ImageProxyProfile profile = target.imageProfile();
		validateImageRequest(request, profile);
		List<String> references = referenceImages(request.get("image"));
		return switch (profile.protocol()) {
			case ARK_SEEDREAM -> arkImageCall(request, profile, target);
			case OPENAI_IMAGE -> references.isEmpty() ? openAiGenerationCall(request, target)
					: openAiEditCall(request, target, references);
			case BAILIAN_QWEN_IMAGE -> bailianImageCall(request, target, references);
		};
	}

	private void validateImageRequest(ObjectNode request, ImageProxyProfile profile) {
		var fields = request.fieldNames();
		while (fields.hasNext()) {
			String field = fields.next();
			if (!IMAGE_REQUEST_FIELDS.contains(field)) {
				throw new ImageRequestException("image_parameter_not_supported", "图片代理不支持参数 " + field);
			}
		}
		if (StrUtil.isBlank(StrUtil.trim(request.path("prompt").asText()))) {
			throw new ImageRequestException("prompt_required", "prompt 不能为空");
		}
		if (request.path("prompt").asText().length() > 32000) {
			throw new ImageRequestException("prompt_too_long", "prompt 长度不能超过 32000 个字符");
		}
		if (hasValue(request, "stream") && !isBooleanLiteral(request.get("stream"))) {
			throw new ImageRequestException("invalid_stream", "stream 必须是布尔值");
		}
		if (booleanValue(request.get("stream"))) {
			throw new ImageRequestException("image_streaming_not_supported", "图片生成不支持流式输出");
		}
		if (hasValue(request, "watermark") && !isBooleanLiteral(request.get("watermark"))) {
			throw new ImageRequestException("invalid_watermark", "watermark 必须是布尔值");
		}
		if (hasValue(request, "seed") && integerValue(request.get("seed")) == null) {
			throw new ImageRequestException("invalid_seed", "seed 必须是整数");
		}
		Integer n = integerValue(request.get("n"));
		if (hasValue(request, "n") && (n == null || n != 1)) {
			throw new ImageRequestException("image_count_not_supported", "单次上游请求只能生成一张图片");
		}
		String background = StrUtil.trim(request.path("background").asText());
		if (StrUtil.isNotBlank(background) && !"opaque".equals(background)) {
			throw new ImageRequestException("transparent_background_not_supported", "图片生成不支持透明背景");
		}
		String responseFormat = StrUtil.trim(request.path("response_format").asText());
		if (StrUtil.isNotBlank(responseFormat) && !IMAGE_RESPONSE_FORMATS.contains(responseFormat)) {
			throw new ImageRequestException("unsupported_response_format", "response_format 仅支持 b64_json 或 url");
		}
		String sequential = StrUtil.trim(request.path("sequential_image_generation").asText());
		if (StrUtil.isNotBlank(sequential)) {
			if (!profile.sequentialControlSupported()) {
				throw new ImageRequestException("sequential_parameter_not_supported", "当前图片模型不支持组图控制参数");
			}
			if (!"disabled".equals(sequential)) {
				throw new ImageRequestException("sequential_images_not_supported", "图片生成仅允许关闭组图");
			}
		}
		String outputFormat = StrUtil.trim(request.path("output_format").asText());
		if (StrUtil.isNotBlank(outputFormat) && !profile.outputFormats().contains(outputFormat)) {
			throw new ImageRequestException("unsupported_output_format", "当前图片模型不支持该输出格式");
		}
		int referenceCount = referenceImageCount(request.get("image"));
		if (referenceCount < 0) {
			throw new ImageRequestException("invalid_reference_images", "image 必须是字符串或字符串数组");
		}
		if (referenceCount > profile.maxReferenceImages()) {
			throw new ImageRequestException("too_many_reference_images", "参考图数量超过当前图片模型上限");
		}
	}

	private List<String> referenceImages(JsonNode image) {
		if (image == null || image.isNull()) {
			return List.of();
		}
		if (image.isTextual()) {
			return List.of(image.asText());
		}
		List<String> references = new ArrayList<>();
		for (JsonNode item : image) {
			references.add(item.asText());
		}
		return references;
	}

	private PreparedImageCall arkImageCall(ObjectNode request, ImageProxyProfile profile, ProxyTarget target) {
		ObjectNode upstream = objectMapper.createObjectNode();
		upstream.put("model", request.path("model").asText());
		upstream.put("prompt", request.path("prompt").asText());
		if (hasValue(request, "image")) {
			upstream.set("image", request.get("image"));
		}
		if (hasValue(request, "seed")) {
			upstream.put("seed", integerValue(request.get("seed")));
		}
		upstream.put("watermark", booleanValue(request.get("watermark")));
		String outputFormat = StrUtil.trim(request.path("output_format").asText());
		if (StrUtil.isNotBlank(outputFormat)) {
			upstream.put("output_format", outputFormat);
		}
		String responseFormat = StrUtil.trim(request.path("response_format").asText());
		upstream.put("response_format", StrUtil.blankToDefault(responseFormat, "b64_json"));
		upstream.put("stream", false);
		if (profile.sequentialControlSupported()) {
			upstream.put("sequential_image_generation", "disabled");
		}
		return PreparedImageCall.json(target.upstreamUri(), toBytes(upstream));
	}

	private PreparedImageCall openAiGenerationCall(ObjectNode request, ProxyTarget target) {
		// GPT 图片上游不支持 watermark/seed/response_format，网关静默丢弃统一协议扩展字段
		ObjectNode upstream = objectMapper.createObjectNode();
		upstream.put("model", request.path("model").asText());
		upstream.put("prompt", request.path("prompt").asText());
		upstream.put("n", 1);
		upstream.put("stream", false);
		String outputFormat = StrUtil.trim(request.path("output_format").asText());
		if (StrUtil.isNotBlank(outputFormat)) {
			upstream.put("output_format", outputFormat);
		}
		String background = StrUtil.trim(request.path("background").asText());
		if (StrUtil.isNotBlank(background)) {
			upstream.put("background", background);
		}
		return PreparedImageCall.json(target.upstreamUri(), toBytes(upstream));
	}

	private PreparedImageCall openAiEditCall(ObjectNode request, ProxyTarget target, List<String> references) {
		MultiValueMap<String, String> fields = new LinkedMultiValueMap<>();
		fields.add("model", request.path("model").asText());
		fields.add("prompt", request.path("prompt").asText());
		fields.add("n", "1");
		fields.add("stream", "false");
		String outputFormat = StrUtil.trim(request.path("output_format").asText());
		if (StrUtil.isNotBlank(outputFormat)) {
			fields.add("output_format", outputFormat);
		}
		String background = StrUtil.trim(request.path("background").asText());
		if (StrUtil.isNotBlank(background)) {
			fields.add("background", background);
		}
		List<PreparedImageFile> files = new ArrayList<>();
		long totalBytes = 0L;
		for (String reference : references) {
			PreparedImageFile file = decodeReferenceImage(reference);
			try {
				totalBytes = Math.addExact(totalBytes, file.bytes().length);
			}
			catch (ArithmeticException exception) {
				throw new ImageRequestException("reference_images_too_large", "参考图总大小不能超过 60MB");
			}
			if (totalBytes > MAX_TOTAL_REFERENCE_IMAGE_BYTES) {
				throw new ImageRequestException("reference_images_too_large", "参考图总大小不能超过 60MB");
			}
			files.add(file);
		}
		return PreparedImageCall.multipart(editsUri(target.upstreamUri()), fields, List.copyOf(files));
	}

	private PreparedImageCall bailianImageCall(ObjectNode request, ProxyTarget target, List<String> references) {
		ObjectNode upstream = objectMapper.createObjectNode();
		upstream.put("model", request.path("model").asText());
		ArrayNode content = objectMapper.createArrayNode();
		for (String reference : references) {
			content.addObject().put("image", reference);
		}
		content.addObject().put("text", request.path("prompt").asText());
		ObjectNode message = objectMapper.createObjectNode();
		message.put("role", "user");
		message.set("content", content);
		upstream.putObject("input").putArray("messages").add(message);
		ObjectNode parameters = upstream.putObject("parameters");
		parameters.put("n", 1);
		parameters.put("watermark", booleanValue(request.get("watermark")));
		if (hasValue(request, "seed")) {
			parameters.put("seed", integerValue(request.get("seed")));
		}
		return PreparedImageCall.json(target.upstreamUri(), toBytes(upstream));
	}

	private PreparedImageFile decodeReferenceImage(String reference) {
		// GPT 图片上游要求 multipart 文件；网关不代下载外部 URL，参考图必须内联 data URL
		int markerIndex = reference.startsWith(DATA_URL_PREFIX) ? reference.indexOf(BASE64_MARKER) : -1;
		if (markerIndex < 0) {
			throw new ImageRequestException("reference_image_url_unsupported", "GPT 图片参考图必须使用 base64 data URL");
		}
		String mediaType = StrUtil.trim(reference.substring(DATA_URL_PREFIX.length(), markerIndex))
				.toLowerCase(Locale.ROOT);
		if (!IMAGE_INPUT_MEDIA_TYPES.contains(mediaType)) {
			throw new ImageRequestException("unsupported_reference_image_type", "参考图仅支持 JPEG、PNG 或 WebP");
		}
		String encoded = reference.substring(markerIndex + BASE64_MARKER.length());
		if ((long) encoded.length() > MAX_REFERENCE_IMAGE_BYTES / 3 * 4 + 8) {
			throw new ImageRequestException("reference_image_too_large", "单张参考图不能超过 10MB");
		}
		byte[] bytes;
		try {
			bytes = Base64.getDecoder().decode(encoded);
		}
		catch (IllegalArgumentException exception) {
			throw new ImageRequestException("invalid_reference_image", "参考图 base64 数据无效");
		}
		if (bytes.length == 0 || bytes.length > MAX_REFERENCE_IMAGE_BYTES) {
			throw new ImageRequestException("reference_image_too_large", "单张参考图不能超过 10MB");
		}
		return new PreparedImageFile(bytes, mediaType);
	}

	private URI editsUri(URI generationsUri) {
		return UriComponentsBuilder.fromUri(generationsUri)
				.replacePath(StrUtil.removeSuffix(generationsUri.getRawPath(), "/generations") + "/edits")
				.build(true)
				.toUri();
	}

	private byte[] toBytes(ObjectNode node) {
		return node.toString().getBytes(StandardCharsets.UTF_8);
	}

	private WebClient.RequestHeadersSpec<?> multipartRequest(WebClient.RequestBodySpec requestSpec,
			PreparedImageCall prepared) {
		MultipartBodyBuilder body = new MultipartBodyBuilder();
		prepared.formFields().forEach((name, values) -> body.part(name, values.get(0)));
		for (int index = 0; index < prepared.files().size(); index++) {
			PreparedImageFile file = prepared.files().get(index);
			String extension = MediaType.IMAGE_JPEG_VALUE.equals(file.mediaType()) ? "jpg"
					: MediaType.IMAGE_PNG_VALUE.equals(file.mediaType()) ? "png" : "webp";
			String filename = "image-" + (index + 1) + StrUtil.DOT + extension;
			ByteArrayResource resource = new ByteArrayResource(file.bytes()) {
				@Override
				public String getFilename() {
					return filename;
				}
			};
			body.part("image[]", resource).contentType(MediaType.parseMediaType(file.mediaType()));
		}
		return requestSpec.contentType(MediaType.MULTIPART_FORM_DATA)
				.body(BodyInserters.fromMultipartData(body.build()));
	}

	private boolean booleanValue(JsonNode value) {
		if (value == null || value.isNull()) {
			return false;
		}
		return value.isBoolean() ? value.booleanValue() : Boolean.parseBoolean(StrUtil.trim(value.asText()));
	}

	private boolean isBooleanLiteral(JsonNode value) {
		if (value == null || value.isNull() || value.isBoolean()) {
			return true;
		}
		String text = StrUtil.trim(value.asText());
		return "true".equalsIgnoreCase(text) || "false".equalsIgnoreCase(text);
	}

	private Integer integerValue(JsonNode value) {
		if (value == null || value.isNull()) {
			return null;
		}
		if (value.canConvertToInt()) {
			return value.intValue();
		}
		try {
			return Integer.valueOf(StrUtil.trim(value.asText()));
		}
		catch (NumberFormatException exception) {
			return null;
		}
	}

	private boolean hasValue(JsonNode request, String field) {
		JsonNode value = request.get(field);
		return value != null && !value.isNull();
	}

	private int referenceImageCount(JsonNode image) {
		if (image == null || image.isNull()) {
			return 0;
		}
		if (image.isTextual()) {
			return StrUtil.isBlank(image.asText()) ? -1 : 1;
		}
		if (!image.isArray()) {
			return -1;
		}
		for (JsonNode item : image) {
			if (!item.isTextual() || StrUtil.isBlank(item.asText())) {
				return -1;
			}
		}
		return image.size();
	}

	private ResponseEntity<Flux<byte[]>> proxyResponse(ResponseEntity<Flux<DataBuffer>> upstream,
			Reservation reservation, AtomicBoolean completed, long startedAt) {
		UsageObserver usageObserver = new UsageObserver(objectMapper);
		Flux<byte[]> body = Objects.requireNonNull(upstream.getBody())
				.map(dataBuffer -> copyAndRelease(dataBuffer, usageObserver))
				.doFinally(signal -> completeResponse(reservation, completed, signal, upstream, usageObserver, startedAt));
		return ResponseEntity.status(upstream.getStatusCode())
				.headers(proxyResponseHeaders(upstream, reservation))
				.body(body);
	}

	private Mono<ResponseEntity<Flux<byte[]>>> maskedProxyResponse(ResponseEntity<Flux<DataBuffer>> upstream,
			Reservation reservation, AtomicBoolean completed, long startedAt, GatewayMaskingSession masking) {
		UsageObserver observer = new UsageObserver(objectMapper);
		Flux<byte[]> raw = Objects.requireNonNull(upstream.getBody())
				.map(buffer -> copyAndRelease(buffer, null))
				.doOnDiscard(DataBuffer.class, DataBufferUtils::release);
		if (!upstream.getStatusCode().is2xxSuccessful()) {
			// 上游错误正文可能回显请求，不透传也不把其 error.code/type 写入审计。
			return raw.take(1).then(Mono.fromSupplier(() -> {
				completeFailedAttempt(reservation, completed, startedAt, AiGatewayConstants.CALL_UPSTREAM_ERROR,
						upstream.getStatusCode().value(), "api_error", "upstream_rejected");
				masking.outcome("upstream_rejected");
				return errorResponse(upstream.getStatusCode(), "api_error", "upstream_rejected",
						"模型服务拒绝请求", reservation.call().requestId(), startedAt, null,
						reservation.call().modelName(), false);
			}));
		}
		MediaType type = upstream.getHeaders().getContentType();
		boolean sse = Objects.nonNull(type) && MediaType.TEXT_EVENT_STREAM.isCompatibleWith(type);
		boolean json = Objects.nonNull(type) && (MediaType.APPLICATION_JSON.isCompatibleWith(type)
				|| type.getSubtype().endsWith("+json"));
		if ((!sse && !json) || sse && !reservation.call().stream()
				|| Objects.nonNull(upstream.getHeaders().getFirst(HttpHeaders.CONTENT_ENCODING))) {
			return raw.take(1).then(Mono.error(GatewayMaskingSession.failure("masking_unsupported_response")));
		}
		Flux<byte[]> restored = new GatewayMaskingResponse(masking, sse).apply(raw)
				.doOnNext(observer::accept)
				.doOnComplete(() -> masking.outcome("success"))
				.doFinally(signal -> {
					ResponseEntity<Flux<DataBuffer>> settledResponse = !sse && signal == SignalType.ON_ERROR
							? ResponseEntity.status(HttpStatus.BAD_GATEWAY).headers(upstream.getHeaders()).body(Flux.empty())
							: upstream;
					completeResponse(reservation, completed, signal, settledResponse, observer, startedAt);
					if (signal == SignalType.CANCEL) masking.outcome("cancelled");
					masking.close();
				});
		HttpHeaders headers = proxyResponseHeaders(upstream, reservation);
		headers.setCacheControl(CacheControl.noStore());
		if (sse) return Mono.just(ResponseEntity.status(upstream.getStatusCode()).headers(headers).body(restored));
		// JSON 在提交响应头之前完整验证，失败由外层转为 502。
		return restored.collectList().map(chunks ->
				ResponseEntity.status(upstream.getStatusCode()).headers(headers).body(Flux.just(join(chunks))));
	}

	private Mono<ResponseEntity<Flux<byte[]>>> proxyImageResponse(ResponseEntity<Flux<DataBuffer>> upstream,
			Reservation reservation, AtomicBoolean completed, long startedAt, ImageProxyProtocol protocol) {
		UsageObserver usageObserver = new UsageObserver(objectMapper);
		return Objects.requireNonNull(upstream.getBody())
				.map(dataBuffer -> copyAndRelease(dataBuffer, usageObserver))
				.collectList()
				.map(chunks -> {
					byte[] body = join(chunks);
					if (upstream.getStatusCode().is2xxSuccessful() && !isJsonObject(body)) {
						throw new InvalidUpstreamResponseException();
					}
					byte[] mappedBody = protocol == ImageProxyProtocol.BAILIAN_QWEN_IMAGE
							? toOpenAiImageResponse(upstream.getStatusCode(), body) : body;
					completeResponse(reservation, completed, SignalType.ON_COMPLETE, upstream, usageObserver, startedAt);
					Flux<byte[]> responseBody = mappedBody.length == 0 ? Flux.empty() : Flux.just(mappedBody);
					return ResponseEntity.status(upstream.getStatusCode())
							.headers(proxyResponseHeaders(upstream, reservation))
							.body(responseBody);
				});
	}

	/**
	 * 把百炼原生 multimodal-generation 响应映射为 OpenAI Images 响应；非 JSON 错误体原样透传。
	 * @param status 上游状态码
	 * @param body 上游响应体
	 * @return OpenAI 兼容响应体
	 */
	private byte[] toOpenAiImageResponse(HttpStatusCode status, byte[] body) {
		JsonNode root;
		try {
			root = body.length == 0 ? null : objectMapper.readTree(body);
		}
		catch (IOException exception) {
			root = null;
		}
		if (root == null || !root.isObject()) {
			return body;
		}
		if (!status.is2xxSuccessful()) {
			ObjectNode mapped = objectMapper.createObjectNode();
			ObjectNode detail = mapped.putObject("error");
			detail.put("message", StrUtil.blankToDefault(root.path("message").asText(), "模型服务调用失败"));
			detail.put("type", "upstream_error");
			String code = StrUtil.trim(root.path("code").asText());
			if (StrUtil.isNotBlank(code)) {
				detail.put("code", code);
			}
			return toBytes(mapped);
		}
		ArrayNode data = objectMapper.createArrayNode();
		for (JsonNode choice : root.path("output").path("choices")) {
			for (JsonNode item : choice.path("message").path("content")) {
				String image = StrUtil.trim(item.path("image").asText());
				if (StrUtil.isNotBlank(image)) {
					data.addObject().put("url", image);
				}
			}
		}
		if (data.isEmpty()) {
			throw new InvalidUpstreamResponseException();
		}
		ObjectNode mapped = objectMapper.createObjectNode();
		mapped.put("created", Instant.now().getEpochSecond());
		mapped.set("data", data);
		if (root.path("usage").isObject()) {
			mapped.set("usage", root.get("usage"));
		}
		return toBytes(mapped);
	}

	private HttpHeaders proxyResponseHeaders(ResponseEntity<?> upstream, Reservation reservation) {
		HttpHeaders headers = new HttpHeaders();
		for (String name : RESPONSE_HEADERS) {
			List<String> values = upstream.getHeaders().get(name);
			if (values != null) {
				headers.put(name, values);
			}
		}
		headers.set("x-request-id", reservation.call().requestId());
		headers.set("x-frame-model", reservation.call().modelName());
		if (headers.get(HttpHeaders.CACHE_CONTROL) == null) {
			headers.setCacheControl(CacheControl.noStore());
		}
		return headers;
	}

	private void completeResponse(Reservation reservation, AtomicBoolean completed, SignalType signal,
			ResponseEntity<Flux<DataBuffer>> upstream, UsageObserver observer, long startedAt) {
		if (!completed.compareAndSet(false, true)) {
			return;
		}
		try {
			String outcome = signal == SignalType.CANCEL ? AiGatewayConstants.CALL_CANCELLED
					: signal == SignalType.ON_ERROR ? AiGatewayConstants.CALL_STREAM_ERROR
					: upstream.getStatusCode().isError() ? AiGatewayConstants.CALL_UPSTREAM_ERROR
							: AiGatewayConstants.CALL_SUCCESS;
			ObservedUsage observed = observer.usage();
			boolean success = AiGatewayConstants.CALL_SUCCESS.equals(outcome);
			Completion completion = new Completion(outcome, upstream.getStatusCode().value(), observed.errorType(),
					observed.errorCode(), upstreamRequestId(upstream.getHeaders()), elapsedMillis(startedAt),
					success || observed.actual() ? toTokenUsage(reservation, observed, observer, success) : null);
			if (success || observed.actual()) {
				governanceService.settle(reservation, completion);
			}
			else {
				governanceService.release(reservation, completion);
			}
			recordCompletion(reservation, completion, startedAt);
		}
		catch (Exception exception) {
			log.error("AI 网关结算失败 requestId={}", reservation.call().requestId(), exception);
		}
		finally {
			rateLimiter.releaseUpstream(reservation.accounts());
		}
	}

	private void completeFailedAttempt(Reservation reservation, AtomicBoolean completed, long startedAt,
			String outcome, int httpStatus, String errorType, String errorCode) {
		if (!completed.compareAndSet(false, true)) {
			return;
		}
		Completion completion = new Completion(outcome, httpStatus, errorType, errorCode, null,
				elapsedMillis(startedAt), null);
		try {
			governanceService.release(reservation, completion);
		}
		catch (Exception exception) {
			log.error("AI 网关失败调用结算异常 requestId={}", reservation.call().requestId(), exception);
		}
		finally {
			rateLimiter.releaseUpstream(reservation.accounts());
		}
		try {
			recordCompletion(reservation, completion, startedAt);
		}
		catch (Exception exception) {
			log.error("AI 网关失败调用指标记录异常 requestId={}", reservation.call().requestId(), exception);
		}
	}

	private TokenUsage toTokenUsage(Reservation reservation, ObservedUsage observed, UsageObserver observer,
			boolean success) {
		if (observed.actual()) {
			return new TokenUsage(observed.promptTokens(), observed.completionTokens(), observed.totalTokens(),
					observed.cachedTokens(), observed.reasoningTokens(), AiGatewayConstants.USAGE_ACTUAL);
		}
		return estimatedUsage(reservation, success ? observer.observedBytes() : 0L);
	}

	private TokenUsage estimatedUsage(Reservation reservation, long responseBytes) {
		long completion = Math.min(Math.max(0L, responseBytes),
				reservation.call().reservedTokens() - reservation.call().estimatedPromptTokens());
		long total = Math.addExact(reservation.call().estimatedPromptTokens(), completion);
		return new TokenUsage(reservation.call().estimatedPromptTokens(), completion, total, null, null,
				AiGatewayConstants.USAGE_ESTIMATED);
	}

	private ResponseEntity<Flux<byte[]>> rejectedResponse(PreparedAccounts accounts, CallContext call,
			AiGatewayException exception, long startedAt) {
		return rejectedResponse(accounts, call, exception.getStatus(), exception.getType(), exception.getCode(),
				exception.getMessage(), startedAt);
	}

	private ResponseEntity<Flux<byte[]>> rejectedResponse(PreparedAccounts accounts, CallContext call,
			HttpStatus status, String type, String code, String message, long startedAt) {
		if (accounts != null) {
			try {
				governanceService.reject(accounts, call,
						new Completion(AiGatewayConstants.CALL_REJECTED, status.value(), type, code, null,
								elapsedMillis(startedAt), null));
			}
			catch (Exception exception) {
				log.error("AI 网关拒绝记账失败 requestId={}", call.requestId(), exception);
				return errorResponse(HttpStatus.SERVICE_UNAVAILABLE, "api_error", "gateway_state_unavailable",
						"网关账目状态暂时不可用", call.requestId(), startedAt, null, call.modelName());
			}
		}
		return errorResponse(status, type, code, message, call.requestId(), startedAt, null, call.modelName());
	}

	private CallContext emptyCall(String requestId, RequestMetadata metadata) {
		return call(requestId, null, null, null, false, metadata);
	}

	private RequestMetadata withoutClientIp(RequestMetadata metadata) {
		return metadata == null ? null : new RequestMetadata(null, metadata.userAgent());
	}

	private CallContext call(String requestId, Long modelId, Long providerId, String modelName, boolean stream,
			RequestMetadata metadata) {
		return new CallContext(requestId, modelId, providerId, null, modelName, stream, 0L, 0L, null, null, metadata);
	}

	private Long requestedOutputTokens(JsonNode request) {
		JsonNode value = request.get("max_completion_tokens");
		if (value == null || value.isNull()) {
			value = request.get("max_tokens");
		}
		return value != null && value.canConvertToLong() ? value.longValue() : null;
	}

	private void recordCompletion(Reservation reservation, Completion completion, long startedAt) {
		TokenUsage usage = completion.usage();
		log.info("openai_proxy request_id={} tenant_id={} username={} model={} status={} duration_ms={} outcome={} prompt_tokens={} completion_tokens={} total_tokens={} usage_source={}",
				reservation.call().requestId(), reservation.accounts().tenantId(), reservation.accounts().username(),
				reservation.call().modelName(), completion.httpStatus(), completion.durationMs(), completion.callStatus(),
				usage == null ? null : usage.promptTokens(), usage == null ? null : usage.completionTokens(),
				usage == null ? null : usage.totalTokens(), usage == null ? null : usage.source());
		recordMetric(completion.callStatus().toLowerCase(Locale.ROOT), startedAt);
	}

	private ResponseEntity<Flux<byte[]>> errorResponse(HttpStatusCode status, String type, String code,
			String message, String requestId, long startedAt, FrameUser user, String modelName) {
		return errorResponse(status, type, code, message, requestId, startedAt, user, modelName, true);
	}

	private ResponseEntity<Flux<byte[]>> errorResponse(HttpStatusCode status, String type, String code,
			String message, String requestId, long startedAt, FrameUser user, String modelName, boolean record) {
		byte[] bytes;
		try {
			bytes = objectMapper.writeValueAsBytes(new OpenAIError(new ErrorDetail(message, type, null, code)));
		}
		catch (Exception exception) {
			bytes = JSONUtil.createObj()
					.set("error", JSONUtil.createObj()
							.set("message", message)
							.set("type", type)
							.set("code", code))
					.toString()
					.getBytes(StandardCharsets.UTF_8);
		}
		if (record) {
			String outcome = status.value() >= 500 ? code : "rejected";
			if (user != null) {
				log.info("openai_proxy request_id={} tenant_id={} username={} model={} status={} duration_ms={} outcome={} code={}",
						requestId, user.getTenantId(), user.getUsername(), modelName, status.value(), elapsedMillis(startedAt), outcome, code);
			}
			recordMetric(outcome, startedAt);
		}
		HttpHeaders headers = new HttpHeaders();
		headers.setContentType(MediaType.APPLICATION_JSON);
		headers.setCacheControl(CacheControl.noStore());
		headers.set("x-request-id", requestId);
		return ResponseEntity.status(status).headers(headers).body(Flux.just(bytes));
	}

	private byte[] copyAndRelease(DataBuffer dataBuffer, UsageObserver usageObserver) {
		try {
			byte[] bytes = new byte[dataBuffer.readableByteCount()];
			dataBuffer.read(bytes);
			if (Objects.nonNull(usageObserver)) usageObserver.accept(bytes);
			return bytes;
		}
		finally {
			DataBufferUtils.release(dataBuffer);
		}
	}

	private byte[] join(List<byte[]> chunks) {
		int length = 0;
		for (byte[] chunk : chunks) {
			length = Math.addExact(length, chunk.length);
		}
		byte[] joined = new byte[length];
		int offset = 0;
		for (byte[] chunk : chunks) {
			System.arraycopy(chunk, 0, joined, offset, chunk.length);
			offset += chunk.length;
		}
		return joined;
	}

	private boolean isJsonObject(byte[] body) {
		if (body.length == 0) {
			return false;
		}
		try {
			JsonNode response = objectMapper.readTree(body);
			return response != null && response.isObject();
		}
		catch (IOException exception) {
			return false;
		}
	}

	private boolean isInvalidUpstreamResponse(Throwable exception) {
		Throwable current = exception;
		while (current != null) {
			if (current instanceof InvalidUpstreamResponseException) {
				return true;
			}
			current = current.getCause() == current ? null : current.getCause();
		}
		return false;
	}

	private boolean isUpstreamTimeout(Throwable exception) {
		Throwable current = exception;
		while (current != null) {
			if (current instanceof TimeoutException || current instanceof HttpTimeoutException) {
				return true;
			}
			current = current.getCause() == current ? null : current.getCause();
		}
		return false;
	}

	private String upstreamRequestId(HttpHeaders headers) {
		return StrUtil.blankToDefault(headers.getFirst("x-request-id"), headers.getFirst("request-id"));
	}

	private long elapsedMillis(long startedAt) {
		return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
	}

	private void recordMetric(String outcome, long startedAt) {
		meterRegistry.ifPresent(registry -> {
			registry.counter("frame.openai.proxy.requests", "outcome", outcome).increment();
			Timer.builder("frame.openai.proxy.duration")
					.tag("outcome", outcome)
					.register(registry)
					.record(System.nanoTime() - startedAt, TimeUnit.NANOSECONDS);
		});
	}

	private record OpenAIError(ErrorDetail error) {
	}

	private record ErrorDetail(String message, String type, String param, String code) {
	}

	record ObservedUsage(Long promptTokens, Long completionTokens, Long totalTokens, Long cachedTokens,
			Long reasoningTokens, String errorType, String errorCode, boolean actual) {
		private static final ObservedUsage EMPTY = new ObservedUsage(null, null, null, null, null, null, null, false);
	}

	static final class UsageObserver {

		private final ObjectMapper objectMapper;

		private final StringBuilder pending = new StringBuilder();

		private final StringBuilder window = new StringBuilder();

		private long observedBytes;

		private byte[] utf8Remainder = new byte[0];

		private boolean textFinished;

		private Boolean jsonBody;

		private ObservedUsage usage = ObservedUsage.EMPTY;

		UsageObserver(ObjectMapper objectMapper) {
			this.objectMapper = objectMapper;
		}

		void accept(byte[] chunk) {
			observedBytes += chunk.length;
			byte[] combined = new byte[utf8Remainder.length + chunk.length];
			System.arraycopy(utf8Remainder, 0, combined, 0, utf8Remainder.length);
			System.arraycopy(chunk, 0, combined, utf8Remainder.length, chunk.length);
			int completeLength = completeUtf8PrefixLength(combined);
			utf8Remainder = java.util.Arrays.copyOfRange(combined, completeLength, combined.length);
			if (completeLength > 0) {
				acceptText(new String(combined, 0, completeLength, StandardCharsets.UTF_8));
			}
		}

		private void acceptText(String text) {
			appendWindow(text);
			if (jsonBody == null) {
				String lead = (pending.toString() + text).stripLeading();
				if (!lead.isEmpty()) {
					jsonBody = lead.charAt(0) == '{';
				}
			}
			pending.append(text);
			if (Boolean.TRUE.equals(jsonBody)) {
				trimToWindow(pending);
				return;
			}
			int lineStart = 0;
			for (int i = 0; i < pending.length(); i++) {
				if (pending.charAt(i) == '\n') {
					consumeSseLine(pending.substring(lineStart, i));
					lineStart = i + 1;
				}
			}
			if (lineStart > 0) {
				pending.delete(0, lineStart);
			}
			// 上游异常输出超长无换行内容时裁剪缓冲，避免内存无限增长；usage/error 兜底仍由尾部 window 提取。
			trimToWindow(pending);
		}

		long observedBytes() {
			return observedBytes;
		}

		ObservedUsage usage() {
			finishText();
			if (Boolean.TRUE.equals(jsonBody)) {
				ObservedUsage parsed = tryParse(pending.toString());
				if (parsed.actual() || parsed.errorCode() != null || parsed.errorType() != null) {
					return parsed;
				}
			}
			if (!pending.isEmpty() && !Boolean.TRUE.equals(jsonBody)) {
				consumeSseLine(pending.toString());
			}
			if (usage.actual() || usage.errorCode() != null || usage.errorType() != null) {
				return usage;
			}
			return tryParse(window.toString());
		}

		private void consumeSseLine(String line) {
			String trimmed = line.strip();
			if (!trimmed.startsWith("data:")) {
				return;
			}
			String data = trimmed.substring("data:".length()).trim();
			if (StrUtil.isBlank(data) || "[DONE]".equals(data)) {
				return;
			}
			ObservedUsage candidate = tryParse(data);
			if (candidate.actual() || candidate.errorCode() != null || candidate.errorType() != null) {
				usage = candidate;
			}
		}

		private void appendWindow(String text) {
			window.append(text);
			trimToWindow(window);
		}

		private void trimToWindow(StringBuilder buffer) {
			if (buffer.length() > USAGE_WINDOW_LIMIT) {
				buffer.delete(0, buffer.length() - USAGE_WINDOW_LIMIT);
			}
		}

		private ObservedUsage tryParse(String body) {
			if (StrUtil.isBlank(body)) {
				return ObservedUsage.EMPTY;
			}
			try {
				int objectStart = body.indexOf('{');
				if (objectStart >= 0) {
					ObservedUsage parsed = usageFrom(objectMapper.readTree(body.substring(objectStart)));
					if (parsed.actual() || parsed.errorCode() != null || parsed.errorType() != null) {
						return parsed;
					}
				}
			}
			catch (Exception ignored) {
				// 大响应的滑动窗口通常不是完整根 JSON，继续从尾部提取 usage/error 对象。
			}
			JsonNode usageNode = parseTrailingObject(body, "usage");
			JsonNode errorNode = parseTrailingObject(body, "error");
			return usageFrom(usageNode, errorNode);
		}

		private ObservedUsage usageFrom(JsonNode root) {
			return usageFrom(root.path("usage"), root.path("error"));
		}

		private ObservedUsage usageFrom(JsonNode usage, JsonNode error) {
			if (usage == null || !usage.isObject()) {
				return new ObservedUsage(null, null, null, null, null, text(error, "type"), text(error, "code"),
						false);
			}
			Long prompt = firstLong(usage, "prompt_tokens", "input_tokens");
			Long completion = firstLong(usage, "completion_tokens", "output_tokens");
			Long total = nullableLong(usage.get("total_tokens"));
			Long cached = nullableLong(usage.path("prompt_tokens_details").get("cached_tokens"));
			Long reasoning = nullableLong(usage.path("completion_tokens_details").get("reasoning_tokens"));
			return new ObservedUsage(prompt, completion, total, cached, reasoning, text(error, "type"),
					text(error, "code"), total != null);
		}

		private JsonNode parseTrailingObject(String body, String fieldName) {
			String field = '"' + fieldName + '"';
			int fieldStart = body.lastIndexOf(field);
			while (fieldStart >= 0) {
				int valueStart = body.indexOf(':', fieldStart + field.length());
				if (valueStart < 0) {
					return null;
				}
				valueStart++;
				while (valueStart < body.length() && Character.isWhitespace(body.charAt(valueStart))) {
					valueStart++;
				}
				if (valueStart < body.length() && body.charAt(valueStart) == '{') {
					int valueEnd = matchingObjectEnd(body, valueStart);
					if (valueEnd > valueStart) {
						try {
							return objectMapper.readTree(body.substring(valueStart, valueEnd + 1));
						}
						catch (Exception ignored) {
							// 继续寻找更早的同名字段，避免正文中出现同名字样时误判。
						}
					}
				}
				fieldStart = body.lastIndexOf(field, fieldStart - 1);
			}
			return null;
		}

		private int matchingObjectEnd(String body, int objectStart) {
			int depth = 0;
			boolean quoted = false;
			boolean escaped = false;
			for (int index = objectStart; index < body.length(); index++) {
				char current = body.charAt(index);
				if (quoted) {
					if (escaped) {
						escaped = false;
					}
					else if (current == '\\') {
						escaped = true;
					}
					else if (current == '"') {
						quoted = false;
					}
					continue;
				}
				if (current == '"') {
					quoted = true;
				}
				else if (current == '{') {
					depth++;
				}
				else if (current == '}' && --depth == 0) {
					return index;
				}
			}
			return -1;
		}

		private int completeUtf8PrefixLength(byte[] bytes) {
			if (bytes.length == 0) {
				return 0;
			}
			int leadIndex = bytes.length - 1;
			int continuationCount = 0;
			while (leadIndex >= 0 && (bytes[leadIndex] & 0xC0) == 0x80) {
				continuationCount++;
				leadIndex--;
			}
			if (leadIndex < 0) {
				return bytes.length < 4 ? 0 : bytes.length;
			}
			int expectedLength = utf8SequenceLength(bytes[leadIndex]);
			if (expectedLength > 1 && continuationCount + 1 < expectedLength) {
				return leadIndex;
			}
			return bytes.length;
		}

		private int utf8SequenceLength(byte value) {
			int unsigned = value & 0xFF;
			if ((unsigned & 0xE0) == 0xC0) {
				return 2;
			}
			if ((unsigned & 0xF0) == 0xE0) {
				return 3;
			}
			if ((unsigned & 0xF8) == 0xF0) {
				return 4;
			}
			return 1;
		}

		private void finishText() {
			if (textFinished) {
				return;
			}
			textFinished = true;
			if (utf8Remainder.length > 0) {
				acceptText(new String(utf8Remainder, StandardCharsets.UTF_8));
				utf8Remainder = new byte[0];
			}
		}

		private String text(JsonNode parent, String name) {
			if (parent == null) {
				return null;
			}
			JsonNode value = parent.get(name);
			return value == null || value.isNull() ? null : StrUtil.nullToEmpty(value.asText()).trim();
		}

		private Long nullableLong(JsonNode value) {
			return value != null && value.canConvertToLong() ? value.longValue() : null;
		}

		private Long firstLong(JsonNode parent, String primary, String fallback) {
			Long value = nullableLong(parent.get(primary));
			return value != null ? value : nullableLong(parent.get(fallback));
		}

	}

	private enum ProxyMode {
		CHAT,
		IMAGE_GENERATION
	}

	private static final class InvalidUpstreamResponseException extends RuntimeException {
	}

	private record PreparedImageCall(URI uri, byte[] jsonBody, MultiValueMap<String, String> formFields,
			List<PreparedImageFile> files) {

		private static PreparedImageCall json(URI uri, byte[] jsonBody) {
			return new PreparedImageCall(uri, jsonBody, null, null);
		}

		private static PreparedImageCall multipart(URI uri, MultiValueMap<String, String> formFields,
				List<PreparedImageFile> files) {
			return new PreparedImageCall(uri, null, formFields, files);
		}

		private boolean multipart() {
			return jsonBody == null;
		}

	}

	private record PreparedImageFile(byte[] bytes, String mediaType) {
	}

	private static final class ImageRequestException extends RuntimeException {

		private final String code;

		private ImageRequestException(String code, String message) {
			super(message);
			this.code = code;
		}

		private String code() {
			return code;
		}

	}

}
