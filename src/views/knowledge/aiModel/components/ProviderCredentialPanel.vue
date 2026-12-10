<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { computed, reactive, ref } from 'vue';
import { watchImmediate } from '@vueuse/core';
import { checkProvider, updateProvider } from '/@/api/knowledge/aiModel';
import { useMessage } from '/@/hooks/message';
import {
	getFirstCheckModel,
	getProviderApiKeyUrl,
	getProviderLabel,
	getProviderLogoUrl,
	isProviderApiKeyRequired,
	normalizeProviderCapabilities,
	validateApiKey,
} from '/@/utils/aiModel';
import type { ProviderModel } from '/@/utils/aiModel';
import type { ProviderForm, ProviderRecord } from '../types';

const props = defineProps<{
	provider: ProviderRecord | null;
	modelPresets?: ProviderModel[];
}>();

const emit = defineEmits<{
	(e: 'saved'): void;
	(e: 'delete', provider: ProviderRecord): void;
}>();

const message = useMessage();
const saving = ref(false);
const checking = ref(false);
const savedBaseUrl = ref('');
const currentProviderKey = ref('');
const pendingSave = ref(false);
const hasStoredApiKey = computed(() => Boolean(props.provider?.hasApiKey ?? props.provider?.apiKey?.trim()));
const apiKeyRequired = computed(() => isProviderApiKeyRequired(form.provider));
const apiKeyPlaceholder = computed(() => {
	if (!apiKeyRequired.value) {
		return t('aiModelUi.optionalForLocalServices');
	}
	return hasStoredApiKey.value ? t('aiModelUi.configuredLeaveEmptyToKeepTheCurrentValue') : t('aiModelUi.enterAnApiKey');
});
const apiKeyUrl = computed(() => getProviderApiKeyUrl(form.provider));

const form = reactive<ProviderForm>({
	provider: '',
	name: '',
	logoKey: '',
	apiKey: '',
	baseUrl: '',
	providerSort: 0,
});

const currentProviderCapabilities = computed(() => normalizeProviderCapabilities(props.provider?.providerCapabilities, []));
const getProviderKey = (provider?: ProviderRecord | null) => String(provider?.id ?? provider?.provider ?? '');

watchImmediate(
	() => props.provider,
	(provider) => {
		const nextProviderKey = getProviderKey(provider);
		const nextSavedBaseUrl = provider?.baseUrl?.trim() || '';
		const providerChanged = nextProviderKey !== currentProviderKey.value;
		const baseUrlClean = (form.baseUrl?.trim() || '') === savedBaseUrl.value;

		currentProviderKey.value = nextProviderKey;
		Object.assign(form, {
			id: provider?.id,
			provider: provider?.provider || '',
			name: provider?.name || '',
			logoKey: provider?.logoKey || '',
			providerSort: provider?.providerSort ?? 0,
		});
		if (providerChanged) {
			form.apiKey = '';
			form.baseUrl = provider?.baseUrl || '';
		} else if (baseUrlClean) {
			form.baseUrl = provider?.baseUrl || '';
		}
		savedBaseUrl.value = nextSavedBaseUrl;
	}
);

const validateCredentialForm = () => {
	const apiKeyWarning = validateApiKey(form.apiKey);
	if (apiKeyWarning) {
		message.warning(apiKeyWarning);
		return false;
	}
	return true;
};

const buildProviderPayload = () => {
	const apiKey = form.apiKey?.trim();
	const payload: ProviderForm = {
		id: form.id,
		provider: form.provider,
		name: form.name,
		logoKey: form.logoKey,
		baseUrl: form.baseUrl?.trim(),
		providerSort: form.providerSort,
		providerCapabilities: props.provider?.providerCapabilities,
		extData: props.provider?.extData,
	};
	if (apiKey) {
		payload.apiKey = apiKey;
	}
	return payload;
};

const hasCredentialChanged = () => Boolean(form.apiKey?.trim()) || (form.baseUrl?.trim() || '') !== savedBaseUrl.value;

const handleSave = async () => {
	if (!props.provider?.id) {
		return;
	}
	if (saving.value) {
		pendingSave.value = true;
		return;
	}
	if (!validateCredentialForm()) {
		return;
	}
	const providerId = props.provider.id;
	const payload = buildProviderPayload();
	saving.value = true;
	let saved = false;
	try {
		await updateProvider(providerId, payload);
		savedBaseUrl.value = payload.baseUrl?.trim() || '';
		if (payload.apiKey && form.apiKey?.trim() === payload.apiKey) {
			form.apiKey = '';
		}
		message.success(t('aiModelUi.savedSuccessfully'));
		emit('saved');
		saved = true;
	} finally {
		saving.value = false;
		if (saved && pendingSave.value) {
			pendingSave.value = false;
			if (hasCredentialChanged()) {
				void handleSave();
			}
		} else if (!saved) {
			pendingSave.value = false;
		}
	}
};

const handleCredentialBlur = async () => {
	if (!hasCredentialChanged()) {
		return;
	}
	await handleSave();
};

const handleOpenApiKeyUrl = () => {
	if (!apiKeyUrl.value) {
		return;
	}
	window.open(apiKeyUrl.value, '_blank', 'noopener,noreferrer');
};

// 一次性连接校验，结果只做即时提示，不持久化
const handleCheck = async () => {
	if (!props.provider?.id) {
		return;
	}
	const checkModel = getFirstCheckModel(form.provider, currentProviderCapabilities.value, props.modelPresets);
	checking.value = true;
	try {
		await checkProvider(props.provider.id, {
			modelType: checkModel?.type,
			modelName: checkModel?.model,
		});
		message.success(t('aiModelUi.connectionParametersAreValid'));
	} finally {
		checking.value = false;
	}
};
</script>

<template>
	<section class="shrink-0 p-4 border-b border-[var(--el-border-color-lighter)] bg-[var(--el-bg-color)]">
		<el-empty v-if="!provider" :image-size="120" :description="t('aiModelUi.selectOrAddAProvider')" />
		<template v-else>
			<div class="flex items-center gap-3 mb-4">
				<img
					class="w-10 h-10 rounded-lg object-contain bg-[var(--el-fill-color-light)]"
					:src="getProviderLogoUrl(form.provider, form.logoKey)"
					:alt="form.name"
				/>
				<div class="grid min-w-0 flex-1 gap-1">
					<strong class="truncate">{{ form.name || getProviderLabel(form.provider) }}</strong>
					<span class="truncate text-xs text-[var(--el-text-color-secondary)]">{{ form.provider }}</span>
				</div>
				<el-button :loading="checking" @click="handleCheck">{{ t('aiModelUi.checkConnection') }}</el-button>
				<el-button v-if="provider?.deletable === true" type="danger" plain :disabled="saving || checking" @click="emit('delete', provider)">
					{{ t('aiModelUi.deleteProvider') }}
				</el-button>
				<el-button type="primary" :loading="saving" @click="handleSave">{{ t('aiModelUi.saveConfiguration') }}</el-button>
			</div>

			<el-form class="grid grid-cols-2 gap-x-3.5" label-position="top" :model="form">
				<el-form-item class="!mb-3.5" label="API Key">
					<el-input
						v-model="form.apiKey"
						type="password"
						show-password
						:placeholder="apiKeyPlaceholder"
						autocomplete="new-password"
						@blur="handleCredentialBlur"
					>
						<template v-if="apiKeyUrl" #append>
							<el-button icon="Link" @click.stop="handleOpenApiKeyUrl">{{ t('aiModelUi.getKey') }}</el-button>
						</template>
					</el-input>
				</el-form-item>
				<el-form-item class="!mb-3.5" label="Base URL">
					<el-input v-model="form.baseUrl" :placeholder="t('aiModelUi.enterABaseUrl')" @blur="handleCredentialBlur">
						<template v-if="form.provider === 'Aliyun'" #append>
							<el-button
								tag="a"
								href="https://bailian.console.aliyun.com/cn-beijing/model/settings/api-key"
								target="_blank"
								rel="noopener noreferrer"
								icon="Link"
								@click.stop
							>
								{{ t('aiModelUi.getBaseUrl') }}
							</el-button>
						</template>
					</el-input>
				</el-form-item>
			</el-form>
		</template>
	</section>
</template>
