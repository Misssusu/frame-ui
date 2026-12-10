<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { MagicStick } from '@element-plus/icons-vue';
import { useWindowSize } from '@vueuse/core';
import type { FormInstance, FormRules } from 'element-plus';
import AiEditor from '/@/components/AiEditor/index.vue';
import ModelList from '/@/components/ModelList/index.vue';
import { AiModelType } from '/@/utils/aiModel';
import type { ReportDictOption, ReportGenerateForm } from '../types';

interface Props {
	formLoading: boolean;
	isGenerating: boolean;
	promptLoaded: boolean;
	promptPlaceholder: string;
	yesNoOptions: ReportDictOption[];
}

defineProps<Props>();

const form = defineModel<ReportGenerateForm>({ required: true });

const emit = defineEmits<{
	cancel: [];
	submit: [];
}>();

const formRef = useTemplateRef<FormInstance>('formRef');
const { height: windowHeight } = useWindowSize();
const editorContentHeight = computed(() => Math.max(260, windowHeight.value - 650));

const rules = computed<FormRules<ReportGenerateForm>>(() => ({
	model: [{ required: true, message: t('knowledgeAiReport.selectAModel'), trigger: 'change' }],
	prompt: [{ required: true, whitespace: true, message: t('knowledgeAiReport.enterAPrompt'), trigger: 'blur' }],
	polish: [{ required: true, message: t('knowledgeAiReport.selectWhetherToUseAiEditing'), trigger: 'change' }],
}));

const handleModelChange = (model: { name: string } | null) => {
	form.value.model = model?.name || '';
};

const validate = () => formRef.value?.validate().catch(() => false) ?? Promise.resolve(false);
const resetFields = () => formRef.value?.resetFields();

defineExpose({ resetFields, validate });
</script>

<template>
	<section class="report-panel flex min-h-[640px] min-w-0 flex-col overflow-hidden rounded-xl border border-base-300/70 bg-base-100 lg:min-h-0">
		<header class="flex h-14 flex-none items-center gap-4 border-b border-base-300/70 px-5 sm:px-6">
			<h2 class="text-base font-semibold text-base-content">{{ t('knowledgeAiReport.reportSettings') }}</h2>
			<p class="text-sm text-base-content/45">{{ t('knowledgeAiReport.setTheGenerationMethodAndContentRequirements') }}</p>
		</header>

		<el-form
			ref="formRef"
			v-loading="formLoading"
			class="flex min-h-0 flex-1 flex-col"
			:hide-required-asterisk="true"
			:model="form"
			:rules="rules"
			label-position="top"
			@submit.prevent
		>
			<div class="grid flex-none grid-cols-1 gap-5 border-b border-base-300/70 px-5 py-5 sm:px-6 md:grid-cols-[minmax(0,1fr)_180px]">
				<el-form-item class="mb-0" :label="t('knowledgeAiReport.model')" prop="model">
					<div class="w-full" :class="{ 'pointer-events-none opacity-60': isGenerating }">
						<ModelList :model-type="[AiModelType.Chat]" @update:model="handleModelChange" />
					</div>
				</el-form-item>

				<el-form-item class="mb-0" :label="t('knowledgeAiReport.aiEditing')" prop="polish">
					<el-radio-group
						v-model="form.polish"
						class="grid w-full grid-cols-2 overflow-hidden rounded-lg border border-base-300/70 px-0.5"
						:disabled="isGenerating"
					>
						<el-radio-button v-for="item in yesNoOptions" :key="item.value" class="w-full" :value="item.value">
							{{ item.label }}
						</el-radio-button>
					</el-radio-group>
				</el-form-item>
			</div>

			<div class="flex min-h-0 flex-1 flex-col px-5 py-5 sm:px-6">
				<el-form-item class="report-prompt-form-item" :label="t('knowledgeAiReport.prompt')" prop="prompt">
					<AiEditor
						v-if="promptLoaded"
						v-model="form.prompt"
						class="report-prompt-editor w-full"
						:disabled="isGenerating"
						:max-height="editorContentHeight"
						:min-height="editorContentHeight"
						:placeholder="promptPlaceholder"
						output="text"
					/>
					<div v-else class="flex min-h-80 w-full items-center justify-center rounded-lg border border-base-300/70 bg-base-200/30">
						<span class="loading loading-spinner loading-sm text-primary"></span>
						<span class="ml-2 text-sm text-base-content/55"> {{ t('knowledgeAiReport.loading') }} </span>
					</div>
				</el-form-item>
			</div>

			<footer class="flex flex-none flex-wrap items-center gap-3 border-t border-base-300/70 px-5 py-6 sm:px-6">
				<button type="button" class="btn btn-outline h-11 min-h-11 min-w-28 font-normal" :disabled="isGenerating" @click="emit('cancel')">
					{{ t('knowledgeAiReport.cancel') }}
				</button>
				<p class="ml-auto text-xs text-base-content/45">{{ t('knowledgeAiReport.generationTakesApproximately1020Seconds') }}</p>
				<button
					type="button"
					class="btn btn-primary h-11 min-h-11 min-w-48 gap-2 text-primary-content"
					:disabled="isGenerating"
					@click="emit('submit')"
				>
					<span v-if="isGenerating" class="loading loading-spinner loading-xs"></span>
					<el-icon v-else><MagicStick /></el-icon>
					{{ isGenerating ? t('knowledgeAiReport.generating') : t('knowledgeAiReport.generateReport') }}
				</button>
			</footer>
		</el-form>
	</section>
</template>

<style scoped>
.report-panel {
	box-shadow: 0 1px 2px rgb(15 23 42 / 4%);
}

.report-prompt-form-item {
	margin-bottom: 0;
	min-height: 0;
}

.report-prompt-form-item :deep(.el-form-item__content) {
	display: block;
	min-height: 0;
	width: 100%;
}

.report-prompt-editor {
	border-color: var(--el-border-color-light) !important;
	box-shadow: none !important;
}

:deep(.el-radio-button__inner) {
	height: 2.25rem;
	border: 0 !important;
	background: transparent;
	box-shadow: none !important;
	width: 100%;
}

:deep(.el-radio-button:first-child .el-radio-button__inner) {
	border-radius: 10px 0 0 10px;
}

:deep(.el-radio-button:last-child .el-radio-button__inner) {
	border-radius: 0 10px 10px 0;
}

:global(.report-generator-drawer .el-radio-button.is-active .el-radio-button__inner) {
	background: var(--el-color-primary-light-9) !important;
	box-shadow: inset 0 0 0 1px var(--el-color-primary) !important;
	color: var(--el-color-primary) !important;
}
</style>
