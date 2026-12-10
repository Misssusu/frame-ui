<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { computed, onMounted, ref, shallowRef } from 'vue';
import { Setting } from '@element-plus/icons-vue';
import { listAipptChatModels } from '/@/api/knowledge/aippt';
import type { AipptGenerateFormValue, AipptModelOption } from '/@/types/aippt';
import { isPreviewMode } from '../../utils/previewMock';
import { PREVIEW_AIPPT_MODEL_NAME } from '../mock/previewData';

interface Props {
	disabled?: boolean;
}

interface Emits {
	modelAvailability: [available: boolean];
}

defineProps<Props>();
const emit = defineEmits<Emits>();
const model = defineModel<AipptGenerateFormValue>({ required: true });
const models = ref<AipptModelOption[]>([]);
const loadingModels = shallowRef(false);
const modelErrorKey = shallowRef('');
const modelError = computed(() => (modelErrorKey.value ? t(modelErrorKey.value) : ''));

const availableModels = computed(() => models.value.filter((item) => item.status !== '0' && item.enabled !== '0'));

async function loadModels(): Promise<void> {
	loadingModels.value = true;
	modelErrorKey.value = '';
	try {
		if (isPreviewMode) {
			models.value = [
				{
					id: 'preview-deepseek',
					name: PREVIEW_AIPPT_MODEL_NAME,
					modelName: 'deepseek-v4-flash',
					provider: 'DeepSeek',
					modelType: 'Chat',
					status: '1',
					enabled: '1',
					defaultModel: '1',
				},
			];
		} else {
			const response = await listAipptChatModels();
			models.value = response.data ?? [];
		}
		if (!model.value.modelName && availableModels.value.length) model.value.modelName = availableModels.value[0].name;
		if (!availableModels.value.length) modelErrorKey.value = 'aippt.noChatModelsAreEnabledContactAnAdministratorTo';
	} catch {
		models.value = [];
		modelErrorKey.value = 'aippt.failedToLoadModelList';
	} finally {
		loadingModels.value = false;
		emit('modelAvailability', availableModels.value.length > 0);
	}
}

onMounted(() => void loadModels());
</script>

<template>
	<div class="generation-settings" :class="{ 'is-disabled': disabled }">
		<div class="generation-settings__heading">
			<el-icon><Setting /></el-icon>
			<span>{{ t('aippt.generationSettings') }}</span>
		</div>
		<el-select v-model="model.language" class="generation-settings__language" :disabled="disabled" :aria-label="t('aippt.language')">
			<el-option :label="t('aippt.simplifiedChinese')" value="zh-CN" />
			<el-option label="English" value="en" />
		</el-select>
		<el-select v-model="model.contentStyle" class="generation-settings__style" :disabled="disabled" :aria-label="t('aippt.contentStyle')">
			<el-option :label="t('aippt.general')" value="GENERAL" />
			<el-option :label="t('aippt.academic')" value="ACADEMIC" />
			<el-option :label="t('aippt.workplace')" value="WORKPLACE" />
			<el-option :label="t('aippt.education')" value="EDUCATION" />
			<el-option :label="t('aippt.marketing')" value="MARKETING" />
		</el-select>
		<el-select
			v-model="model.contentPageCount"
			class="generation-settings__pages"
			:disabled="disabled"
			:aria-label="t('aippt.targetContentSlideCount')"
		>
			<el-option v-for="count in [8, 12, 16, 20]" :key="count" :label="t('aippt.contentSlides', { value0: count })" :value="count" />
		</el-select>
		<el-select
			v-model="model.modelName"
			class="generation-settings__model"
			:disabled="disabled"
			:loading="loadingModels"
			:placeholder="modelError || t('aippt.selectAnEnabledModel')"
			:aria-label="t('aippt.generationModel')"
		>
			<el-option v-for="item in availableModels" :key="item.id" :label="item.name" :value="item.name" />
		</el-select>
		<el-button v-if="modelError && !disabled" link type="danger" @click="loadModels">{{ t('aippt.retry') }}</el-button>
	</div>
</template>

<style scoped>
.generation-settings {
	display: flex;
	min-width: 0;
	flex: 1;
	align-items: center;
	justify-content: flex-end;
	gap: 10px;
}

.generation-settings__heading {
	display: flex;
	flex: none;
	align-items: center;
	gap: 7px;
	margin-left: 2px;
	padding-left: 20px;
	border-left: 1px solid var(--el-border-color-light);
	color: var(--el-text-color-regular);
	font-size: 13px;
	white-space: nowrap;
}

.generation-settings__heading .el-icon {
	flex: none;
	color: var(--el-color-primary);
	font-size: 18px;
}

.generation-settings__language {
	width: 142px;
}

.generation-settings__style {
	width: 152px;
}

.generation-settings__pages {
	width: 148px;
}

.generation-settings__model {
	min-width: 220px;
	max-width: 320px;
	flex: 1;
}

.generation-settings.is-disabled {
	opacity: 0.88;
}

@media (max-width: 1280px) {
	.generation-settings {
		width: 100%;
		justify-content: flex-start;
		flex-wrap: wrap;
	}

	.generation-settings__heading {
		padding-left: 0;
		border-left: 0;
	}

	.generation-settings__model {
		max-width: none;
	}
}
</style>
