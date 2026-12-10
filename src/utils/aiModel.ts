import { i18n } from '/@/i18n';
const t = (key: string, params?: Record<string, unknown>) => i18n.global.t(key, params ?? {});
import { baseURL } from '/@/utils/globalProperties';
import agentServiceLogo from '/@/assets/icons/ai/agent-service.svg?url';
import baiduCloudLogo from '/@/assets/icons/ai/baiducloud.svg?url';
import bochaLogo from '/@/assets/icons/ai/bocha.svg?url';
import doclingLogo from '/@/assets/icons/ai/docling.svg?url';
import knowhereLogo from '/@/assets/icons/ai/knowhere.svg?url';
import mineruLogo from '/@/assets/icons/ai/mineru.svg?url';
import parseServiceLogo from '/@/assets/icons/ai/parse-service.svg?url';
import searchServiceLogo from '/@/assets/icons/ai/search-service.svg?url';
import zhipuLogo from '/@/assets/icons/ai/zhipu.svg?url';

// 其他分类的供应商（工具服务）
export const otherProviders = ['Jina', 'Mineru', 'PPOcr', 'Docling', 'Knowhere'];

// 判断是否为"其他"分类
export const isOtherProvider = (provider: string) => otherProviders.includes(provider);

// 供应商分组
export const providerGroups = [
	{
		get label() {
			return t('aiModelUi.aiModels');
		},
		options: [
			{
				get label() {
					return t('aiModelUi.openaiProtocol');
				},
				value: 'OpenAI',
			},
			{
				get label() {
					return t('aiModelUi.alibabaBailian');
				},
				value: 'Aliyun',
			},
			{
				get label() {
					return t('aiModelUi.volcengineArk');
				},
				value: 'Ark',
			},
			{ label: 'Kimi', value: 'Kimi' },
			{ label: 'DeepSeek', value: 'DeepSeek' },
			{
				get label() {
					return t('aiModelUi.siliconflow');
				},
				value: 'Siliconflow',
			},
			{
				get label() {
					return t('aiModelUi.meituan');
				},
				value: 'Meituan',
			},
			{
				get label() {
					return t('aiModelUi.zhipuChatglm');
				},
				value: 'ChatGLM',
			},
			{ label: 'OpenRouter', value: 'OpenRouter' },
			{ label: 'Gitee', value: 'Gitee' },
			{ label: 'Ollama', value: 'Ollama' },
			{
				get label() {
					return t('aiModelUi.bochaSearch');
				},
				value: 'Search',
			},
		],
	},
	{
		get label() {
			return t('aiModelUi.decision');
		},
		options: [
			{
				get label() {
					return t('aiModelUi.jevDecisionModel');
				},
				value: 'TypeSafe',
			},
		],
	},
	{
		get label() {
			return t('aiModelUi.other');
		},
		options: [
			{ label: 'Jina', value: 'Jina' },
			{ label: 'Mineru', value: 'Mineru' },
			{ label: 'PP-OCR', value: 'PPOcr' },
			{ label: 'Docling', value: 'Docling' },
			{ label: 'Knowhere', value: 'Knowhere' },
		],
	},
];

// 保留扁平 providers 用于兼容
export const providers = providerGroups.flatMap((g) => g.options);

const parseAggregateProviderId = '__parse_provider__';
const parseAggregateProviderCode = 'Parse';

const apiKeyOptionalProviders = ['Ollama', 'Docling'];

export const isProviderApiKeyRequired = (provider?: string) => !provider || !apiKeyOptionalProviders.includes(provider);

// 校验 API Key：不能含中文、长度上限 512；合法返回空串，否则返回错误文案。label 区分厂商级 / 模型级 Key
export const validateApiKey = (value?: string, label = 'API Key'): string => {
	if (!value) {
		return '';
	}
	if (/[一-龥]/.test(value)) {
		return t('aiModelUi.cannotContainChineseCharacters', { label: label });
	}
	if (value.length > 512) {
		return t('aiModelUi.cannotExceedCharacters', { label: label, count: 512 });
	}
	return '';
};

export enum AiModelType {
	Chat = 'Chat',
	Reason = 'Reason',
	Embedding = 'Embedding',
	Reranker = 'Reranker',
	Image = 'Image',
	Video = 'Video',
	Voice = 'Voice',
	Search = 'Search',
	Decision = 'Decision',
	Parse = 'Parse',
}

export const DEFAULT_MODEL_RESPONSE_LIMIT = 102400;

export const MAX_MODEL_RESPONSE_LIMIT = 128 * 1024;

export const MINERU_PROVIDER = 'Mineru';
export const MINERU_MODEL_NAME = 'mineru';

export type MineruMode = 'agent' | 'cloud' | 'local';

export const MINERU_MODE_AGENT: MineruMode = 'agent';
export const MINERU_MODE_CLOUD: MineruMode = 'cloud';
export const MINERU_MODE_LOCAL: MineruMode = 'local';

export const mineruModeOptions: Array<{ label: string; value: MineruMode }> = [
	{ label: 'Agent', value: MINERU_MODE_AGENT },
	{ label: 'Cloud', value: MINERU_MODE_CLOUD },
	{ label: 'Local', value: MINERU_MODE_LOCAL },
];

export const getMineruAgentRestrictionText = () => t('aiModelUi.agentModeNeedsNoTokenAndLimitsRequestsBy');

export const isArkVoiceModel = (provider?: string, modelType?: string) => provider === 'Ark' && modelType === AiModelType.Voice;

export type CapabilityAggregateProvider = {
	id: string;
	provider: string;
	name: string;
	logoKey: string;
	capability: AiModelType;
};

export const capabilityAggregateProviders: CapabilityAggregateProvider[] = [
	{
		id: parseAggregateProviderId,
		provider: parseAggregateProviderCode,
		get name() {
			return t('aiModelUi.parsingServices');
		},
		logoKey: 'parse-service',
		capability: AiModelType.Parse,
	},
	{
		id: '__decision_provider__',
		provider: 'Decision',
		get name() {
			return t('aiModelUi.decision');
		},
		logoKey: 'agent-service',
		capability: AiModelType.Decision,
	},
	{
		id: '__search_provider__',
		provider: 'Search',
		get name() {
			return t('aiModelUi.searchServices');
		},
		logoKey: 'search-service',
		capability: AiModelType.Search,
	},
];

const getCapabilityAggregateProviderById = (id?: string | number) => capabilityAggregateProviders.find((item) => item.id === String(id ?? ''));

export const isCapabilityAggregateId = (id?: string | number) => Boolean(getCapabilityAggregateProviderById(id));

export type ModelTypeOption = {
	label: string;
	value: AiModelType;
};

export type VoiceOption = {
	label: string;
	value: string;
};

export type VoiceTypeValue = 0 | 1;

export const getVoiceTypeLabel = (voiceType?: unknown) =>
	Number(voiceType) === 1 ? t('aiModelUi.speechRecognition') : t('aiModelUi.speechSynthesis');

export type ModelEnabledValue = '0' | '1';

export type ModelMultimodalValue = '0' | '1';

export type ImageExtDataDefaults = {
	guidanceScale?: number;
	watermark?: boolean;
	sequentialImageGeneration?: string;
};

export type ImageExtDataConfig = {
	profile?: string;
	sizes?: string[];
	defaultSize?: string;
	outputFormats?: string[];
	defaults?: ImageExtDataDefaults;
	ui?: {
		showSeed?: boolean;
		showGuidanceScale?: boolean;
		showNegativePrompt?: boolean;
	};
};

export type ProviderModel = {
	type: AiModelType;
	model: string;
	displayProvider?: string;
	dimensions?: number[];
	multimodal?: boolean;
	image?: boolean;
	lastFrame?: boolean;
	audio?: boolean;
	sizes?: string[];
	resolutions?: string[];
	ratios?: string[];
	stream?: boolean;
	voiceType?: VoiceTypeValue;
	voices?: VoiceOption[];
	extData?: Record<string, any>;
};

export const resolveModelDefaultDimension = (dimensions?: unknown, preset?: ProviderModel) => {
	if (typeof dimensions === 'number' && Number.isFinite(dimensions)) {
		return dimensions;
	}
	const dimensionOptions = Array.isArray(dimensions) ? dimensions : preset?.dimensions || [];
	const normalizedDimensions = dimensionOptions.map((item) => Number(item)).filter((item) => Number.isFinite(item));
	return normalizedDimensions.length ? Math.max(...normalizedDimensions) : undefined;
};

const arkSeedream50ProImageSizes = ['2K', '1.5K', '1K'];
const arkSeedream50LiteImageSizes = ['2K', '3K', '4K'];

const aliyunQwenImage30Sizes = ['2048x2048', '1536x1536', '1024x1024', '1024x1536', '1536x1024', '1080x1920', '1920x1080', '2048x872'];

const openAiGptImage2Sizes = ['1024x1024', '1024x1536', '1536x1024'];

const buildArkImageExtData = (profile: string, sizes: string[], outputFormats: string[] = [], sequentialControl = true) => ({
	image: {
		profile,
		sizes,
		defaultSize: sizes[0],
		outputFormats,
		defaults: {
			watermark: false,
			...(sequentialControl ? { sequentialImageGeneration: 'disabled' } : {}),
		},
		ui: {
			showSeed: true,
			showGuidanceScale: false,
			showNegativePrompt: false,
		},
	},
});

const arkSeedream50ProImageExtData = buildArkImageExtData('seedream-5.0-pro', arkSeedream50ProImageSizes, ['jpeg', 'png'], false);
const arkSeedream50LiteImageExtData = buildArkImageExtData('seedream-5.0-lite', arkSeedream50LiteImageSizes, ['jpeg', 'png']);

const aliyunQwenImage30ExtData = {
	image: {
		sizes: aliyunQwenImage30Sizes,
		defaultSize: aliyunQwenImage30Sizes[0],
		defaults: {
			watermark: false,
		},
		ui: {
			showSeed: true,
			showGuidanceScale: false,
			showNegativePrompt: true,
		},
	},
};

const openAiGptImage2ExtData = {
	image: {
		profile: 'gpt-image-2',
		sizes: openAiGptImage2Sizes,
		defaultSize: openAiGptImage2Sizes[0],
		outputFormats: ['jpeg', 'png'],
		ui: {
			showSeed: false,
			showGuidanceScale: false,
			showNegativePrompt: false,
		},
	},
};

const arkSeedance20VideoResolutions = ['720p', '480p', '1080p'];

const arkSeedance20VideoRatios = ['16:9', '21:9', '4:3', '1:1', '3:4', '9:16'];

const aliyunQwenTtsVoices: VoiceOption[] = [
	{
		get label() {
			return t('aiModelUi.cherry');
		},
		value: 'Cherry',
	},
	{
		get label() {
			return t('aiModelUi.serena');
		},
		value: 'Serena',
	},
	{
		get label() {
			return t('aiModelUi.ethan');
		},
		value: 'Ethan',
	},
	{
		get label() {
			return t('aiModelUi.chelsie');
		},
		value: 'Chelsie',
	},
	{
		get label() {
			return t('aiModelUi.momo');
		},
		value: 'Momo',
	},
	{
		get label() {
			return t('aiModelUi.vivian');
		},
		value: 'Vivian',
	},
	{
		get label() {
			return t('aiModelUi.moon');
		},
		value: 'Moon',
	},
	{
		get label() {
			return t('aiModelUi.maia');
		},
		value: 'Maia',
	},
	{
		get label() {
			return t('aiModelUi.kai');
		},
		value: 'Kai',
	},
	{
		get label() {
			return t('aiModelUi.nofish');
		},
		value: 'Nofish',
	},
	{
		get label() {
			return t('aiModelUi.bella');
		},
		value: 'Bella',
	},
	{
		get label() {
			return t('aiModelUi.eldricSage');
		},
		value: 'Eldric Sage',
	},
	{
		get label() {
			return t('aiModelUi.mia');
		},
		value: 'Mia',
	},
	{
		get label() {
			return t('aiModelUi.mochi');
		},
		value: 'Mochi',
	},
	{
		get label() {
			return t('aiModelUi.bellona');
		},
		value: 'Bellona',
	},
	{
		get label() {
			return t('aiModelUi.vincent');
		},
		value: 'Vincent',
	},
	{
		get label() {
			return t('aiModelUi.bunny');
		},
		value: 'Bunny',
	},
	{
		get label() {
			return t('aiModelUi.neil');
		},
		value: 'Neil',
	},
	{
		get label() {
			return t('aiModelUi.elias');
		},
		value: 'Elias',
	},
	{
		get label() {
			return t('aiModelUi.arthur');
		},
		value: 'Arthur',
	},
	{
		get label() {
			return t('aiModelUi.nini');
		},
		value: 'Nini',
	},
	{
		get label() {
			return t('aiModelUi.seren');
		},
		value: 'Seren',
	},
	{
		get label() {
			return t('aiModelUi.pip');
		},
		value: 'Pip',
	},
	{
		get label() {
			return t('aiModelUi.stella');
		},
		value: 'Stella',
	},
];

// DeepSeek 工具接口无 model 参数，以下标识仅用于本系统配置。
const deepSeekVoices: VoiceOption[] = [
	{
		value: 'stella',
		get label() {
			return t('aiModelUi.deepSeekStella');
		},
	},
	{
		value: 'tide',
		get label() {
			return t('aiModelUi.deepSeekTide');
		},
	},
];

const arkDoubaoTts20Voices: VoiceOption[] = [
	{
		get label() {
			return t('aiModelUi.coolFemaleVoice');
		},
		value: 'zh_female_gaolengyujie_uranus_bigtts',
	},
	{
		get label() {
			return t('aiModelUi.generalFemaleVoice');
		},
		value: 'zh_female_tianmeisongruan_mars_bigtts',
	},
	{
		get label() {
			return t('aiModelUi.generalMaleVoice');
		},
		value: 'zh_male_yangguangqingnian_mars_bigtts',
	},
	{
		get label() {
			return t('aiModelUi.gentleFemaleVoice');
		},
		value: 'zh_female_wenrounvyou_venus_bigtts',
	},
	{
		get label() {
			return t('aiModelUi.deepMaleVoice');
		},
		value: 'zh_male_chengshuxingnan_venus_bigtts',
	},
];

const chatThinkingDefaultExtDataMap: Record<string, Record<string, any>> = {
	Ollama: { think: false },
	Siliconflow: { enable_thinking: false },
	Aliyun: { enable_thinking: false },
	ChatGLM: { thinking: { type: 'disabled' } },
	Ark: { thinking: { type: 'disabled' } },
	DeepSeek: { thinking: { type: 'disabled' } },
	Kimi: { thinking: { type: 'disabled' } },
};

// 按厂商的运行时思考适配判断，包含不使用思考开关的 Kimi K3 / K3.1 Pro。
export const isChatThinkingSupported = (provider?: string) =>
	Boolean(provider && Object.prototype.hasOwnProperty.call(chatThinkingDefaultExtDataMap, provider));

export const KIMI_THINKING_TEMPERATURE = 1;
export const KIMI_THINKING_TOP_P = 0.95;

export const isKimiK3Model = (provider?: string, modelName?: string) =>
	provider === 'Kimi' && ['kimi-k3', 'kimi-k3.1-pro', 'kimi-k3.1-pro-highspeed'].includes(modelName || '');

const isKimiK3ReasoningModel = (provider?: string, modelType?: AiModelType | string, modelName?: string) =>
	isKimiK3Model(provider, modelName) && modelType === AiModelType.Chat;

export const getChatThinkingDefaultExtData = (provider: string, modelName?: string) => {
	if (isKimiK3Model(provider, modelName)) {
		return undefined;
	}

	const defaultExtData = chatThinkingDefaultExtDataMap[provider];
	if (!defaultExtData) {
		return undefined;
	}

	return JSON.parse(JSON.stringify(defaultExtData));
};

type ExtDataObject = Record<string, any>;

const isExtDataObject = (value: unknown): value is ExtDataObject => Boolean(value && typeof value === 'object' && !Array.isArray(value));

const cloneExtDataObject = (value: ExtDataObject): ExtDataObject => JSON.parse(JSON.stringify(value));

const parseExtDataObject = (raw?: unknown): ExtDataObject => {
	if (isExtDataObject(raw)) {
		return cloneExtDataObject(raw);
	}
	if (typeof raw !== 'string' || !raw.trim()) {
		return {};
	}
	try {
		const parsed = JSON.parse(raw);
		return isExtDataObject(parsed) ? parsed : {};
	} catch {
		return {};
	}
};

export const normalizeMineruMode = (value?: unknown): MineruMode => {
	const mode = String(value ?? '')
		.trim()
		.toLowerCase();
	if (mode === MINERU_MODE_CLOUD) {
		return MINERU_MODE_CLOUD;
	}
	if (mode === MINERU_MODE_LOCAL) {
		return MINERU_MODE_LOCAL;
	}
	return MINERU_MODE_AGENT;
};

export const getMineruMode = (extData?: unknown): MineruMode => normalizeMineruMode(parseExtDataObject(extData).mode);

export const mergeMineruModeExtData = (extData: unknown, mode: MineruMode): Record<string, any> => {
	const ext = parseExtDataObject(extData);
	ext.mode = mode;
	return ext;
};

export const isMineruParseModel = (provider?: string, modelType?: string, modelName?: string) =>
	provider === MINERU_PROVIDER && modelType === AiModelType.Parse && (!modelName || modelName === MINERU_MODEL_NAME);

// 仅在 target 缺失字段时补默认值，已有值（含 false / 嵌套对象内已设键）一律保留；同为对象时递归合并
const mergeMissingExtDataDefaults = (target: ExtDataObject, defaults: ExtDataObject) => {
	Object.entries(defaults).forEach(([key, value]) => {
		if (target[key] === undefined) {
			target[key] = isExtDataObject(value) ? cloneExtDataObject(value) : value;
			return;
		}

		if (isExtDataObject(target[key]) && isExtDataObject(value)) {
			mergeMissingExtDataDefaults(target[key], value);
		}
	});
};

const applyKimiK3ManagedExtData = (ext: ExtDataObject, provider?: string, modelType?: AiModelType | string, modelName?: string) => {
	if (isKimiK3ReasoningModel(provider, modelType, modelName)) {
		delete ext.think;
		delete ext.enable_thinking;
		delete ext.thinking;
		ext.reasoning_effort = 'max';
		return;
	}

	if (provider === 'Kimi') {
		delete ext.reasoning_effort;
	}
};

// 聊天模型缺省补齐：结构化输出 json=true 与厂商关闭态思考参数（think/enable_thinking/thinking.type=disabled），不覆盖用户已有值
// Kimi K3 / K3.1 Pro 始终开启推理，仅使用 reasoning_effort=max，不沿用 K2.x 的 thinking 参数。
export const mergeChatModelDefaultExtData = (provider?: string, extData?: unknown, modelName?: string): ExtDataObject => {
	const ext = parseExtDataObject(extData);
	if (ext.json === undefined) {
		ext.json = true;
	}
	if (ext.vision === undefined) {
		ext.vision = false;
	}
	applyKimiK3ManagedExtData(ext, provider, AiModelType.Chat, modelName);
	if (isKimiK3Model(provider, modelName)) {
		return ext;
	}

	const thinkingDefaults = provider ? getChatThinkingDefaultExtData(provider, modelName) : undefined;
	if (thinkingDefaults) {
		mergeMissingExtDataDefaults(ext, thinkingDefaults);
	}

	return ext;
};

// 清理聊天模型托管字段，供模型类型切换为非聊天时移除残留的结构化、思考与视觉能力
export const removeChatModelManagedExtData = (ext: ExtDataObject) => {
	delete ext.json;
	delete ext.vision;
	delete ext.think;
	delete ext.enable_thinking;
	delete ext.thinking;
};

export const mergeModelManagedExtData = (
	provider?: string,
	modelType?: AiModelType | string,
	extData?: unknown,
	modelName?: string
): ExtDataObject => {
	if (modelType === AiModelType.Chat) {
		return mergeChatModelDefaultExtData(provider, extData, modelName);
	}

	const ext = parseExtDataObject(extData);
	removeChatModelManagedExtData(ext);
	applyKimiK3ManagedExtData(ext, provider, modelType, modelName);
	return ext;
};

export const isChatThinkingEnabled = (extData?: unknown) => {
	const ext = parseExtDataObject(extData);
	return ext.think === true || ext.enable_thinking === true || ext.thinking?.type === 'enabled' || ext.reasoning_effort === 'max';
};

export const isChatVisionEnabled = (extData?: unknown) => parseExtDataObject(extData).vision === true;

export const shouldFixKimiThinkingParams = (provider?: string, modelType?: string, thinkingEnabled?: boolean, modelName?: string) =>
	isKimiK3ReasoningModel(provider, modelType, modelName) || (provider === 'Kimi' && modelType === AiModelType.Chat && thinkingEnabled === true);

const normalizeStringArray = (value: unknown) => (Array.isArray(value) ? value.map((item) => String(item).trim()).filter(Boolean) : []);

const normalizeImageExtData = (extData?: unknown): ImageExtDataConfig => {
	const ext = parseExtDataObject(extData);
	const image = parseExtDataObject(ext.image);
	const defaults = parseExtDataObject(image.defaults);
	const ui = parseExtDataObject(image.ui);
	const sizes = normalizeStringArray(image.sizes);
	const outputFormats = normalizeStringArray(image.outputFormats);
	const profile = typeof image.profile === 'string' && image.profile.trim() ? image.profile.trim() : undefined;
	const defaultSize = typeof image.defaultSize === 'string' && sizes.includes(image.defaultSize) ? image.defaultSize : undefined;
	const normalizedDefaults: ImageExtDataDefaults = {};
	const normalizedUi: NonNullable<ImageExtDataConfig['ui']> = {};

	if (typeof defaults.guidanceScale === 'number' && defaults.guidanceScale > 0) {
		normalizedDefaults.guidanceScale = defaults.guidanceScale;
	}
	if (typeof defaults.watermark === 'boolean') {
		normalizedDefaults.watermark = defaults.watermark;
	}
	if (typeof defaults.sequentialImageGeneration === 'string' && defaults.sequentialImageGeneration.trim()) {
		normalizedDefaults.sequentialImageGeneration = defaults.sequentialImageGeneration.trim();
	}
	if (typeof ui.showSeed === 'boolean') {
		normalizedUi.showSeed = ui.showSeed;
	}
	if (typeof ui.showGuidanceScale === 'boolean') {
		normalizedUi.showGuidanceScale = ui.showGuidanceScale;
	}
	if (typeof ui.showNegativePrompt === 'boolean') {
		normalizedUi.showNegativePrompt = ui.showNegativePrompt;
	}

	return {
		profile,
		sizes,
		defaultSize,
		outputFormats,
		defaults: normalizedDefaults,
		ui: normalizedUi,
	};
};

const applyDefinedImageConfig = (image: ExtDataObject, config: ImageExtDataConfig) => {
	if (config.profile) {
		image.profile = config.profile;
	}
	if (config.sizes?.length) {
		image.sizes = config.sizes;
	}
	if (config.defaultSize) {
		image.defaultSize = config.defaultSize;
	}
	if (config.outputFormats) {
		image.outputFormats = config.outputFormats;
	}
	if (config.defaults && Object.keys(config.defaults).length) {
		image.defaults = {
			...config.defaults,
			...parseExtDataObject(image.defaults),
		};
	}
	if (config.ui && Object.keys(config.ui).length) {
		image.ui = {
			...config.ui,
			...parseExtDataObject(image.ui),
		};
	}
};

export const resolveImageModelConfig = (preset?: ProviderModel, extData?: unknown): ImageExtDataConfig => {
	const presetConfig = normalizeImageExtData(preset?.extData);
	const overrideConfig = normalizeImageExtData(extData);
	const sizes = overrideConfig.sizes?.length ? overrideConfig.sizes : presetConfig.sizes?.length ? presetConfig.sizes : preset?.sizes || [];
	const defaultSize =
		overrideConfig.defaultSize && sizes.includes(overrideConfig.defaultSize)
			? overrideConfig.defaultSize
			: presetConfig.defaultSize && sizes.includes(presetConfig.defaultSize)
			? presetConfig.defaultSize
			: sizes[0];

	return {
		profile: presetConfig.profile,
		sizes,
		defaultSize,
		outputFormats: presetConfig.outputFormats,
		defaults: {
			...presetConfig.defaults,
			...overrideConfig.defaults,
		},
		ui: {
			...presetConfig.ui,
			...overrideConfig.ui,
		},
	};
};

export const mergeImageModelExtData = (extData?: unknown, preset?: ProviderModel): Record<string, any> => {
	const ext = { ...parseExtDataObject(extData) };
	const imageConfig = resolveImageModelConfig(preset, ext);
	if (
		!imageConfig.sizes?.length &&
		!imageConfig.profile &&
		!imageConfig.defaultSize &&
		!imageConfig.outputFormats?.length &&
		!Object.keys(imageConfig.defaults || {}).length &&
		!Object.keys(imageConfig.ui || {}).length
	) {
		return ext;
	}

	const image = {
		...parseExtDataObject(ext.image),
	};
	applyDefinedImageConfig(image, imageConfig);
	ext.image = image;
	return ext;
};

// 模型类型
export const modelTypes: ModelTypeOption[] = [
	{
		get label() {
			return t('aiModelUi.chat');
		},
		value: AiModelType.Chat,
	},
	{
		get label() {
			return t('aiModelUi.embedding');
		},
		value: AiModelType.Embedding,
	},
	{
		get label() {
			return t('aiModelUi.reranking');
		},
		value: AiModelType.Reranker,
	},
	{
		get label() {
			return t('aiModelUi.image');
		},
		value: AiModelType.Image,
	},
	{
		get label() {
			return t('aiModelUi.video');
		},
		value: AiModelType.Video,
	},
	{
		get label() {
			return t('aiModelUi.audio');
		},
		value: AiModelType.Voice,
	},
	{
		get label() {
			return t('aiModelUi.search');
		},
		value: AiModelType.Search,
	},
	{
		get label() {
			return t('aiModelUi.decision');
		},
		value: AiModelType.Decision,
	},
	{
		get label() {
			return t('aiModelUi.parsing');
		},
		value: AiModelType.Parse,
	},
];

export const defaultProviderCapabilities = [AiModelType.Chat];

export const normalizeProviderCapabilities = (capabilities?: unknown, fallback: string[] = defaultProviderCapabilities) => {
	const values = Array.isArray(capabilities) ? capabilities : typeof capabilities === 'string' ? capabilities.split(',') : [];
	const normalized = values
		.map((item) => String(item).trim())
		.filter((item) => item && item !== 'Agent')
		.filter((item, index, array) => array.indexOf(item) === index);
	return normalized.length ? normalized : [...fallback];
};

const getOllamaModelName = (item: Record<string, unknown>) => String(item.id || item.name || item.model || '').trim();

const isOllamaCloudValue = (value: unknown): boolean => {
	if (Array.isArray(value)) {
		return value.some((item) => isOllamaCloudValue(item));
	}
	return (
		String(value ?? '')
			.trim()
			.toLowerCase() === 'cloud'
	);
};

const isOllamaCloudModel = (item: Record<string, unknown>, modelName: string) => {
	const details = isExtDataObject(item.details) ? item.details : {};
	return (
		modelName.toLowerCase().endsWith(':cloud') ||
		isOllamaCloudValue(item.type) ||
		isOllamaCloudValue(item.source) ||
		isOllamaCloudValue(item.owned_by) ||
		isOllamaCloudValue(item.ownedBy) ||
		isOllamaCloudValue(item.tags) ||
		isOllamaCloudValue(item.capabilities) ||
		isOllamaCloudValue(details.type)
	);
};

export const parseOllamaModels = (raw: unknown): ProviderModel[] => {
	let value = raw;
	if (typeof raw === 'string') {
		try {
			value = JSON.parse(raw);
		} catch {
			return [];
		}
	}

	const records = isExtDataObject(value) ? (Array.isArray(value.data) ? value.data : Array.isArray(value.models) ? value.models : []) : [];
	const modelNames = Array.from(
		new Set(
			records
				.map((item) => {
					const record = item as Record<string, unknown>;
					const modelName = getOllamaModelName(record);
					return modelName && !isOllamaCloudModel(record, modelName) ? modelName : '';
				})
				.filter(Boolean)
		)
	);
	return modelNames.flatMap((model): ProviderModel[] => {
		// /v1/models 不返回模型能力，按官方决策模型名称识别，支持命名空间与量化标签。
		if (/^(?:[^/]+\/)?(?:nimble|tev1|clef(?:-flash)?)(?::|$)/i.test(model)) {
			return [{ type: AiModelType.Decision, model, extData: { ...decisionModelDefaults, maxCandidates: 25 } }];
		}
		return [
			{ type: AiModelType.Chat, model },
			{ type: AiModelType.Embedding, model },
		];
	});
};

// 各供应商的模型映射
export const decisionModelDefaults = {
	scenes: ['dataset', 'skills', 'workflow', 'chat2sql'],
	timeoutMs: 3000,
	minConfidence: 0.6,
	skillThreshold: 0.7,
	maxCandidates: 50,
	maxSkills: 3,
	fallbackOnError: true,
	ragInjectionThreshold: 0.7,
	ragConflictThreshold: 0.7,
	ragRelevanceThreshold: 0.45,
	ragEvidenceThreshold: 0.55,
	ragMaxCandidates: 20,
	ragMaxInputChars: 24000,
};

export const providerModels: Record<string, ProviderModel[]> = {
	// https://longcat.chat/platform/docs/api/chat
	Meituan: [{ type: AiModelType.Chat, model: 'LongCat-2.5', extData: { vision: true } }],
	// 核对于 2026-11-04：https://help.aliyun.com/zh/model-studio/models
	Aliyun: [
		{ type: AiModelType.Decision, model: 'decision-model-preview', extData: decisionModelDefaults },
		{ type: AiModelType.Chat, model: 'qwen3.8-max', extData: { vision: true } },
		{ type: AiModelType.Chat, model: 'qwen3.7-plus', extData: { vision: true } },
		{ type: AiModelType.Chat, model: 'qwen3.8-flash', extData: { vision: true } },
		{ type: AiModelType.Embedding, model: 'qwen3.7-text-embedding', dimensions: [2560, 2048, 1536, 1024, 768, 512, 256] },
		{ type: AiModelType.Embedding, model: 'qwen3.7-text-embedding-flash', dimensions: [1024, 768, 512, 256] },
		{ type: AiModelType.Embedding, model: 'qwen3-vl-embedding', dimensions: [2560, 2048, 1536, 1024, 768, 512, 256], multimodal: true },
		{ type: AiModelType.Reranker, model: 'qwen3-rerank' },
		{ type: AiModelType.Voice, model: 'qwen3-tts-flash-realtime', voices: aliyunQwenTtsVoices, voiceType: 0, stream: true },
		{ type: AiModelType.Voice, model: 'qwen3-asr-flash-realtime', voiceType: 1, stream: true }, // 实时语音识别
		{ type: AiModelType.Image, model: 'qwen-image-3.0', image: true, sizes: aliyunQwenImage30Sizes, extData: aliyunQwenImage30ExtData },
		{ type: AiModelType.Image, model: 'qwen-image-3.0-pro', image: true, sizes: aliyunQwenImage30Sizes, extData: aliyunQwenImage30ExtData },
	],
	// 核对于 2026-11-04：https://docs.volcengine.com/docs/ark/model-list?lang=zh
	Ark: [
		{ type: AiModelType.Chat, model: 'doubao-seed-2-1-pro-260915', extData: { vision: true } },
		{ type: AiModelType.Chat, model: 'doubao-seed-2-1-lite-260915', extData: { vision: true } },
		{ type: AiModelType.Chat, model: 'doubao-seed-2-1-turbo-260628', extData: { vision: true } },
		{ type: AiModelType.Chat, model: 'deepseek-v4-1-flash-261017', extData: { vision: true } },
		{ type: AiModelType.Chat, model: 'deepseek-v4-pro-ga-260813' },
		{ type: AiModelType.Embedding, model: 'doubao-embedding-vision-251215', dimensions: [2048, 1024], multimodal: true },
		{ type: AiModelType.Voice, model: 'seed-tts-2.0', voices: arkDoubaoTts20Voices, voiceType: 0, stream: true },
		{
			type: AiModelType.Voice,
			model: 'bigmodel_async',
			voiceType: 1,
			stream: true,
			extData: { resourceId: 'volc.seedasr.sauc.duration' },
		},
		{
			type: AiModelType.Image,
			model: 'doubao-seedream-5-0-pro-260628',
			image: true,
			sizes: arkSeedream50ProImageSizes,
			extData: arkSeedream50ProImageExtData,
		},
		{
			type: AiModelType.Image,
			model: 'doubao-seedream-5-0-lite-260128',
			image: true,
			sizes: arkSeedream50LiteImageSizes,
			extData: arkSeedream50LiteImageExtData,
		},
		{
			type: AiModelType.Video,
			model: 'doubao-seed-2-0-pro-260215',
			image: true,
			lastFrame: true,
			audio: true,
			resolutions: arkSeedance20VideoResolutions,
			ratios: arkSeedance20VideoRatios,
		},
		{
			type: AiModelType.Video,
			model: 'doubao-seedance-2-0-260128',
			image: true,
			lastFrame: true,
			audio: true,
			resolutions: arkSeedance20VideoResolutions,
			ratios: arkSeedance20VideoRatios,
		},
		{
			type: AiModelType.Video,
			model: 'doubao-seedance-2-0-fast-260128',
			image: true,
			audio: true,
			resolutions: arkSeedance20VideoResolutions,
			ratios: arkSeedance20VideoRatios,
		},
		{
			type: AiModelType.Video,
			model: 'doubao-seedance-1-5-pro-251215',
			image: false,
			sizes: ['1280x720', '720x1280', '960x960'],
			ratios: ['16:9', '9:16', '1:1'],
		},
	],
	DeepSeek: [
		{ type: AiModelType.Voice, model: 'deepseek-asr', voiceType: 1, stream: false },
		{ type: AiModelType.Voice, model: 'deepseek-tts', voiceType: 0, voices: deepSeekVoices, stream: false },
		{ type: AiModelType.Chat, model: 'deepseek-flash', extData: { vision: true } },
		{ type: AiModelType.Chat, model: 'deepseek-v4-pro' },
		{ type: AiModelType.Search, model: 'deepseek-web-search', displayProvider: 'DeepSeek' },
		{ type: AiModelType.Parse, model: 'deepseek-web-fetch', displayProvider: 'DeepSeek' },
	],
	// 核对于 2026-11-04：https://docs.bigmodel.cn/cn/guide/models/text/glm-5.3
	ChatGLM: [
		{ type: AiModelType.Chat, model: 'glm-5.3', extData: { thinking: { type: 'enabled' }, reasoning_effort: 'max' } },
		{ type: AiModelType.Chat, model: 'glm-4.7-flash' },
		{ type: AiModelType.Chat, model: 'glm-5v-turbo', extData: { vision: true } },
		{ type: AiModelType.Embedding, model: 'embedding-3', dimensions: [2048, 1024, 512, 256] },
	],
	// 核对于 2026-11-04：https://developers.openai.com/api/docs/models
	OpenAI: [
		{ type: AiModelType.Chat, model: 'gpt-6-astra', extData: { vision: true } },
		{ type: AiModelType.Chat, model: 'gpt-6.1-sol', extData: { vision: true } },
		{ type: AiModelType.Chat, model: 'gpt-6.1-terra', extData: { vision: true } },
		{ type: AiModelType.Chat, model: 'gpt-6-luna', extData: { vision: true } },
		{ type: AiModelType.Embedding, model: 'text-embedding-3-small', dimensions: [1536] },
		{ type: AiModelType.Embedding, model: 'text-embedding-3-large', dimensions: [3072] },
		{ type: AiModelType.Reranker, model: 'Qwen/Qwen3-Reranker-8B' },
		{ type: AiModelType.Reranker, model: 'BAAI/bge-reranker-v2-m3' },
		{ type: AiModelType.Image, model: 'gpt-image-2', image: true, sizes: openAiGptImage2Sizes, extData: openAiGptImage2ExtData },
		{ type: AiModelType.Image, model: 'gpt-image-2.5-flare', image: true, sizes: openAiGptImage2Sizes, extData: openAiGptImage2ExtData },
		{ type: AiModelType.Image, model: 'gpt-image-2.5-sunburst', image: true, sizes: openAiGptImage2Sizes, extData: openAiGptImage2ExtData },
	],
	// 核对于 2026-11-04：https://docs.siliconflow.cn/docs/release-notes/overview
	Siliconflow: [
		{ type: AiModelType.Decision, model: 'SemIf', extData: decisionModelDefaults },
		{ type: AiModelType.Decision, model: 'diffusiongemma', extData: decisionModelDefaults },
		{ type: AiModelType.Decision, model: 'Kev-4b', extData: decisionModelDefaults },
		{ type: AiModelType.Chat, model: 'deepseek-ai/DeepSeek-V4.1-Flash', extData: { vision: true } },
		{ type: AiModelType.Chat, model: 'deepseek-ai/DeepSeek-V4-Pro' },
		{ type: AiModelType.Chat, model: 'Qwen/Qwen3.6-27B', extData: { vision: true } },
		{ type: AiModelType.Embedding, model: 'Qwen/Qwen3-Embedding-8B', dimensions: [4096, 2560, 2048, 1536, 1024, 768, 512, 256, 128, 64] },
		{ type: AiModelType.Embedding, model: 'Qwen/Qwen3-Embedding-4B', dimensions: [2560, 2048, 1536, 1024, 768, 512, 256, 128, 64] },
		{ type: AiModelType.Embedding, model: 'Qwen/Qwen3-Embedding-0.6B', dimensions: [1024, 768, 512, 256, 128, 64] },
		{ type: AiModelType.Embedding, model: 'BAAI/bge-m3', dimensions: [1024] },
		{ type: AiModelType.Reranker, model: 'Qwen/Qwen3-Reranker-8B' },
		{ type: AiModelType.Reranker, model: 'Qwen/Qwen3-Reranker-4B' },
		{ type: AiModelType.Reranker, model: 'BAAI/bge-reranker-v2-m3' },
		{ type: AiModelType.Reranker, model: 'netease-youdao/bce-reranker-base_v1' },
	],
	// 核对于 2026-11-04：https://openrouter.ai/api/v1/models
	OpenRouter: [
		{ type: AiModelType.Chat, model: 'openai/gpt-6.1-sol', extData: { vision: true } },
		{ type: AiModelType.Chat, model: 'moonshotai/kimi-k3.1-pro', extData: { vision: true } },
		{ type: AiModelType.Chat, model: 'deepseek/deepseek-v4.1-flash', extData: { vision: true } },
		{ type: AiModelType.Chat, model: 'qwen/qwen3.8-flash', extData: { vision: true } },
	],
	// 核对于 2026-11-04：https://ai.gitee.com/v1/models
	Gitee: [
		{ type: AiModelType.Chat, model: 'deepseek-v4.1-flash', extData: { vision: true } },
		{ type: AiModelType.Chat, model: 'qwen3.8-flash', extData: { vision: true } },
		{ type: AiModelType.Chat, model: 'GLM-5.3', extData: { thinking: { type: 'enabled' }, reasoning_effort: 'max' } },
		{ type: AiModelType.Embedding, model: 'Qwen3-Embedding-8B', dimensions: [4096] },
		{ type: AiModelType.Embedding, model: 'Qwen3-Embedding-4B', dimensions: [2560] },
		{ type: AiModelType.Embedding, model: 'Qwen3-Embedding-0.6B', dimensions: [1024] },
	],
	// 核对于 2026-11-04：https://platform.kimi.com/docs/guide/kimi-k3-1-pro-quickstart
	Kimi: [
		{ type: AiModelType.Chat, model: 'kimi-k3.1-pro', extData: { reasoning_effort: 'max', vision: true } },
		{ type: AiModelType.Chat, model: 'kimi-k3.1-pro-highspeed', extData: { reasoning_effort: 'max', vision: true } },
	],
	Search: [
		{ type: AiModelType.Search, model: 'bocha-web-search' },
		{
			type: AiModelType.Search,
			model: 'sear-xng',
			get displayProvider() {
				return t('aiModelUi.selfHosted');
			},
		},
		{ type: AiModelType.Search, model: 'ollama-web-search', displayProvider: 'Ollama Cloud' },
	],
	Jina: [{ type: AiModelType.Parse, model: 'jina-ai/jina-reader' }],
	Mineru: [{ type: AiModelType.Parse, model: 'mineru' }],
	PPOcr: [{ type: AiModelType.Parse, model: 'ppocr' }],
	Docling: [{ type: AiModelType.Parse, model: 'docling' }],
	Knowhere: [{ type: AiModelType.Parse, model: 'knowhere', extData: { model: 'advanced', ocr_enabled: true } }],
	TypeSafe: [{ type: AiModelType.Decision, model: 'jev-1.14.0', extData: decisionModelDefaults }],
};

export const isCapabilityAggregateMemberProvider = (capability: AiModelType, provider?: string, capabilities?: unknown) => {
	if (provider === 'DeepSeek') return false;
	const normalizedCapabilities = normalizeProviderCapabilities(capabilities, []);
	if (normalizedCapabilities.length) {
		return normalizedCapabilities.length === 1 && normalizedCapabilities[0] === capability;
	}
	const presets = provider ? providerModels[provider] || [] : [];
	return Boolean(presets.length) && presets.every((item) => item.type === capability);
};

const providerDefaultCapabilitiesMap: Record<string, AiModelType[]> = {
	Ollama: [AiModelType.Chat, AiModelType.Embedding, AiModelType.Decision],
};

export const getProviderDefaultCapabilities = (provider?: string) => {
	const mappedCapabilities = provider ? providerDefaultCapabilitiesMap[provider] : undefined;
	const capabilities = mappedCapabilities || Array.from(new Set((provider ? providerModels[provider] || [] : []).map((item) => item.type)));
	return capabilities.length ? [...capabilities] : [...defaultProviderCapabilities];
};

// 默认的 baseURL 的映射
export const providerBaseURLMap = {
	OpenAI: 'https://api.openai-hk.com/v1',
	Ark: 'https://ark.cn-beijing.volces.com/api/v3',
	Aliyun: 'https://dashscope.aliyuncs.com/compatible-mode/v1',
	DeepSeek: 'https://api.deepseek.com/v1',
	Ollama: 'http://localhost:11434/v1',
	Siliconflow: 'https://api.siliconflow.cn/v1',
	ChatGLM: 'https://open.bigmodel.cn/api/paas/v4',
	MiniMax: 'https://api.minimax.chat/v1',
	Claude: 'https://api.anthropic.com/v1',
	Search: 'https://api.bochaai.com/v1/',
	Jina: 'https://api.jina.ai/v1',
	Gitee: 'https://ai.gitee.com/v1',
	Kimi: 'https://api.moonshot.cn/v1',
	OpenRouter: 'https://openrouter.ai/api/v1',
	Meituan: 'https://api.longcat.chat/openai',
	Mineru: 'https://mineru.net/api/v4',
	PPOcr: 'https://paddleocr.aistudio-app.com/api/v2/ocr/jobs',
	Docling: 'http://localhost:5001',
	Knowhere: 'https://api.knowhereto.ai',
	TypeSafe: 'https://api.typesafe.ai',
};

export const providerApiKeyUrlMap: Record<string, string> = {
	OpenAI: 'https://platform.openai.com/api-keys',
	Aliyun: 'https://bailian.console.aliyun.com/?apiKey=1#/api-key',
	Ark: 'https://console.volcengine.com/ark/region:ark+cn-beijing/apiKey?apikey=%7B%7D',
	Kimi: 'https://platform.kimi.com/console/api-keys',
	DeepSeek: 'https://platform.deepseek.com/api_keys',
	Siliconflow: 'https://cloud.siliconflow.cn/me/account/ak',
	Meituan: 'https://longcat.chat/platform/api_keys',
	ChatGLM: 'https://bigmodel.cn/usercenter/proj-mgmt/apikeys',
	OpenRouter: 'https://openrouter.ai/keys',
	Gitee: 'https://ai.gitee.com/dashboard/settings/tokens',
	Search: 'https://open.bochaai.com/api-keys',
	Jina: 'https://jina.ai/api-dashboard/key-manager',
	Mineru: 'https://mineru.net/apiManage/token',
	PPOcr: 'https://aistudio.baidu.com/paddleocr/task',
	Knowhere: 'https://knowhereto.ai',
	TypeSafe: 'https://console.typesafe.ai',
};

export const ARK_VOICE_API_KEY_URL = 'https://console.volcengine.com/speech/new/setting/apikeys?projectName=default';

export const providerLogoKeyMap: Record<string, string> = {
	OpenAI: 'openai',
	Aliyun: 'alibabacloud',
	Ark: 'volcengine',
	Kimi: 'moonshot',
	DeepSeek: 'deepseek',
	Siliconflow: 'siliconcloud',
	Meituan: 'meituan',
	ChatGLM: 'zhipu',
	OpenRouter: 'openrouter',
	Gitee: 'gitee',
	Ollama: 'ollama',
	Search: 'bocha',
	Jina: 'jina',
	Mineru: 'mineru',
	PPOcr: 'baiducloud',
	Docling: 'docling',
	Knowhere: 'knowhere',
	TypeSafe: 'agent-service',
};

const lobePngLogoBaseUrl = 'https://registry.npmmirror.com/@lobehub/icons-static-png/latest/files/light';

const logoKeyUrlMap: Record<string, string> = {
	'agent-service': agentServiceLogo,
	baiducloud: baiduCloudLogo,
	bocha: bochaLogo,
	docling: doclingLogo,
	knowhere: knowhereLogo,
	mineru: mineruLogo,
	'parse-service': parseServiceLogo,
	'search-service': searchServiceLogo,
	zhipu: zhipuLogo,
};

const providerLegacyLogoKeyMap: Record<string, string[]> = {
	Mineru: ['mineru'],
	PPOcr: ['paddlepaddle'],
	Docling: ['docling'],
	Knowhere: ['knowhere'],
};

export type ModelOverrideLike = {
	id?: string | number;
	providerId?: string | number;
	provider?: string;
	modelType?: AiModelType | string;
	modelName?: string;
	name?: string;
	defaultModel?: string;
	enabled?: string;
	responseLimit?: number;
	temperature?: number;
	topP?: number;
	imageSize?: string;
	imageQuality?: string;
	imageStyle?: string;
	dimensions?: number;
	extData?: string;
};

export type MergedModelCatalogItem = ModelOverrideLike & {
	provider: string;
	providerId?: string | number;
	displayProvider?: string;
	type: AiModelType | string;
	model: string;
	modelType: AiModelType | string;
	modelName: string;
	name: string;
	source: 'preset' | 'override' | 'custom';
	modelRef: string;
	preset?: ProviderModel;
};

export const getProviderLabel = (provider?: string) => providers.find((item) => item.value === provider)?.label || provider || '';

export const getModelTypeLabel = (type?: AiModelType | string) => modelTypes.find((item) => item.value === type)?.label || type || '';

export const getProviderLogoKey = (provider?: string, logoKey?: string) => logoKey || (provider ? providerLogoKeyMap[provider] : '') || 'bot';

const isLogoUrl = (logoKey?: string) => /^(https?:)?\/\//i.test(logoKey || '') || /^data:image\//i.test(logoKey || '');

const isUploadedLogoPath = (logoKey?: string) => Boolean(logoKey?.startsWith('/'));

const resolveUploadedLogoPath = (logoKey: string) => (isLogoUrl(logoKey) ? logoKey : `${baseURL}${logoKey}`);

const shouldUseProviderDefaultLogo = (provider?: string, logoKey?: string) => {
	if (!provider || !logoKey) {
		return true;
	}

	return logoKey === providerLogoKeyMap[provider] || Boolean(providerLegacyLogoKeyMap[provider]?.includes(logoKey));
};

export const getProviderLogoUrl = (provider?: string, logoKey?: string) => {
	if (isLogoUrl(logoKey)) {
		return logoKey as string;
	}
	if (isUploadedLogoPath(logoKey)) {
		return resolveUploadedLogoPath(logoKey as string);
	}

	const useProviderDefaultLogo = shouldUseProviderDefaultLogo(provider, logoKey);
	if (provider && useProviderDefaultLogo) {
		const defaultLogoKey = providerLogoKeyMap[provider];
		if (defaultLogoKey && logoKeyUrlMap[defaultLogoKey]) {
			return logoKeyUrlMap[defaultLogoKey];
		}
	}

	const key = useProviderDefaultLogo ? getProviderLogoKey(provider) : getProviderLogoKey(provider, logoKey);
	return logoKeyUrlMap[key] || `${lobePngLogoBaseUrl}/${key}.png`;
};

export const buildModelRef = (provider: string, modelName: string) => `${provider}:${modelName}`;

export const normalizeModelEnabled = (value?: unknown): ModelEnabledValue => (String(value ?? '') === '1' ? '1' : '0');

export const resolveCatalogEnabled = (override?: ModelOverrideLike): ModelEnabledValue => {
	if (!override?.id) {
		return '0';
	}
	return normalizeModelEnabled(override.enabled ?? '1');
};

const getVoiceTypeCatalogGroup = (modelType?: AiModelType | string, extData?: unknown, preset?: ProviderModel) => {
	if (modelType !== AiModelType.Voice) {
		return '';
	}
	const ext = parseExtDataObject(extData);
	const voiceType =
		ext.voiceType !== undefined && ext.voiceType !== null && ext.voiceType !== '' ? (Number(ext.voiceType) === 1 ? 1 : 0) : preset?.voiceType ?? 0;
	return `:voice:${voiceType}`;
};

export const buildModelCatalogKey = (modelType?: AiModelType | string, modelName?: string, extData?: unknown, preset?: ProviderModel) => {
	const voiceTypeGroup = getVoiceTypeCatalogGroup(modelType, extData, preset);
	return `${modelType}:${modelName}${voiceTypeGroup}`;
};

const buildPresetCatalogKey = (preset: ProviderModel) => buildModelCatalogKey(preset.type, preset.model, preset.extData, preset);

const buildOverrideCatalogKey = (override: ModelOverrideLike, preset?: ProviderModel) =>
	buildModelCatalogKey(override.modelType, override.modelName, override.extData, preset);

export const getProviderDefaultBaseUrl = (provider?: string) => {
	if (!provider) {
		return '';
	}
	return (providerBaseURLMap as Record<string, string>)[provider] || '';
};

export const getProviderApiKeyUrl = (provider?: string) => {
	if (!provider) {
		return '';
	}
	return providerApiKeyUrlMap[provider] || '';
};

export const getProviderGroupLabel = (provider?: string) => {
	if (!provider) {
		return '';
	}
	return providerGroups.find((group) => group.options.some((item) => item.value === provider))?.label || '';
};

// 连接检测优先选聊天模型，厂商无聊天模型时回退到首个预置模型
export const getFirstCheckModel = (provider?: string, capabilities?: unknown, modelPresets?: ProviderModel[]) => {
	const capabilitySet = new Set(
		normalizeProviderCapabilities(
			capabilities,
			modelTypes.map((item) => item.value)
		)
	);
	const models = provider ? (modelPresets ?? providerModels[provider] ?? []).filter((item) => capabilitySet.has(item.type)) : [];
	return models.find((item) => item.type === AiModelType.Chat) || models[0];
};

/**
 * 合并厂商预置模型目录与数据库配置记录：已配置模型优先独立展示，
 * 预置目录只补充同类型、同模型名、同音频属性下尚未配置的模型。
 */
export const mergeProviderModelCatalog = (
	provider: string,
	providerId: string | number | undefined,
	overrides: ModelOverrideLike[] = [],
	capabilities?: unknown,
	modelPresets?: ProviderModel[]
): MergedModelCatalogItem[] => {
	const capabilitySet = new Set(normalizeProviderCapabilities(capabilities));
	const presets = (modelPresets ?? providerModels[provider] ?? []).filter((preset) => capabilitySet.has(preset.type));
	const presetMap = new Map(presets.map((preset) => [buildPresetCatalogKey(preset), preset]));

	const configuredItems = overrides
		.filter((item) => item.modelType && item.modelName && capabilitySet.has(item.modelType as AiModelType))
		.map((item) => {
			const fallbackPreset = presets.find((preset) => preset.type === item.modelType && preset.model === item.modelName);
			const key = buildOverrideCatalogKey(item, fallbackPreset);
			const preset = presetMap.get(key);
			const modelName = item.modelName || preset?.model || '';
			const modelType = item.modelType || preset?.type || AiModelType.Chat;
			const modelRef = buildModelRef(provider, modelName);
			return {
				...preset,
				...item,
				provider,
				providerId,
				type: modelType,
				model: modelName,
				modelType,
				modelName,
				name: item.name || modelRef,
				defaultModel: item.defaultModel || '0',
				enabled: normalizeModelEnabled(item.enabled ?? '1'),
				source: 'override',
				modelRef,
				preset,
			} as MergedModelCatalogItem;
		});
	const configuredKeys = new Set(configuredItems.map((item) => buildModelCatalogKey(item.modelType, item.modelName, item.extData, item.preset)));

	const presetItems = presets
		.filter((preset) => !configuredKeys.has(buildPresetCatalogKey(preset)))
		.map((preset) => {
			const modelRef = buildModelRef(provider, preset.model);
			return {
				...preset,
				provider,
				providerId,
				type: preset.type,
				model: preset.model,
				modelType: preset.type,
				modelName: preset.model,
				name: modelRef,
				defaultModel: '0',
				enabled: resolveCatalogEnabled(),
				source: 'preset',
				modelRef,
				preset,
			} as MergedModelCatalogItem;
		});

	return [...configuredItems, ...presetItems];
};

export const getProviderModelMeta = (provider?: string, modelName?: string, type?: AiModelType): ProviderModel | undefined => {
	if (!provider || !modelName) {
		return undefined;
	}

	return providerModels[provider]?.find((item) => item.model === modelName && (type ? item.type === type : true));
};

const getResolvedProviderModelMeta = (
	provider?: string,
	modelName?: string,
	type?: AiModelType | string,
	preset?: ProviderModel
): ProviderModel | undefined => {
	if (preset && preset.model === modelName && (!type || preset.type === type)) {
		return preset;
	}

	return getProviderModelMeta(provider, modelName, type as AiModelType | undefined);
};

export const getVoiceOptions = (provider?: string, modelName?: string): VoiceOption[] => {
	const voices = getProviderModelMeta(provider, modelName, AiModelType.Voice)?.voices ?? [];
	return voices.map((voice) => ({ ...voice }));
};

export const inferVoiceType = (provider?: string, modelName?: string, extVoiceType?: unknown, preset?: ProviderModel): VoiceTypeValue => {
	if (extVoiceType !== undefined && extVoiceType !== null && extVoiceType !== '') {
		return Number(extVoiceType) === 1 ? 1 : 0;
	}

	return getResolvedProviderModelMeta(provider, modelName, AiModelType.Voice, preset)?.voiceType ?? 0;
};

export const getModelStreamEnabled = (provider?: string, modelName?: string, modelType?: AiModelType | string, preset?: ProviderModel) =>
	getResolvedProviderModelMeta(provider, modelName, modelType, preset)?.stream === true;

export const getModelMultimodalEnabled = (provider?: string, modelName?: string, modelType?: AiModelType | string, preset?: ProviderModel) =>
	modelType === AiModelType.Embedding && getResolvedProviderModelMeta(provider, modelName, modelType, preset)?.multimodal === true;

export const normalizeModelMultimodalValue = (value?: unknown): ModelMultimodalValue => {
	if (value === 1 || value === true || value === '1' || value === 'true') {
		return '1';
	}
	return '0';
};

export const resolveModelMultimodalValue = (
	provider?: string,
	modelName?: string,
	modelType?: AiModelType | string,
	extMultimodal?: unknown,
	preset?: ProviderModel
): ModelMultimodalValue => {
	if (extMultimodal !== undefined && extMultimodal !== null && extMultimodal !== '') {
		return normalizeModelMultimodalValue(extMultimodal);
	}
	return getModelMultimodalEnabled(provider, modelName, modelType, preset) ? '1' : '0';
};

export const isModelMultimodalConfigured = (
	extData?: unknown,
	provider?: string,
	modelName?: string,
	modelType?: AiModelType | string,
	preset?: ProviderModel
) => {
	const ext = parseExtDataObject(extData);
	return resolveModelMultimodalValue(provider, modelName, modelType, ext.multimodal, preset) === '1';
};

export const normalizeModelStreamValue = (value?: unknown): boolean | undefined => {
	if (typeof value === 'boolean') {
		return value;
	}
	if (value === 1 || value === '1' || value === 'true') {
		return true;
	}
	if (value === 0 || value === '0' || value === 'false') {
		return false;
	}
	return undefined;
};

export const resolveModelStreamEnabled = (
	provider?: string,
	modelName?: string,
	modelType?: AiModelType | string,
	extStream?: unknown,
	preset?: ProviderModel
) => normalizeModelStreamValue(extStream) ?? getModelStreamEnabled(provider, modelName, modelType, preset);
