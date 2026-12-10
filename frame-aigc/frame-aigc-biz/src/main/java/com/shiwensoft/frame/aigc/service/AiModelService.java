package com.shiwensoft.frame.aigc.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.shiwensoft.frame.aigc.constant.ModelTypeEnums;
import com.shiwensoft.frame.aigc.constant.VoiceTypeEnums;
import com.shiwensoft.frame.aigc.dto.AiModelCatalogDTO;
import com.shiwensoft.frame.aigc.dto.AiModelProviderCheckDTO;
import com.shiwensoft.frame.aigc.dto.AiModelProviderDTO;
import com.shiwensoft.frame.aigc.dto.AiModelProviderSortDTO;
import com.shiwensoft.frame.aigc.dto.AiModelRuntimeCatalogDTO;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;

import java.util.ArrayList;
import java.util.List;

/**
 * AI模型管理服务接口
 * <p>
 * 统一管理系统中的AI模型配置，包括模型的注册、更新、删除 和同步等操作，支持多厂商、多模型的管理。
 *
 * @author frame
 * @date 2024/06/01
 */
public interface AiModelService extends IService<AiModelEntity> {

	/**
	 * 读取当前租户已启用的默认决策模型，并合并厂商凭据，不使用内置模型兜底。
	 * @return 有效配置；未配置、厂商不支持或必填参数不完整时为 null
	 */
	AiModelEntity resolveDefaultDecisionModel();

	/**
	 * 根据模型名称获取模型配置
	 * <p>
	 * 用于获取工具服务（如 Mineru、PPOcr 等）的配置信息
	 * @param modelName 模型名称
	 * @return 模型配置实体，如果不存在则返回 null
	 */
	AiModelEntity getByModelName(String modelName);

	/**
	 * 判断平台别名是否已被占用，跨租户判断
	 * <p>
	 * 平台别名是运行时模型缓存与 OpenAI 兼容接口的调用键，必须全局唯一。
	 * @param name 平台别名
	 * @param excludeId 需排除的模型ID，编辑时传当前模型ID，新增时为 null
	 * @return 任一租户已存在同名别名时返回 true
	 */
	boolean existsName(String name, Long excludeId);

	/**
	 * MinerU 运行时配置。
	 *
	 * @param enabled 是否启用 MinerU 解析
	 * @param mode 解析模式：agent、cloud、local
	 * @param apiKey Cloud Token
	 * @param baseUrl Local 私有化服务地址
	 */
	record MineruRuntimeConfig(boolean enabled, String mode, String apiKey, String baseUrl) {

		/**
		 * Agent 轻量解析模式
		 */
		public static final String MODE_AGENT = "agent";

		/**
		 * Cloud 精准解析模式
		 */
		public static final String MODE_CLOUD = "cloud";

		/**
		 * Local 私有化部署模式
		 */
		public static final String MODE_LOCAL = "local";

		public static MineruRuntimeConfig disabled() {
			return new MineruRuntimeConfig(false, "", "", "");
		}

		public boolean isAgent() {
			return enabled && MODE_AGENT.equals(mode);
		}

		public boolean isCloud() {
			return enabled && MODE_CLOUD.equals(mode);
		}

		public boolean isLocal() {
			return enabled && MODE_LOCAL.equals(mode);
		}

	}

	/**
	 * 解析 MinerU 运行时配置。仅真实 ai_model 记录启用时返回有效配置，不走厂商兜底。
	 * @return MinerU 运行时配置
	 */
	MineruRuntimeConfig resolveMineruRuntimeConfig();

	/**
	 * 是否存在会在解析内容中保留图片或链接的启用解析模型。
	 * @return true 表示 RAG 回答需要原样保留已知信息中的图片和链接
	 */
	boolean isReferencePreservingParserEnabled();

	/**
	 * 更新AI模型配置
	 * <p>
	 * 更新已注册模型的配置信息，包括API密钥、端点地址、 参数设置等，更新后立即生效。
	 * @param aiModel AI模型实体，包含更新的配置信息
	 * @return 操作结果，包含成功状态和消息
	 */
	R updateModel(AiModelEntity aiModel);

	/**
	 * 批量删除AI模型
	 * <p>
	 * 根据模型ID列表批量删除模型配置，删除前会检查 模型是否正在使用，避免影响业务。
	 * @param list 待删除的模型ID列表
	 * @return 操作结果，包含成功状态和删除数量
	 */
	R removeModel(ArrayList<Long> list);

	/**
	 * 保存新的AI模型
	 * <p>
	 * 注册新的AI模型到系统中，包括模型基本信息、 认证配置、能力参数等。
	 * @param aiModel AI模型实体，包含完整的模型配置
	 * @return 操作结果，包含保存的模型信息
	 */
	R saveModel(AiModelEntity aiModel);

	/**
	 * 同步AI模型列表
	 * <p>
	 * 从各AI服务提供商同步最新的模型列表， 更新模型能力、价格、限制等信息。
	 * @return 同步结果，包含更新的模型数量和状态
	 */
	R syncModel();

	/**
	 * 查询已启用且厂商能力允许的模型列表。
	 * @param modelType 模型类型数组
	 * @return 模型列表
	 */
	List<AiModelEntity> listEnabledModels(String[] modelType);

	/**
	 * 生成 PigWork 桌面端使用的企业模型运行时目录，不包含凭据和真实服务地址。
	 * @return 当前租户的对话、推理和图片生成模型目录
	 */
	AiModelRuntimeCatalogDTO getRuntimeCatalog();

	/**
	 * 解析支持视觉输入的聊天模型。
	 * <p>
	 * {@code modelRef} 为空时优先选择已开启视觉能力的默认聊天模型，没有默认项时回退到任意已启用的视觉聊天模型。
	 * </p>
	 * @param modelRef 模型引用（平台别名或原始模型名），为空则选择默认视觉聊天模型
	 * @return 带厂商凭据的聊天模型
	 * @throws com.shiwensoft.frame.common.core.exception.CheckedException
	 * 未配置视觉聊天模型、指定模型不存在，或指定聊天模型未开启视觉能力
	 */
	AiModelEntity resolveRuntimeVisionModel(String modelRef);

	/**
	 * 生成用于前端展示的模型配置，敏感扩展字段会被脱敏。
	 * @param model 模型配置
	 * @return 脱敏后的模型配置
	 */
	AiModelEntity maskModelForView(AiModelEntity model);

	/**
	 * 批量生成用于前端展示的模型配置，敏感扩展字段会被脱敏。
	 * @param models 模型配置列表
	 * @return 脱敏后的模型配置列表
	 */
	List<AiModelEntity> maskModelsForView(List<AiModelEntity> models);

	/**
	 * 查询默认多模态向量模型。
	 * @return 默认多模态向量模型，不存在返回 null
	 */
	AiModelEntity getDefaultMultimodalEmbeddingModel();

	/**
	 * 获取Ollama模型列表
	 * <p>
	 * 从指定的Ollama服务器获取可用的模型列表， 通过调用Ollama API的 /api/tags 端点获取动态模型信息。
	 * @param baseUrl Ollama服务器的基础URL地址
	 * @return 操作结果，包含模型列表(格式化为前端需要的SimpleModel格式)
	 */
	R getOllamaModels(String baseUrl);

	/**
	 * 查询厂商列表。
	 * @return 厂商列表
	 */
	R listProviders();

	/**
	 * 查询厂商详情。
	 * @param id 厂商记录ID
	 * @return 厂商详情
	 */
	R getProvider(Long id);

	/**
	 * 删除自定义厂商，内置厂商及仍有模型配置的厂商不可删除。
	 * @param id 厂商记录ID
	 * @return 操作结果
	 */
	R removeProvider(Long id);

	/**
	 * 新增厂商配置。
	 * @param providerDTO 厂商配置
	 * @return 操作结果
	 */
	R saveProvider(AiModelProviderDTO providerDTO);

	/**
	 * 更新厂商配置。
	 * @param id 厂商记录ID
	 * @param providerDTO 厂商配置
	 * @return 操作结果
	 */
	R updateProvider(Long id, AiModelProviderDTO providerDTO);

	/**
	 * 更新厂商排序。
	 * @param sortDTO 厂商排序信息
	 * @return 操作结果
	 */
	R sortProviders(AiModelProviderSortDTO sortDTO);

	/**
	 * 检测厂商配置。
	 * @param id 厂商记录ID
	 * @param checkDTO 检测参数
	 * @return 操作结果
	 */
	R checkProvider(Long id, AiModelProviderCheckDTO checkDTO);

	/**
	 * 查询厂商模型覆盖列表。
	 * @param providerId 厂商记录ID
	 * @return 模型覆盖列表
	 */
	R listProviderModels(Long providerId);

	/**
	 * 新增厂商模型覆盖。
	 * @param providerId 厂商记录ID
	 * @param catalogDTO 模型目录配置
	 * @return 操作结果
	 */
	R saveProviderModel(Long providerId, AiModelCatalogDTO catalogDTO);

	/**
	 * 更新厂商模型覆盖。
	 * @param id 模型记录ID
	 * @param catalogDTO 模型目录配置
	 * @return 操作结果
	 */
	R updateProviderModel(Long id, AiModelCatalogDTO catalogDTO);

	/**
	 * 解析运行时模型配置。
	 * @param modelRef 模型引用
	 * @param modelType 模型类型
	 * @return 带厂商凭据的模型配置
	 */
	AiModelEntity resolveRuntimeModel(String modelRef, ModelTypeEnums modelType);

	/**
	 * 解析运行时模型配置。
	 * @param modelRef 模型引用
	 * @param modelType 模型类型
	 * @param thinkingEnabled 是否强制开启本次 Chat 调用的思考；false 保留模型配置
	 * @return 带厂商凭据的模型配置
	 */
	AiModelEntity resolveRuntimeModel(String modelRef, ModelTypeEnums modelType, Boolean thinkingEnabled);

	/**
	 * 解析语音运行时模型配置。
	 * @param modelRef 模型引用
	 * @param voiceType 语音模型用途
	 * @return 带厂商凭据的模型配置
	 */
	AiModelEntity resolveRuntimeVoiceModel(String modelRef, VoiceTypeEnums voiceType);

}
