package com.shiwensoft.frame.aigc.support.handler.parse;

import cn.hutool.cache.CacheUtil;
import cn.hutool.cache.impl.TimedCache;
import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.constant.ModelSupportEnums;
import com.shiwensoft.frame.aigc.constant.ModelTypeEnums;
import com.shiwensoft.frame.aigc.entity.AiDatasetEntity;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import com.shiwensoft.frame.aigc.service.AiModelService;
import com.shiwensoft.frame.aigc.support.util.AiModelCapabilities;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * 知识库解析模型解析器
 *
 * @author frame
 * @date 2026/7/8
 */
@Component
@RequiredArgsConstructor
public class AiDatasetParseModelResolver {

	private static final String ERROR_EMPTY = "请先配置视觉模型或专用解析模型";

	private static final String ERROR_INVALID = "解析模型不存在或未启用";

	private static final Set<String> SUPPORTED_PARSE_MODEL_CODES = Set.of(ModelSupportEnums.MINERU.getCode(),
			ModelSupportEnums.PPOCR.getCode(), ModelSupportEnums.DOCLING.getCode(), ModelSupportEnums.KNOWHERE.getCode());

	private static final long CACHE_TTL_MILLIS = 10_000L;

	// ponytail: 10s 本地缓存，覆盖单次解析分发中多个 handler 的重复查询；模型配置变更最多延迟 10s 生效
	private final TimedCache<String, Optional<AiModelEntity>> modelCache = CacheUtil.newTimedCache(CACHE_TTL_MILLIS);

	private final AiModelService aiModelService;

	/**
	 * 解析知识库选择的已启用模型。
	 * @param dataset 知识库配置
	 * @return 已启用模型，不存在返回 null
	 */
	public AiModelEntity resolveEnabledModel(AiDatasetEntity dataset) {
		if (Objects.isNull(dataset) || StrUtil.isBlank(dataset.getParseModelType())
				|| StrUtil.isBlank(dataset.getParseModel())) {
			return null;
		}

		String cacheKey = StrUtil.join(StrUtil.COLON, Objects.toString(TenantContextHolder.getTenantId(), StrUtil.EMPTY),
				dataset.getParseModelType(), dataset.getParseModel());
		Optional<AiModelEntity> cached = modelCache.get(cacheKey, false);
		if (Objects.isNull(cached)) {
			List<AiModelEntity> models = aiModelService
				.listEnabledModels(new String[] { dataset.getParseModelType() });
			cached = models.stream()
				.filter(model -> StrUtil.equals(model.getName(), dataset.getParseModel()))
				.findFirst();
			modelCache.put(cacheKey, cached);
		}
		return cached.orElse(null);
	}

	/**
	 * 校验知识库解析模型配置。
	 * @param dataset 知识库配置
	 * @return 空字符串表示通过，否则返回错误文案
	 */
	public String validate(AiDatasetEntity dataset) {
		if (Objects.isNull(dataset) || StrUtil.isBlank(dataset.getParseModelType())
				|| StrUtil.isBlank(dataset.getParseModel())) {
			return ERROR_EMPTY;
		}
		if (!StrUtil.equalsAny(dataset.getParseModelType(), ModelTypeEnums.CHAT.getType(),
				ModelTypeEnums.PARSE.getType())) {
			return ERROR_INVALID;
		}

		AiModelEntity model = resolveEnabledModel(dataset);
		if (Objects.isNull(model)) {
			return ERROR_INVALID;
		}
		if (StrUtil.equals(dataset.getParseModelType(), ModelTypeEnums.PARSE.getType())
				&& !SUPPORTED_PARSE_MODEL_CODES.contains(model.getModelName())) {
			return ERROR_INVALID;
		}
		if (StrUtil.equals(dataset.getParseModelType(), ModelTypeEnums.CHAT.getType())
				&& !AiModelCapabilities.supportsVision(model)) {
			return ERROR_INVALID;
		}
		return StrUtil.EMPTY;
	}

	/**
	 * 判断知识库是否选择了可用视觉模型。
	 * @param dataset 知识库配置
	 * @return true 表示已选择可用视觉模型
	 */
	public boolean isVisionModel(AiDatasetEntity dataset) {
		if (!StrUtil.equals(dataset.getParseModelType(), ModelTypeEnums.CHAT.getType())) {
			return false;
		}
		return AiModelCapabilities.supportsVision(resolveEnabledModel(dataset));
	}

	/**
	 * 判断知识库是否选择了指定专用解析模型。
	 * @param dataset 知识库配置
	 * @param parserModel 专用解析模型
	 * @return true 表示匹配
	 */
	public boolean matchesParser(AiDatasetEntity dataset, ModelSupportEnums parserModel) {
		if (!StrUtil.equals(dataset.getParseModelType(), ModelTypeEnums.PARSE.getType())) {
			return false;
		}

		AiModelEntity model = resolveEnabledModel(dataset);
		return Objects.nonNull(model) && StrUtil.equals(model.getModelName(), parserModel.getCode());
	}

}
