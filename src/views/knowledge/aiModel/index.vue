<script setup lang="ts" name="systemAiModel">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { trimTextFields } from '/@/utils/validate';
import { computed, onMounted, reactive, shallowRef } from 'vue';
import type { FormInstance } from 'element-plus';
import {
	addProvider,
	deleteProvider,
	fetchProviderModels,
	fetchProviders,
	getOllamaModels,
	list as fetchConfiguredModels,
	sortProviders as sortProviderList,
	sync,
} from '/@/api/knowledge/aiModel';
import { useMessage, useMessageBox } from '/@/hooks/message';
import ProviderCredentialPanel from './components/ProviderCredentialPanel.vue';
import ModelCatalog from './components/ModelCatalog.vue';
import ProviderSidebar from './components/ProviderSidebar.vue';
import UploadImage from '/@/components/Upload/Image.vue';
import {
	buildModelRef,
	capabilityAggregateProviders,
	defaultProviderCapabilities,
	getProviderApiKeyUrl,
	getProviderDefaultBaseUrl,
	getProviderDefaultCapabilities,
	getProviderLabel,
	isCapabilityAggregateId,
	isCapabilityAggregateMemberProvider,
	isProviderApiKeyRequired,
	mergeProviderModelCatalog,
	modelTypes,
	normalizeProviderCapabilities,
	parseOllamaModels,
	providerModels,
	validateApiKey,
} from '/@/utils/aiModel';
import type { CapabilityAggregateProvider, ProviderModel } from '/@/utils/aiModel';
import type { CatalogItem, ModelOverrideRecord, ProviderForm, ProviderRecord } from './types';

const message = useMessage();

const providers = shallowRef<ProviderRecord[]>([]);
const modelOverrides = shallowRef<ModelOverrideRecord[]>([]);
const configuredModels = shallowRef<CatalogItem[]>([]);
const currentProviderId = shallowRef<string | number>();
const providersLoading = shallowRef(false);
const modelsLoading = shallowRef(false);
const configuredModelsLoading = shallowRef(false);
const providerDialogVisible = shallowRef(false);
const providerSaving = shallowRef(false);
const providerFormRef = shallowRef<FormInstance>();
const providerCodeRules = [
	{
		required: true,
		get message() {
			return t('aiModelUi.enterAProviderCode');
		},
		trigger: 'blur',
	},
	{
		pattern: /^[A-Za-z-]+$/,
		get message() {
			return t('aiModelUi.providerCodeCanOnlyContainLettersAndHyphens');
		},
		trigger: 'blur',
	},
];
const providerSortSaving = shallowRef(false);
const ollamaModelCache = shallowRef<Record<string, ProviderModel[]>>({});
const ollamaModelLoadingMap = shallowRef<Record<string, boolean>>({});

const providerForm = reactive<ProviderForm>({
	provider: '',
	name: '',
	logoKey: '',
	apiKey: '',
	baseUrl: '',
	providerCapabilities: [...defaultProviderCapabilities],
});

const providerFormApiKeyRequired = computed(() => isProviderApiKeyRequired(providerForm.provider));
const providerFormApiKeyPlaceholder = computed(() =>
	providerFormApiKeyRequired.value ? t('aiModelUi.enterAnApiKey') : t('aiModelUi.optionalForLocalServices')
);
const providerFormApiKeyUrl = computed(() => getProviderApiKeyUrl(providerForm.provider));

const isSameProviderId = (source?: string | number, target?: string | number) =>
	source !== undefined && source !== null && target !== undefined && target !== null && String(source) === String(target);

type AggregateProviderGroup = {
	aggregateProvider: CapabilityAggregateProvider;
	members: ProviderRecord[];
	record: ProviderRecord;
};

const getAggregateMemberProviders = (aggregateProvider: CapabilityAggregateProvider) =>
	providers.value.filter(
		(provider) =>
			provider.deletable !== true &&
			isCapabilityAggregateMemberProvider(aggregateProvider.capability, provider.provider, provider.providerCapabilities)
	);

const buildAggregateProviderRecord = (aggregateProvider: CapabilityAggregateProvider, members: ProviderRecord[]): ProviderRecord => ({
	id: aggregateProvider.id,
	provider: aggregateProvider.provider,
	name: aggregateProvider.name,
	logoKey: aggregateProvider.logoKey,
	apiKey: '',
	baseUrl: '',
	hasApiKey: false,
	providerCapabilities: [aggregateProvider.capability],
	providerSort: members[0]?.providerSort ?? 0,
});

const aggregateProviderGroups = computed<AggregateProviderGroup[]>(() =>
	capabilityAggregateProviders.reduce<AggregateProviderGroup[]>((groups, aggregateProvider) => {
		const members = getAggregateMemberProviders(aggregateProvider);
		if (members.length) {
			groups.push({
				aggregateProvider,
				members,
				record: buildAggregateProviderRecord(aggregateProvider, members),
			});
		}
		return groups;
	}, [])
);

const getAggregateProviderGroupById = (id?: string | number) =>
	aggregateProviderGroups.value.find((group) => group.aggregateProvider.id === String(id ?? ''));

const getAggregateProviderGroupByProvider = (provider?: ProviderRecord | null) => {
	if (!provider) {
		return undefined;
	}
	return aggregateProviderGroups.value.find((group) =>
		group.members.some(
			(member) =>
				(provider.id !== undefined && provider.id !== null ? isSameProviderId(member.id, provider.id) : false) ||
				member.provider === provider.provider
		)
	);
};

const visibleProviders = computed(() => {
	if (!aggregateProviderGroups.value.length) {
		return providers.value;
	}
	const insertedAggregateIds = new Set<string>();
	return providers.value.reduce<ProviderRecord[]>((items, provider) => {
		const aggregateGroup = getAggregateProviderGroupByProvider(provider);
		if (!aggregateGroup) {
			items.push(provider);
			return items;
		}
		if (!insertedAggregateIds.has(aggregateGroup.aggregateProvider.id)) {
			items.push(aggregateGroup.record);
			insertedAggregateIds.add(aggregateGroup.aggregateProvider.id);
		}
		return items;
	}, []);
});

const currentAggregateProviderGroup = computed(() => getAggregateProviderGroupById(currentProviderId.value));

const currentAggregateMembers = computed(() => currentAggregateProviderGroup.value?.members || []);

const currentProvider = computed(() => {
	if (isCapabilityAggregateId(currentProviderId.value)) {
		return currentAggregateProviderGroup.value?.record || null;
	}
	return providers.value.find((item) => isSameProviderId(item.id, currentProviderId.value) || item.provider === currentProviderId.value) || null;
});

const isAggregateProviderSelected = computed(() => Boolean(currentAggregateProviderGroup.value));
const hasSelectedProvider = computed(() => currentProviderId.value !== undefined && currentProviderId.value !== null);

const resolveVisibleProviderId = (id?: string | number) => {
	if (id === undefined || id === null || isCapabilityAggregateId(id)) {
		return id;
	}
	const provider = providers.value.find((item) => isSameProviderId(item.id, id) || item.provider === id);
	const aggregateGroup = getAggregateProviderGroupByProvider(provider);
	return aggregateGroup ? aggregateGroup.aggregateProvider.id : id;
};

const providerRecordMap = computed(() =>
	providers.value.reduce<Record<string, ProviderRecord>>((map, provider) => {
		if (provider.id !== undefined && provider.id !== null) {
			map[String(provider.id)] = provider;
		}
		if (provider.provider) {
			map[provider.provider] = provider;
		}
		return map;
	}, {})
);

const buildOllamaModelCacheKey = (provider?: ProviderRecord | null) => {
	if (provider?.provider !== 'Ollama' || provider.id === undefined || provider.id === null) {
		return '';
	}
	return `${provider.id}:${provider.baseUrl?.trim() || ''}`;
};

const hasOllamaModelCache = (key: string) => Object.prototype.hasOwnProperty.call(ollamaModelCache.value, key);

const setOllamaModelCache = (key: string, models: ProviderModel[]) => {
	ollamaModelCache.value = {
		...ollamaModelCache.value,
		[key]: models,
	};
};

const setOllamaModelLoading = (key: string, loading: boolean) => {
	const nextLoadingMap = { ...ollamaModelLoadingMap.value };
	if (loading) {
		nextLoadingMap[key] = true;
	} else {
		delete nextLoadingMap[key];
	}
	ollamaModelLoadingMap.value = nextLoadingMap;
};

const getProviderModelPresets = (provider?: ProviderRecord | null) => {
	if (!provider) {
		return [];
	}
	if (provider.provider !== 'Ollama') {
		return providerModels[provider.provider] || [];
	}
	const cacheKey = buildOllamaModelCacheKey(provider);
	return cacheKey ? ollamaModelCache.value[cacheKey] || [] : [];
};

const currentProviderModelPresets = computed(() => getProviderModelPresets(currentProvider.value));

const currentProviderModelOptionsLoading = computed(() => {
	const cacheKey = buildOllamaModelCacheKey(currentProvider.value);
	return Boolean(cacheKey && ollamaModelLoadingMap.value[cacheKey]);
});

const loadProviderModelPresets = async (provider?: ProviderRecord | null) => {
	if (provider?.provider !== 'Ollama') {
		return;
	}
	const cacheKey = buildOllamaModelCacheKey(provider);
	if (!cacheKey || hasOllamaModelCache(cacheKey) || ollamaModelLoadingMap.value[cacheKey]) {
		return;
	}
	const baseUrl = provider.baseUrl?.trim();
	if (!baseUrl) {
		setOllamaModelCache(cacheKey, []);
		return;
	}

	setOllamaModelLoading(cacheKey, true);
	try {
		const { data } = await getOllamaModels(baseUrl);
		const models = parseOllamaModels(data);
		setOllamaModelCache(cacheKey, models);
		if (!models.length) {
			message.warning(t('aiModelUi.noModelsFoundInTheOllamaResponseEnterA'));
		}
	} catch {
		message.warning(t('aiModelUi.failedToLoadOllamaModelsEnterAModelName'));
	} finally {
		setOllamaModelLoading(cacheKey, false);
	}
};

const providerNameMap = computed(() =>
	providers.value.reduce<Record<string, string>>((map, provider) => {
		map[provider.provider] = provider.name || provider.provider;
		return map;
	}, {})
);

const addProviderModelKeywords = (map: Record<string, string[]>, key: string | number | undefined, values: unknown[]) => {
	if (key === undefined || key === null) {
		return;
	}
	const normalizedKey = String(key).trim();
	if (!normalizedKey) {
		return;
	}
	const currentKeywords = map[normalizedKey] || [];
	const nextKeywords = values.map((item) => String(item ?? '').trim()).filter(Boolean);
	map[normalizedKey] = Array.from(new Set([...currentKeywords, ...nextKeywords]));
};

const findProviderByModel = (model: Pick<ModelOverrideRecord, 'providerId' | 'provider'>) =>
	providers.value.find((provider) =>
		model.providerId != null ? String(provider.id) === String(model.providerId) : provider.provider === model.provider
	);

const providerModelKeywords = computed<Record<string, string[]>>(() => {
	const keywordMap: Record<string, string[]> = {};
	providers.value.forEach((provider) => {
		const capabilities = normalizeProviderCapabilities(provider.providerCapabilities);
		const presetModelNames = getProviderModelPresets(provider)
			.filter((item) => capabilities.includes(item.type))
			.map((item) => item.model);
		addProviderModelKeywords(keywordMap, provider.id, presetModelNames);
		addProviderModelKeywords(keywordMap, provider.provider, presetModelNames);
	});

	aggregateProviderGroups.value.forEach(({ aggregateProvider, members }) => {
		const aggregateKeywords = members.flatMap((provider) => [
			provider.name,
			provider.provider,
			getProviderLabel(provider.provider),
			...getProviderModelPresets(provider).map((item) => item.model),
		]);
		addProviderModelKeywords(keywordMap, aggregateProvider.id, aggregateKeywords);
		addProviderModelKeywords(keywordMap, aggregateProvider.provider, aggregateKeywords);
	});

	configuredModels.value.forEach((model) => {
		const provider = findProviderByModel(model);
		const values = [model.modelName, model.name, model.modelRef];
		addProviderModelKeywords(keywordMap, provider?.id ?? model.providerId, values);
		addProviderModelKeywords(keywordMap, provider?.provider ?? model.provider, values);
		const aggregateGroup = getAggregateProviderGroupByProvider(provider);
		if (aggregateGroup) {
			addProviderModelKeywords(keywordMap, aggregateGroup.aggregateProvider.id, values);
			addProviderModelKeywords(keywordMap, aggregateGroup.aggregateProvider.provider, values);
		}
	});

	const provider = currentProvider.value;
	if (provider) {
		const capabilities = normalizeProviderCapabilities(provider.providerCapabilities);
		modelOverrides.value
			.filter((model) => capabilities.includes(model.modelType))
			.forEach((model) => {
				const values = [model.modelName, model.name, buildModelRef(provider.provider, model.modelName || '')];
				addProviderModelKeywords(keywordMap, provider.id, values);
				addProviderModelKeywords(keywordMap, provider.provider, values);
			});
	}

	return keywordMap;
});

const sortProviderRecords = (items: ProviderRecord[]) =>
	[...items].sort((a, b) => (a.providerSort ?? 0) - (b.providerSort ?? 0) || a.provider.localeCompare(b.provider));

const normalizeProviderRecord = (item: ProviderRecord): ProviderRecord => ({
	...item,
	apiKey: '',
	hasApiKey: item.hasApiKey ?? Boolean(item.apiKey?.trim()),
});

const isProviderModelTypeSupported = (providerCode: string, providerId: string | number | undefined, modelType?: string) => {
	if (!modelType) {
		return false;
	}
	const provider = providers.value.find((item) => (providerId != null ? String(item.id) === String(providerId) : item.provider === providerCode));
	if (!provider) {
		return true;
	}
	return normalizeProviderCapabilities(provider.providerCapabilities).includes(modelType);
};

const getProviderCatalogCapabilities = (provider: ProviderRecord) =>
	normalizeProviderCapabilities(provider.providerCapabilities, getProviderDefaultCapabilities(provider.provider));

const getProviderModelOverrides = (provider: ProviderRecord) =>
	modelOverrides.value.filter((model) =>
		model.providerId !== undefined && model.providerId !== null
			? String(model.providerId) === String(provider.id)
			: model.provider === provider.provider
	);

const catalogItems = computed<CatalogItem[]>(() => {
	if (!currentProvider.value) {
		return [];
	}
	if (isAggregateProviderSelected.value) {
		return currentAggregateMembers.value.flatMap((provider) =>
			mergeProviderModelCatalog(
				provider.provider,
				provider.id,
				getProviderModelOverrides(provider),
				getProviderCatalogCapabilities(provider),
				getProviderModelPresets(provider)
			)
		) as CatalogItem[];
	}
	return mergeProviderModelCatalog(
		currentProvider.value.provider,
		currentProvider.value.id,
		getProviderModelOverrides(currentProvider.value),
		currentProvider.value.providerCapabilities,
		currentProviderModelPresets.value
	) as CatalogItem[];
});

const normalizeConfiguredModel = (item: ModelOverrideRecord): CatalogItem => {
	const provider = item.provider || '';
	const modelName = item.modelName || '';
	return {
		...item,
		provider,
		modelName,
		name: item.name || buildModelRef(provider, modelName),
		defaultModel: item.defaultModel || '0',
		source: 'override',
		modelRef: buildModelRef(provider, modelName),
	};
};

const loadConfiguredModels = async () => {
	configuredModelsLoading.value = true;
	try {
		const { data } = await fetchConfiguredModels();
		configuredModels.value = Array.isArray(data)
			? data
					.map((item) => normalizeConfiguredModel(item))
					.filter((item) => isProviderModelTypeSupported(item.provider, item.providerId, item.modelType))
			: [];
	} finally {
		configuredModelsLoading.value = false;
	}
};

const loadAggregateProviderModels = async () => {
	modelsLoading.value = true;
	modelOverrides.value = [];
	try {
		const modelGroups = await Promise.all(
			currentAggregateMembers.value
				.filter((provider) => provider.id !== undefined && provider.id !== null)
				.map(async (provider) => {
					const { data } = await fetchProviderModels(provider.id as string | number);
					return Array.isArray(data) ? data : [];
				})
		);
		modelOverrides.value = modelGroups.flat();
	} finally {
		modelsLoading.value = false;
	}
};

const loadProviders = async (preferredId?: string | number) => {
	providersLoading.value = true;
	try {
		const { data } = await fetchProviders();
		providers.value = Array.isArray(data) ? sortProviderRecords(data.map((item: ProviderRecord) => normalizeProviderRecord(item))) : [];
		const nextId = resolveVisibleProviderId(preferredId ?? currentProviderId.value);
		const nextProviderAvailable = isCapabilityAggregateId(nextId)
			? Boolean(getAggregateProviderGroupById(nextId))
			: providers.value.some((item) => isSameProviderId(item.id, nextId));
		currentProviderId.value = nextProviderAvailable ? nextId : undefined;
		if (isAggregateProviderSelected.value) {
			await loadAggregateProviderModels();
		} else if (currentProviderId.value) {
			const selectedProvider = providers.value.find((item) => isSameProviderId(item.id, currentProviderId.value));
			void loadProviderModelPresets(selectedProvider);
			await loadProviderModels(currentProviderId.value);
		} else {
			modelOverrides.value = [];
			await loadConfiguredModels();
		}
	} finally {
		providersLoading.value = false;
	}
};

const loadProviderModels = async (providerId?: string | number) => {
	if (!providerId) {
		modelOverrides.value = [];
		return;
	}
	modelsLoading.value = true;
	modelOverrides.value = [];
	try {
		const { data } = await fetchProviderModels(providerId);
		modelOverrides.value = Array.isArray(data) ? data : [];
	} finally {
		modelsLoading.value = false;
	}
};

const handleSelectProvider = async (provider: ProviderRecord) => {
	currentProviderId.value = provider.id ?? provider.provider;
	if (isCapabilityAggregateId(provider.id)) {
		await loadAggregateProviderModels();
		return;
	}
	void loadProviderModelPresets(provider);
	await loadProviderModels(provider.id);
};

const handleResetProvider = async () => {
	currentProviderId.value = undefined;
	modelOverrides.value = [];
	await loadConfiguredModels();
};

const handleSelectConfiguredModel = async (model: CatalogItem) => {
	const provider = providers.value.find((item) =>
		model.providerId != null ? String(item.id) === String(model.providerId) : item.provider === model.provider
	);
	if (!provider) {
		message.warning(t('aiModelUi.providerNotFoundForThisModel'));
		return;
	}
	const aggregateGroup = getAggregateProviderGroupByProvider(provider);
	if (aggregateGroup) {
		currentProviderId.value = aggregateGroup.aggregateProvider.id;
		await loadAggregateProviderModels();
		return;
	}
	await handleSelectProvider(provider);
};

const resetProviderForm = () => {
	Object.assign(providerForm, {
		provider: '',
		name: '',
		logoKey: '',
		apiKey: '',
		baseUrl: '',
		providerCapabilities: [...defaultProviderCapabilities],
	});
};

const openProviderDialog = () => {
	resetProviderForm();
	providerDialogVisible.value = true;
};

const handleProviderCodeChange = (provider?: string) => {
	const providerCode = provider?.trim();
	if (!providerCode) {
		return;
	}
	if (!providerForm.name?.trim()) {
		providerForm.name = getProviderLabel(providerCode) || providerCode;
	}
	if (!providerForm.baseUrl?.trim()) {
		providerForm.baseUrl = getProviderDefaultBaseUrl(providerCode);
	}
	providerForm.providerCapabilities = getProviderDefaultCapabilities(providerCode);
};

const getNextProviderSort = () => providers.value.reduce((maxSort, provider) => Math.max(maxSort, provider.providerSort ?? 0), -10) + 10;

const buildProviderPayload = () => {
	const name = providerForm.name.trim();
	const apiKey = providerForm.apiKey?.trim();
	const payload: ProviderForm = {
		...providerForm,
		provider: providerForm.provider,
		name,
		baseUrl: providerForm.baseUrl?.trim(),
		logoKey: providerForm.logoKey?.trim(),
		providerSort: getNextProviderSort(),
		providerCapabilities: normalizeProviderCapabilities(providerForm.providerCapabilities),
	};
	if (apiKey) {
		payload.apiKey = apiKey;
	}
	return payload;
};

const validateProviderForm = () => {
	if (!providerForm.logoKey?.trim()) {
		message.warning(t('aiModelUi.uploadAProviderLogo'));
		return false;
	}
	if (!providerForm.name?.trim()) {
		message.warning(t('aiModelUi.enterAProviderName'));
		return false;
	}
	const apiKey = providerForm.apiKey?.trim();
	const baseUrl = providerForm.baseUrl?.trim();
	if (providerFormApiKeyRequired.value && !apiKey && !baseUrl) {
		message.warning(t('aiModelUi.enterAnApiKeyAndBaseUrl'));
		return false;
	}
	if (providerFormApiKeyRequired.value && !apiKey) {
		message.warning(t('aiModelUi.enterAnApiKey2'));
		return false;
	}
	if (!baseUrl) {
		message.warning(t('aiModelUi.enterABaseUrl2'));
		return false;
	}
	const apiKeyWarning = validateApiKey(apiKey);
	if (apiKeyWarning) {
		message.warning(apiKeyWarning);
		return false;
	}
	providerForm.providerCapabilities = normalizeProviderCapabilities(providerForm.providerCapabilities, []);
	if (!providerForm.providerCapabilities.length) {
		message.warning(t('aiModelUi.selectTheProviderSSupportedCapabilities'));
		return false;
	}
	return true;
};

const saveProvider = async () => {
	trimTextFields(providerForm, ['provider']);
	const codeValid = await providerFormRef.value?.validateField('provider').catch(() => false);
	if (!codeValid || !validateProviderForm()) {
		return;
	}
	providerSaving.value = true;
	try {
		const { data } = await addProvider(buildProviderPayload());
		providerDialogVisible.value = false;
		message.success(t('aiModelUi.addedSuccessfully'));
		await loadProviders(data?.id);
	} catch (error) {
		message.error((error as { msg?: string } | null)?.msg || t('aiModelUi.failedToAddTheProviderTryAgainLater'));
	} finally {
		providerSaving.value = false;
	}
};

const handleOpenProviderFormApiKeyUrl = () => {
	if (!providerFormApiKeyUrl.value) {
		return;
	}
	window.open(providerFormApiKeyUrl.value, '_blank', 'noopener,noreferrer');
};

// ponytail: 后端在事务提交前清模型缓存，存在并发请求用旧数据回填的窗口；
// 变更成功响应后（事务已提交）再补一次 sync 做提交后失效，无需用户手动点「同步缓存」
const syncModelCache = () => sync().catch(() => {});

const handleDeleteProvider = async (provider: ProviderRecord) => {
	if (provider.deletable !== true || provider.id === undefined || provider.id === null) {
		return;
	}
	try {
		await useMessageBox().confirm(t('aiModelUi.deleteProvider2', { name: provider.name || provider.provider }));
	} catch {
		return;
	}
	try {
		await deleteProvider(provider.id);
		message.success(t('aiModelUi.deletedSuccessfully'));
		void syncModelCache();
		await loadProviders();
	} catch (error) {
		message.error((error as { msg?: string } | null)?.msg || t('aiModelUi.failedToDeleteTheProviderTryAgainLater'));
	}
};

const handleProviderChanged = async () => {
	void syncModelCache();
	await loadProviders(currentProviderId.value);
};

const reorderProvidersByIds = (providerIds: Array<string | number>) => {
	const orderMap = new Map(providerIds.map((id, index) => [String(id), index]));
	return [...providers.value].sort(
		(a, b) => (orderMap.get(String(a.id)) ?? providers.value.length) - (orderMap.get(String(b.id)) ?? providers.value.length)
	);
};

const expandProviderSortIds = (providerIds: Array<string | number>) =>
	providerIds.flatMap((id) => {
		const aggregateGroup = getAggregateProviderGroupById(id);
		return aggregateGroup
			? aggregateGroup.members.map((provider) => provider.id).filter((providerId): providerId is string | number => providerId !== undefined)
			: [id];
	});

const handleProviderSort = async (providerIds: Array<string | number>) => {
	if (providerSortSaving.value || providersLoading.value) {
		return;
	}
	const expandedProviderIds = expandProviderSortIds(providerIds);
	if (expandedProviderIds.length !== providers.value.length) {
		message.warning(t('aiModelUi.providerSortScopeIsIncomplete'));
		await loadProviders(currentProviderId.value);
		return;
	}

	const previousProviders = providers.value;
	providers.value = reorderProvidersByIds(expandedProviderIds);
	providerSortSaving.value = true;
	try {
		await sortProviderList({ providerIds: expandedProviderIds });
		message.success(t('aiModelUi.sortOrderSaved'));
		await loadProviders(currentProviderId.value);
	} catch {
		providers.value = previousProviders;
		await loadProviders(currentProviderId.value);
	} finally {
		providerSortSaving.value = false;
	}
};

const handleModelChanged = async () => {
	void syncModelCache();
	if (isAggregateProviderSelected.value) {
		await loadAggregateProviderModels();
	} else if (currentProviderId.value) {
		await loadProviderModels(currentProviderId.value);
	} else {
		await loadConfiguredModels();
	}
};

const handleSync = async () => {
	await sync();
	message.success(t('aiModelUi.cacheSynced'));
};

onMounted(() => {
	loadProviders();
});
</script>

<template>
	<div class="layout-padding">
		<div class="flex h-[calc(100vh-110px)] overflow-hidden rounded-lg border border-[var(--el-border-color-light)] bg-[var(--el-bg-color)]">
			<ProviderSidebar
				:providers="visibleProviders"
				:current-id="currentProviderId"
				:loading="providersLoading"
				:sorting="providerSortSaving"
				:provider-model-keywords="providerModelKeywords"
				@select="handleSelectProvider"
				@sort="handleProviderSort"
				@reset="handleResetProvider"
				@add="openProviderDialog"
				@sync="handleSync"
			/>

			<main class="flex min-w-0 flex-1 flex-col">
				<ProviderCredentialPanel
					v-if="currentProvider && !isAggregateProviderSelected"
					:provider="currentProvider"
					:model-presets="currentProviderModelPresets"
					@saved="handleProviderChanged"
					@delete="handleDeleteProvider"
				/>
				<ModelCatalog
					:provider="currentProvider"
					:items="hasSelectedProvider ? catalogItems : configuredModels"
					:loading="hasSelectedProvider ? modelsLoading : configuredModelsLoading"
					:read-only="!hasSelectedProvider"
					:show-provider="!hasSelectedProvider || isAggregateProviderSelected"
					:provider-records="providerRecordMap"
					:edit-provider-credentials="isAggregateProviderSelected"
					:allow-custom-model="true"
					:custom-model-providers="isAggregateProviderSelected ? currentAggregateMembers : undefined"
					:provider-names="providerNameMap"
					:model-presets="currentProviderModelPresets"
					:model-options-loading="currentProviderModelOptionsLoading"
					@refresh="handleModelChanged"
					@provider-saved="handleProviderChanged"
					@select-model="handleSelectConfiguredModel"
				/>
			</main>
		</div>

		<el-dialog v-model="providerDialogVisible" :title="t('aiModelUi.addProvider')" width="560px">
			<el-form ref="providerFormRef" label-position="top" :model="providerForm">
				<div class="grid grid-cols-[96px_minmax(0,1fr)] gap-x-4">
					<el-form-item class="row-span-5" :label="t('aiModelUi.providerLogo')" required>
						<UploadImage
							v-model:imageUrl="providerForm.logoKey"
							width="72px"
							height="72px"
							border-radius="8px"
							:file-size="2"
							:file-type="['png', 'jpg', 'jpeg', 'svg', 'webp']"
							:drag="false"
							:drag-upload="false"
						/>
					</el-form-item>
					<el-form-item :label="t('aiModelUi.providerCode')" prop="provider" :rules="providerCodeRules">
						<el-input
							v-model="providerForm.provider"
							clearable
							:placeholder="t('aiModelUi.enterLettersOrHyphensForExampleMyProvider')"
							@change="handleProviderCodeChange"
						/>
					</el-form-item>
					<el-form-item :label="t('aiModelUi.providerName')" required>
						<el-input v-model="providerForm.name" :placeholder="t('aiModelUi.forExampleDeepseek')" />
					</el-form-item>
					<el-form-item label="Base URL" required>
						<el-input v-model="providerForm.baseUrl" placeholder="https://api.example.com/v1" />
					</el-form-item>
					<el-form-item label="API Key" :required="providerFormApiKeyRequired">
						<el-input v-model="providerForm.apiKey" type="password" show-password :placeholder="providerFormApiKeyPlaceholder">
							<template v-if="providerFormApiKeyUrl" #append>
								<el-button icon="Link" @click.stop="handleOpenProviderFormApiKeyUrl">{{ t('aiModelUi.getKey') }}</el-button>
							</template>
						</el-input>
					</el-form-item>
					<el-form-item class="col-span-2" :label="t('aiModelUi.supportedCapabilities')" required>
						<el-checkbox-group v-model="providerForm.providerCapabilities">
							<el-checkbox v-for="item in modelTypes" :key="item.value" :value="item.value">{{ item.label }}</el-checkbox>
						</el-checkbox-group>
					</el-form-item>
				</div>
			</el-form>
			<template #footer>
				<el-button @click="providerDialogVisible = false">{{ t('aiModelUi.cancel') }}</el-button>
				<el-button type="primary" :loading="providerSaving" @click="saveProvider">{{ t('aiModelUi.confirm') }}</el-button>
			</template>
		</el-dialog>
	</div>
</template>
