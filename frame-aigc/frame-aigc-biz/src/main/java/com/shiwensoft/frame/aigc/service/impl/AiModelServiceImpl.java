package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.hutool.http.HttpUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.shiwensoft.frame.aigc.config.AiEmbedInitRunner;
import com.shiwensoft.frame.aigc.config.properties.AiKnowledgeProperties;
import com.shiwensoft.frame.aigc.config.properties.DefaultModelProperties;
import com.shiwensoft.frame.aigc.constant.ModelSupportEnums;
import com.shiwensoft.frame.aigc.constant.ModelTypeEnums;
import com.shiwensoft.frame.aigc.constant.VoiceTypeEnums;
import com.shiwensoft.frame.aigc.dto.*;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.entity.AiModelProviderEntity;
import com.shiwensoft.frame.aigc.mapper.AiModelMapper;
import com.shiwensoft.frame.aigc.mapper.AiModelProviderMapper;
import com.shiwensoft.frame.aigc.service.AiModelService;
import com.shiwensoft.frame.aigc.support.audio.RealtimeSpeechRecognitionCapabilities;
import com.shiwensoft.frame.aigc.support.systemone.DecisionModelOptions;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.proxy.ImageProxyProfiles;
import com.shiwensoft.frame.aigc.support.proxy.SeedreamImageProfile;
import com.shiwensoft.frame.aigc.support.util.AiModelCapabilities;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.core.exception.CheckedException;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.core.util.SpringContextHolder;
import com.shiwensoft.frame.common.data.tenant.TenantBroker;
import com.shiwensoft.frame.common.sensitive.util.DesensitizedUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.*;

/**
 * AI模型配置服务实现类
 * <p>
 * 管理AI模型的配置信息 支持模型的增删改查和同步操作 维护每种类型的默认模型设置
 *
 * @author frame
 * @date 2024-09-27 23:37:54
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiModelServiceImpl extends ServiceImpl<AiModelMapper, AiModelEntity> implements AiModelService {

	/**
	 * 读取当前租户已启用的默认决策模型，并合并厂商凭据，不使用内置模型兜底。
	 * @return 有效配置；未配置、厂商不支持或必填参数不完整时为 null
	 */
	@Override
	public AiModelEntity resolveDefaultDecisionModel() {
		AiModelEntity model = findDefaultModel(ModelTypeEnums.DECISION);
		if (model == null)
			return null;
		if (!DecisionModelOptions.supportsProvider(model.getProvider()))
			return null;
		AiModelProviderEntity provider = model.getProviderId() == null ? null
				: aiModelProviderMapper.selectById(model.getProviderId());
		if (provider == null || !model.getProvider().equals(provider.getProvider())
				|| !isProviderCapabilityEnabled(provider, ModelTypeEnums.DECISION.getType())
				|| StrUtil.hasBlank(model.getModelName(), provider.getBaseUrl())
				|| (!"Ollama".equals(provider.getProvider()) && StrUtil.isBlank(provider.getApiKey()))) {
			log.warn("默认决策模型配置不完整，沿用原识别路径，modelId={}", model.getId());
			return null;
		}
		model.setApiKey(provider.getApiKey());
		model.setBaseUrl(provider.getBaseUrl());
		return model;
	}

	private static final String EXT_KEY_MULTIMODAL = "multimodal";

	private static final String EXT_KEY_VOICE_TYPE = "voiceType";

	private static final String EXT_KEY_API_KEY = "apiKey";

	private static final String EXT_KEY_MINERU_MODE = "mode";

	private static final Set<String> API_KEY_OPTIONAL_PROVIDERS = Set.of("Ollama", "Docling");

	private static final Set<String> MODEL_TYPES = Arrays.stream(ModelTypeEnums.values())
		.map(ModelTypeEnums::getType)
		.collect(java.util.stream.Collectors.toUnmodifiableSet());

	private static final List<String> PIGWORK_CONVERSATION_MODEL_TYPES = List.of(ModelTypeEnums.CHAT.getType(),
			ModelTypeEnums.REASON.getType());

	private static final List<String> PIGWORK_RUNTIME_MODEL_TYPES = List.of(ModelTypeEnums.CHAT.getType(),
			ModelTypeEnums.REASON.getType(), ModelTypeEnums.IMAGE.getType());

	private static final String ARK_PROVIDER = "Ark";

	private static final int DEFAULT_RESPONSE_LIMIT = 102400;

	private static final String PIGWORK_PROVIDER_PREFIX = "frame-";

	/**
	 * 模型提供者 管理模型实例的生命周期
	 */
	private final ModelProvider modelProvider;

	/**
	 * AI 知识库配置属性
	 */
	private final AiKnowledgeProperties aiKnowledgeProperties;

	/**
	 * AI 模型厂商 Mapper
	 */
	private final AiModelProviderMapper aiModelProviderMapper;

	/**
	 * MinerU 运行时配置缓存，模型/厂商变更时由 {@link #clearModelCaches()} 失效
	 */
	private volatile AiModelService.MineruRuntimeConfig mineruRuntimeConfigCache;

	/**
	 * RAG 是否需要保留解析内容中的图片/链接缓存，模型/厂商变更时由 {@link #clearModelCaches()} 失效
	 */
	private volatile Boolean referencePreservingParserEnabledCache;

	/**
	 * 跨租户判断平台别名是否已被占用，编辑时排除当前模型
	 * @param name 平台别名
	 * @param excludeId 需排除的模型ID，为 null 时不排除任何模型
	 * @return 任一租户存在未被排除的同名模型时返回 true，否则返回 false
	 */
	@Override
	public boolean existsName(String name, Long excludeId) {
		return TenantBroker.noneAs(() -> baseMapper.selectCount(Wrappers.<AiModelEntity>lambdaQuery()
			.eq(AiModelEntity::getName, name)
			.ne(Objects.nonNull(excludeId), AiModelEntity::getId, excludeId))) > 0;
	}

	/**
	 * 根据模型名称获取模型配置
	 * <p>
	 * 用于获取工具服务（如 Mineru、PPOcr 等）的配置信息。与 resolveRuntimeModel 共用 「别名 →
	 * 原始模型名」解析标准；都未命中时按厂商编码或名称构造运行时配置， 覆盖仅配置了厂商没有模型记录的工具型场景（如博查搜索、Jina）。
	 * @param modelName 模型名称
	 * @return 模型配置实体，如果不存在则返回 null
	 */
	@Override
	public AiModelEntity getByModelName(String modelName) {
		if (StrUtil.isBlank(modelName)) {
			return null;
		}

		AiModelEntity model = findAliasModel(modelName);
		if (Objects.isNull(model)) {
			model = findOriginalNameModel(modelName, null);
		}
		if (Objects.nonNull(model)) {
			return mergeProviderCredential(model);
		}

		AiModelProviderEntity provider = aiModelProviderMapper.selectOne(Wrappers.<AiModelProviderEntity>lambdaQuery()
			.and(wrapper -> wrapper.eq(AiModelProviderEntity::getProvider, modelName)
				.or()
				.eq(AiModelProviderEntity::getName, modelName)), false);
		if (Objects.isNull(provider)) {
			return null;
		}

		AiModelEntity runtime = new AiModelEntity();
		runtime.setProviderId(provider.getId());
		runtime.setProvider(provider.getProvider());
		runtime.setModelName(modelName);
		runtime.setName(provider.getName());
		runtime.setApiKey(provider.getApiKey());
		runtime.setBaseUrl(provider.getBaseUrl());
		return runtime;
	}

	/**
	 * 查询 MinerU 模型记录。
	 * @return MinerU 模型记录，不存在返回 null
	 */
	private AiModelEntity findMineruModel() {
		return baseMapper.selectOne(Wrappers.<AiModelEntity>lambdaQuery()
			.eq(AiModelEntity::getProvider, ModelSupportEnums.MINERU.getProvider())
			.eq(AiModelEntity::getModelName, ModelSupportEnums.MINERU.getCode()), false);
	}

	/**
	 * 解析 MinerU 运行时配置，命中缓存直接返回，否则加载后写入缓存。
	 * @return MinerU 运行时配置
	 */
	@Override
	public AiModelService.MineruRuntimeConfig resolveMineruRuntimeConfig() {
		AiModelService.MineruRuntimeConfig cachedConfig = mineruRuntimeConfigCache;
		if (Objects.nonNull(cachedConfig)) {
			return cachedConfig;
		}

		AiModelService.MineruRuntimeConfig runtimeConfig = loadMineruRuntimeConfig();
		mineruRuntimeConfigCache = runtimeConfig;
		return runtimeConfig;
	}

	/**
	 * 加载 MinerU 运行时配置：模型停用、模式非法或厂商缺失时返回禁用配置。
	 * @return MinerU 运行时配置
	 */
	private AiModelService.MineruRuntimeConfig loadMineruRuntimeConfig() {
		AiModelEntity model = findMineruModel();
		if (Objects.isNull(model) || !YesNoEnum.YES.getCode().equals(model.getEnabled())) {
			return AiModelService.MineruRuntimeConfig.disabled();
		}

		String mode = resolveMineruMode(model);
		if (StrUtil.isBlank(mode)) {
			log.warn("MinerU 模式无效，已关闭运行时解析: {}", model.getExtData());
			return AiModelService.MineruRuntimeConfig.disabled();
		}

		AiModelProviderEntity provider = findMineruProvider(model);
		if (Objects.isNull(provider)) {
			log.warn("MinerU 厂商不存在，已关闭运行时解析");
			return AiModelService.MineruRuntimeConfig.disabled();
		}

		return new AiModelService.MineruRuntimeConfig(true, mode, StrUtil.trim(provider.getApiKey()),
				StrUtil.trim(provider.getBaseUrl()));
	}

	/**
	 * 判断 RAG 是否需要保留解析内容中的图片/链接：启用 MinerU、Docling 或 KnowHere 任一解析器即为 true，结果带缓存。
	 * @return true 表示需要保留引用
	 */
	@Override
	public boolean isReferencePreservingParserEnabled() {
		Boolean cachedEnabled = referencePreservingParserEnabledCache;
		if (Objects.nonNull(cachedEnabled)) {
			return cachedEnabled;
		}

		boolean enabled = resolveMineruRuntimeConfig().enabled() || isEnabledParserModel(ModelSupportEnums.DOCLING)
				|| isEnabledParserModel(ModelSupportEnums.KNOWHERE);
		referencePreservingParserEnabledCache = enabled;
		return enabled;
	}

	/**
	 * 判断指定解析器模型是否存在且已启用。
	 * @param parserModel 解析器模型枚举
	 * @return true 表示已启用
	 */
	private boolean isEnabledParserModel(ModelSupportEnums parserModel) {
		return baseMapper.selectCount(Wrappers.<AiModelEntity>lambdaQuery()
			.eq(AiModelEntity::getProvider, parserModel.getProvider())
			.eq(AiModelEntity::getModelName, parserModel.getCode())
			.eq(AiModelEntity::getEnabled, YesNoEnum.YES.getCode())) > 0;
	}

	/**
	 * 清空模型相关缓存：模型实例、MinerU 运行时配置、引用保留开关，模型/厂商变更后调用。
	 */
	private void clearModelCaches() {
		modelProvider.clearModels();
		mineruRuntimeConfigCache = null;
		referencePreservingParserEnabledCache = null;
	}

	/**
	 * 向量模型变更提交后刷新语义路由；复用现有异步初始化，回滚时保留原索引。
	 */
	private void refreshEmbeddingRoutes(AiModelEntity... models) {
		if (Arrays.stream(models).noneMatch(this::isEmbeddingModel)) {
			return;
		}
		Runnable refresh = () -> {
			// 提交前可能有请求重新缓存旧模型，提交后再清理一次。
			modelProvider.clearModels();
			SpringContextHolder.publishEvent(new AiEmbedInitRunner.EmbedInitEvent(this));
		};
		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
				@Override
				public void afterCommit() {
					refresh.run();
				}
			});
		}
		else {
			refresh.run();
		}
	}

	/**
	 * 保存新模型
	 * <p>
	 * 自动处理默认模型设置 确保每种类型只有一个默认模型；向量模型变更提交后异步刷新语义路由。
	 * @param aiModel AI模型实体
	 * @return 操作结果
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public R saveModel(AiModelEntity aiModel) {
		AiModelProviderEntity provider = getProviderEntity(aiModel.getProviderId());
		aiModel.setProvider(provider.getProvider());
		validateModel(aiModel);
		validateProviderCredential(provider, aiModel);
		setDefaultModel(aiModel);
		baseMapper.insert(aiModel);
		clearModelCaches();
		refreshEmbeddingRoutes(aiModel);
		return R.ok(maskModelForView(aiModel));
	}

	/**
	 * 同步模型缓存
	 * <p>
	 * 清空模型缓存以重新加载 用于模型配置更新后的刷新
	 * @return 操作成功响应
	 */
	@Override
	public R syncModel() {
		clearModelCaches();
		return R.ok();
	}

	/**
	 * 查询已启用且厂商能力允许的模型列表。
	 * @param modelType 模型类型数组
	 * @return 模型列表
	 */
	@Override
	public List<AiModelEntity> listEnabledModels(String[] modelType) {
		List<AiModelEntity> models = baseMapper.selectList(Wrappers.<AiModelEntity>lambdaQuery()
			.ne(AiModelEntity::getModelType, "Agent")
			.eq(AiModelEntity::getEnabled, YesNoEnum.YES.getCode())
			.in(Objects.nonNull(modelType) && modelType.length > 0, AiModelEntity::getModelType, modelType)
			.orderByDesc(AiModelEntity::getDefaultModel, AiModelEntity::getCreateTime));
		if (models.isEmpty()) {
			return models;
		}

		List<Long> providerIds = models.stream()
			.map(AiModelEntity::getProviderId)
			.filter(Objects::nonNull)
			.distinct()
			.toList();
		Map<Long, AiModelProviderEntity> providerMap = new HashMap<>(providerIds.size());
		if (!providerIds.isEmpty()) {
			aiModelProviderMapper.selectBatchIds(providerIds)
				.forEach(provider -> providerMap.put(provider.getId(), provider));
		}

		return models.stream()
			.filter(model -> isProviderCapabilityEnabled(providerMap.get(model.getProviderId()), model.getModelType()))
			.map(this::maskModelForView)
			.toList();
	}

	/**
	 * 生成 PigWork 桌面端使用的企业模型目录。
	 * <p>
	 * 目录保留对话和推理模型的启用状态和不完整配置，同时仅发布已选择受支持 Seedream 档案的方舟图片模型； 真实凭据与服务地址只在服务端代理请求时解析。
	 * @return 当前租户的模型目录
	 */
	@Override
	public AiModelRuntimeCatalogDTO getRuntimeCatalog() {
		List<AiModelEntity> models = baseMapper.selectList(Wrappers.<AiModelEntity>lambdaQuery()
			.in(AiModelEntity::getModelType, PIGWORK_RUNTIME_MODEL_TYPES)
			.orderByDesc(AiModelEntity::getDefaultModel, AiModelEntity::getCreateTime));
		models = models.stream().filter(this::isPigWorkRuntimeModel).toList();
		List<AiModelEntity> voiceModels = baseMapper.selectList(Wrappers.<AiModelEntity>lambdaQuery()
			.eq(AiModelEntity::getModelType, ModelTypeEnums.VOICE.getType())
			.orderByDesc(AiModelEntity::getDefaultModel, AiModelEntity::getCreateTime));
		AiModelRuntimeCatalogDTO.RealtimeSpeechRecognition realtimeSpeechRecognition = findPigWorkRealtimeSpeechRecognition(
				voiceModels);
		AiModelRuntimeCatalogDTO.SpeechRecognition speechRecognition = findPigWorkSpeechRecognition(voiceModels,
				realtimeSpeechRecognition);
		if (models.isEmpty()) {
			return buildRuntimeCatalog(List.of(), null, null, realtimeSpeechRecognition, speechRecognition);
		}

		Set<Long> providerIds = models.stream()
			.map(AiModelEntity::getProviderId)
			.filter(Objects::nonNull)
			.collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
		Map<Long, AiModelProviderEntity> providerMap = new HashMap<>(providerIds.size());
		if (!providerIds.isEmpty()) {
			aiModelProviderMapper.selectBatchIds(providerIds)
				.forEach(provider -> providerMap.put(provider.getId(), provider));
		}

		Map<String, List<AiModelEntity>> modelsByRuntimeProvider = new LinkedHashMap<>();
		Map<String, AiModelProviderEntity> runtimeProviders = new HashMap<>();
		Map<Long, String> runtimeModelRefs = new LinkedHashMap<>();
		for (AiModelEntity model : models) {
			AiModelProviderEntity provider = providerMap.get(model.getProviderId());
			String runtimeProviderId = runtimeProviderId(model, provider);
			runtimeModelRefs.put(model.getId(), runtimeProviderId + StrUtil.SLASH + StrUtil.trim(model.getModelName()));
			modelsByRuntimeProvider.computeIfAbsent(runtimeProviderId, ignored -> new ArrayList<>()).add(model);
			if (Objects.nonNull(provider)) {
				runtimeProviders.put(runtimeProviderId, provider);
			}
		}

		String defaultModel = models.stream()
			.filter(model -> PIGWORK_CONVERSATION_MODEL_TYPES.contains(model.getModelType()))
			.filter(model -> YesNoEnum.YES.getCode().equals(model.getDefaultModel()))
			.map(AiModelEntity::getId)
			.map(runtimeModelRefs::get)
			.filter(Objects::nonNull)
			.findFirst()
			.orElse(null);
		String defaultImageModel = models.stream()
			.filter(model -> ModelTypeEnums.IMAGE.getType().equals(model.getModelType()))
			.filter(model -> YesNoEnum.YES.getCode().equals(model.getDefaultModel()))
			.map(AiModelEntity::getId)
			.map(runtimeModelRefs::get)
			.filter(Objects::nonNull)
			.findFirst()
			.orElse(null);
		List<AiModelRuntimeCatalogDTO.Provider> providers = new ArrayList<>();
		for (Map.Entry<String, List<AiModelEntity>> entry : modelsByRuntimeProvider.entrySet()) {
			String runtimeProviderId = entry.getKey();
			List<AiModelEntity> providerModels = entry.getValue();
			AiModelProviderEntity provider = runtimeProviders.get(runtimeProviderId);
			AiModelEntity firstModel = providerModels.get(0);
			List<AiModelRuntimeCatalogDTO.Model> runtimeModels = providerModels.stream()
				.map(model -> toRuntimeCatalogModel(model,
						Objects.equals(ModelTypeEnums.IMAGE.getType(), model.getModelType())
								? Objects.equals(defaultImageModel, runtimeModelRefs.get(model.getId()))
								: Objects.equals(defaultModel, runtimeModelRefs.get(model.getId()))))
				.toList();
			providers.add(new AiModelRuntimeCatalogDTO.Provider(runtimeProviderId,
					Objects.nonNull(provider) ? provider.getId() : firstModel.getProviderId(),
					Objects.nonNull(provider) ? provider.getProvider() : firstModel.getProvider(),
					Objects.nonNull(provider) ? provider.getName() : firstModel.getProvider(),
					Objects.nonNull(provider) ? provider.getLogoKey() : null, runtimeModels));
		}
		return buildRuntimeCatalog(providers, defaultModel, defaultImageModel, realtimeSpeechRecognition,
				speechRecognition);
	}

	private AiModelRuntimeCatalogDTO.RealtimeSpeechRecognition findPigWorkRealtimeSpeechRecognition(
			List<AiModelEntity> models) {
		return models.stream()
			.filter(RealtimeSpeechRecognitionCapabilities::supports)
			.map(model -> new AiModelRuntimeCatalogDTO.RealtimeSpeechRecognition(
					StrUtil.blankToDefault(StrUtil.trim(model.getName()), StrUtil.trim(model.getModelName())),
					StrUtil.trim(model.getModelName()), StrUtil.trim(model.getProvider()),
					RealtimeSpeechRecognitionCapabilities.PCM_SAMPLE_RATE,
					RealtimeSpeechRecognitionCapabilities.PCM_ENCODING))
			.findFirst()
			.orElse(null);
	}

	private AiModelRuntimeCatalogDTO.SpeechRecognition findPigWorkSpeechRecognition(List<AiModelEntity> models,
			AiModelRuntimeCatalogDTO.RealtimeSpeechRecognition realtime) {
		AiModelEntity model = models.stream()
			.filter(item -> isVoiceType(item, VoiceTypeEnums.SPEECH_TO_TEXT)
					&& YesNoEnum.YES.getCode().equals(item.getDefaultModel())
					&& YesNoEnum.YES.getCode().equals(item.getEnabled()))
			.findFirst()
			.orElse(null);
		if (Objects.nonNull(model) && StrUtil.equals(model.getProvider(), "DeepSeek")) {
			return new AiModelRuntimeCatalogDTO.SpeechRecognition(
					StrUtil.blankToDefault(model.getName(), model.getModelName()), model.getModelName(),
					model.getProvider(), 16000, "pcm_s16le", "file");
		}
		return Objects.isNull(realtime) ? null : new AiModelRuntimeCatalogDTO.SpeechRecognition(realtime.modelRef(),
				realtime.modelName(), realtime.provider(), realtime.sampleRate(), realtime.encoding(), "realtime");
	}

	private boolean isPigWorkRuntimeModel(AiModelEntity model) {
		if (!ModelTypeEnums.IMAGE.getType().equals(model.getModelType())) {
			return true;
		}
		return ImageProxyProfiles.fromExtData(model.getProvider(), model.getExtData()).isPresent();
	}

	private AiModelRuntimeCatalogDTO.Model toRuntimeCatalogModel(AiModelEntity model, boolean defaultModel) {
		String modelId = StrUtil.trim(model.getModelName());
		AiModelRuntimeCatalogDTO.ImageProfile imageProfile = ImageProxyProfiles
			.fromExtData(model.getProvider(), model.getExtData())
			.map(profile -> new AiModelRuntimeCatalogDTO.ImageProfile(profile.id(), profile.protocol().id(),
					profile.maxReferenceImages(), profile.sizes(), profile.defaultSize(), profile.outputFormats(),
					profile.spatialEditing(), profile.canvasExpansion()))
			.orElse(null);
		return new AiModelRuntimeCatalogDTO.Model(model.getId(), modelId,
				StrUtil.blankToDefault(StrUtil.trim(model.getName()), modelId), model.getModelType(), defaultModel,
				YesNoEnum.YES.getCode().equals(model.getEnabled()), model.getResponseLimit(), model.getTemperature(),
				model.getTopP(), AiModelCapabilities.supportsVision(model), imageProfile);
	}

	private AiModelRuntimeCatalogDTO buildRuntimeCatalog(List<AiModelRuntimeCatalogDTO.Provider> providers,
			String defaultModel, String defaultImageModel,
			AiModelRuntimeCatalogDTO.RealtimeSpeechRecognition realtimeSpeechRecognition,
			AiModelRuntimeCatalogDTO.SpeechRecognition speechRecognition) {
		String fingerprint = JSONUtil.toJsonStr(List.of(providers, Objects.toString(defaultModel, StrUtil.EMPTY),
				Objects.toString(defaultImageModel, StrUtil.EMPTY),
				Objects.toString(realtimeSpeechRecognition, StrUtil.EMPTY),
				Objects.toString(speechRecognition, StrUtil.EMPTY)));
		String version = "frame-models-v5:" + DigestUtil.sha256Hex(fingerprint);
		return new AiModelRuntimeCatalogDTO(version, System.currentTimeMillis(), defaultModel, defaultImageModel,
				realtimeSpeechRecognition, speechRecognition, providers);
	}

	private String runtimeProviderId(AiModelEntity model, AiModelProviderEntity provider) {
		Long providerId = Objects.nonNull(provider) ? provider.getId() : model.getProviderId();
		return PIGWORK_PROVIDER_PREFIX + Objects.toString(providerId, "missing-" + model.getId());
	}

	/**
	 * 生成用于前端展示的模型副本，对敏感扩展字段（如 Ark 语音 API Key）做脱敏，不修改原对象。
	 * @param model 原始模型记录
	 * @return 脱敏后的模型副本，入参为 null 时返回 null
	 */
	@Override
	public AiModelEntity maskModelForView(AiModelEntity model) {
		if (Objects.isNull(model)) {
			return null;
		}
		AiModelEntity viewModel = new AiModelEntity();
		BeanUtil.copyProperties(model, viewModel);
		maskModelExtData(viewModel);
		return viewModel;
	}

	/**
	 * 批量生成脱敏后的模型展示副本。
	 * @param models 原始模型列表
	 * @return 脱敏后的模型列表
	 */
	@Override
	public List<AiModelEntity> maskModelsForView(List<AiModelEntity> models) {
		if (Objects.isNull(models) || models.isEmpty()) {
			return models;
		}
		return models.stream().map(this::maskModelForView).toList();
	}

	/**
	 * 更新模型配置
	 * <p>
	 * 更新后清理对应的模型缓存 自动处理默认模型切换；向量模型变更提交后异步刷新语义路由。
	 * @param aiModel AI模型实体
	 * @return 操作成功响应
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public R updateModel(AiModelEntity aiModel) {
		AiModelProviderEntity provider = getProviderEntity(aiModel.getProviderId());
		aiModel.setProvider(provider.getProvider());
		AiModelEntity oldModel = Objects.nonNull(aiModel.getId()) ? baseMapper.selectById(aiModel.getId()) : null;
		mergeMaskedArkVoiceApiKey(aiModel, oldModel);
		validateModel(aiModel);
		validateProviderCredential(provider, aiModel);
		setDefaultModel(aiModel);
		baseMapper.updateById(aiModel);
		clearModelCaches();
		refreshEmbeddingRoutes(oldModel, aiModel);
		return R.ok();
	}

	/**
	 * 批量删除模型
	 * <p>
	 * 删除后清理模型缓存；涉及向量模型时，事务提交后异步刷新语义路由。
	 * @param idList 模型ID列表
	 * @return 操作成功响应
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public R removeModel(ArrayList<Long> idList) {
		List<AiModelEntity> removedModels = CollUtil.isEmpty(idList) ? List.of() : baseMapper.selectByIds(idList);
		baseMapper.deleteBatchIds(idList);
		clearModelCaches();
		refreshEmbeddingRoutes(removedModels.toArray(AiModelEntity[]::new));
		return R.ok();
	}

	/**
	 * 设置默认模型
	 * <p>
	 * 当新模型设为默认时 自动取消同组的其他默认模型。
	 * <p>
	 * 聊天模型共用一个默认，思考开关只影响调用参数。 向量模型按是否支持多模态拆分默认组：普通向量和多模态向量分别维护默认值。
	 * 音频模型按模型名称和语音类型拆分默认组：同一个模型名下，文转语音和语音转文分别维护默认值。 其他模型类型仍保持每种类型一个默认。
	 * @param aiModel 待设置的AI模型
	 */
	private void setDefaultModel(AiModelEntity aiModel) {
		if (YesNoEnum.NO.getCode().equals(aiModel.getEnabled())) {
			aiModel.setDefaultModel(YesNoEnum.NO.getCode());
			return;
		}

		if (YesNoEnum.YES.getCode().equals(aiModel.getDefaultModel())) {
			if (isEmbeddingModel(aiModel)) {
				resetSameEmbeddingDefaults(aiModel);
				return;
			}
			if (isVoiceModel(aiModel)) {
				resetSameVoiceDefaults(aiModel);
				return;
			}
			resetSameTypeDefaults(aiModel);
		}
	}

	/**
	 * 取消同一模型类型下其他模型的默认标记。
	 * @param aiModel 待设为默认的模型
	 */
	private void resetSameTypeDefaults(AiModelEntity aiModel) {
		AiModelEntity aiModelEntity = new AiModelEntity();
		aiModelEntity.setDefaultModel(YesNoEnum.NO.getCode());
		baseMapper.update(aiModelEntity,
				Wrappers.<AiModelEntity>lambdaUpdate()
					.eq(AiModelEntity::getModelType, aiModel.getModelType())
					.eq(AiModelEntity::getDefaultModel, YesNoEnum.YES.getCode()));
	}

	/**
	 * 取消同一多模态分组下其他向量模型的默认标记，普通向量与多模态向量互不影响。
	 * @param aiModel 待设为默认的向量模型
	 */
	private void resetSameEmbeddingDefaults(AiModelEntity aiModel) {
		boolean multimodal = isEmbeddingMultimodal(aiModel);
		List<Long> resetIds = baseMapper
			.selectList(Wrappers.<AiModelEntity>lambdaQuery()
				.select(AiModelEntity::getId, AiModelEntity::getModelType, AiModelEntity::getExtData)
				.eq(AiModelEntity::getModelType, ModelTypeEnums.EMBEDDING.getType())
				.eq(AiModelEntity::getDefaultModel, YesNoEnum.YES.getCode()))
			.stream()
			.filter(model -> multimodal == isEmbeddingMultimodal(model))
			.map(AiModelEntity::getId)
			.filter(Objects::nonNull)
			.toList();
		if (resetIds.isEmpty()) {
			return;
		}

		AiModelEntity resetModel = new AiModelEntity();
		resetModel.setDefaultModel(YesNoEnum.NO.getCode());
		baseMapper.update(resetModel, Wrappers.<AiModelEntity>lambdaUpdate().in(AiModelEntity::getId, resetIds));
	}

	/**
	 * 取消同一模型名 + 语音用途分组下其他语音模型的默认标记，文转语音与语音转文互不影响。
	 * @param aiModel 待设为默认的语音模型
	 */
	private void resetSameVoiceDefaults(AiModelEntity aiModel) {
		int voiceType = getVoiceType(aiModel);
		List<Long> resetIds = baseMapper
			.selectList(Wrappers.<AiModelEntity>lambdaQuery()
				.select(AiModelEntity::getId, AiModelEntity::getModelType, AiModelEntity::getModelName,
						AiModelEntity::getExtData)
				.eq(AiModelEntity::getModelType, ModelTypeEnums.VOICE.getType())
				.eq(AiModelEntity::getModelName, aiModel.getModelName())
				.eq(AiModelEntity::getDefaultModel, YesNoEnum.YES.getCode()))
			.stream()
			.filter(model -> voiceType == getVoiceType(model))
			.map(AiModelEntity::getId)
			.filter(Objects::nonNull)
			.toList();
		if (resetIds.isEmpty()) {
			return;
		}

		AiModelEntity resetModel = new AiModelEntity();
		resetModel.setDefaultModel(YesNoEnum.NO.getCode());
		baseMapper.update(resetModel, Wrappers.<AiModelEntity>lambdaUpdate().in(AiModelEntity::getId, resetIds));
	}

	/**
	 * 判断是否为聊天（CHAT）类型模型。
	 */
	private boolean isChatModel(AiModelEntity aiModel) {
		return Objects.nonNull(aiModel) && StrUtil.equals(aiModel.getModelType(), ModelTypeEnums.CHAT.getType());
	}

	/**
	 * 判断是否为语音（VOICE）类型模型。
	 */
	private boolean isVoiceModel(AiModelEntity aiModel) {
		return Objects.nonNull(aiModel) && StrUtil.equals(aiModel.getModelType(), ModelTypeEnums.VOICE.getType());
	}

	/**
	 * 判断是否为向量（EMBEDDING）类型模型。
	 */
	private boolean isEmbeddingModel(AiModelEntity aiModel) {
		return Objects.nonNull(aiModel) && StrUtil.equals(aiModel.getModelType(), ModelTypeEnums.EMBEDDING.getType());
	}

	/**
	 * 兼容多种类型判断扩展字段是否为真值：Boolean 直取、Number 取 1、字符串识别 "1"/"true"。
	 * @param value 扩展字段值
	 * @return true 表示真值
	 */
	private boolean isTruthyExtValue(Object value) {
		if (value instanceof Boolean boolValue) {
			return boolValue;
		}
		if (value instanceof Number numberValue) {
			return numberValue.intValue() == 1;
		}
		String text = String.valueOf(value);
		return YesNoEnum.YES.getCode().equals(text) || "true".equalsIgnoreCase(text);
	}

	/**
	 * 判断向量模型是否为多模态，依据 extData.multimodal。
	 * @param aiModel 模型记录
	 * @return true 表示多模态向量模型
	 */
	private boolean isEmbeddingMultimodal(AiModelEntity aiModel) {
		if (!isEmbeddingModel(aiModel) || StrUtil.isBlank(aiModel.getExtData())
				|| !JSONUtil.isTypeJSON(aiModel.getExtData())) {
			return false;
		}
		return isTruthyExtValue(JSONUtil.parseObj(aiModel.getExtData()).get(EXT_KEY_MULTIMODAL));
	}

	/**
	 * 读取语音模型用途，依据 extData.voiceType：0 为语音合成，1 为语音识别。
	 * @param aiModel 模型记录
	 * @return 语音用途值，非语音模型或未配置返回 0
	 */
	private int getVoiceType(AiModelEntity aiModel) {
		if (!isVoiceModel(aiModel) || StrUtil.isBlank(aiModel.getExtData())
				|| !JSONUtil.isTypeJSON(aiModel.getExtData())) {
			return 0;
		}
		return JSONUtil.parseObj(aiModel.getExtData()).getInt(EXT_KEY_VOICE_TYPE, 0);
	}

	/**
	 * 获取Ollama模型列表
	 * <p>
	 * 通过Hutool HttpUtil调用Ollama的 /api/tags 端点 直接返回原始响应
	 * @param baseUrl Ollama服务器的基础URL地址
	 * @return 操作结果，包含Ollama原始响应字符串
	 */
	@Override
	public R getOllamaModels(String baseUrl) {
		// 参数校验
		if (StrUtil.isBlank(baseUrl)) {
			log.warn("获取Ollama模型列表失败: baseUrl为空");
			return R.failed("baseUrl不能为空");
		}

		try {
			// 构建Ollama API端点 (https://docs.ollama.com/api/tags)
			String apiUrl = baseUrl + "/models";
			log.info("正在从Ollama服务器获取模型列表: {}", apiUrl);

			// 调用Ollama API并直接返回响应
			String response = HttpUtil.get(apiUrl);
			log.info("成功获取Ollama模型列表");

			return R.ok(response);
		}
		catch (Exception e) {
			log.error("获取Ollama模型列表失败: {}", e.getMessage(), e);
			return R.failed("获取Ollama模型列表失败: " + e.getMessage());
		}
	}

	/**
	 * 查询厂商列表。
	 * @return 厂商列表
	 */
	@Override
	public R listProviders() {
		return R.ok(aiModelProviderMapper.selectList(activeProviderQuery()
			.orderByAsc(AiModelProviderEntity::getProviderSort)
			.orderByAsc(AiModelProviderEntity::getProvider)));
	}

	private LambdaQueryWrapper<AiModelProviderEntity> activeProviderQuery() {
		return Wrappers.<AiModelProviderEntity>lambdaQuery()
			.and(q -> q.isNull(AiModelProviderEntity::getProviderCapabilities)
				.or().ne(AiModelProviderEntity::getProviderCapabilities, "Agent"));
	}

	/**
	 * 查询厂商详情。
	 * @param id 厂商记录ID
	 * @return 厂商详情
	 */
	@Override
	public R getProvider(Long id) {
		return R.ok(getProviderEntity(id));
	}

	/**
	 * 逻辑删除没有模型配置的自定义厂商，并清理模型缓存。 模型引用同时按厂商记录 ID 和厂商编码检查。
	 * @param id 厂商记录 ID，不可为 null
	 * @return 删除成功的操作结果，不包含数据
	 * @throws CheckedException ID 为 null、厂商不存在、属于内置厂商或仍有模型配置
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public R removeProvider(Long id) {
		AiModelProviderEntity provider = getProviderEntity(id);
		if (!provider.isDeletable()) {
			throw new CheckedException("内置厂商不可删除");
		}
		Long modelCount = baseMapper.selectCount(Wrappers.<AiModelEntity>lambdaQuery()
			.and(wrapper -> wrapper.eq(AiModelEntity::getProviderId, id)
				.or()
				.eq(AiModelEntity::getProvider, provider.getProvider())));
		if (modelCount > 0) {
			throw new CheckedException("该厂商下仍有模型配置，请先删除模型");
		}
		aiModelProviderMapper.deleteById(id);
		clearModelCaches();
		return R.ok();
	}

	/**
	 * 新增厂商配置。
	 * @param providerDTO 厂商配置
	 * @return 操作结果
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public R saveProvider(AiModelProviderDTO providerDTO) {
		validateProvider(providerDTO);

		long count = aiModelProviderMapper.selectCount(Wrappers.<AiModelProviderEntity>lambdaQuery()
			.eq(AiModelProviderEntity::getProvider, providerDTO.getProvider()));
		if (count > 0) {
			throw new CheckedException("厂商已存在");
		}

		AiModelProviderEntity provider = new AiModelProviderEntity();
		BeanUtil.copyProperties(providerDTO, provider);
		aiModelProviderMapper.insert(provider);
		clearModelCaches();
		return R.ok(provider);
	}

	/**
	 * 更新厂商配置；该厂商包含向量模型时，提交后异步刷新语义路由。
	 * @param id 厂商记录ID
	 * @param providerDTO 厂商配置
	 * @return 操作结果
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public R updateProvider(Long id, AiModelProviderDTO providerDTO) {
		AiModelProviderEntity oldProvider = getProviderEntity(id);
		if (!oldProvider.isDeletable() && !StrUtil.equals(oldProvider.getProvider(), providerDTO.getProvider())) {
			throw new CheckedException("内置厂商编码不可修改");
		}
		providerDTO.setId(id);
		providerDTO.setProviderCapabilities(Arrays.stream(Objects.requireNonNullElse(oldProvider.getProviderCapabilities(), new String[0]))
			.filter(capability -> !"Agent".equals(capability)).toArray(String[]::new));
		validateProvider(providerDTO);

		long count = aiModelProviderMapper.selectCount(Wrappers.<AiModelProviderEntity>lambdaQuery()
			.eq(AiModelProviderEntity::getProvider, providerDTO.getProvider())
			.ne(AiModelProviderEntity::getId, id));
		if (count > 0) {
			throw new CheckedException("厂商已存在");
		}

		AiModelProviderEntity provider = new AiModelProviderEntity();
		BeanUtil.copyProperties(providerDTO, provider);
		provider.setId(id);
		// @Sensitive 序列化脱敏导致前端回显的密钥含 *，空值或掩码值不应覆盖库中原始密钥
		if (StrUtil.isBlank(providerDTO.getApiKey()) || providerDTO.getApiKey().contains("*")) {
			provider.setApiKey(oldProvider.getApiKey());
		}
		aiModelProviderMapper.updateById(provider);
		clearModelCaches();
		List<AiModelEntity> embeddingModels = baseMapper.selectList(Wrappers.<AiModelEntity>lambdaQuery()
			.eq(AiModelEntity::getProviderId, id)
			.eq(AiModelEntity::getModelType, ModelTypeEnums.EMBEDDING.getType()));
		refreshEmbeddingRoutes(embeddingModels.toArray(AiModelEntity[]::new));
		return R.ok(provider);
	}

	/**
	 * 更新厂商排序。
	 * @param sortDTO 厂商排序信息
	 * @return 操作结果
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public R sortProviders(AiModelProviderSortDTO sortDTO) {
		List<Long> providerIds = sortDTO.getProviderIds();
		Set<Long> uniqueProviderIds = new HashSet<>(providerIds);
		if (uniqueProviderIds.size() != providerIds.size()) {
			return R.failed("厂商排序ID不能重复");
		}

		List<AiModelProviderEntity> providers = aiModelProviderMapper
			.selectList(activeProviderQuery());
		Set<Long> providerIdSet = new HashSet<>();
		for (AiModelProviderEntity provider : providers) {
			providerIdSet.add(provider.getId());
		}

		if (providerIds.size() != providerIdSet.size() || !providerIdSet.containsAll(providerIds)) {
			return R.failed("厂商排序范围不正确");
		}

		for (int index = 0; index < providerIds.size(); index++) {
			AiModelProviderEntity provider = new AiModelProviderEntity();
			provider.setId(providerIds.get(index));
			provider.setProviderSort(index * 10);
			aiModelProviderMapper.updateById(provider);
		}

		clearModelCaches();
		return R.ok();
	}

	/**
	 * 检测厂商配置，一次性校验连接参数，结果只返回给调用方，不做持久化。
	 * @param id 厂商记录ID
	 * @param checkDTO 检测参数
	 * @return 操作结果
	 */
	@Override
	public R checkProvider(Long id, AiModelProviderCheckDTO checkDTO) {
		AiModelProviderEntity provider = getProviderEntity(id);
		AiModelProviderCheckDTO safeCheckDTO = Objects.nonNull(checkDTO) ? checkDTO : new AiModelProviderCheckDTO();

		try {
			if (StrUtil.isBlank(provider.getBaseUrl())
					|| (StrUtil.isBlank(provider.getApiKey()) && !("Ollama".equals(provider.getProvider())
							&& ModelTypeEnums.DECISION.getType().equals(safeCheckDTO.getModelType())))) {
				throw new CheckedException("请先配置 API Key 和 Base URL");
			}

			AiModelEntity tempModel = new AiModelEntity();
			tempModel.setProviderId(provider.getId());
			tempModel.setProvider(provider.getProvider());
			tempModel.setModelType(StrUtil.blankToDefault(safeCheckDTO.getModelType(), ModelTypeEnums.CHAT.getType()));
			tempModel.setModelName(StrUtil.blankToDefault(safeCheckDTO.getModelName(), provider.getName()));
			tempModel.setName(provider.getProvider() + StrUtil.COLON + tempModel.getModelName());
			tempModel.setApiKey(provider.getApiKey());
			tempModel.setBaseUrl(provider.getBaseUrl());

			if (ModelTypeEnums.DECISION.getType().equals(tempModel.getModelType())) {
				if (!DecisionModelOptions.supportsProvider(provider.getProvider())
						|| !isProviderCapabilityEnabled(provider, ModelTypeEnums.DECISION.getType())) {
					throw new CheckedException("当前厂商不支持决策模型");
				}
				return R.ok(Boolean.TRUE, "决策模型连接参数校验通过，实际连通性以调用结果为准");
			}
			if (!modelProvider.support(tempModel) || !modelProvider.checkParams(tempModel)) {
				throw new CheckedException("当前模型处理器不支持该厂商配置");
			}
		}
		catch (Exception ex) {
			return R.failed(StrUtil.blankToDefault(ex.getMessage(), "连接参数校验失败"));
		}

		return R.ok(Boolean.TRUE, "连接参数校验通过");
	}

	/**
	 * 查询厂商模型覆盖列表。
	 * @param providerId 厂商记录ID
	 * @return 模型覆盖列表
	 */
	@Override
	public R listProviderModels(Long providerId) {
		getProviderEntity(providerId);
		return R.ok(maskModelsForView(baseMapper.selectList(Wrappers.<AiModelEntity>lambdaQuery()
			.ne(AiModelEntity::getModelType, "Agent")
			.eq(AiModelEntity::getProviderId, providerId)
			.orderByDesc(AiModelEntity::getDefaultModel)
			.orderByDesc(AiModelEntity::getCreateTime))));
	}

	/**
	 * 新增厂商模型覆盖；向量模型提交后异步刷新语义路由。
	 * @param providerId 厂商记录ID
	 * @param catalogDTO 模型目录配置
	 * @return 操作结果
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public R saveProviderModel(Long providerId, AiModelCatalogDTO catalogDTO) {
		AiModelProviderEntity provider = getProviderEntity(providerId);
		AiModelEntity model = buildModelEntity(provider, catalogDTO);
		validateModel(model);
		validateProviderCredential(provider, model);
		setDefaultModel(model);
		baseMapper.insert(model);
		clearModelCaches();
		refreshEmbeddingRoutes(model);
		return R.ok(maskModelForView(model));
	}

	/**
	 * 更新厂商模型覆盖；修改前后任一为向量模型时，提交后异步刷新语义路由。
	 * @param id 模型记录ID
	 * @param catalogDTO 模型目录配置
	 * @return 操作结果
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public R updateProviderModel(Long id, AiModelCatalogDTO catalogDTO) {
		AiModelEntity oldModel = baseMapper.selectById(id);
		if (Objects.isNull(oldModel)) {
			throw new CheckedException("模型不存在");
		}
		AiModelProviderEntity provider = getProviderEntity(
				Objects.nonNull(catalogDTO.getProviderId()) ? catalogDTO.getProviderId() : oldModel.getProviderId());
		catalogDTO.setId(id);
		AiModelEntity model = buildModelEntity(provider, catalogDTO);
		model.setId(id);
		mergeMaskedArkVoiceApiKey(model, oldModel);
		validateModel(model);
		validateProviderCredential(provider, model);
		setDefaultModel(model);
		baseMapper.updateById(model);
		clearModelCaches();
		refreshEmbeddingRoutes(oldModel, model);
		return R.ok(maskModelForView(model));
	}

	/**
	 * 解析运行时模型配置。
	 * <p>
	 * 按序尝试：别名（name）→ 原始模型名（model_name），均为精确查库，不解析引用格式； 模型落库时别名默认就是
	 * provider:modelName，因此该形式的引用同样由别名命中。
	 * @param modelRef 模型引用
	 * @param modelType 模型类型
	 * @return 带厂商凭据的模型配置
	 */
	@Override
	public AiModelEntity resolveRuntimeModel(String modelRef, ModelTypeEnums modelType) {
		return resolveRuntimeModel(modelRef, modelType, Boolean.FALSE);
	}

	/**
	 * 解析运行时模型配置，深度思考调用使用独立的运行时参数副本。
	 * <p>
	 * 解析顺序：modelRef 为空走默认模型，否则别名 → 原始模型名；均未命中时返回内置兜底模型。 深度思考调用未命中时直接报错，不使用关闭思考的内置兜底模型。
	 * @param modelRef 模型引用
	 * @param modelType 模型类型
	 * @param thinkingEnabled 是否强制开启本次 Chat 调用的思考；false 保留模型配置
	 * @return 带厂商凭据的模型配置
	 */
	@Override
	public AiModelEntity resolveRuntimeModel(String modelRef, ModelTypeEnums modelType, Boolean thinkingEnabled) {
		AiModelEntity model;
		if (StrUtil.isBlank(modelRef)) {
			model = findDefaultModel(modelType);
		}
		else {
			model = findAliasModel(modelRef);
			if (Objects.isNull(model)) {
				model = findOriginalNameModel(modelRef, modelType);
			}
		}

		if (Boolean.TRUE.equals(thinkingEnabled) && ModelTypeEnums.CHAT == modelType) {
			if (Objects.isNull(model)) {
				throw new CheckedException("请先配置可用的 Chat 模型，深度思考助手不使用内置兜底模型");
			}
			model = forceChatThinking(model);
		}
		if (Objects.isNull(model)) {
			return buildFallbackModel(modelRef, modelType);
		}

		return mergeProviderCredential(model);
	}

	/**
	 * 在副本上按厂商协议开启思考，不修改模型管理中的配置。 支持 Ollama、Aliyun、Siliconflow、DeepSeek、Ark、ChatGLM 和
	 * Kimi； Kimi K3 / K3.1 Pro 使用 reasoning_effort=max，其他模型使用对应厂商的思考开关。
	 * @param configuredModel 已配置的 Chat 模型，非空 extData 必须为有效 JSON 对象
	 * @return 已开启思考的独立模型副本，Kimi 同时使用规定的 temperature 和 topP
	 * @throws CheckedException 模型不是 Chat 类型或厂商不在支持范围内
	 * @throws cn.hutool.json.JSONException extData 无法解析为 JSON 对象
	 */
	private AiModelEntity forceChatThinking(AiModelEntity configuredModel) {
		if (!isChatModel(configuredModel)) {
			throw new CheckedException("深度思考助手请选择 Chat 模型");
		}
		AiModelEntity model = BeanUtil.copyProperties(configuredModel, AiModelEntity.class);
		JSONObject ext = StrUtil.isBlank(model.getExtData()) ? new JSONObject() : JSONUtil.parseObj(model.getExtData());
		String provider = StrUtil.blankToDefault(model.getProvider(), StrUtil.EMPTY);
		switch (provider) {
			case "Ollama" -> ext.set("think", true);
			case "Aliyun", "Siliconflow" -> ext.set("enable_thinking", true);
			case "DeepSeek", "Ark", "ChatGLM", "Kimi" -> {
				if (StrUtil.equals(provider, "Kimi") && StrUtil.equalsAny(model.getModelName(), "kimi-k3",
						"kimi-k3.1-pro", "kimi-k3.1-pro-highspeed")) {
					ext.remove("think");
					ext.remove("enable_thinking");
					ext.remove("thinking");
					ext.set("reasoning_effort", "max");
				}
				else {
					if (StrUtil.equals(provider, "Kimi")) {
						ext.remove("reasoning_effort");
					}
					JSONObject thinking = ext.getJSONObject("thinking");
					if (Objects.isNull(thinking)) {
						thinking = new JSONObject();
					}
					ext.set("thinking", thinking.set("type", "enabled"));
				}
				if (StrUtil.equals(provider, "Kimi")) {
					model.setTemperature(1.0);
					model.setTopP(0.95);
				}
			}
			default -> throw new CheckedException("暂不支持该厂商的深度思考参数：" + provider + "，请更换模型");
		}
		model.setExtData(ext.toString());
		return model;
	}

	/**
	 * 解析支持视觉输入的聊天模型。
	 * <p>
	 * {@code modelRef} 为空时选择已开启视觉能力的默认聊天模型，没有默认项时回退到任意已启用的视觉聊天模型； 否则按平台别名、原始模型名解析，且必须是
	 * Chat 并开启 {@code extData.vision}。
	 * </p>
	 * @param modelRef 模型引用，为空则选择默认视觉聊天模型
	 * @return 带厂商凭据的聊天模型
	 * @throws CheckedException 未配置视觉聊天模型、指定模型不存在，或指定聊天模型未开启视觉能力
	 */
	@Override
	public AiModelEntity resolveRuntimeVisionModel(String modelRef) {
		AiModelEntity model;
		if (StrUtil.isBlank(modelRef)) {
			model = findDefaultVisionModel();
		}
		else {
			model = findAliasModel(modelRef);
			if (Objects.isNull(model)) {
				model = findOriginalNameModel(modelRef, ModelTypeEnums.CHAT);
			}
		}
		if (Objects.isNull(model)) {
			throw new CheckedException(StrUtil.isBlank(modelRef) ? "请先配置已开启视觉能力的聊天模型" : "聊天模型不存在");
		}
		if (!AiModelCapabilities.supportsVision(model)) {
			throw new CheckedException("聊天模型未开启视觉能力");
		}
		return mergeProviderCredential(model);
	}

	/**
	 * 解析语音运行时模型配置。
	 * <p>
	 * 语音模型共用 Voice 类型，默认模型需要按 extData.voiceType 区分：0 为语音合成，1 为语音识别。
	 * @param modelRef 模型引用
	 * @param voiceType 语音模型用途
	 * @return 带厂商凭据的模型配置
	 */
	@Override
	public AiModelEntity resolveRuntimeVoiceModel(String modelRef, VoiceTypeEnums voiceType) {
		AiModelEntity model;
		if (StrUtil.isBlank(modelRef)) {
			model = findDefaultVoiceModel(voiceType);
		}
		else {
			model = findAliasModel(modelRef);
			if (Objects.isNull(model)) {
				model = findOriginalNameModel(modelRef, ModelTypeEnums.VOICE);
			}
		}

		if (Objects.isNull(model)) {
			return null;
		}
		if (!isVoiceType(model, voiceType)) {
			log.warn("语音模型用途不匹配，忽略运行时模型: {}, expectedVoiceType={}", modelRef, voiceType);
			return null;
		}
		return mergeProviderCredential(model);
	}

	/**
	 * 按厂商原始模型名查询模型记录，指定类型时按类型过滤。
	 * @param modelRef 模型引用
	 * @param modelType 模型类型
	 * @return 模型记录，不存在或已停用返回 null
	 */
	private AiModelEntity findOriginalNameModel(String modelRef, ModelTypeEnums modelType) {
		AiModelEntity model = baseMapper.selectOne(Wrappers.<AiModelEntity>lambdaQuery()
			.eq(AiModelEntity::getModelName, modelRef)
			.eq(Objects.nonNull(modelType), AiModelEntity::getModelType,
					Objects.nonNull(modelType) ? modelType.getType() : null),
				false);
		if (Objects.nonNull(model) && YesNoEnum.NO.getCode().equals(model.getEnabled())) {
			log.warn("模型已停用，忽略运行时模型名: {}", modelRef);
			return null;
		}
		return model;
	}

	/**
	 * 按主键查询厂商记录，记录不存在或类型不是 Provider 时抛出异常。
	 * @param id 厂商记录ID
	 * @return 厂商记录
	 */
	private AiModelProviderEntity getProviderEntity(Long id) {
		if (Objects.isNull(id)) {
			throw new CheckedException("厂商不存在");
		}
		AiModelProviderEntity provider = aiModelProviderMapper.selectById(id);
		if (Objects.isNull(provider) || Arrays.equals(provider.getProviderCapabilities(), new String[] { "Agent" })) {
			throw new CheckedException("厂商不存在");
		}
		return provider;
	}

	/**
	 * 判断厂商 API Key 是否必填，本地化服务允许仅配置 Base URL。
	 * @param provider 厂商记录
	 * @return true 表示 API Key 必填
	 */
	private boolean isProviderApiKeyRequired(AiModelProviderEntity provider) {
		return Objects.isNull(provider) || !API_KEY_OPTIONAL_PROVIDERS.contains(StrUtil.trim(provider.getProvider()));
	}

	/**
	 * 校验厂商凭据：MinerU 走专用规则；Ark 语音密钥落在模型 extData 不强制厂商 Key；本地化厂商允许仅配 Base URL。
	 * @param provider 厂商记录
	 * @param model 模型记录
	 */
	private void validateProviderCredential(AiModelProviderEntity provider, AiModelEntity model) {
		if (isMineruModel(model)) {
			validateMineruProviderCredential(provider, model);
			return;
		}
		boolean apiKeyBlank = isProviderApiKeyRequired(provider) && !isArkVoiceModel(model)
				&& StrUtil.isBlank(provider.getApiKey());
		boolean baseUrlBlank = StrUtil.isBlank(provider.getBaseUrl());
		if (apiKeyBlank && baseUrlBlank) {
			throw new CheckedException("请先配置模型厂商 API Key 和 Base URL");
		}
		if (apiKeyBlank) {
			throw new CheckedException("请先配置模型厂商 API Key");
		}
		if (baseUrlBlank) {
			throw new CheckedException("请先配置模型厂商 Base URL");
		}
	}

	/**
	 * 判断厂商是否声明支持指定模型类型。
	 * @param provider 厂商记录
	 * @param modelType 模型类型
	 * @return true 表示允许展示或使用
	 */
	private boolean isProviderCapabilityEnabled(AiModelProviderEntity provider, String modelType) {
		if (Objects.isNull(provider) || StrUtil.isBlank(modelType)) {
			return false;
		}
		return Arrays.stream(Objects.requireNonNullElse(provider.getProviderCapabilities(), new String[0]))
			.filter(StrUtil::isNotBlank)
			.map(StrUtil::trim)
			.anyMatch(modelType::equals);
	}

	/**
	 * 校验厂商配置必填项与扩展参数格式。
	 * @param providerDTO 厂商配置
	 */
	private void validateProvider(AiModelProviderDTO providerDTO) {
		if (Objects.isNull(providerDTO) || StrUtil.isBlank(providerDTO.getProvider())) {
			throw new CheckedException("厂商不能为空");
		}
		if (StrUtil.isBlank(providerDTO.getName())) {
			throw new CheckedException("厂商名称不能为空");
		}
		String[] providerCapabilities = Arrays
			.stream(Objects.requireNonNullElse(providerDTO.getProviderCapabilities(), new String[0]))
			.filter(StrUtil::isNotBlank)
			.map(StrUtil::trim)
			.distinct()
			.toArray(String[]::new);
		if (Arrays.asList(providerCapabilities).contains("Agent")) {
			throw new CheckedException("Agent 专用配置已下线，请使用 OpenAI 兼容聊天模型");
		}
		if (providerCapabilities.length == 0) {
			throw new CheckedException("厂商支持能力不能为空");
		}

		providerDTO.setProviderCapabilities(providerCapabilities);
		if (Objects.isNull(providerDTO.getProviderSort())) {
			providerDTO.setProviderSort(0);
		}
		if (StrUtil.isNotBlank(providerDTO.getExtData()) && !JSONUtil.isTypeJSON(providerDTO.getExtData())) {
			throw new CheckedException("扩展参数必须是合法 JSON");
		}
	}

	/**
	 * 校验模型必填项、别名唯一性与扩展参数格式，平台别名为空时按 provider:modelName 自动生成。
	 * @param model 模型记录
	 */
	private void validateModel(AiModelEntity model) {
		if (Objects.isNull(model) || StrUtil.isBlank(model.getModelType())) {
			throw new CheckedException("模型类型不能为空");
		}
		if (!MODEL_TYPES.contains(model.getModelType())) {
			throw new CheckedException("模型类型不支持");
		}
		if (StrUtil.isBlank(model.getModelName())) {
			throw new CheckedException("模型名称不能为空");
		}
		model.setModelName(StrUtil.trim(model.getModelName()));
		if (model.getModelName().length() > 100) {
			throw new CheckedException("模型名称最多100个字符");
		}
		if (StrUtil.isBlank(model.getProvider())) {
			throw new CheckedException("厂商不能为空");
		}
		if (StrUtil.isBlank(model.getEnabled())) {
			model.setEnabled(YesNoEnum.YES.getCode());
		}
		if (StrUtil.isBlank(model.getDefaultModel()) || YesNoEnum.NO.getCode().equals(model.getEnabled())) {
			model.setDefaultModel(YesNoEnum.NO.getCode());
		}
		if (PIGWORK_CONVERSATION_MODEL_TYPES.contains(model.getModelType())
				&& Objects.isNull(model.getResponseLimit())) {
			model.setResponseLimit(DEFAULT_RESPONSE_LIMIT);
		}

		// 平台别名全局唯一，避免运行时按别名解析时命中不确定记录
		String alias = StrUtil.blankToDefault(StrUtil.trim(model.getName()),
				model.getProvider() + StrUtil.COLON + model.getModelName());
		if (alias.length() > 100) {
			throw new CheckedException("模型别名最多100个字符");
		}
		model.setName(alias);
		if (existsName(alias, model.getId())) {
			throw new CheckedException("模型别名已存在");
		}

		if (ModelTypeEnums.IMAGE.getType().equals(model.getModelType())) {
			long modelNameCount = baseMapper.selectCount(Wrappers.<AiModelEntity>lambdaQuery()
				.eq(AiModelEntity::getModelName, model.getModelName())
				.eq(AiModelEntity::getModelType, ModelTypeEnums.IMAGE.getType())
				.ne(Objects.nonNull(model.getId()), AiModelEntity::getId, model.getId()));
			if (modelNameCount > 0) {
				throw new CheckedException("图片生成模型名称已存在");
			}
		}

		if (StrUtil.isNotBlank(model.getExtData()) && !JSONUtil.isTypeJSON(model.getExtData())) {
			throw new CheckedException("扩展参数必须是合法 JSON");
		}
		boolean decision = ModelTypeEnums.DECISION.getType().equals(model.getModelType());
		if (DecisionModelOptions.PROVIDER.equals(model.getProvider()) && !decision) {
			throw new CheckedException("TypeSafe 厂商仅支持决策模型");
		}
		if (decision && !DecisionModelOptions.supportsProvider(model.getProvider())) {
			throw new CheckedException("决策模型请选择 TypeSafe、阿里百炼、硅基流动或 Ollama 厂商");
		}
		if (decision) {
			try {
				DecisionModelOptions options = DecisionModelOptions.parse(model.getExtData());
				if (options.scenes().contains(DecisionModelOptions.SECURITY)
						&& !DecisionModelOptions.PROVIDER.equals(model.getProvider())) {
					throw new IllegalArgumentException("安全分析场景仅支持 TypeSafe 厂商");
				}
			}
			catch (RuntimeException exception) {
				throw new CheckedException("决策参数无效：" + exception.getMessage(), exception);
			}
		}
		validateVisionCapability(model);
		if (ModelTypeEnums.IMAGE.getType().equals(model.getModelType()) && ARK_PROVIDER.equals(model.getProvider())
				&& SeedreamImageProfile.fromExtData(model.getExtData()).isEmpty()) {
			throw new CheckedException("火山方舟图片模型必须选择 PigWork 已适配的 Seedream 档案");
		}
		validateArkVoiceApiKey(model);
	}

	/**
	 * 校验视觉能力只能以布尔值配置在聊天模型上。
	 * @param model 模型配置
	 */
	private void validateVisionCapability(AiModelEntity model) {
		if (StrUtil.isBlank(model.getExtData())) {
			return;
		}
		JSONObject extData = JSONUtil.parseObj(model.getExtData());
		if (!extData.containsKey(AiModelCapabilities.VISION)) {
			return;
		}
		if (!(extData.get(AiModelCapabilities.VISION) instanceof Boolean)) {
			throw new CheckedException("视觉能力必须为布尔值");
		}
		if (!ModelTypeEnums.CHAT.getType().equals(model.getModelType())) {
			throw new CheckedException("仅聊天模型支持视觉能力");
		}
	}

	/**
	 * 校验启用状态下的 Ark 语音模型 extData.apiKey 必填且非掩码值。
	 * @param model 模型记录
	 */
	private void validateArkVoiceApiKey(AiModelEntity model) {
		if (!isArkVoiceModel(model) || YesNoEnum.NO.getCode().equals(model.getEnabled())) {
			return;
		}
		String apiKey = StrUtil.trim(parseModelExtData(model).getStr(EXT_KEY_API_KEY));
		if (StrUtil.isBlank(apiKey) || isMaskedValue(apiKey)) {
			throw new CheckedException("请填写模型 API Key");
		}
	}

	/**
	 * 判断是否为 MinerU 模型。
	 */
	private boolean isMineruModel(AiModelEntity model) {
		return Objects.nonNull(model) && StrUtil.equals(model.getProvider(), ModelSupportEnums.MINERU.getProvider())
				&& StrUtil.equals(model.getModelName(), ModelSupportEnums.MINERU.getCode());
	}

	/**
	 * 按 MinerU 运行模式校验厂商凭据：cloud 模式需 API Key，local 模式需 Base URL，agent 模式无需额外凭据。
	 * @param provider 厂商记录
	 * @param model 模型记录
	 */
	private void validateMineruProviderCredential(AiModelProviderEntity provider, AiModelEntity model) {
		if (YesNoEnum.NO.getCode().equals(model.getEnabled())) {
			return;
		}
		String mode = resolveMineruMode(model);
		if (StrUtil.isBlank(mode)) {
			throw new CheckedException("MinerU 模式无效");
		}
		if (MineruRuntimeConfig.MODE_CLOUD.equals(mode) && StrUtil.isBlank(provider.getApiKey())) {
			throw new CheckedException("请先配置 MinerU Cloud API Key");
		}
		if (MineruRuntimeConfig.MODE_LOCAL.equals(mode) && StrUtil.isBlank(provider.getBaseUrl())) {
			throw new CheckedException("请先配置 MinerU Local Base URL");
		}
	}

	/**
	 * 判断是否为 Ark（豆包 TTS）语音模型，其 API Key 单独存于模型 extData。
	 */
	private boolean isArkVoiceModel(AiModelEntity model) {
		return isVoiceModel(model)
				&& StrUtil.equalsIgnoreCase(model.getProvider(), ModelSupportEnums.ARK_DOUBAO_TTS_2_0.getProvider());
	}

	/**
	 * 解析模型 extData 为 JSONObject，空值或非法 JSON 返回空对象。
	 * @param model 模型记录
	 * @return 扩展参数对象
	 */
	private JSONObject parseModelExtData(AiModelEntity model) {
		if (Objects.isNull(model) || StrUtil.isBlank(model.getExtData()) || !JSONUtil.isTypeJSON(model.getExtData())) {
			return new JSONObject();
		}
		return JSONUtil.parseObj(model.getExtData());
	}

	/**
	 * 解析 MinerU 运行模式：取 extData.mode，缺省回退 agent，非 agent/cloud/local 时返回空串表示非法。
	 * @param model 模型记录
	 * @return 规范化后的模式，非法返回空串
	 */
	private String resolveMineruMode(AiModelEntity model) {
		JSONObject ext = parseModelExtData(model);
		String mode = StrUtil.trim(ext.getStr(EXT_KEY_MINERU_MODE));
		if (StrUtil.isBlank(mode)) {
			return MineruRuntimeConfig.MODE_AGENT;
		}
		mode = mode.toLowerCase(Locale.ROOT);
		return switch (mode) {
			case MineruRuntimeConfig.MODE_AGENT, MineruRuntimeConfig.MODE_CLOUD, MineruRuntimeConfig.MODE_LOCAL -> mode;
			default -> StrUtil.EMPTY;
		};
	}

	/**
	 * 判断字符串是否为脱敏后的掩码值（含 *）。
	 */
	private boolean isMaskedValue(String value) {
		return StrUtil.isNotBlank(value) && StrUtil.contains(value, "*");
	}

	/**
	 * 更新 Ark 语音模型时，前端回显的掩码 API Key 不应覆盖库中原值，命中掩码则用旧值回填；旧值缺失或仍是掩码则抛异常。
	 * @param model 待保存的模型记录
	 * @param oldModel 库中原模型记录
	 */
	private void mergeMaskedArkVoiceApiKey(AiModelEntity model, AiModelEntity oldModel) {
		if (!isArkVoiceModel(model)) {
			return;
		}
		JSONObject ext = parseModelExtData(model);
		if (!ext.containsKey(EXT_KEY_API_KEY)) {
			return;
		}
		String apiKey = StrUtil.trim(ext.getStr(EXT_KEY_API_KEY));
		if (!isMaskedValue(apiKey)) {
			return;
		}

		String oldApiKey = StrUtil.trim(parseModelExtData(oldModel).getStr(EXT_KEY_API_KEY));
		if (StrUtil.isBlank(oldApiKey) || isMaskedValue(oldApiKey)) {
			throw new CheckedException("模型 API Key 无效，请重新填写");
		}
		ext.set(EXT_KEY_API_KEY, oldApiKey);
		model.setExtData(ext.toString());
	}

	/**
	 * 对 Ark 语音模型 extData 中的 API Key 做脱敏，供前端展示。
	 * @param model 模型记录（原地修改 extData）
	 */
	private void maskModelExtData(AiModelEntity model) {
		if (!isArkVoiceModel(model)) {
			return;
		}
		JSONObject ext = parseModelExtData(model);
		String apiKey = StrUtil.trim(ext.getStr(EXT_KEY_API_KEY));
		if (StrUtil.isBlank(apiKey)) {
			return;
		}
		ext.set(EXT_KEY_API_KEY, DesensitizedUtils.key(apiKey));
		model.setExtData(ext.toString());
	}

	/**
	 * 由模型目录配置构建模型记录，凭据字段置空统一走厂商记录。
	 * @param provider 所属厂商记录
	 * @param catalogDTO 模型目录配置
	 * @return 模型记录
	 */
	private AiModelEntity buildModelEntity(AiModelProviderEntity provider, AiModelCatalogDTO catalogDTO) {
		if (Objects.isNull(catalogDTO)) {
			throw new CheckedException("模型配置不能为空");
		}
		AiModelEntity model = new AiModelEntity();
		BeanUtil.copyProperties(catalogDTO, model);
		model.setProviderId(provider.getId());
		model.setProvider(provider.getProvider());
		model.setName(
				StrUtil.blankToDefault(model.getName(), provider.getProvider() + StrUtil.COLON + model.getModelName()));
		model.setDefaultModel(StrUtil.blankToDefault(model.getDefaultModel(), YesNoEnum.NO.getCode()));
		model.setEnabled(StrUtil.blankToDefault(model.getEnabled(), YesNoEnum.YES.getCode()));
		return model;
	}

	/**
	 * 查询已开启视觉能力的默认聊天模型。
	 * <p>
	 * 优先取 {@code default_model=1} 且 {@code extData.vision=true} 的 Chat
	 * 模型，否则回退到任意已启用的视觉聊天模型。
	 * </p>
	 * @return 视觉聊天模型，不存在返回 null
	 */
	private AiModelEntity findDefaultVisionModel() {
		List<AiModelEntity> models = baseMapper.selectList(Wrappers.<AiModelEntity>lambdaQuery()
			.eq(AiModelEntity::getEnabled, YesNoEnum.YES.getCode())
			.eq(AiModelEntity::getModelType, ModelTypeEnums.CHAT.getType())
			.orderByDesc(AiModelEntity::getDefaultModel, AiModelEntity::getCreateTime));
		return models.stream().filter(AiModelCapabilities::supportsVision).findFirst().orElse(null);
	}

	/**
	 * 查询指定类型的默认模型。
	 * <p>
	 * Chat 类型共用一个默认；历史多默认记录按创建时间倒序确定性选择。
	 * @param modelType 模型类型
	 * @return 默认模型，不存在返回 null
	 */
	private AiModelEntity findDefaultModel(ModelTypeEnums modelType) {
		if (ModelTypeEnums.CHAT == modelType) {
			List<AiModelEntity> defaults = baseMapper.selectList(Wrappers.<AiModelEntity>lambdaQuery()
				.eq(AiModelEntity::getEnabled, YesNoEnum.YES.getCode())
				.eq(AiModelEntity::getModelType, modelType.getType())
				.eq(AiModelEntity::getDefaultModel, YesNoEnum.YES.getCode())
				.orderByDesc(AiModelEntity::getCreateTime));
			if (defaults.isEmpty()) {
				return null;
			}
			return defaults.get(0);
		}
		if (ModelTypeEnums.EMBEDDING == modelType) {
			return findDefaultEmbeddingModel(false);
		}
		return baseMapper.selectOne(Wrappers.<AiModelEntity>lambdaQuery()
			.eq(AiModelEntity::getEnabled, YesNoEnum.YES.getCode())
			.eq(Objects.nonNull(modelType), AiModelEntity::getModelType,
					Objects.nonNull(modelType) ? modelType.getType() : null)
			.eq(AiModelEntity::getDefaultModel, YesNoEnum.YES.getCode()), false);
	}

	/**
	 * 按多模态分组查询默认向量模型，普通向量与多模态向量分别维护默认值。
	 * @param multimodal 是否查询多模态向量默认模型
	 * @return 默认向量模型，不存在返回 null
	 */
	private AiModelEntity findDefaultEmbeddingModel(boolean multimodal) {
		List<AiModelEntity> defaults = baseMapper.selectList(Wrappers.<AiModelEntity>lambdaQuery()
			.eq(AiModelEntity::getEnabled, YesNoEnum.YES.getCode())
			.eq(AiModelEntity::getModelType, ModelTypeEnums.EMBEDDING.getType())
			.eq(AiModelEntity::getDefaultModel, YesNoEnum.YES.getCode())
			.orderByDesc(AiModelEntity::getCreateTime));
		return defaults.stream().filter(model -> multimodal == isEmbeddingMultimodal(model)).findFirst().orElse(null);
	}

	/**
	 * 查询默认多模态向量模型并合并厂商凭据。
	 * @return 带厂商凭据的多模态向量模型，不存在返回 null
	 */
	@Override
	public AiModelEntity getDefaultMultimodalEmbeddingModel() {
		AiModelEntity model = findDefaultEmbeddingModel(true);
		return Objects.nonNull(model) ? mergeProviderCredential(model) : null;
	}

	/**
	 * 按平台别名查询模型记录。
	 * @param modelRef 平台别名
	 * @return 模型记录，不存在返回 null
	 */
	private AiModelEntity findAliasModel(String modelRef) {
		AiModelEntity model = baseMapper
			.selectOne(Wrappers.<AiModelEntity>lambdaQuery().eq(AiModelEntity::getName, modelRef), false);
		if (Objects.nonNull(model) && YesNoEnum.NO.getCode().equals(model.getEnabled())) {
			log.warn("模型已停用，忽略运行时模型别名: {}", modelRef);
			return null;
		}
		return model;
	}

	/**
	 * 按语音用途查询默认 Voice 模型。
	 * @param voiceType 语音模型用途
	 * @return 默认语音模型，不存在返回 null
	 */
	private AiModelEntity findDefaultVoiceModel(VoiceTypeEnums voiceType) {
		if (Objects.isNull(voiceType)) {
			return null;
		}
		List<AiModelEntity> defaults = baseMapper.selectList(Wrappers.<AiModelEntity>lambdaQuery()
			.eq(AiModelEntity::getEnabled, YesNoEnum.YES.getCode())
			.eq(AiModelEntity::getModelType, ModelTypeEnums.VOICE.getType())
			.eq(AiModelEntity::getDefaultModel, YesNoEnum.YES.getCode())
			.orderByDesc(AiModelEntity::getCreateTime));
		return defaults.stream().filter(model -> isVoiceType(model, voiceType)).findFirst().orElse(null);
	}

	/**
	 * 判断语音模型用途是否与期望一致。
	 * @param model 模型记录
	 * @param voiceType 期望的语音用途
	 * @return true 表示匹配
	 */
	private boolean isVoiceType(AiModelEntity model, VoiceTypeEnums voiceType) {
		return Objects.nonNull(voiceType) && isVoiceModel(model) && getVoiceType(model) == voiceType.getType();
	}

	/**
	 * 查询 MinerU 模型所属厂商：优先按 providerId，缺失时按厂商编码兜底。
	 * @param model MinerU 模型记录
	 * @return MinerU 厂商记录，不存在返回 null
	 */
	private AiModelProviderEntity findMineruProvider(AiModelEntity model) {
		AiModelProviderEntity provider = null;
		if (Objects.nonNull(model.getProviderId())) {
			provider = aiModelProviderMapper.selectById(model.getProviderId());
		}
		if (Objects.isNull(provider)) {
			provider = aiModelProviderMapper.selectOne(Wrappers.<AiModelProviderEntity>lambdaQuery()
				.eq(AiModelProviderEntity::getProvider, ModelSupportEnums.MINERU.getProvider()), false);
		}
		return provider;
	}

	/**
	 * 把所属厂商记录的凭据合并到模型记录上；模型自带完整凭据时直接返回，找不到可用凭据时抛出异常。
	 * @param model 模型记录
	 * @return 带厂商凭据的模型记录
	 */
	private AiModelEntity mergeProviderCredential(AiModelEntity model) {
		AiModelProviderEntity provider = null;
		if (Objects.nonNull(model.getProviderId())) {
			provider = aiModelProviderMapper.selectById(model.getProviderId());
		}
		if (Objects.isNull(provider) && StrUtil.isNotBlank(model.getProvider())) {
			provider = aiModelProviderMapper.selectOne(Wrappers.<AiModelProviderEntity>lambdaQuery()
				.eq(AiModelProviderEntity::getProvider, model.getProvider()), false);
		}
		if (Objects.isNull(provider)) {
			if (StrUtil.isNotBlank(model.getApiKey()) && StrUtil.isNotBlank(model.getBaseUrl())) {
				return model;
			}
			throw new CheckedException("请先配置模型厂商凭据");
		}

		model.setApiKey(provider.getApiKey());
		model.setBaseUrl(provider.getBaseUrl());
		return model;
	}

	/**
	 * 模型未配置时构建系统内置兜底模型，仅支持 CHAT、EMBEDDING 类型。
	 * @param modelRef 原始模型引用，用于日志提示
	 * @param modelType 模型类型
	 * @return 内置兜底模型，不支持的类型返回 null
	 */
	private AiModelEntity buildFallbackModel(String modelRef, ModelTypeEnums modelType) {
		if (Objects.isNull(modelType)) {
			return null;
		}

		if (StrUtil.equalsAnyIgnoreCase(modelType.getType(), ModelTypeEnums.CHAT.getType())) {
			log.error("模型不存在:{}，请先在模型配置中添加，默认使用系统内置模型", modelRef);
			DefaultModelProperties modelProperties = aiKnowledgeProperties.getDefaultModel();
			String defaultModelName = modelProperties.getModel().getCode();
			AiModelEntity defaultModel = new AiModelEntity();
			defaultModel.setName(defaultModelName);
			defaultModel.setApiKey(modelProperties.getApiKey());
			defaultModel.setBaseUrl(modelProperties.getBaseUrl());
			defaultModel.setModelName(defaultModelName);
			defaultModel.setModelType(modelType.getType());
			// 关闭思考
			defaultModel.setExtData("{\"json\":true,\"thinking\":{\"type\":\"disabled\"}}");
			return defaultModel;
		}

		if (StrUtil.equalsAnyIgnoreCase(modelType.getType(), ModelTypeEnums.EMBEDDING.getType())) {
			log.error("模型不存在:{}，请先在模型配置中添加，默认使用系统内置模型", modelRef);
			DefaultModelProperties modelProperties = aiKnowledgeProperties.getDefaultModel();
			AiModelEntity defaultModel = new AiModelEntity();
			defaultModel.setName(modelProperties.getEmbedModel().getCode());
			defaultModel.setApiKey(modelProperties.getEmbedApiKey());
			defaultModel.setBaseUrl(modelProperties.getEmbedBaseUrl());
			defaultModel.setModelName(modelProperties.getEmbedModel().getCode());
			defaultModel.setModelType(modelType.getType());
			defaultModel.setDimensions(modelProperties.getDimensions());
			return defaultModel;
		}

		return null;
	}

}
