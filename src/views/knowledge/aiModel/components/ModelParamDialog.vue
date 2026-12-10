<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { isBlankText } from '/@/utils/validate';
import { computed, reactive, ref, watch } from 'vue';
import { useVModel, watchIgnorable, watchImmediate, whenever } from '@vueuse/core';
import type { FormInstance, FormRules } from 'element-plus';
import DecisionParams from './DecisionParams.vue';
// @ts-ignore
import JsonEditor from '@axolo/json-editor-vue';
import { checkName } from '/@/api/knowledge/aiModel';
import { useMessage } from '/@/hooks/message';
import {
	AiModelType,
	ARK_VOICE_API_KEY_URL,
	DEFAULT_MODEL_RESPONSE_LIMIT,
	KIMI_THINKING_TOP_P,
	KIMI_THINKING_TEMPERATURE,
	MAX_MODEL_RESPONSE_LIMIT,
	getMineruAgentRestrictionText,
	MINERU_MODE_AGENT,
	MINERU_MODE_CLOUD,
	MINERU_MODE_LOCAL,
	MINERU_PROVIDER,
	getChatThinkingDefaultExtData,
	getMineruMode,
	getModelStreamEnabled,
	getProviderDefaultBaseUrl,
	getProviderLabel,
	getProviderApiKeyUrl,
	getVoiceOptions,
	getVoiceTypeLabel,
	inferVoiceType,
	isArkVoiceModel,
	isKimiK3Model,
	isMineruParseModel,
	isProviderApiKeyRequired,
	mergeImageModelExtData,
	mergeMineruModeExtData,
	mergeModelManagedExtData,
	modelTypes,
	mineruModeOptions,
	normalizeModelStreamValue,
	normalizeProviderCapabilities,
	providerModels,
	resolveImageModelConfig,
	resolveModelDefaultDimension,
	resolveModelMultimodalValue,
	resolveModelStreamEnabled,
	shouldFixKimiThinkingParams,
	validateApiKey,
} from '/@/utils/aiModel';
import type { MineruMode, ModelMultimodalValue, ProviderModel, VoiceTypeValue } from '/@/utils/aiModel';
import type { ModelParamForm, ProviderRecord } from '../types';

const props = defineProps<{
	modelValue: boolean;
	item: ModelParamForm | null;
	custom?: boolean;
	provider?: ProviderRecord | null;
	showProviderCredentialFields?: boolean;
	modelOptionsLoading?: boolean;
	modelPresets?: ProviderModel[];
	providerOptions?: ProviderRecord[];
}>();

const emit = defineEmits<{
	(e: 'update:modelValue', value: boolean): void;
	(e: 'save', value: ModelParamForm): void;
}>();

const message = useMessage();
const defaultModelParams = {
	responseLimit: DEFAULT_MODEL_RESPONSE_LIMIT,
	temperature: 0.4,
	topP: 0.7,
};

const form = reactive<ModelParamForm>({
	provider: '',
	modelType: AiModelType.Chat,
	modelName: '',
	name: '',
	defaultModel: '0',
	temperature: defaultModelParams.temperature,
	topP: defaultModelParams.topP,
	responseLimit: defaultModelParams.responseLimit,
	imageSize: '',
	imageQuality: '',
	imageStyle: '',
	dimensions: undefined,
	extData: '',
	voiceType: 0,
	timbre: '',
	stream: false,
	multimodal: '0',
	modelApiKey: '',
	enabled: '0',
});

const providerCredentialForm = reactive({
	baseUrl: '',
	apiKey: '',
});
const storedModelApiKeyMask = ref('');
const mineruMode = ref<MineruMode>(MINERU_MODE_AGENT);

const visible = useVModel(props, 'modelValue', emit);

const resolveProviderFromItem = (item?: Pick<ModelParamForm, 'providerId' | 'provider'> | null) => {
	const options = props.providerOptions || [];
	return (
		options.find((provider) => (item?.providerId != null ? String(provider.id) === String(item.providerId) : provider.provider === item?.provider)) ||
		(item?.providerId == null ? props.provider : null) ||
		null
	);
};

const resolveProviderBaseUrl = (provider?: ProviderRecord | null) => {
	const savedBaseUrl = provider?.baseUrl?.trim();
	if (provider?.provider === MINERU_PROVIDER) {
		return savedBaseUrl || '';
	}
	return savedBaseUrl || getProviderDefaultBaseUrl(provider?.provider);
};

const selectedProvider = computed(() => resolveProviderFromItem(form));
const showProviderSelect = computed(() => Boolean(props.showProviderCredentialFields && props.custom && (props.providerOptions?.length || 0) > 1));
const providerApiKeyUrl = computed(() => getProviderApiKeyUrl(selectedProvider.value?.provider));
const providerHasStoredApiKey = computed(() => Boolean(selectedProvider.value?.hasApiKey ?? selectedProvider.value?.apiKey?.trim()));
const showModelApiKeyField = computed(() => isArkVoiceModel(form.provider, form.modelType));
const hasStoredModelApiKey = computed(() => Boolean(storedModelApiKeyMask.value));
const isMineruParseConfig = computed(() => isMineruParseModel(form.provider, form.modelType, form.modelName));
const showMineruAgentTip = computed(() => isMineruParseConfig.value && mineruMode.value === MINERU_MODE_AGENT);
const showProviderApiKeyField = computed(
	() =>
		Boolean(props.showProviderCredentialFields) &&
		!showModelApiKeyField.value &&
		(!isMineruParseConfig.value || mineruMode.value === MINERU_MODE_CLOUD || mineruMode.value === MINERU_MODE_LOCAL)
);
const showMineruModelApiKeyRow = computed(() => isMineruParseConfig.value && showProviderApiKeyField.value);
const showProviderBaseUrlField = computed(
	() =>
		Boolean(props.showProviderCredentialFields) &&
		!showModelApiKeyField.value &&
		(!isMineruParseConfig.value || mineruMode.value === MINERU_MODE_LOCAL)
);
const showMineruModeBaseUrlRow = computed(() => isMineruParseConfig.value && showProviderBaseUrlField.value);
const providerBaseUrlRequired = computed(() => !isMineruParseConfig.value || mineruMode.value === MINERU_MODE_LOCAL);
const providerApiKeyRequiredForCurrentModel = computed(() => {
	if (isMineruParseConfig.value) {
		return mineruMode.value === MINERU_MODE_CLOUD;
	}
	return isProviderApiKeyRequired(selectedProvider.value?.provider) && !showModelApiKeyField.value;
});
const providerApiKeyPlaceholder = computed(() => {
	if (isMineruParseConfig.value) {
		if (providerHasStoredApiKey.value) {
			return t('aiModelUi.savedLeaveEmptyToKeepTheCurrentValue');
		}
		return mineruMode.value === MINERU_MODE_CLOUD ? t('aiModelUi.enterTheCloudApiKey') : t('aiModelUi.optionalForSelfHostedServices');
	}
	if (providerHasStoredApiKey.value) {
		return t('aiModelUi.savedLeaveEmptyToKeepTheCurrentValue');
	}
	return providerApiKeyRequiredForCurrentModel.value ? t('aiModelUi.enterAnApiKey') : t('aiModelUi.optionalForSpeechModels');
});
const providerBaseUrlPlaceholder = computed(() =>
	isMineruParseConfig.value && mineruMode.value === MINERU_MODE_LOCAL ? t('aiModelUi.enterTheLocalServiceUrl') : t('aiModelUi.enterABaseUrl')
);
const modelApiKeyPlaceholder = computed(() =>
	hasStoredModelApiKey.value ? t('aiModelUi.savedLeaveEmptyToKeepTheCurrentValue') : t('aiModelUi.enterAnApiKey')
);

const getProviderCapabilityOptions = (provider?: ProviderRecord | null) => {
	const capabilities = normalizeProviderCapabilities(provider?.providerCapabilities, []);
	if (capabilities.length) {
		return capabilities;
	}
	const providerCode = provider?.provider || '';
	const presetCapabilities = (providerModels[providerCode] || []).map((item) => item.type);
	return presetCapabilities.length ? Array.from(new Set(presetCapabilities)) : [AiModelType.Chat];
};

const modelTypeSelectOptions = computed(() => {
	const capabilitySet = new Set(getProviderCapabilityOptions(selectedProvider.value));
	return modelTypes.filter((item) => capabilitySet.has(item.value));
});

const handleOpenProviderApiKeyUrl = () => {
	if (!providerApiKeyUrl.value) {
		return;
	}
	window.open(providerApiKeyUrl.value, '_blank', 'noopener,noreferrer');
};

const handleOpenVoiceApiKeyUrl = () => {
	window.open(ARK_VOICE_API_KEY_URL, '_blank', 'noopener,noreferrer');
};

type SliderParamKey = 'responseLimit' | 'temperature' | 'topP';

type SliderParamOption = {
	key: SliderParamKey;
	label: string;
	min: number;
	max: number;
	step: number;
	defaultValue: number;
	centerLabel?: string;
	maxLabel?: string;
};

const sliderParamOptions: SliderParamOption[] = [
	{
		key: 'responseLimit',
		get label() {
			return t('aiModelUi.responseLength');
		},
		min: 0,
		max: MAX_MODEL_RESPONSE_LIMIT,
		step: 1,
		defaultValue: defaultModelParams.responseLimit,
		maxLabel: '128K',
	},
	{
		key: 'temperature',
		get label() {
			return t('aiModelUi.randomness');
		},
		min: 0,
		max: 1,
		step: 0.1,
		defaultValue: defaultModelParams.temperature,
	},
	{
		key: 'topP',
		get label() {
			return t('aiModelUi.topP');
		},
		min: 0,
		max: 1,
		step: 0.05,
		defaultValue: defaultModelParams.topP,
		centerLabel: '0.5',
	},
];
const serviceModelTypes = new Set<AiModelType>([AiModelType.Parse, AiModelType.Decision, AiModelType.Search]);
const showLanguageModelParams = computed(() => !serviceModelTypes.has(form.modelType as AiModelType));
const visibleSliderParamOptions = computed(() => (showLanguageModelParams.value ? sliderParamOptions : []));

const getSliderOption = (key: SliderParamKey) => sliderParamOptions.find((item) => item.key === key);

const normalizeSliderValue = (option: SliderParamOption, value: number) => {
	const normalizedValue = Math.min(option.max, Math.max(option.min, value));
	return option.key === 'responseLimit' ? Math.round(normalizedValue) : Number(normalizedValue.toFixed(2));
};

const getSliderValue = (key: SliderParamKey) => {
	if (key === 'temperature' && isKimiThinkingParamsLocked.value) {
		return KIMI_THINKING_TEMPERATURE;
	}
	if (key === 'topP' && isKimiThinkingParamsLocked.value) {
		return KIMI_THINKING_TOP_P;
	}
	const option = getSliderOption(key);
	const defaultValue = option?.defaultValue ?? 0;
	const value = form[key] ?? defaultValue;

	return option ? normalizeSliderValue(option, value) : value;
};

const setSliderValue = (key: SliderParamKey, value: number) => {
	if (isKimiThinkingParamsLocked.value && (key === 'temperature' || key === 'topP')) {
		applyKimiThinkingParams();
		return;
	}
	const option = getSliderOption(key);
	const nextValue = option ? normalizeSliderValue(option, value) : value;

	if (key === 'responseLimit') {
		form.responseLimit = nextValue;
	} else if (key === 'temperature') {
		form.temperature = nextValue;
	} else {
		form.topP = nextValue;
	}
};

const normalizeSliderInput = (value: number | number[]) => (Array.isArray(value) ? value[0] : value);

const formatSliderTooltip = (option: SliderParamOption, value: number) => {
	const nextValue = normalizeSliderValue(option, value);
	return option.key === 'responseLimit' ? String(nextValue) : Number(nextValue.toFixed(2)).toString();
};

const getSliderTooltip = (option: SliderParamOption, value: number | number[]) => formatSliderTooltip(option, Number(normalizeSliderInput(value)));

const handleSliderUpdate = (option: SliderParamOption, value: number | number[]) => {
	setSliderValue(option.key, Number(normalizeSliderInput(value)));
};

type ExtDataObject = Record<string, any>;

const MODEL_API_KEY_EXT_KEY = 'apiKey';

const voiceTypeOptions: Array<{ label: string; value: VoiceTypeValue }> = [
	{
		get label() {
			return getVoiceTypeLabel(0);
		},
		value: 0,
	},
	{
		get label() {
			return getVoiceTypeLabel(1);
		},
		value: 1,
	},
];

const multimodalOptions: Array<{ label: string; value: ModelMultimodalValue }> = [
	{
		get label() {
			return t('aiModelUi.textVectors');
		},
		value: '0',
	},
	{
		get label() {
			return t('aiModelUi.multimodalVectors');
		},
		value: '1',
	},
];

// 聊天模型默认支持结构化输出，存储为 extData.json（沿用旧版约定）
const structuredEnabled = ref(true);
// 聊天模型的深度思考开关，按厂商写入 extData 的对应键
const thinkingEnabled = ref(false);
// 视觉是聊天模型的可选能力，统一存储为 extData.vision
const visionEnabled = ref(false);

// 当前厂商在 extData 中使用的思考开关键名（think / enable_thinking / thinking），无约定的厂商不展示思考开关
const thinkingKey = computed(() => {
	const defaults = getChatThinkingDefaultExtData(form.provider || '', form.modelName);
	return defaults ? Object.keys(defaults)[0] : '';
});
const isKimiK3ThinkingModel = computed(() => form.modelType === AiModelType.Chat && isKimiK3Model(form.provider, form.modelName));
const showThinkingSwitch = computed(() => Boolean(thinkingKey.value) || isKimiK3ThinkingModel.value);
const thinkingTip = computed(() =>
	isKimiK3ThinkingModel.value
		? t('aiModelUi.kimiK3AlwaysUsesDeepThinkingTheRequestWrites')
		: t('aiModelUi.controlsThinkingInOtherScenariosTheDeepThinkingAssistant')
);

const isKimiThinkingParamsLocked = computed(() => shouldFixKimiThinkingParams(form.provider, form.modelType, thinkingEnabled.value, form.modelName));

const isSliderLocked = (key: SliderParamKey) => (key === 'temperature' || key === 'topP') && isKimiThinkingParamsLocked.value;

const applyKimiThinkingParams = () => {
	if (isKimiThinkingParamsLocked.value) {
		form.temperature = KIMI_THINKING_TEMPERATURE;
		form.topP = KIMI_THINKING_TOP_P;
	}
};

const providerPresetOptions = computed(() => {
	const selectedProviderCode = selectedProvider.value?.provider || form.provider;
	if (props.providerOptions?.length && selectedProviderCode !== props.provider?.provider) {
		return providerModels[selectedProviderCode] || [];
	}
	return props.modelPresets ?? providerModels[selectedProviderCode] ?? [];
});

const selectedModelPreset = computed<ProviderModel | undefined>(() => {
	if (form.preset && form.preset.model === form.modelName && form.preset.type === form.modelType) {
		return form.preset;
	}
	return providerPresetOptions.value.find((item) => item.model === form.modelName && item.type === form.modelType);
});

const presetModelOptions = computed(() => providerPresetOptions.value.filter((item) => item.type === form.modelType));

const modelNameOptions = computed(() => {
	const optionMap = new Map<string, ProviderModel>();
	presetModelOptions.value.forEach((item) => {
		optionMap.set(item.model, item);
	});
	if (form.modelName && !optionMap.has(form.modelName)) {
		optionMap.set(form.modelName, {
			type: form.modelType as AiModelType,
			model: form.modelName,
		});
	}
	return [...optionMap.values()];
});

const availableVoiceOptions = computed(() => {
	if (form.modelType !== AiModelType.Voice || form.voiceType !== 0) {
		return [];
	}
	const voices = selectedModelPreset.value?.voices ?? getVoiceOptions(form.provider, form.modelName);
	return voices.map((voice) => ({ ...voice }));
});

const showVoiceTimbreField = computed(() => availableVoiceOptions.value.length > 0);

const showMultimodalField = computed(() => form.modelType === AiModelType.Embedding);

const imageConfig = computed(() => resolveImageModelConfig(selectedModelPreset.value, form.extData));

const imageSizeOptions = computed(() => imageConfig.value.sizes || []);

const isExtDataObject = (value: unknown): value is ExtDataObject => Boolean(value && typeof value === 'object' && !Array.isArray(value));

const normalizeExtDataString = (raw?: unknown) => {
	if (typeof raw === 'string') {
		return raw;
	}
	if (isExtDataObject(raw)) {
		return JSON.stringify(raw);
	}
	return '';
};

const parseExtData = (raw?: unknown): ExtDataObject => {
	if (isExtDataObject(raw)) {
		return { ...raw };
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

const resetModelApiKeyField = () => {
	storedModelApiKeyMask.value = '';
	form.modelApiKey = '';
};

const syncModelApiKeyFromExtData = () => {
	if (!showModelApiKeyField.value || !isValidJson(form.extData)) {
		resetModelApiKeyField();
		return;
	}
	const ext = parseExtData(form.extData);
	const apiKey = ext[MODEL_API_KEY_EXT_KEY];
	storedModelApiKeyMask.value = typeof apiKey === 'string' ? apiKey.trim() : '';
	form.modelApiKey = '';
	if (Object.prototype.hasOwnProperty.call(ext, MODEL_API_KEY_EXT_KEY)) {
		delete ext[MODEL_API_KEY_EXT_KEY];
		form.extData = Object.keys(ext).length ? JSON.stringify(ext) : '';
	}
};

const applyModelApiKeyToExt = (ext: ExtDataObject) => {
	if (!showModelApiKeyField.value) {
		return;
	}
	const apiKey = form.modelApiKey?.trim();
	if (apiKey) {
		ext[MODEL_API_KEY_EXT_KEY] = apiKey;
		return;
	}
	if (storedModelApiKeyMask.value) {
		ext[MODEL_API_KEY_EXT_KEY] = storedModelApiKeyMask.value;
		return;
	}
	delete ext[MODEL_API_KEY_EXT_KEY];
};

const resolveInitialExtData = (item?: ModelParamForm | null) => {
	const raw = item?.extData || item?.preset?.extData;
	const modelType = item?.modelType || item?.type || item?.preset?.type;
	const modelName = item?.modelName || item?.preset?.model;
	const provider = resolveProviderFromItem(item);
	if (isValidJson(raw)) {
		const ext = mergeModelManagedExtData(item?.provider || provider?.provider || form.provider, modelType, raw, modelName);
		return Object.keys(ext).length ? JSON.stringify(ext) : '';
	}

	return normalizeExtDataString(raw);
};

const resolveInitialImageSize = (item?: ModelParamForm | null) => {
	const preset = item?.preset as ProviderModel | undefined;
	const imageConfig = resolveImageModelConfig(preset, item?.extData || preset?.extData);
	return item?.imageSize || imageConfig.defaultSize || preset?.sizes?.[0] || '';
};

const modelStreamDefault = computed(() => getModelStreamEnabled(form.provider, form.modelName, form.modelType, selectedModelPreset.value));

const shouldManageStreamField = (ext: ExtDataObject) => modelStreamDefault.value || normalizeModelStreamValue(ext.stream) !== undefined;

const showStreamField = computed(
	() => !(form.provider === 'DeepSeek' && form.modelType === AiModelType.Voice) && shouldManageStreamField(parseExtData(form.extData))
);

const readThinkingEnabled = (ext: ExtDataObject) => {
	if (isKimiK3ThinkingModel.value) {
		return true;
	}
	if (thinkingKey.value === 'think') {
		return ext.think === true;
	}
	if (thinkingKey.value === 'enable_thinking') {
		return ext.enable_thinking === true;
	}
	if (thinkingKey.value === 'thinking') {
		return ext.thinking?.type === 'enabled';
	}
	return false;
};

const readStructuredEnabled = (ext: ExtDataObject) => {
	if (ext.json === false || ext.json === 0 || ext.json === '0' || ext.json === 'false') {
		return false;
	}
	return true;
};

const normalizeVoiceType = (value: unknown): VoiceTypeValue => inferVoiceType(undefined, undefined, value);

// 把结构化、思考与视觉开关的当前值写入扩展参数对象
const applySwitchesToExt = (ext: ExtDataObject) => {
	ext.json = structuredEnabled.value;
	ext.vision = visionEnabled.value;
	if (isKimiK3ThinkingModel.value) {
		delete ext.think;
		delete ext.enable_thinking;
		delete ext.thinking;
		ext.reasoning_effort = 'max';
		return;
	}
	if (thinkingKey.value === 'think') {
		ext.think = thinkingEnabled.value;
	} else if (thinkingKey.value === 'enable_thinking') {
		ext.enable_thinking = thinkingEnabled.value;
	} else if (thinkingKey.value === 'thinking') {
		ext.thinking = {
			...(ext.thinking && typeof ext.thinking === 'object' ? ext.thinking : {}),
			type: thinkingEnabled.value ? 'enabled' : 'disabled',
		};
	}
};

const resolveVoiceTimbre = (preferredTimbre?: string) => {
	if (form.modelType !== AiModelType.Voice || form.voiceType !== 0) {
		return '';
	}

	const candidate = preferredTimbre ?? form.timbre;
	if (candidate && availableVoiceOptions.value.some((voice) => voice.value === candidate)) {
		return candidate;
	}

	return availableVoiceOptions.value[0]?.value ?? '';
};

const syncVoiceTimbre = (preferredTimbre?: string) => {
	form.timbre = resolveVoiceTimbre(preferredTimbre);
};

const applyVoiceFieldsToExt = (ext: ExtDataObject) => {
	if (form.modelType !== AiModelType.Voice) {
		delete ext.voiceType;
		delete ext.timbre;
		return;
	}

	const voiceType = normalizeVoiceType(form.voiceType);
	form.voiceType = voiceType;
	ext.voiceType = voiceType;
	if (voiceType === 0 && showVoiceTimbreField.value && form.timbre) {
		ext.timbre = form.timbre;
	} else {
		delete ext.timbre;
	}
};

const applyEmbeddingFieldsToExt = (ext: ExtDataObject) => {
	if (form.modelType !== AiModelType.Embedding) {
		delete ext.multimodal;
		return;
	}
	ext.multimodal = form.multimodal === '1' ? '1' : '0';
};

const applyImageFieldsToExt = (ext: ExtDataObject) => {
	if (form.modelType !== AiModelType.Image) {
		return;
	}
	const mergedExt = mergeImageModelExtData(ext, selectedModelPreset.value);
	if (isExtDataObject(mergedExt.image)) {
		ext.image = mergedExt.image;
	}
};

const applyStreamFieldToExt = (ext: ExtDataObject) => {
	if (form.provider === 'DeepSeek' && form.modelType === AiModelType.Voice) {
		ext.stream = false;
		return;
	}
	if (!shouldManageStreamField(ext)) {
		delete ext.stream;
		return;
	}
	ext.stream = form.stream === true;
};

const isValidJson = (raw?: unknown) => {
	if (isExtDataObject(raw)) {
		return true;
	}
	if (typeof raw !== 'string') {
		return !raw;
	}
	if (!raw.trim()) {
		return true;
	}
	try {
		JSON.parse(raw);
		return true;
	} catch {
		return false;
	}
};

// 开关切换时实时维护到扩展参数 JSON；手填内容暂不合法时跳过，保存时统一校验合并
const syncSwitchesToExtData = () => {
	if (form.modelType !== AiModelType.Chat || !isValidJson(form.extData)) {
		return;
	}
	const ext = parseExtData(form.extData);
	applySwitchesToExt(ext);
	form.extData = JSON.stringify(ext);
};

const syncSwitchesFromExtData = () => {
	const ext = parseExtData(form.extData);
	ignoreSwitchUpdates(() => {
		structuredEnabled.value = readStructuredEnabled(ext);
		thinkingEnabled.value = readThinkingEnabled(ext);
		visionEnabled.value = ext.vision === true;
	});
	applyKimiThinkingParams();
};

const syncVoiceFieldsToExtData = () => {
	if (!isValidJson(form.extData)) {
		return;
	}
	const ext = parseExtData(form.extData);
	applyVoiceFieldsToExt(ext);
	form.extData = Object.keys(ext).length ? JSON.stringify(ext) : '';
};

const syncVoiceFieldsFromExtData = () => {
	if (!isValidJson(form.extData)) {
		return;
	}
	const ext = parseExtData(form.extData);
	ignoreVoiceUpdates(() => {
		form.voiceType = inferVoiceType(form.provider, form.modelName, ext.voiceType, selectedModelPreset.value);
		syncVoiceTimbre(typeof ext.timbre === 'string' ? ext.timbre : undefined);
	});
};

const syncEmbeddingFieldsToExtData = () => {
	if (!isValidJson(form.extData)) {
		return;
	}
	const ext = parseExtData(form.extData);
	applyEmbeddingFieldsToExt(ext);
	form.extData = Object.keys(ext).length ? JSON.stringify(ext) : '';
};

const syncEmbeddingFieldsFromExtData = () => {
	if (!isValidJson(form.extData)) {
		return;
	}
	const ext = parseExtData(form.extData);
	ignoreMultimodalUpdates(() => {
		form.multimodal = resolveModelMultimodalValue(form.provider, form.modelName, form.modelType, ext.multimodal, selectedModelPreset.value);
	});
};

const syncStreamFieldToExtData = () => {
	if (!isValidJson(form.extData)) {
		return;
	}
	const ext = parseExtData(form.extData);
	applyStreamFieldToExt(ext);
	form.extData = Object.keys(ext).length ? JSON.stringify(ext) : '';
};

const syncStreamFieldFromExtData = () => {
	if (!isValidJson(form.extData)) {
		return;
	}
	const ext = parseExtData(form.extData);
	ignoreStreamUpdates(() => {
		form.stream = resolveModelStreamEnabled(form.provider, form.modelName, form.modelType, ext.stream, selectedModelPreset.value);
	});
};

const applyMineruModeToExt = (ext: ExtDataObject) => {
	if (!isMineruParseConfig.value) {
		return;
	}
	ext.mode = mineruMode.value;
};

const syncMineruModeToExtData = () => {
	if (!isMineruParseConfig.value || !isValidJson(form.extData)) {
		return;
	}
	form.extData = JSON.stringify(mergeMineruModeExtData(form.extData, mineruMode.value));
};

const syncMineruModeFromExtData = () => {
	ignoreMineruModeUpdates(() => {
		mineruMode.value = isMineruParseConfig.value && isValidJson(form.extData) ? getMineruMode(form.extData) : MINERU_MODE_AGENT;
	});
};

const syncModelManagedFieldsFromDefaults = () => {
	if (!isValidJson(form.extData)) {
		return;
	}
	const ext = mergeModelManagedExtData(form.provider || props.provider?.provider, form.modelType, form.extData, form.modelName);
	delete ext.voiceType;
	delete ext.timbre;
	delete ext.stream;
	delete ext.multimodal;
	ignoreVoiceUpdates(() => {
		form.voiceType = inferVoiceType(form.provider, form.modelName, undefined, selectedModelPreset.value);
		syncVoiceTimbre();
	});
	ignoreStreamUpdates(() => {
		form.stream = modelStreamDefault.value;
	});
	ignoreMultimodalUpdates(() => {
		form.multimodal = resolveModelMultimodalValue(form.provider, form.modelName, form.modelType, undefined, selectedModelPreset.value);
	});
	if (!showModelApiKeyField.value) {
		resetModelApiKeyField();
	}
	if (
		form.modelType === AiModelType.Embedding &&
		selectedModelPreset.value?.dimensions?.length &&
		!selectedModelPreset.value.dimensions.includes(form.dimensions || 0)
	) {
		form.dimensions = resolveModelDefaultDimension(undefined, selectedModelPreset.value);
	}
	if (form.modelType === AiModelType.Image) {
		const imageConfig = resolveImageModelConfig(selectedModelPreset.value, ext);
		const sizes = imageConfig.sizes || [];
		if (sizes.length && !sizes.includes(form.imageSize || '')) {
			form.imageSize = imageConfig.defaultSize || sizes[0];
		}
	}
	applyVoiceFieldsToExt(ext);
	applyStreamFieldToExt(ext);
	applyEmbeddingFieldsToExt(ext);
	applyImageFieldsToExt(ext);
	applyMineruModeToExt(ext);
	form.extData = Object.keys(ext).length ? JSON.stringify(ext) : '';
	syncSwitchesFromExtData();
};

const { ignoreUpdates: ignoreSwitchUpdates } = watchIgnorable([structuredEnabled, thinkingEnabled, visionEnabled], () => {
	ignoreExtDataUpdates(() => syncSwitchesToExtData());
});
const { ignoreUpdates: ignoreVoiceUpdates } = watchIgnorable([() => form.voiceType, () => form.timbre], () => {
	ignoreExtDataUpdates(() => syncVoiceFieldsToExtData());
});
const { ignoreUpdates: ignoreStreamUpdates } = watchIgnorable(
	() => form.stream,
	() => {
		ignoreExtDataUpdates(() => syncStreamFieldToExtData());
	}
);
const { ignoreUpdates: ignoreMultimodalUpdates } = watchIgnorable(
	() => form.multimodal,
	() => {
		ignoreExtDataUpdates(() => syncEmbeddingFieldsToExtData());
	}
);
const { ignoreUpdates: ignoreMineruModeUpdates } = watchIgnorable(mineruMode, () => {
	ignoreExtDataUpdates(() => syncMineruModeToExtData());
});
const { ignoreUpdates: ignoreExtDataUpdates } = watchIgnorable(
	() => form.extData,
	() => {
		syncSwitchesFromExtData();
		syncVoiceFieldsFromExtData();
		syncEmbeddingFieldsFromExtData();
		syncStreamFieldFromExtData();
		syncMineruModeFromExtData();
	}
);
const { ignoreUpdates: ignoreModelSelectionUpdates } = watchIgnorable(
	() => [form.provider, form.modelName, form.modelType, form.preset?.model],
	() => {
		ignoreExtDataUpdates(() => syncModelManagedFieldsFromDefaults());
	}
);

const getProviderFirstModelType = (provider?: ProviderRecord | null) => {
	const capabilities = getProviderCapabilityOptions(provider);
	return capabilities[0] || AiModelType.Chat;
};

const handleProviderChange = (providerId: string | number) => {
	const provider = (props.providerOptions || []).find((item) => String(item.id) === String(providerId));
	if (!provider) {
		return;
	}
	ignoreModelSelectionUpdates(() => {
		Object.assign(form, {
			providerId: provider.id,
			provider: provider.provider,
			modelType: getProviderFirstModelType(provider),
			modelName: '',
			name: '',
			imageSize: '',
			imageQuality: '',
			imageStyle: '',
			dimensions: undefined,
			voiceType: 0,
			timbre: '',
			stream: false,
			multimodal: '0',
			modelApiKey: '',
			preset: undefined,
		});
	});
	resetModelApiKeyField();
	providerCredentialForm.baseUrl = resolveProviderBaseUrl(provider);
	providerCredentialForm.apiKey = '';
	ignoreExtDataUpdates(() => {
		form.extData = '';
	});
	syncMineruModeFromExtData();
};

watch(isKimiThinkingParamsLocked, () => {
	applyKimiThinkingParams();
});

watchImmediate(
	() => props.provider,
	(provider) => {
		providerCredentialForm.baseUrl = resolveProviderBaseUrl(provider);
		providerCredentialForm.apiKey = '';
	}
);

watchImmediate(
	() => props.item,
	(item) => {
		const provider = resolveProviderFromItem(item);
		providerCredentialForm.baseUrl = resolveProviderBaseUrl(provider);
		providerCredentialForm.apiKey = '';
		resetModelApiKeyField();
		const source = item as any;
		ignoreModelSelectionUpdates(() => {
			Object.assign(form, {
				id: item?.id,
				providerId: item?.providerId,
				provider: item?.provider || '',
				modelType: item?.modelType || source?.type || AiModelType.Chat,
				modelName: item?.modelName || source?.model || '',
				name: item?.name || source?.modelRef || '',
				defaultModel: item?.defaultModel || '0',
				responseLimit: item?.responseLimit ?? defaultModelParams.responseLimit,
				temperature: item?.temperature ?? defaultModelParams.temperature,
				topP: item?.topP ?? defaultModelParams.topP,
				imageSize: resolveInitialImageSize(item),
				imageQuality: item?.imageQuality || '',
				imageStyle: item?.imageStyle || '',
				dimensions: resolveModelDefaultDimension(item?.dimensions, item?.preset),
				extData: resolveInitialExtData(item),
				voiceType: 0,
				timbre: '',
				stream: false,
				multimodal: '0',
				modelApiKey: '',
				enabled: item?.enabled ?? (item?.id ? '1' : '0'),
				source: item?.source,
				preset: item?.preset,
			});
		});
		ignoreExtDataUpdates(() => {
			syncModelApiKeyFromExtData();
		});
		// 从 extData 回显开关状态，回显本身不触发反向写入
		syncSwitchesFromExtData();
		syncVoiceFieldsFromExtData();
		syncEmbeddingFieldsFromExtData();
		syncStreamFieldFromExtData();
		syncMineruModeFromExtData();
		ignoreExtDataUpdates(() => {
			syncVoiceFieldsToExtData();
			syncEmbeddingFieldsToExtData();
			syncStreamFieldToExtData();
			syncMineruModeToExtData();
		});
	}
);

const validateJson = () => {
	if (isValidJson(form.extData)) {
		return true;
	}
	message.error(t('aiModelUi.extendedParametersMustContainValidJson'));
	return false;
};

const resolveAlias = () => (form.name?.trim() || (form.provider && form.modelName ? `${form.provider}:${form.modelName}` : '')).trim();

const formRef = ref<FormInstance>();
const formRules: FormRules = {
	name: [
		{
			trigger: 'blur',
			asyncValidator: async () => {
				const alias = resolveAlias();
				if (!alias) return;
				if (alias.length > 100) throw new Error(t('aiModelUi.cannotExceedCharacters', { label: t('aiModelUi.platformAlias'), count: 100 }));
				const { data: exists } = await checkName({ name: alias, id: form.id });
				if (exists) throw new Error(t('aiModelUi.thisAliasExistsUseDifferentPlatformAliasesForModels'));
			},
		},
	],
};
// 弹窗关闭不销毁，重新打开时清掉上一次的校验结果
whenever(visible, () => formRef.value?.clearValidate());

const validateProviderCredentialForm = () => {
	if (!props.showProviderCredentialFields) {
		return true;
	}
	if (showProviderBaseUrlField.value && providerBaseUrlRequired.value && !providerCredentialForm.baseUrl.trim()) {
		message.warning(isMineruParseConfig.value ? t('aiModelUi.enterTheMineruLocalBaseUrl') : t('aiModelUi.enterABaseUrl2'));
		return false;
	}
	const apiKey = providerCredentialForm.apiKey.trim();
	if (showProviderApiKeyField.value && providerApiKeyRequiredForCurrentModel.value && !providerHasStoredApiKey.value && !apiKey) {
		message.warning(isMineruParseConfig.value ? t('aiModelUi.enterTheMineruCloudApiKey') : t('aiModelUi.enterAnApiKey2'));
		return false;
	}
	const apiKeyWarning = showProviderApiKeyField.value ? validateApiKey(apiKey) : '';
	if (apiKeyWarning) {
		message.warning(apiKeyWarning);
		return false;
	}
	return true;
};

const validateModelApiKeyForm = () => {
	if (!showModelApiKeyField.value) {
		return true;
	}
	const apiKey = form.modelApiKey?.trim() || '';
	if (!hasStoredModelApiKey.value && !apiKey) {
		message.warning(t('aiModelUi.enterTheSpeechApiKey'));
		return false;
	}
	const apiKeyWarning = validateApiKey(apiKey, t('aiModelUi.speechApiKey'));
	if (apiKeyWarning) {
		message.warning(apiKeyWarning);
		return false;
	}
	return true;
};

const validateForm = async () => {
	if (!form.modelType || isBlankText(form.modelName)) {
		message.warning(t('aiModelUi.enterTheModelTypeAndModelName'));
		return false;
	}
	if (form.modelName.trim().length > 100) {
		message.warning(t('aiModelUi.cannotExceedCharacters', { label: t('aiModelUi.modelName'), count: 100 }));
		return false;
	}
	if (!validateProviderCredentialForm()) {
		return false;
	}
	if (!validateJson()) {
		return false;
	}
	if (form.modelType === AiModelType.Decision) {
		const { scenes } = mergeModelManagedExtData(form.provider, form.modelType, form.extData, form.modelName);
		if (
			scenes !== undefined &&
			(!Array.isArray(scenes) ||
				!scenes.every((scene) =>
					['dataset', 'skills', 'workflow', 'chat2sql', ...(form.provider === 'TypeSafe' ? ['security'] : [])].includes(scene)
				))
		) {
			message.warning(t('aiModelUi.scenariosCanOnlyIncludeDatasetSkillsWorkflowAndChat2sql'));
			return false;
		}
	}
	const alias = resolveAlias();
	const aliasValid = await formRef.value?.validateField('name').catch(() => false);
	if (!aliasValid) {
		return false;
	}
	if (form.modelType === AiModelType.Image && !form.imageSize) {
		message.warning(t('aiModelUi.selectAnImageSize'));
		return false;
	}
	if (form.modelType === AiModelType.Embedding && selectedModelPreset.value?.dimensions?.length && !form.dimensions) {
		message.warning(t('aiModelUi.selectVectorDimensions'));
		return false;
	}
	if (form.modelType === AiModelType.Voice && form.voiceType !== 0 && form.voiceType !== 1) {
		message.warning(t('aiModelUi.selectASpeechType'));
		return false;
	}
	if (!validateModelApiKeyForm()) {
		return false;
	}
	if (showVoiceTimbreField.value && !form.timbre) {
		message.warning(t('aiModelUi.selectAVoice'));
		return false;
	}
	if (showMultimodalField.value && form.multimodal !== '0' && form.multimodal !== '1') {
		message.warning(t('aiModelUi.selectAVectorType'));
		return false;
	}
	form.name = alias;
	return true;
};

const handleSave = async () => {
	applyKimiThinkingParams();
	form.enabled = form.enabled === '1' ? '1' : '0';
	if (form.enabled !== '1') {
		form.defaultModel = '0';
	}
	if (!form.id && form.enabled !== '1') {
		message.warning(t('aiModelUi.notEnabledParametersWereNotSaved'));
		visible.value = false;
		return;
	}
	if (!(await validateForm())) {
		return;
	}
	// 聊天模型把结构化、思考与视觉开关写回 extData，非聊天模型清理聊天托管标记
	const displayExt = mergeModelManagedExtData(form.provider || props.provider?.provider, form.modelType, form.extData, form.modelName);
	if (form.modelType === AiModelType.Chat) {
		applySwitchesToExt(displayExt);
	}
	applyVoiceFieldsToExt(displayExt);
	applyEmbeddingFieldsToExt(displayExt);
	applyStreamFieldToExt(displayExt);
	applyImageFieldsToExt(displayExt);
	applyMineruModeToExt(displayExt);
	// 模型 API Key 只进入提交 payload，不回写到 JSON 编辑器，避免保存失败时明文回显。
	if (showModelApiKeyField.value) {
		delete displayExt[MODEL_API_KEY_EXT_KEY];
	}
	form.extData = Object.keys(displayExt).length ? JSON.stringify(displayExt) : '';
	const submitExt = { ...displayExt };
	applyModelApiKeyToExt(submitExt);
	const submitForm = {
		...form,
		extData: Object.keys(submitExt).length ? JSON.stringify(submitExt) : '',
	};
	Reflect.deleteProperty(submitForm, 'voiceType');
	Reflect.deleteProperty(submitForm, 'timbre');
	Reflect.deleteProperty(submitForm, 'stream');
	Reflect.deleteProperty(submitForm, 'multimodal');
	Reflect.deleteProperty(submitForm, 'modelApiKey');
	if (props.showProviderCredentialFields && !showModelApiKeyField.value) {
		const baseUrl = providerCredentialForm.baseUrl.trim();
		const apiKey = providerCredentialForm.apiKey.trim();
		if (!isMineruParseConfig.value) {
			submitForm.providerBaseUrl = baseUrl;
			submitForm.providerApiKey = apiKey;
		} else {
			if (mineruMode.value === MINERU_MODE_LOCAL) {
				submitForm.providerBaseUrl = baseUrl;
			}
			if ((mineruMode.value === MINERU_MODE_CLOUD || mineruMode.value === MINERU_MODE_LOCAL) && apiKey) {
				submitForm.providerApiKey = apiKey;
			}
		}
	}
	emit('save', submitForm);
};

watch(
	() => [form.provider, form.modelName, form.modelType, form.voiceType, availableVoiceOptions.value.map((voice) => voice.value).join('|')],
	() => {
		ignoreVoiceUpdates(() => syncVoiceTimbre());
		ignoreExtDataUpdates(() => syncVoiceFieldsToExtData());
	}
);
</script>

<template>
	<el-dialog v-model="visible" :title="custom ? t('aiModelUi.addModel') : t('aiModelUi.modelParameters')" width="720px">
		<el-form ref="formRef" label-position="top" :model="form" :rules="formRules">
			<div class="mb-4 flex items-center gap-3">
				<h3 class="shrink-0 text-base font-semibold text-[var(--el-text-color-primary)]">{{ t('aiModelUi.basicInformation') }}</h3>
				<el-divider class="!m-0 flex-1" />
			</div>
			<div class="grid grid-cols-2 gap-x-8">
				<div v-if="showProviderCredentialFields" class="col-span-2 grid grid-cols-2 gap-x-8">
					<el-form-item v-if="showProviderSelect" class="col-span-2" :label="t('aiModelUi.provider')" required>
						<el-select :model-value="form.providerId" :placeholder="t('aiModelUi.selectAProvider')" @change="handleProviderChange">
							<el-option
								v-for="provider in providerOptions"
								:key="provider.id ?? provider.provider"
								:label="provider.name || getProviderLabel(provider.provider)"
								:value="provider.id"
							/>
						</el-select>
					</el-form-item>
					<el-form-item v-if="showProviderApiKeyField && !isMineruParseConfig" label="API Key" :required="providerApiKeyRequiredForCurrentModel">
						<el-input v-model="providerCredentialForm.apiKey" type="password" show-password :placeholder="providerApiKeyPlaceholder">
							<template v-if="providerApiKeyUrl" #append>
								<el-button icon="Link" @click.stop="handleOpenProviderApiKeyUrl">{{ t('aiModelUi.getKey') }}</el-button>
							</template>
						</el-input>
					</el-form-item>
					<el-form-item v-if="showProviderBaseUrlField && !isMineruParseConfig" label="Base URL" :required="providerBaseUrlRequired">
						<el-input v-model="providerCredentialForm.baseUrl" class="min-w-0 flex-1" :placeholder="providerBaseUrlPlaceholder" />
					</el-form-item>
				</div>
				<el-alert
					v-if="showMineruAgentTip"
					class="col-span-2 mb-3.5"
					type="info"
					:closable="false"
					show-icon
					:title="getMineruAgentRestrictionText()"
				/>
				<div v-if="isMineruParseConfig" class="col-span-2 grid grid-cols-2 gap-x-8">
					<el-form-item :label="t('aiModelUi.parsingMode')" required>
						<el-radio-group v-model="mineruMode">
							<el-radio-button v-for="item in mineruModeOptions" :key="item.value" :value="item.value">{{ item.label }}</el-radio-button>
						</el-radio-group>
					</el-form-item>
					<el-form-item :label="t('aiModelUi.modelType')" required>
						<el-select v-model="form.modelType" class="min-w-0 flex-1" :disabled="!custom">
							<el-option v-for="item in modelTypeSelectOptions" :key="item.value" :label="item.label" :value="item.value" />
						</el-select>
					</el-form-item>
				</div>
				<el-form-item v-else :label="t('aiModelUi.modelType')" required>
					<el-select v-model="form.modelType" class="min-w-0 flex-1" :disabled="!custom">
						<el-option v-for="item in modelTypeSelectOptions" :key="item.value" :label="item.label" :value="item.value" />
					</el-select>
				</el-form-item>
				<el-form-item v-if="showMineruModeBaseUrlRow" label="Base URL" :required="providerBaseUrlRequired">
					<el-input v-model="providerCredentialForm.baseUrl" class="min-w-0 flex-1" :placeholder="providerBaseUrlPlaceholder" />
				</el-form-item>
				<div v-if="showMineruModelApiKeyRow" class="col-span-2 grid grid-cols-2 gap-x-8">
					<el-form-item :label="t('aiModelUi.parsingModel')" required>
						<el-select
							v-model="form.modelName"
							:disabled="!custom"
							:loading="modelOptionsLoading"
							filterable
							allow-create
							default-first-option
							clearable
							:placeholder="t('aiModelUi.selectOrEnterAModelName')"
						>
							<el-option v-for="item in modelNameOptions" :key="`${item.type}:${item.model}`" :label="item.model" :value="item.model" />
						</el-select>
					</el-form-item>
					<el-form-item label="API Key" :required="providerApiKeyRequiredForCurrentModel">
						<el-input v-model="providerCredentialForm.apiKey" type="password" show-password :placeholder="providerApiKeyPlaceholder">
							<template v-if="providerApiKeyUrl" #append>
								<el-button icon="Link" @click.stop="handleOpenProviderApiKeyUrl">{{ t('aiModelUi.getKey') }}</el-button>
							</template>
						</el-input>
					</el-form-item>
				</div>
				<el-form-item v-else :label="isMineruParseConfig ? t('aiModelUi.parsingModel') : t('aiModelUi.modelName')" required>
					<el-select
						v-model="form.modelName"
						:disabled="!custom"
						:loading="modelOptionsLoading"
						filterable
						allow-create
						default-first-option
						clearable
						:placeholder="t('aiModelUi.selectOrEnterAModelName')"
					>
						<el-option v-for="item in modelNameOptions" :key="`${item.type}:${item.model}`" :label="item.model" :value="item.model" />
					</el-select>
				</el-form-item>
				<el-form-item prop="name">
					<template #label>{{ t('aiModelUi.platformAlias') }}<tip :content="t('aiModelUi.aliasesMustBeUniqueChatAndReasoningModelsCan')" /></template>
					<el-input v-model="form.name" maxlength="100" :placeholder="t('aiModelUi.defaultsToProviderModelname')" />
				</el-form-item>
				<el-form-item>
					<template #label>{{ t('aiModelUi.enabled') }}<tip :content="t('aiModelUi.disabledModelsKeepTheirParametersButDoNotAppear')" /></template>
					<el-switch v-model="form.enabled" active-value="1" inactive-value="0" />
				</el-form-item>
			</div>

			<template v-if="visibleSliderParamOptions.length">
				<div class="mb-4 mt-1 flex items-center gap-3">
					<h3 class="shrink-0 text-base font-semibold text-[var(--el-text-color-primary)]">{{ t('aiModelUi.generationParameters') }}</h3>
					<el-divider class="!m-0 flex-1" />
				</div>
				<div class="grid grid-cols-2 gap-x-8">
					<el-form-item v-for="item in visibleSliderParamOptions" :key="item.key" :label="item.label">
						<div class="w-full min-w-0">
							<el-slider
								:model-value="getSliderValue(item.key)"
								:min="item.min"
								:max="item.max"
								:step="item.step"
								:disabled="isSliderLocked(item.key)"
								:format-tooltip="(value: number | number[]) => getSliderTooltip(item, value)"
								class="model-param-slider__control"
								@update:model-value="(value: number | number[]) => handleSliderUpdate(item, value)"
							/>
							<div class="relative flex justify-between -mt-0.5 text-[13px] leading-[18px] text-[var(--el-text-color-secondary)]">
								<span>{{ item.min }}</span>
								<span v-if="item.centerLabel" class="absolute -translate-x-1/2 left-1/2">{{ item.centerLabel }}</span>
								<span>{{ item.maxLabel ?? item.max }}</span>
							</div>
						</div>
					</el-form-item>
					<el-form-item v-if="form.modelType === AiModelType.Embedding" :label="t('aiModelUi.vectorDimensions')">
						<el-select v-if="selectedModelPreset?.dimensions?.length" v-model="form.dimensions" clearable>
							<el-option v-for="item in selectedModelPreset.dimensions" :key="item" :label="item" :value="item" />
						</el-select>
						<el-input-number v-else v-model="form.dimensions" :min="1" class="w-full" controls-position="right" />
					</el-form-item>
					<el-form-item v-if="showMultimodalField" class="!mb-[30px]" :label="t('aiModelUi.vectorType')" required>
						<el-radio-group v-model="form.multimodal">
							<el-radio-button v-for="item in multimodalOptions" :key="item.value" :value="item.value">{{ item.label }}</el-radio-button>
						</el-radio-group>
					</el-form-item>
					<el-form-item v-if="form.modelType === AiModelType.Image" :label="t('aiModelUi.imageSize')">
						<el-select v-if="imageSizeOptions.length" v-model="form.imageSize" clearable>
							<el-option v-for="item in imageSizeOptions" :key="item" :label="item" :value="item" />
						</el-select>
						<el-input v-else v-model="form.imageSize" />
					</el-form-item>
					<el-form-item v-if="form.modelType === AiModelType.Image" :label="t('aiModelUi.imageQuality')">
						<el-input v-model="form.imageQuality" />
					</el-form-item>
					<el-form-item v-if="form.modelType === AiModelType.Image" :label="t('aiModelUi.imageStyle')">
						<el-input v-model="form.imageStyle" />
					</el-form-item>
					<div v-if="form.modelType === AiModelType.Voice" class="col-span-2 grid grid-cols-2 gap-x-8">
						<el-form-item :label="t('aiModelUi.speechType')" required>
							<el-select v-model="form.voiceType" :disabled="form.provider === 'DeepSeek'" :placeholder="t('aiModelUi.selectASpeechType')">
								<el-option v-for="item in voiceTypeOptions" :key="item.value" :label="item.label" :value="item.value" />
							</el-select>
						</el-form-item>
						<el-form-item v-if="showVoiceTimbreField" :label="t('aiModelUi.voice')" required>
							<el-select v-model="form.timbre" :placeholder="t('aiModelUi.selectAVoice')">
								<el-option v-for="item in availableVoiceOptions" :key="item.value" :label="item.label" :value="item.value" />
							</el-select>
						</el-form-item>
						<el-form-item v-if="showModelApiKeyField" :label="t('aiModelUi.speechApiKey')" required>
							<el-input v-model="form.modelApiKey" type="password" show-password :placeholder="modelApiKeyPlaceholder" autocomplete="new-password">
								<template #append>
									<el-button icon="Link" @click.stop="handleOpenVoiceApiKeyUrl">{{ t('aiModelUi.getKey') }}</el-button>
								</template>
							</el-input>
						</el-form-item>
					</div>
				</div>
			</template>

			<template v-if="form.modelType === AiModelType.Chat || showStreamField">
				<div class="mb-4 mt-1 flex items-center gap-3">
					<h3 class="shrink-0 text-base font-semibold text-[var(--el-text-color-primary)]">{{ t('aiModelUi.modelCapabilities') }}</h3>
					<el-divider class="!m-0 flex-1" />
				</div>
				<div class="grid grid-cols-3 gap-x-8">
					<template v-if="form.modelType === AiModelType.Chat">
						<el-form-item>
							<template #label
								>{{ t('aiModelUi.structuredOutput') }}<tip :content="t('aiModelUi.whetherTheModelSupportsStructuredJsonOutput')"
							/></template>
							<el-switch v-model="structuredEnabled" />
						</el-form-item>
						<el-form-item v-if="showThinkingSwitch">
							<template #label>{{ t('aiModelUi.thinking') }}<tip :content="thinkingTip" /></template>
							<el-switch v-model="thinkingEnabled" :disabled="isKimiK3ThinkingModel" />
						</el-form-item>
						<el-form-item>
							<template #label>{{ t('aiModelUi.vision') }}<tip :content="t('aiModelUi.whetherTheModelCanReceiveAndUnderstandImages')" /></template>
							<el-switch v-model="visionEnabled" />
						</el-form-item>
					</template>
					<el-form-item v-if="showStreamField">
						<template #label>{{ t('aiModelUi.streaming') }}<tip :content="t('aiModelUi.whetherTheModelSupportsStreaming')" /></template>
						<el-switch v-model="form.stream" />
					</el-form-item>
				</div>
			</template>

			<DecisionParams v-if="form.modelType === AiModelType.Decision" v-model="form.extData" :provider="form.provider" />

			<div class="mb-4 mt-1 flex items-center gap-3">
				<h3 class="shrink-0 text-base font-semibold text-[var(--el-text-color-primary)]">{{ t('aiModelUi.advancedParameters') }}</h3>
				<el-divider class="!m-0 flex-1" />
			</div>
			<el-form-item class="!mb-0">
				<json-editor v-model="form.extData" class="w-full" />
			</el-form-item>
		</el-form>

		<template #footer>
			<el-button @click="visible = false">{{ t('aiModelUi.cancel') }}</el-button>
			<el-button type="primary" @click="handleSave">{{ t('aiModelUi.confirm') }}</el-button>
		</template>
	</el-dialog>
</template>

<style scoped>
/* 仅保留需要 :deep() 穿透 el-slider 内部结构的样式，布局类样式统一用原子类 */
.model-param-slider__control {
	--el-slider-main-bg-color: var(--el-color-primary);
	--el-slider-runway-bg-color: var(--el-fill-color-darker);
}

.model-param-slider__control :deep(.el-slider__runway) {
	height: 8px;
	margin: 12px 0 0;
	border-radius: 999px;
}

.model-param-slider__control :deep(.el-slider__bar) {
	height: 8px;
	border-radius: 999px;
}

.model-param-slider__control :deep(.el-slider__button-wrapper) {
	top: -14px;
}

.model-param-slider__control :deep(.el-slider__button) {
	width: 24px;
	height: 24px;
	border: 4px solid var(--el-color-primary);
	background: var(--el-bg-color);
	box-shadow: 0 2px 8px rgb(31 45 61 / 12%);
}
</style>
