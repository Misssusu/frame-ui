package com.shiwensoft.frame.aigc.support.proxy;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.shiwensoft.frame.aigc.constant.ModelTypeEnums;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.entity.AiModelProviderEntity;
import com.shiwensoft.frame.aigc.mapper.AiModelMapper;
import com.shiwensoft.frame.aigc.mapper.AiModelProviderMapper;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * OpenAI 代理专用模型解析器。
 * <p>
 * 对话请求优先按当前租户的唯一平台别名解析，兼容无歧义的上游原始模型名；图片请求未指定模型名称时解析管理员配置的默认图片模型。
 * 不回退内置模型，也不进入 LangChain4j 模型构建链。
 *
 * @author frame
 * @date 2026/08/17
 */
@Component
@RequiredArgsConstructor
public class OpenAIProxyModelResolver {

	private static final List<String> PROXY_MODEL_TYPES = List.of(ModelTypeEnums.CHAT.getType(),
			ModelTypeEnums.REASON.getType());

	private static final String CHAT_COMPLETIONS_PATH = "/chat/completions";

	private static final String IMAGE_GENERATIONS_PATH = "/images/generations";

	private static final String BAILIAN_IMAGE_GENERATIONS_PATH =
			"/api/v1/services/aigc/multimodal-generation/generation";

	private final AiModelMapper aiModelMapper;

	private final AiModelProviderMapper aiModelProviderMapper;

	/**
	 * 解析当前租户可供透明代理使用的模型和厂商快照。
	 * @param modelName 请求体中的平台别名或上游模型名称
	 * @return 解析结果；失败时保留稳定错误语义，成功时返回不可变代理目标
	 */
	public Resolution resolve(String modelName) {
		List<AiModelEntity> models = aiModelMapper.selectList(Wrappers.<AiModelEntity>lambdaQuery()
				.and(query -> query.eq(AiModelEntity::getName, modelName)
						.or().eq(AiModelEntity::getModelName, modelName))
				.in(AiModelEntity::getModelType, PROXY_MODEL_TYPES));
		if (models.isEmpty()) {
			return Resolution.failed(ResolutionStatus.NOT_FOUND, null, null);
		}

		AiModelEntity model = selectProxyModel(models, modelName);
		if (Objects.isNull(model)) {
			return Resolution.failed(ResolutionStatus.AMBIGUOUS, null, null);
		}
		if (!YesNoEnum.YES.getCode().equals(model.getEnabled())) {
			return Resolution.failed(ResolutionStatus.DISABLED, model.getId(), model.getProviderId());
		}
		if (model.getResponseLimit() == null || model.getResponseLimit() <= 0) {
			return Resolution.failed(ResolutionStatus.RESPONSE_LIMIT_REQUIRED, model.getId(), model.getProviderId());
		}

		AiModelProviderEntity provider = Objects.nonNull(model.getProviderId())
				? aiModelProviderMapper.selectById(model.getProviderId()) : null;
		if (Objects.isNull(provider)) {
			return Resolution.failed(ResolutionStatus.PROVIDER_MISSING, model.getId(), model.getProviderId());
		}
		if (!supportsModelType(provider, model.getModelType())) {
			return Resolution.failed(ResolutionStatus.CAPABILITY_DISABLED, model.getId(), model.getProviderId());
		}

		URI upstreamUri = upstreamUri(provider.getBaseUrl(), CHAT_COMPLETIONS_PATH);
		if (Objects.isNull(upstreamUri)) {
			return Resolution.failed(ResolutionStatus.PROVIDER_INVALID, model.getId(), model.getProviderId());
		}

		ProxyTarget target = new ProxyTarget(model.getId(), provider.getId(), provider.getName(), model.getModelName(),
				model.getModelType(), model.getResponseLimit(), upstreamUri, StrUtil.trim(provider.getApiKey()), null);
		return Resolution.resolved(target);
	}

	/**
	 * 解析当前租户可供图片代理使用的模型；图片生成与编辑共用同一上游解析结果。
	 * @param modelName 请求体中的上游模型名称；blank 或 null 时解析管理员配置的默认图片模型
	 * @return 图片模型解析结果
	 */
	public Resolution resolveImage(String modelName) {
		List<AiModelEntity> models = aiModelMapper.selectList(Wrappers.<AiModelEntity>lambdaQuery()
				.eq(AiModelEntity::getModelType, ModelTypeEnums.IMAGE.getType())
				.eq(StrUtil.isNotBlank(modelName), AiModelEntity::getModelName, modelName)
				.eq(StrUtil.isBlank(modelName), AiModelEntity::getDefaultModel, YesNoEnum.YES.getCode())
				.orderByDesc(StrUtil.isBlank(modelName), AiModelEntity::getUpdateTime, AiModelEntity::getCreateTime));
		if (models.isEmpty()) {
			return Resolution.failed(ResolutionStatus.NOT_FOUND, null, null);
		}
		if (StrUtil.isNotBlank(modelName) && models.size() != 1) {
			return Resolution.failed(ResolutionStatus.AMBIGUOUS, null, null);
		}
		AiModelEntity model = models.get(0);
		if (!YesNoEnum.YES.getCode().equals(model.getEnabled())) {
			return Resolution.failed(ResolutionStatus.DISABLED, model.getId(), model.getProviderId());
		}
		AiModelProviderEntity provider = Objects.nonNull(model.getProviderId())
				? aiModelProviderMapper.selectById(model.getProviderId()) : null;
		if (Objects.isNull(provider)) {
			return Resolution.failed(ResolutionStatus.PROVIDER_MISSING, model.getId(), model.getProviderId());
		}
		if (!supportsModelType(provider, model.getModelType())) {
			return Resolution.failed(ResolutionStatus.CAPABILITY_DISABLED, model.getId(), model.getProviderId());
		}
		if (!ImageProxyProfiles.supportsProvider(provider.getProvider())) {
			return Resolution.failed(ResolutionStatus.IMAGE_PROVIDER_UNSUPPORTED, model.getId(), model.getProviderId());
		}
		Optional<ImageProxyProfile> imageProfile = ImageProxyProfiles.fromExtData(provider.getProvider(), model.getExtData());
		if (imageProfile.isEmpty()) {
			return Resolution.failed(ResolutionStatus.IMAGE_PROFILE_REQUIRED, model.getId(), model.getProviderId());
		}
		URI upstreamUri = imageProfile.get().protocol() == ImageProxyProtocol.BAILIAN_QWEN_IMAGE
				? replacePath(provider.getBaseUrl(), BAILIAN_IMAGE_GENERATIONS_PATH)
				: upstreamUri(provider.getBaseUrl(), IMAGE_GENERATIONS_PATH);
		if (Objects.isNull(upstreamUri)) {
			return Resolution.failed(ResolutionStatus.PROVIDER_INVALID, model.getId(), model.getProviderId());
		}
		ProxyTarget target = new ProxyTarget(model.getId(), provider.getId(), provider.getName(), model.getModelName(),
				model.getModelType(), null, upstreamUri, StrUtil.trim(provider.getApiKey()), imageProfile.get());
		return Resolution.resolved(target);
	}

	private boolean supportsModelType(AiModelProviderEntity provider, String modelType) {
		return Arrays.stream(Objects.requireNonNullElse(provider.getProviderCapabilities(), new String[0]))
				.filter(StrUtil::isNotBlank)
				.map(StrUtil::trim)
				.anyMatch(modelType::equals);
	}

	private AiModelEntity selectProxyModel(List<AiModelEntity> models, String modelRef) {
		List<AiModelEntity> aliases = models.stream()
				.filter(model -> StrUtil.equals(model.getName(), modelRef))
				.toList();
		List<AiModelEntity> candidates = aliases.isEmpty() ? models : aliases;
		return candidates.size() == 1 ? candidates.get(0) : null;
	}

	private URI upstreamUri(String baseUrl, String endpointPath) {
		if (StrUtil.isBlank(baseUrl)) {
			return null;
		}
		try {
			URI base = URI.create(StrUtil.trim(baseUrl));
			String scheme = Objects.toString(base.getScheme(), StrUtil.EMPTY).toLowerCase(Locale.ROOT);
			if ((!"http".equals(scheme) && !"https".equals(scheme)) || StrUtil.isBlank(base.getHost())) {
				return null;
			}
			String path = StrUtil.removeSuffix(Objects.toString(base.getRawPath(), StrUtil.EMPTY), StrUtil.SLASH);
			if (!path.endsWith(endpointPath)) {
				path += endpointPath;
			}
			return UriComponentsBuilder.fromUri(base)
					.replacePath(path)
					.fragment(null)
					.build(true)
					.toUri();
		}
		catch (IllegalArgumentException exception) {
			return null;
		}
	}

	private URI replacePath(String baseUrl, String endpointPath) {
		if (StrUtil.isBlank(baseUrl)) {
			return null;
		}
		try {
			URI base = URI.create(StrUtil.trim(baseUrl));
			String scheme = Objects.toString(base.getScheme(), StrUtil.EMPTY).toLowerCase(Locale.ROOT);
			if ((!"http".equals(scheme) && !"https".equals(scheme)) || StrUtil.isBlank(base.getHost())) {
				return null;
			}
			return UriComponentsBuilder.fromUri(base)
					.replacePath(endpointPath)
					.fragment(null)
					.build(true)
					.toUri();
		}
		catch (IllegalArgumentException exception) {
			return null;
		}
	}

	/**
	 * 模型解析状态及稳定的 OpenAI 兼容错误信息。
	 */
	public enum ResolutionStatus {

		OK(null, null, null),
		NOT_FOUND(HttpStatus.NOT_FOUND, "model_not_found", "模型不存在"),
		AMBIGUOUS(HttpStatus.CONFLICT, "model_ambiguous", "模型名称存在重复配置"),
		DISABLED(HttpStatus.BAD_REQUEST, "model_disabled", "模型已停用"),
		RESPONSE_LIMIT_REQUIRED(HttpStatus.BAD_REQUEST, "response_limit_required", "模型必须配置响应上限"),
		PROVIDER_MISSING(HttpStatus.BAD_REQUEST, "model_provider_missing", "模型厂商不存在"),
		CAPABILITY_DISABLED(HttpStatus.BAD_REQUEST, "model_capability_disabled", "模型厂商未启用该能力"),
		IMAGE_PROVIDER_UNSUPPORTED(HttpStatus.BAD_REQUEST, "image_provider_unsupported", "图片模型未配置受支持的厂商能力档案"),
		IMAGE_PROFILE_REQUIRED(HttpStatus.BAD_REQUEST, "image_profile_required", "图片模型未配置受支持的能力档案"),
		PROVIDER_INVALID(HttpStatus.BAD_REQUEST, "model_provider_invalid", "模型厂商 Base URL 无效");

		private final HttpStatus httpStatus;

		private final String code;

		private final String message;

		ResolutionStatus(HttpStatus httpStatus, String code, String message) {
			this.httpStatus = httpStatus;
			this.code = code;
			this.message = message;
		}

		public HttpStatus httpStatus() {
			return httpStatus;
		}

		public String code() {
			return code;
		}

		public String message() {
			return message;
		}

	}

	/**
	 * 解析结果。失败结果只携带记账所需的模型、厂商标识，不泄露持久化实体。
	 */
	public record Resolution(ResolutionStatus status, Long modelId, Long providerId, ProxyTarget target) {

		private static Resolution resolved(ProxyTarget target) {
			return new Resolution(ResolutionStatus.OK, target.modelId(), target.providerId(), target);
		}

		private static Resolution failed(ResolutionStatus status, Long modelId, Long providerId) {
			return new Resolution(status, modelId, providerId, null);
		}

		public boolean isResolved() {
			return status == ResolutionStatus.OK && target != null;
		}

	}

	/**
	 * 透明代理需要的最小运行时快照。
	 */
	public record ProxyTarget(Long modelId, Long providerId, String providerName, String modelName, String modelType,
			Integer responseLimit, URI upstreamUri, String apiKey, ImageProxyProfile imageProfile) {
	}

}
