<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { computed, shallowReactive, shallowRef, watch } from 'vue';
import { useOffsetPagination, watchImmediate } from '@vueuse/core';
import { addProviderModel, delObjs, updateProvider, updateProviderModel } from '/@/api/knowledge/aiModel';
import { useMessage, useMessageBox } from '/@/hooks/message';
import {
	AiModelType,
	DEFAULT_MODEL_RESPONSE_LIMIT,
	KIMI_THINKING_TOP_P,
	KIMI_THINKING_TEMPERATURE,
	buildModelCatalogKey,
	getMineruMode,
	getModelStreamEnabled,
	getModelTypeLabel,
	getProviderLabel,
	getVoiceTypeLabel,
	inferVoiceType,
	isArkVoiceModel,
	isMineruParseModel,
	isChatThinkingEnabled,
	isChatVisionEnabled,
	isProviderApiKeyRequired,
	mergeImageModelExtData,
	mergeModelManagedExtData,
	modelTypes,
	normalizeModelStreamValue,
	normalizeProviderCapabilities,
	providerModels,
	resolveModelDefaultDimension,
	resolveModelMultimodalValue,
	resolveModelStreamEnabled,
	shouldFixKimiThinkingParams,
} from '/@/utils/aiModel';
import ModelParamDialog from './ModelParamDialog.vue';
import type { ProviderModel } from '/@/utils/aiModel';
import type { CatalogItem, ModelParamForm, ProviderRecord } from '../types';

const props = defineProps<{
	provider: ProviderRecord | null;
	items: CatalogItem[];
	loading?: boolean;
	modelOptionsLoading?: boolean;
	modelPresets?: ProviderModel[];
	providerRecords?: Record<string, ProviderRecord>;
	editProviderCredentials?: boolean;
	allowCustomModel?: boolean;
	customModelProviders?: ProviderRecord[];
	readOnly?: boolean;
	showProvider?: boolean;
	providerNames?: Record<string, string>;
}>();

const emit = defineEmits<{
	(e: 'refresh'): void;
	(e: 'providerSaved'): void;
	(e: 'selectModel', model: CatalogItem): void;
}>();

const message = useMessage();
const responseLimitedModelTypes = new Set<AiModelType>([AiModelType.Chat, AiModelType.Reason]);
const tableHeaderCellStyle = {
	textAlign: 'center',
	background: 'var(--el-table-row-hover-bg-color)',
	color: 'var(--el-text-color-primary)',
};
const modelType = shallowRef('');
const dialogVisible = shallowRef(false);
const dialogCustom = shallowRef(false);
const currentItem = shallowRef<ModelParamForm | null>(null);
const selectedRows = shallowRef<CatalogItem[]>([]);
const allowCustomModel = computed(() => props.allowCustomModel !== false);
const customModelProviders = computed(() =>
	props.customModelProviders?.length ? props.customModelProviders : props.provider ? [props.provider] : []
);

const providerCapabilities = computed(() => normalizeProviderCapabilities(props.provider?.providerCapabilities));

const modelTypeOptions = computed(() => {
	const capabilitySet = new Set(providerCapabilities.value);
	const options = !props.provider || props.readOnly ? [...modelTypes] : modelTypes.filter((item) => capabilitySet.has(item.value));
	return options.sort((a, b) => Number(a.value === AiModelType.Decision) - Number(b.value === AiModelType.Decision));
});

const sortMaintainedFirst = (items: CatalogItem[]) =>
	items
		.map((item, index) => ({ item, index }))
		.sort((a, b) => Number(Boolean(b.item.id)) - Number(Boolean(a.item.id)) || a.index - b.index)
		.map(({ item }) => item);

const filteredItems = computed(() => {
	const items = modelType.value ? props.items.filter((item) => item.modelType === modelType.value) : props.items;
	return sortMaintainedFirst(items);
});

const getProviderName = (provider?: string) => (provider ? props.providerNames?.[provider] || getProviderLabel(provider) : '');

const resolveItemProvider = (item?: Pick<ModelParamForm, 'providerId' | 'provider'> | null) => {
	if (!item) {
		return props.provider;
	}
	const providerId = item.providerId;
	if (providerId !== undefined && providerId !== null) {
		const provider = props.providerRecords?.[String(providerId)];
		if (provider) {
			return provider;
		}
	}
	if (item.provider) {
		const provider = props.providerRecords?.[item.provider];
		if (provider) {
			return provider;
		}
	}
	return props.provider;
};

const currentItemProvider = computed(() => resolveItemProvider(currentItem.value));

const currentItemModelPresets = computed(() => {
	const itemProvider = currentItemProvider.value;
	if (!itemProvider || itemProvider.provider === props.provider?.provider) {
		return props.modelPresets;
	}
	return providerModels[itemProvider.provider] || [];
});

const totalItems = computed(() => filteredItems.value.length);
const { currentPage, currentPageSize: pageSize } = useOffsetPagination({
	total: totalItems,
	page: 1,
	pageSize: 20,
});

// 目录数据在前端合并，分页同样在前端切片
// el-switch 需要响应式行对象，启用后默认开关才会立即刷新；enabled/defaultModel 都是顶层标量，浅响应式即可。
const pagedItems = computed(() => {
	const start = (currentPage.value - 1) * pageSize.value;
	return filteredItems.value.slice(start, start + pageSize.value).map((row) => shallowReactive(row));
});

const getRowKey = (row: CatalogItem) => {
	return row.id ?? `${row.provider}:${buildModelCatalogKey(row.modelType, row.modelName, row.extData, row.preset)}`;
};

const getStableRowKey = (row: CatalogItem) => String(getRowKey(row));
// 系统内置免费模型白名单，key 格式为 provider:modelType:modelName，命中的目录项展示「免费」徽标
const freeBuiltinModelKeys = new Set(['ChatGLM:Chat:glm-4.7-flash', 'ChatGLM:Chat:glm-4.6v-flash']);
const isFreeBuiltinModel = (row: CatalogItem) => freeBuiltinModelKeys.has(`${row.provider}:${row.modelType}:${row.modelName}`);
const getChatCapabilityTags = (row: CatalogItem) => {
	if (row.modelType !== AiModelType.Chat) {
		return [];
	}
	return isChatVisionEnabled(row.extData) ? [t('aiModelUi.vision')] : [];
};

// 切换类型筛选后回到第一页
watch(modelType, () => {
	currentPage.value = 1;
	selectedRows.value = [];
});

// 切换厂商后回到第一页
watch(
	() => props.provider?.id,
	() => {
		currentPage.value = 1;
		selectedRows.value = [];
	}
);

// 目录刷新时保留当前页，页码边界由 useOffsetPagination 自动收敛
watchImmediate([() => props.items, totalItems, pageSize], () => {
	const validRowKeys = new Set(filteredItems.value.map((item) => getStableRowKey(item)));
	selectedRows.value = selectedRows.value.filter((item) => validRowKeys.has(getStableRowKey(item)));
});

watch(modelTypeOptions, (options) => {
	if (modelType.value && !options.some((item) => item.value === modelType.value)) {
		modelType.value = '';
	}
});

type ExtDataObject = Record<string, any>;

const parseExtData = (raw?: unknown): ExtDataObject => {
	if (raw && typeof raw === 'object' && !Array.isArray(raw)) {
		return { ...(raw as ExtDataObject) };
	}
	if (typeof raw !== 'string' || !raw.trim()) {
		return {};
	}
	try {
		const parsed = JSON.parse(raw);
		return parsed && typeof parsed === 'object' && !Array.isArray(parsed) ? parsed : {};
	} catch {
		return {};
	}
};

const getCatalogModelTypeLabel = (row: CatalogItem) => {
	if (row.modelType !== AiModelType.Voice) {
		return getModelTypeLabel(row.modelType);
	}
	const ext = parseExtData(row.extData);
	return getVoiceTypeLabel(inferVoiceType(row.provider, row.modelName, ext.voiceType, row.preset));
};

const applyCatalogManagedExtData = (item: ModelParamForm) => {
	const ext = mergeModelManagedExtData(item.provider || props.provider?.provider, item.modelType, item.extData, item.modelName);
	if (item.modelType === AiModelType.Embedding) {
		ext.multimodal = resolveModelMultimodalValue(item.provider, item.modelName, item.modelType, ext.multimodal, item.preset);
	} else {
		delete ext.multimodal;
	}
	if (item.modelType === AiModelType.Voice) {
		const voiceType = inferVoiceType(item.provider, item.modelName, ext.voiceType, item.preset);
		ext.voiceType = voiceType;
		if (voiceType === 0 && item.preset?.voices?.length && !ext.timbre) {
			ext.timbre = item.preset.voices[0].value;
		}
		if (voiceType === 1) {
			delete ext.timbre;
		}
	}
	if (getModelStreamEnabled(item.provider, item.modelName, item.modelType, item.preset) || normalizeModelStreamValue(ext.stream) !== undefined) {
		ext.stream = resolveModelStreamEnabled(item.provider, item.modelName, item.modelType, ext.stream, item.preset);
	}
	if (item.modelType === AiModelType.Image) {
		const mergedExt = mergeImageModelExtData(ext, item.preset);
		if (mergedExt.image && typeof mergedExt.image === 'object' && !Array.isArray(mergedExt.image)) {
			ext.image = mergedExt.image;
		}
	}
	return Object.keys(ext).length ? JSON.stringify(ext) : '';
};

const resolveModelDimensions = (item: ModelParamForm) => resolveModelDefaultDimension(item.dimensions, item.preset);

const buildModelPayload = (item: ModelParamForm, provider: ProviderRecord) => {
	const enabled = item.enabled === '1' ? '1' : '0';
	const extData = applyCatalogManagedExtData(item);
	const responseLimit = responseLimitedModelTypes.has(item.modelType as AiModelType)
		? item.responseLimit ?? DEFAULT_MODEL_RESPONSE_LIMIT
		: item.responseLimit;
	const kimiThinkingLocked = shouldFixKimiThinkingParams(
		item.provider || props.provider?.provider,
		item.modelType,
		isChatThinkingEnabled(extData),
		item.modelName
	);
	return {
		id: item.id,
		providerId: provider.id,
		provider: provider.provider,
		modelType: item.modelType,
		modelName: item.modelName,
		name: item.name || item.modelRef,
		defaultModel: enabled === '1' ? item.defaultModel || '0' : '0',
		enabled,
		responseLimit,
		temperature: kimiThinkingLocked ? KIMI_THINKING_TEMPERATURE : item.temperature,
		topP: kimiThinkingLocked ? KIMI_THINKING_TOP_P : item.topP,
		imageSize: item.imageSize,
		imageQuality: item.imageQuality,
		imageStyle: item.imageStyle,
		dimensions: resolveModelDimensions(item),
		extData,
	};
};

const getErrorMessage = (error: unknown, fallback: string) => {
	if (error && typeof error === 'object' && 'msg' in error) {
		return String((error as { msg?: unknown }).msg || fallback);
	}
	return fallback;
};

const getMineruCredentialWarning = (provider?: ProviderRecord | null, item?: ModelParamForm) => {
	if (!isMineruParseModel(item?.provider || provider?.provider, item?.modelType, item?.modelName)) {
		return '';
	}
	const mode = getMineruMode(item?.extData);
	const providerHasApiKey = Boolean(provider?.hasApiKey ?? provider?.apiKey?.trim());
	if (mode === 'cloud' && !providerHasApiKey) {
		return t('aiModelUi.configureTheMineruCloudApiKeyFirst');
	}
	if (mode === 'local' && !provider?.baseUrl?.trim()) {
		return t('aiModelUi.configureTheMineruLocalBaseUrlFirst');
	}
	return '';
};

const getProviderCredentialWarning = (provider?: ProviderRecord | null, item?: ModelParamForm) => {
	const mineruWarning = getMineruCredentialWarning(provider, item);
	if (mineruWarning || isMineruParseModel(item?.provider || provider?.provider, item?.modelType, item?.modelName)) {
		return mineruWarning;
	}
	const apiKeyRequired = isProviderApiKeyRequired(provider?.provider) && !isArkVoiceModel(item?.provider || provider?.provider, item?.modelType);
	const providerHasApiKey = Boolean(provider?.hasApiKey ?? provider?.apiKey?.trim());
	const apiKeyBlank = apiKeyRequired && !providerHasApiKey;
	const baseUrlBlank = !provider?.baseUrl?.trim();
	if (apiKeyBlank && baseUrlBlank) {
		return t('aiModelUi.configureTheModelProviderSApiKeyAndBase');
	}
	if (apiKeyBlank) {
		return t('aiModelUi.configureTheModelProviderSApiKeyFirst');
	}
	if (baseUrlBlank) {
		return t('aiModelUi.configureTheModelProviderSBaseUrlFirst');
	}
	return '';
};

const validateProviderCredential = (provider?: ProviderRecord | null, item?: ModelParamForm) => {
	const warning = getProviderCredentialWarning(provider, item);
	if (warning) {
		message.warning(warning);
		return false;
	}
	return true;
};

const saveProviderCredential = async (provider: ProviderRecord, item: ModelParamForm) => {
	const hasCredentialPayload = item.providerBaseUrl !== undefined || item.providerApiKey !== undefined;
	if (!props.editProviderCredentials || !hasCredentialPayload || provider.id === undefined || provider.id === null) {
		return provider;
	}
	const baseUrl = item.providerBaseUrl?.trim() ?? provider.baseUrl?.trim() ?? '';
	const apiKey = item.providerApiKey?.trim();
	const payload: Record<string, unknown> = {
		provider: provider.provider,
		name: provider.name || getProviderLabel(provider.provider),
		logoKey: provider.logoKey,
		baseUrl,
		providerSort: provider.providerSort,
		providerCapabilities: provider.providerCapabilities,
		extData: provider.extData,
	};
	if (apiKey) {
		payload.apiKey = apiKey;
	}
	await updateProvider(provider.id, payload);
	return {
		...provider,
		baseUrl,
		apiKey: '',
		hasApiKey: provider.hasApiKey || Boolean(apiKey),
	};
};

const saveModel = async (item: ModelParamForm) => {
	const sourceProvider = resolveItemProvider(item);
	if (!sourceProvider?.id) {
		return false;
	}
	const shouldRevealSavedModel = Boolean(dialogVisible.value && modelType.value && item.modelType && modelType.value !== item.modelType);
	const hasCredentialPayload = item.providerBaseUrl !== undefined || item.providerApiKey !== undefined;
	let provider = sourceProvider;
	try {
		provider = await saveProviderCredential(sourceProvider, item);
	} catch (error) {
		message.error(getErrorMessage(error, t('aiModelUi.failedToSaveProviderConfiguration')));
		return false;
	}
	if (!validateProviderCredential(provider, item)) {
		return false;
	}
	const providerModelCapabilities = normalizeProviderCapabilities(provider.providerCapabilities, []);
	if (providerModelCapabilities.length && !providerModelCapabilities.includes(item.modelType || '')) {
		message.warning(t('aiModelUi.theCurrentProviderDoesNotSupportThisCapability'));
		return false;
	}
	const payload = buildModelPayload(item, provider);
	try {
		if (item.id) {
			await updateProviderModel(item.id, payload);
		} else {
			await addProviderModel(provider.id, payload);
		}
	} catch (error) {
		message.error(getErrorMessage(error, t('aiModelUi.failedToSave')));
		return false;
	}
	dialogVisible.value = false;
	if (shouldRevealSavedModel) {
		modelType.value = item.modelType || '';
	}
	message.success(t('aiModelUi.savedSuccessfully'));
	if (props.editProviderCredentials && hasCredentialPayload) {
		emit('providerSaved');
	} else {
		emit('refresh');
	}
	return true;
};

const handleEnabledChange = async (item: CatalogItem) => {
	const enabled = item.enabled === '1' ? '1' : '0';
	const previousEnabled = enabled === '1' ? '0' : '1';
	const nextItem: ModelParamForm = {
		...item,
		enabled,
		defaultModel: enabled === '1' ? item.defaultModel || '0' : '0',
	};
	const saved = await saveModel(nextItem);
	if (!saved) {
		item.enabled = previousEnabled;
	}
};

// 开关切换默认模型：预置行首次开启会落一条覆盖记录
const handleDefaultChange = async (item: CatalogItem) => {
	const previousDefaultModel = item.defaultModel === '1' ? '0' : '1';
	if (item.enabled !== '1') {
		item.defaultModel = '0';
		message.warning(t('aiModelUi.enableTheModelFirst'));
		return;
	}
	const saved = await saveModel({ ...item, enabled: '1' });
	if (!saved) {
		item.defaultModel = previousDefaultModel;
	}
};

const openParam = (item: CatalogItem) => {
	dialogCustom.value = false;
	currentItem.value = { ...item };
	dialogVisible.value = true;
};

const handleRowClick = (item: CatalogItem) => {
	if (!props.readOnly) {
		return;
	}
	emit('selectModel', item);
};

const openCustom = () => {
	const provider = customModelProviders.value[0];
	if (!provider) {
		return;
	}
	const providerCapabilityOptions = normalizeProviderCapabilities(provider.providerCapabilities, []);
	const defaultModelType =
		(modelType.value && providerCapabilityOptions.includes(modelType.value) ? modelType.value : providerCapabilityOptions[0]) ||
		modelTypeOptions.value[0]?.value ||
		AiModelType.Chat;
	dialogCustom.value = true;
	currentItem.value = {
		providerId: provider.id,
		provider: provider.provider,
		modelType: defaultModelType,
		modelName: '',
		name: '',
		defaultModel: '0',
		enabled: '1',
		source: 'custom',
	};
	dialogVisible.value = true;
};

const removeOverride = async (item: CatalogItem) => {
	if (!item.id) {
		return;
	}
	try {
		await useMessageBox().confirm(t('aiModelUi.deleteThisModelConfiguration'));
	} catch {
		return;
	}
	await delObjs([item.id]);
	message.success(t('aiModelUi.deletedSuccessfully'));
	emit('refresh');
};

const selectableRow = (row: CatalogItem) => Boolean(row.id);

const handleSelectionChange = (rows: CatalogItem[]) => {
	selectedRows.value = rows;
};

const selectedModelIds = computed(() =>
	selectedRows.value.map((item) => item.id).filter((id): id is string | number => id !== undefined && id !== null)
);

const removeSelectedOverrides = async () => {
	if (!selectedModelIds.value.length) {
		message.warning(t('aiModelUi.selectModelConfigurationsToDelete'));
		return;
	}
	try {
		await useMessageBox().confirm(t('aiModelUi.deleteTheSelectedModelConfigurations', { count: selectedModelIds.value.length }));
	} catch {
		return;
	}
	await delObjs(selectedModelIds.value);
	selectedRows.value = [];
	message.success(t('aiModelUi.deletedSuccessfully'));
	emit('refresh');
};
</script>

<template>
	<section class="flex min-h-0 min-w-0 flex-1 flex-col p-4">
		<div class="flex items-center justify-between gap-3 mb-3">
			<el-segmented v-model="modelType" :options="[{ label: t('aiModelUi.all'), value: '' }, ...modelTypeOptions]" />
			<div v-if="!readOnly" class="flex items-center gap-2">
				<el-button icon="Delete" :disabled="!selectedModelIds.length" @click="removeSelectedOverrides">{{ t('aiModelUi.deleteSelected') }}</el-button>
				<el-button v-if="allowCustomModel" icon="Plus" type="primary" :disabled="!customModelProviders.length" @click="openCustom">{{
					t('aiModelUi.addModel')
				}}</el-button>
			</div>
		</div>

		<div class="min-h-0 min-w-0 flex-1">
			<el-table
				v-loading="loading"
				:data="pagedItems"
				border
				height="100%"
				:row-key="getRowKey"
				:class="{ 'model-catalog-table--clickable': readOnly }"
				:header-cell-style="tableHeaderCellStyle"
				@row-click="handleRowClick"
				@selection-change="handleSelectionChange"
			>
				<el-table-column v-if="!readOnly" type="selection" width="48" reserve-selection :selectable="selectableRow" />
				<el-table-column v-if="showProvider" :label="t('aiModelUi.provider')" width="120" show-overflow-tooltip>
					<template #default="{ row }">
						<span class="font-semibold">{{ getProviderName(row.displayProvider || row.provider) }}</span>
					</template>
				</el-table-column>
				<el-table-column :label="t('aiModelUi.type')" width="120" align="center">
					<template #default="{ row }">
						<div class="flex flex-wrap items-center justify-center gap-1">
							<el-tag>{{ getCatalogModelTypeLabel(row) }}</el-tag>
							<el-tag v-for="capability in getChatCapabilityTags(row)" :key="capability" type="success" effect="plain">{{ capability }}</el-tag>
						</div>
					</template>
				</el-table-column>
				<el-table-column :label="t('aiModelUi.model')" min-width="200" show-overflow-tooltip>
					<template #default="{ row }">
						<div class="flex min-w-0 items-center gap-2">
							<span class="truncate font-semibold">{{ row.modelName }}</span>
							<el-tag
								v-if="isFreeBuiltinModel(row)"
								class="shrink-0"
								type="success"
								size="small"
								effect="plain"
								:title="t('aiModelUi.builtInFreeModel')"
								>{{ t('aiModelUi.free') }}</el-tag
							>
						</div>
					</template>
				</el-table-column>
				<el-table-column :label="t('aiModelUi.platformAlias')" min-width="200" show-overflow-tooltip>
					<template #default="{ row }">
						<span class="text-[var(--el-text-color-secondary)]">{{ row.name }}</span>
					</template>
				</el-table-column>
				<el-table-column :label="t('aiModelUi.enable')" width="100" align="center">
					<template #default="{ row }">
						<el-switch v-if="!readOnly" v-model="row.enabled" active-value="1" inactive-value="0" @change="handleEnabledChange(row)" />
						<el-tag v-else :type="row.enabled === '1' ? 'primary' : 'info'" effect="plain">
							{{ row.enabled === '1' ? t('aiModelUi.enable') : t('aiModelUi.disable') }}
						</el-tag>
					</template>
				</el-table-column>
				<el-table-column :label="t('aiModelUi.default')" width="110" align="center">
					<template #default="{ row }">
						<el-switch
							v-if="!readOnly"
							v-model="row.defaultModel"
							active-value="1"
							inactive-value="0"
							:disabled="row.enabled !== '1'"
							@change="handleDefaultChange(row)"
						/>
						<el-tag v-else :type="row.defaultModel === '1' ? 'primary' : 'info'" effect="plain">{{
							row.defaultModel === '1' ? t('aiModelUi.yes') : t('aiModelUi.no')
						}}</el-tag>
					</template>
				</el-table-column>
				<el-table-column :label="t('aiModelUi.actions')" width="160" fixed="right" align="center">
					<template #default="{ row }">
						<el-button v-if="!readOnly" icon="setting" link type="primary" @click="openParam(row)">{{ t('aiModelUi.arguments') }}</el-button>
						<el-button v-if="row.id" icon="delete" link type="primary" @click.stop="removeOverride(row)">{{ t('aiModelUi.delete') }}</el-button>
					</template>
				</el-table-column>
			</el-table>
		</div>

		<div class="flex justify-end pt-3">
			<el-pagination
				v-model:current-page="currentPage"
				v-model:page-size="pageSize"
				:total="totalItems"
				:page-sizes="[10, 20, 50, 100]"
				layout="total, sizes, prev, pager, next"
				background
			/>
		</div>

		<ModelParamDialog
			v-model="dialogVisible"
			:item="currentItem"
			:custom="dialogCustom"
			:provider="currentItemProvider"
			:show-provider-credential-fields="editProviderCredentials"
			:provider-options="customModelProviders"
			:model-presets="currentItemModelPresets"
			:model-options-loading="modelOptionsLoading"
			@save="saveModel"
		/>
	</section>
</template>

<style scoped>
.model-catalog-table--clickable :deep(.el-table__body tr) {
	cursor: pointer;
}
</style>
