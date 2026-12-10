<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { ref } from 'vue';
import type { FormInstance, FormRules } from 'element-plus';
import { useMessage } from '/@/hooks/message';
import type { AipptGenerateFormValue } from '/@/types/aippt';
import { DEFAULT_END_TEXT } from '../core/planning';
import RequirementFileUpload from './RequirementFileUpload.vue';

interface Props {
	disabled?: boolean;
	hasOutline?: boolean;
	modelAvailable?: boolean;
}

interface Emits {
	submit: [];
	blank: [];
}

const props = withDefaults(defineProps<Props>(), { disabled: false, hasOutline: false, modelAvailable: false });
const emit = defineEmits<Emits>();
const model = defineModel<AipptGenerateFormValue>({ required: true });
const formRef = ref<FormInstance>();

const rules: FormRules<AipptGenerateFormValue> = {
	title: [
		{
			required: true,
			get message() {
				return t('aippt.enterAPresentationTitle');
			},
			trigger: 'blur',
		},
		{
			max: 255,
			get message() {
				return t('aippt.thePresentationTitleMustNotExceed255Characters');
			},
			trigger: 'blur',
		},
	],
	coverSubtitle: [
		{
			max: 255,
			get message() {
				return t('aippt.theCoverSubtitleMustNotExceed255Characters');
			},
			trigger: 'blur',
		},
	],
	endText: [
		{
			required: true,
			get message() {
				return t('aippt.enterClosingText');
			},
			trigger: 'blur',
		},
	],
	supplement: [
		{
			max: 5000,
			get message() {
				return t('aippt.additionalInstructionsMustNotExceed5000Characters');
			},
			trigger: 'blur',
		},
	],
};

async function handleSubmit(): Promise<void> {
	if (props.disabled || !formRef.value) return;
	if (!model.value.language || !model.value.contentStyle || !model.value.contentPageCount || !props.modelAvailable || !model.value.modelName) {
		useMessage().warning(t('aippt.completeTheGenerationSettingsAtTheTopFirst'));
		return;
	}
	try {
		await formRef.value.validate();
		model.value.title = model.value.title.trim();
		model.value.coverSubtitle = model.value.coverSubtitle.trim();
		model.value.endText = model.value.endText.trim() || DEFAULT_END_TEXT;
		model.value.supplement = model.value.supplement.trim();
		if (!model.value.title) {
			useMessage().warning(t('aippt.enterAPresentationTitle'));
			return;
		}
		emit('submit');
	} catch {
		useMessage().warning(t('aippt.completeTheGenerationSettingsFirst'));
	}
}

function handleRequirementFileParsed(file: { fileName: string }): void {
	if (model.value.title.trim()) return;
	model.value.title = file.fileName.replace(/\.(docx?|txt|md|markdown)$/i, '');
}
</script>

<template>
	<section class="h-full min-h-0 bg-[var(--el-bg-color)]">
		<el-form
			ref="formRef"
			class="flex h-full min-h-0 flex-col"
			:model="model"
			:rules="rules"
			label-position="top"
			:disabled="disabled"
			@submit.prevent="handleSubmit"
		>
			<div class="min-h-0 flex-1 overflow-y-auto px-6 pt-5">
				<section class="border-b border-[var(--el-border-color-lighter)] pb-5">
					<div class="mb-4 flex items-center gap-2">
						<span class="h-4 w-1 rounded-full bg-primary"></span>
						<h2 class="m-0 text-base font-semibold text-[var(--el-text-color-primary)]">{{ t('aippt.basicInformation') }}</h2>
						<span class="text-xs text-[var(--el-text-color-secondary)]">{{ t('aippt.defineThePresentationTopicAndFixedSlideText') }}</span>
					</div>
					<el-form-item :label="t('aippt.presentationTitle')" prop="title">
						<el-input
							v-model="model.title"
							size="large"
							maxlength="255"
							show-word-limit
							:placeholder="t('aippt.exampleEnterpriseAiImplementationMethodsFor2026')"
						/>
					</el-form-item>
					<div class="grid grid-cols-1 gap-x-4 md:grid-cols-2">
						<el-form-item :label="t('aippt.coverSubtitle')" prop="coverSubtitle">
							<el-input v-model="model.coverSubtitle" maxlength="255" :placeholder="t('aippt.optionalUsesThePresentationTitleWhenEmpty')" />
						</el-form-item>
						<el-form-item :label="t('aippt.closingText')" prop="endText">
							<el-input v-model="model.endText" maxlength="255" />
						</el-form-item>
					</div>
				</section>

				<section class="py-5">
					<div class="mb-4 flex items-center gap-2">
						<span class="h-4 w-1 rounded-full bg-primary"></span>
						<h2 class="m-0 text-base font-semibold text-[var(--el-text-color-primary)]">{{ t('aippt.requirementContent') }}</h2>
						<span class="text-xs text-[var(--el-text-color-secondary)]">{{ t('aippt.theOutlineUsesBothTheRequirementFileAndAdditional') }}</span>
					</div>
					<div class="demand-content-grid">
						<el-form-item :label="t('aippt.requirementFileOptional')" class="!mb-0">
							<RequirementFileUpload
								v-model="model.requirementFile"
								class="requirement-upload"
								:disabled="disabled"
								@parsed="handleRequirementFileParsed"
							/>
						</el-form-item>
						<el-form-item :label="t('aippt.additionalInstructions')" prop="supplement" class="!mb-0">
							<el-input
								v-model="model.supplement"
								class="supplement-input"
								type="textarea"
								:rows="7"
								resize="none"
								maxlength="5000"
								show-word-limit
								:placeholder="t('aippt.describeTheAudienceUseCaseKeyContentToneAnd')"
							/>
						</el-form-item>
					</div>
				</section>
			</div>

			<div class="flex shrink-0 items-center justify-end gap-3 border-t border-[var(--el-border-color-lighter)] bg-[var(--el-bg-color)] px-6 py-4">
				<span v-if="!hasOutline" class="mr-auto text-xs text-[var(--el-text-color-secondary)]">{{
					t('aippt.afterGenerationTheOutlineWorkspaceOpensForEditingAnd')
				}}</span>
				<el-button v-if="!hasOutline" :disabled="disabled" @click="emit('blank')">{{ t('aippt.startWithAnEmptyOutline') }}</el-button>
				<el-button native-type="submit" type="primary" size="large" :disabled="disabled || !modelAvailable">
					{{ hasOutline ? t('aippt.regenerateDraftOutline') : t('aippt.generateDraftOutline') }}
				</el-button>
			</div>
		</el-form>
	</section>
</template>

<style scoped>
.demand-content-grid {
	display: grid;
	grid-template-columns: minmax(280px, 0.68fr) minmax(480px, 1.55fr);
	gap: 24px;
}

.requirement-upload {
	min-height: 220px;
}

.supplement-input :deep(.el-textarea__inner) {
	min-height: 220px !important;
}

@media (max-width: 1024px) {
	.demand-content-grid {
		grid-template-columns: 1fr;
	}
}
</style>
