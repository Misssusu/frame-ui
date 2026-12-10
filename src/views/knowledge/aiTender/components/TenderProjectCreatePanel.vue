<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { watch, useTemplateRef } from 'vue';
import { UploadFilled } from '@element-plus/icons-vue';
import type { UploadFile, UploadInstance, UploadRawFile } from 'element-plus';
import { useMessage } from '/@/hooks/message';
import type { AiTenderId, AiTenderModelOption, AiTenderProjectType } from '/@/types/aiTender';
import TenderReferencePicker from './TenderReferencePicker.vue';

interface Props {
	models: AiTenderModelOption[];
	loadingModels?: boolean;
	modelError?: string;
	previewMode?: boolean;
	canAdd?: boolean;
	creating?: boolean;
	canSubmit?: boolean;
}

interface Emits {
	submit: [];
	'reload-models': [];
}

withDefaults(defineProps<Props>(), {
	loadingModels: false,
	modelError: '',
	previewMode: false,
	canAdd: false,
	creating: false,
	canSubmit: false,
});
const emit = defineEmits<Emits>();

const selectedFile = defineModel<File | null>('selectedFile', { required: true });
const projectName = defineModel<string>('projectName', { required: true });
const projectType = defineModel<AiTenderProjectType>('projectType', { required: true });
const modelName = defineModel<string>('modelName', { required: true });
const datasetIds = defineModel<AiTenderId[]>('datasetIds', { required: true });
const referenceFiles = defineModel<File[]>('referenceFiles', { required: true });
const autoIllustration = defineModel<boolean>('autoIllustration', { required: true });

const MAX_FILE_SIZE = 50 * 1024 * 1024;
const ACCEPTED_EXTENSIONS = new Set(['doc', 'docx', 'pdf', 'txt', 'md', 'markdown']);
const uploadRef = useTemplateRef<UploadInstance>('uploadRef');

watch(selectedFile, (file) => {
	if (!file) uploadRef.value?.clearFiles();
});

function handleFileChange(uploadFile: UploadFile): void {
	if (!uploadFile.raw) return;
	if (!validateFile(uploadFile.raw)) {
		clearFile();
		return;
	}
	selectedFile.value = uploadFile.raw;
	if (!projectName.value.trim()) projectName.value = uploadFile.name.replace(/\.[^.]+$/, '');
}

function handleExceed(files: File[]): void {
	clearFile();
	const file = files[0];
	if (!file || !validateFile(file)) return;
	uploadRef.value?.handleStart(file as UploadRawFile);
	selectedFile.value = file;
	projectName.value = file.name.replace(/\.[^.]+$/, '');
}

function handleFileRemove(): void {
	selectedFile.value = null;
}

function validateFile(file: File): boolean {
	const extension = file.name.split('.').pop()?.toLowerCase() ?? '';
	if (!ACCEPTED_EXTENSIONS.has(extension)) {
		useMessage().warning(t('aiTender.onlyWordPdfTxtAndMarkdownTenderDocumentsAre'));
		return false;
	}
	if (file.size > MAX_FILE_SIZE) {
		useMessage().warning(t('aiTender.theFileMustNotExceed50Mb'));
		return false;
	}
	if (file.size === 0) {
		useMessage().warning(t('aiTender.theFileIsEmptySelectAnotherFile'));
		return false;
	}
	return true;
}

function clearFile(): void {
	selectedFile.value = null;
	uploadRef.value?.clearFiles();
}

function formatFileSize(size: number): string {
	if (size < 1024) return `${size} B`;
	if (size < 1024 * 1024) return `${Math.ceil(size / 1024)} KB`;
	return `${(size / 1024 / 1024).toFixed(2)} MB`;
}
</script>

<template>
	<section
		class="flex h-full min-h-[720px] min-w-0 flex-col overflow-hidden rounded-xl border border-[var(--el-border-color-lighter)] bg-[var(--el-bg-color)]"
		:class="{ 'opacity-70': !canAdd }"
	>
		<header
			class="flex min-h-16 shrink-0 items-center gap-8 border-b border-[var(--el-border-color-lighter)] px-6 py-2 max-[720px]:flex-col max-[720px]:items-stretch max-[720px]:gap-2 max-[720px]:px-4"
		>
			<div class="flex shrink-0 items-center gap-2">
				<h2 class="m-0 text-xl font-semibold text-[var(--el-text-color-primary)]">{{ t('aiTender.createBidProject') }}</h2>
				<el-tag v-if="previewMode" type="warning" effect="plain">{{ t('aiTender.demoMode') }}</el-tag>
			</div>
			<div class="flex min-w-0 items-center gap-3 max-[720px]:w-full">
				<span class="shrink-0 text-sm font-medium text-[var(--el-text-color-primary)]">{{ t('aiTender.generationModel') }}</span>
				<el-select
					v-model="modelName"
					class="!w-[280px] max-[720px]:!w-full"
					clearable
					:loading="loadingModels"
					:placeholder="modelError || t('aiTender.leaveEmptyToUseTheDefaultSystemModel')"
					:disabled="!canAdd || creating"
					:aria-label="t('aiTender.generationModel')"
				>
					<el-option v-for="item in models" :key="item.id" :label="item.name" :value="item.name" />
				</el-select>
				<el-button v-if="modelError && !loadingModels" class="shrink-0" link type="primary" @click="emit('reload-models')">{{
					t('aiTender.retry')
				}}</el-button>
			</div>
		</header>
		<p v-if="previewMode" class="m-0 border-b border-[var(--el-border-color-extra-light)] px-6 py-2 text-xs text-[var(--el-text-color-secondary)]">
			{{ t('aiTender.redactedSampleContentIsPrefilledCreationAnalysisExtractionOutlines') }}
		</p>

		<div class="step-grid relative grid min-h-0 flex-1 grid-rows-3 px-6 max-[720px]:grid-rows-none max-[720px]:px-4">
			<section
				class="grid min-h-0 grid-cols-[180px_minmax(0,1fr)] gap-6 border-b border-[var(--el-border-color-extra-light)] py-5 max-[860px]:grid-cols-1 max-[860px]:gap-3"
			>
				<header class="relative z-10 grid grid-cols-[28px_minmax(0,1fr)] content-start gap-3">
					<span class="grid size-7 place-items-center rounded-full bg-[var(--el-color-primary)] text-xs font-semibold text-white">1</span>
					<div>
						<h3 class="m-0 flex items-center gap-1 text-base font-semibold text-[var(--el-text-color-primary)]">
							{{ t('aiTender.uploadTenderDocument') }}<i class="not-italic text-[var(--el-color-danger)]">*</i>
						</h3>
						<p class="mb-0 mt-1 text-xs leading-5 text-[var(--el-text-color-secondary)]">
							{{ t('aiTender.uploadTheMainTenderDocumentForThisProject') }}
						</p>
					</div>
				</header>

				<div class="flex w-full max-w-[640px] min-w-0 flex-col">
					<el-upload
						ref="uploadRef"
						drag
						:auto-upload="false"
						:limit="1"
						:show-file-list="false"
						:disabled="!canAdd || creating"
						accept=".doc,.docx,.pdf,.txt,.md,.markdown"
						:on-change="handleFileChange"
						:on-exceed="handleExceed"
						:on-remove="handleFileRemove"
					>
						<div class="grid min-h-32 place-items-center content-center gap-1 px-4 py-3 text-[var(--el-color-primary)]">
							<span class="flex max-w-full items-center gap-2">
								<el-icon :size="18"><UploadFilled /></el-icon>
								<strong class="truncate text-sm text-[var(--el-text-color-primary)]">
									{{ selectedFile ? selectedFile.name : t('aiTender.clickOrDragAFileHereToUpload') }}
								</strong>
							</span>
							<span class="text-xs text-[var(--el-text-color-secondary)]">
								{{
									selectedFile
										? t('aiTender.awaitingUpload', { value0: formatFileSize(selectedFile.size) })
										: t('aiTender.wordPdfTxtAndMarkdownMaximum50Mb')
								}}
							</span>
						</div>
					</el-upload>
				</div>
			</section>

			<section
				class="grid min-h-0 grid-cols-[180px_minmax(0,1fr)] gap-6 border-b border-[var(--el-border-color-extra-light)] py-5 max-[860px]:grid-cols-1 max-[860px]:gap-3"
			>
				<header class="relative z-10 grid grid-cols-[28px_minmax(0,1fr)] content-start gap-3">
					<span class="grid size-7 place-items-center rounded-full bg-[var(--el-color-primary)] text-xs font-semibold text-white">2</span>
					<div>
						<h3 class="m-0 flex items-center gap-1 text-base font-semibold text-[var(--el-text-color-primary)]">
							{{ t('aiTender.enterTenderInformation') }}<i class="not-italic text-[var(--el-color-danger)]">*</i>
						</h3>
					</div>
				</header>

				<div class="grid min-w-0 grid-cols-2 content-start gap-5 max-[720px]:grid-cols-1">
					<el-input
						v-model="projectName"
						class="w-full"
						maxlength="120"
						show-word-limit
						:placeholder="t('aiTender.enterAProjectName')"
						:disabled="!canAdd || creating"
						:aria-label="t('aiTender.projectName')"
					/>
					<el-select v-model="projectType" class="w-full" :disabled="!canAdd || creating" :aria-label="t('aiTender.projectType')">
						<el-option :label="t('aiTender.construction')" value="ENGINEERING" />
						<el-option :label="t('aiTender.goods')" value="GOODS" />
						<el-option :label="t('aiTender.services')" value="SERVICE" />
						<el-option :label="t('aiTender.other')" value="OTHER" />
					</el-select>
				</div>
			</section>

			<section class="grid min-h-0 grid-cols-[180px_minmax(0,1fr)] gap-6 py-5 max-[860px]:grid-cols-1 max-[860px]:gap-3">
				<header class="relative z-10 grid grid-cols-[28px_minmax(0,1fr)] content-start gap-3">
					<span class="grid size-7 place-items-center rounded-full bg-[var(--el-color-primary)] text-xs font-semibold text-white">3</span>
					<div>
						<div class="flex items-center gap-2">
							<h3 class="m-0 text-base font-semibold text-[var(--el-text-color-primary)]">{{ t('aiTender.addKnowledgeBaseFiles') }}</h3>
							<span class="text-[11px] text-[var(--el-text-color-placeholder)]">{{ t('aiTender.optional') }}</span>
						</div>
					</div>
				</header>

				<TenderReferencePicker v-model:dataset-ids="datasetIds" v-model:files="referenceFiles" compact :disabled="!canAdd || creating" />
			</section>
		</div>

		<footer
			class="grid min-h-[86px] shrink-0 grid-cols-[minmax(0,1fr)_minmax(220px,.75fr)] items-center gap-6 border-t border-[var(--el-border-color-lighter)] px-6 py-3 max-[720px]:grid-cols-1 max-[720px]:gap-3 max-[720px]:px-4"
		>
			<div class="flex min-w-0 items-center justify-between gap-4">
				<div class="min-w-0">
					<strong class="block text-sm text-[var(--el-text-color-primary)]">{{ t('aiTender.automaticIllustrations') }}</strong>
					<span class="mt-0.5 block truncate text-[11px] text-[var(--el-text-color-secondary)]">{{
						t('aiTender.offByDefaultGeneratesOnlyForNewTextSuitable')
					}}</span>
				</div>
				<el-switch
					v-model="autoIllustration"
					:disabled="!canAdd || creating"
					inline-prompt
					:active-text="t('aiTender.on')"
					:inactive-text="t('aiTender.off')"
				/>
			</div>
			<div>
				<el-button class="!w-full" type="primary" size="large" :loading="creating" :disabled="!canSubmit" @click="emit('submit')">{{
					t('aiTender.createProject')
				}}</el-button>
				<p v-if="!canAdd" class="mb-0 mt-1 text-center text-xs text-[var(--el-color-warning)]">
					{{ t('aiTender.thisAccountCannotCreateBidProjects') }}
				</p>
			</div>
		</footer>
	</section>
</template>

<style scoped>
.step-grid::before {
	position: absolute;
	top: 34px;
	bottom: calc(100% / 3 - 34px);
	left: 37px;
	border-left: 1px dashed var(--el-color-primary-light-7);
	content: '';
}

:deep(.el-upload),
:deep(.el-upload-dragger) {
	width: 100%;
}

:deep(.el-upload-dragger) {
	border-color: var(--el-color-primary-light-7);
	background: var(--el-fill-color-lighter);
	border-radius: 8px;
	padding: 0;
}

:deep(.el-upload-dragger:hover) {
	border-color: var(--el-color-primary);
}

@media (max-width: 720px) {
	.step-grid::before {
		display: none;
	}
}
</style>
