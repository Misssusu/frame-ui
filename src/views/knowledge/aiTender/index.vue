<script setup lang="ts" name="AiTenderProjectList">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { computed, onMounted, shallowRef } from 'vue';
import { watchImmediate } from '@vueuse/core';
import { useRoute } from 'vue-router';
import { FolderOpened, Refresh, Search } from '@element-plus/icons-vue';
import { listAiTenderChatModels } from '/@/api/knowledge/aiTender';
import type { AiTenderModelOption, AiTenderProjectStatus, AiTenderProjectType } from '/@/types/aiTender';
import PagePagination from '/@/components/Pagination/index.vue';
import { isPreviewMode } from '../utils/previewMock';
import TenderProjectCard from './components/TenderProjectCard.vue';
import TenderProjectCreatePanel from './components/TenderProjectCreatePanel.vue';
import AiTenderWorkspaceView from './workspace.vue';
import { useAiTenderProjects } from './composables/useAiTenderProjects';
import { createPreviewTenderFile, PREVIEW_TENDER_MODEL, PREVIEW_TENDER_PROJECT_NAME } from './mock/previewTender';

const MODEL_FLAG_ENABLED: NonNullable<AiTenderModelOption['enabled']> = '1';
const MODEL_FLAG_DISABLED: NonNullable<AiTenderModelOption['enabled']> = '0';

const route = useRoute();
const selectedFile = shallowRef<File | null>(null);
const projectName = shallowRef('');
const projectType = shallowRef<AiTenderProjectType>('ENGINEERING');
const modelName = shallowRef('');
const models = shallowRef<AiTenderModelOption[]>([]);
const loadingModels = shallowRef(false);
const modelErrorKey = shallowRef('');
const modelError = computed(() => (modelErrorKey.value ? t(modelErrorKey.value) : ''));
const selectedDatasetIds = shallowRef<string[]>([]);
const referenceFiles = shallowRef<File[]>([]);
const autoIllustration = shallowRef(false);
const projectId = computed(() => (route.query.id ? String(route.query.id) : null));

const {
	projects,
	loading,
	creating,
	deletingIds,
	filters,
	pagination,
	canAdd,
	canEdit,
	canDelete,
	loadProjects,
	createProject,
	openProject,
	removeProject,
	search,
	reset,
	changeSize,
	changePage,
} = useAiTenderProjects();

const statusOptions: Array<{ label: string; value: AiTenderProjectStatus }> = [
	{
		get label() {
			return t('aiTender.awaitingAnalysis');
		},
		value: 'UPLOADED',
	},
	{
		get label() {
			return t('aiTender.analyzing');
		},
		value: 'INTERPRETING',
	},
	{
		get label() {
			return t('aiTender.analyzed');
		},
		value: 'INTERPRETED',
	},
	{
		get label() {
			return t('aiTender.extractingResponseItems');
		},
		value: 'EXTRACTING',
	},
	{
		get label() {
			return t('aiTender.responseItemsNeedConfirmation');
		},
		value: 'REQUIREMENTS_READY',
	},
	{
		get label() {
			return t('aiTender.generatingOutline');
		},
		value: 'OUTLINING',
	},
	{
		get label() {
			return t('aiTender.outlineNeedsConfirmation');
		},
		value: 'OUTLINE_READY',
	},
	{
		get label() {
			return t('aiTender.writing');
		},
		value: 'WRITING',
	},
	{
		get label() {
			return t('aiTender.bidDraft');
		},
		value: 'DRAFT_READY',
	},
	{
		get label() {
			return t('aiTender.checking');
		},
		value: 'CHECKING',
	},
	{
		get label() {
			return t('aiTender.checkComplete');
		},
		value: 'CHECKED',
	},
	{
		get label() {
			return t('aiTender.processingFailed');
		},
		value: 'FAILED',
	},
];

const availableModels = computed(() => models.value.filter((item) => item.status !== MODEL_FLAG_DISABLED && item.enabled !== MODEL_FLAG_DISABLED));
const canSubmit = computed(() => canAdd.value && Boolean(selectedFile.value && projectName.value.trim()) && !creating.value);

watchImmediate(projectId, (id) => {
	if (!id) {
		applyPreviewDefaults();
		void loadProjects();
	}
});

onMounted(() => void loadModels());

async function loadModels(): Promise<void> {
	loadingModels.value = true;
	modelErrorKey.value = '';
	try {
		if (isPreviewMode) {
			models.value = [
				{
					id: 'preview-tender-model',
					name: PREVIEW_TENDER_MODEL,
					status: MODEL_FLAG_ENABLED,
					enabled: MODEL_FLAG_ENABLED,
					defaultModel: MODEL_FLAG_ENABLED,
				},
			];
			modelName.value = PREVIEW_TENDER_MODEL;
			return;
		}
		const response = await listAiTenderChatModels();
		models.value = response.data ?? [];
		const preferred = availableModels.value.find((item) => item.defaultModel === MODEL_FLAG_ENABLED) ?? availableModels.value[0];
		if (!modelName.value && preferred) modelName.value = preferred.name;
		if (!availableModels.value.length) modelErrorKey.value = 'aiTender.noModelsAreEnabledTheDefaultSystemModelWill';
	} catch {
		models.value = [];
		modelErrorKey.value = 'aiTender.failedToLoadModelListTheDefaultSystemModel';
	} finally {
		loadingModels.value = false;
	}
}

function applyPreviewDefaults(): void {
	if (!isPreviewMode) return;
	if (!selectedFile.value) selectedFile.value = createPreviewTenderFile();
	if (!projectName.value.trim()) projectName.value = PREVIEW_TENDER_PROJECT_NAME;
	projectType.value = 'GOODS';
}

function clearFile(): void {
	selectedFile.value = null;
}

async function submitProject(): Promise<void> {
	const file = selectedFile.value;
	if (!file || !projectName.value.trim()) return;
	const created = await createProject({
		file,
		projectName: projectName.value.trim(),
		projectType: projectType.value,
		modelName: modelName.value.trim() || undefined,
		autoIllustration: autoIllustration.value,
		datasetIds: selectedDatasetIds.value,
		referenceFiles: referenceFiles.value,
	});
	if (created) {
		clearFile();
		selectedDatasetIds.value = [];
		referenceFiles.value = [];
		autoIllustration.value = false;
	}
}
</script>

<template>
	<AiTenderWorkspaceView v-if="projectId" :project-id="projectId" />
	<div v-else class="layout-padding">
		<div
			class="layout-padding-auto layout-padding-view box-border flex h-full min-h-0 flex-col !overflow-x-hidden !overflow-y-auto !p-6 max-[720px]:!p-3"
		>
			<div class="grid min-h-[720px] flex-1 grid-cols-[minmax(660px,1.15fr)_minmax(460px,.85fr)] items-stretch gap-5 max-[1280px]:grid-cols-1">
				<TenderProjectCreatePanel
					v-model:selected-file="selectedFile"
					v-model:project-name="projectName"
					v-model:project-type="projectType"
					v-model:model-name="modelName"
					v-model:dataset-ids="selectedDatasetIds"
					v-model:reference-files="referenceFiles"
					v-model:auto-illustration="autoIllustration"
					:models="availableModels"
					:loading-models="loadingModels"
					:model-error="modelError"
					:preview-mode="isPreviewMode"
					:can-add="canAdd"
					:creating="creating"
					:can-submit="canSubmit"
					@reload-models="loadModels"
					@submit="submitProject"
				/>

				<section
					class="flex h-full min-h-[720px] min-w-0 flex-col rounded-xl border border-[var(--el-border-color-lighter)] bg-[var(--el-bg-color)] p-6 max-[1280px]:h-auto max-[720px]:p-4"
				>
					<div class="flex flex-col gap-4 border-b border-[var(--el-border-color-extra-light)] pb-5">
						<h2 class="m-0 text-xl font-semibold text-[var(--el-text-color-primary)]">{{ t('aiTender.recentProjects') }}</h2>
						<div class="grid grid-cols-[minmax(0,1fr)_150px_32px] items-center gap-2 max-[720px]:grid-cols-1">
							<el-input
								v-model="filters.projectName"
								clearable
								:placeholder="t('aiTender.searchProjectNames')"
								:prefix-icon="Search"
								@clear="search"
								@keyup.enter="search"
							/>
							<el-select v-model="filters.status" clearable :placeholder="t('aiTender.allStatuses')" @change="search">
								<el-option v-for="option in statusOptions" :key="option.value" :label="option.label" :value="option.value" />
							</el-select>
							<el-button :icon="Refresh" :loading="loading" :aria-label="t('aiTender.refreshProject')" @click="loadProjects" />
						</div>
					</div>
					<el-button v-if="filters.projectName || filters.status" class="mt-2 self-end" link type="primary" @click="reset">{{
						t('aiTender.clearFilters')
					}}</el-button>

					<main v-loading="loading" class="min-h-0 flex-1 overflow-y-auto pr-1 pt-5" aria-live="polite">
						<div v-if="projects.length" class="flex flex-col gap-4">
							<TenderProjectCard
								v-for="project in projects"
								:key="project.id"
								:project="project"
								:can-edit="canEdit"
								:can-delete="canDelete"
								:deleting="deletingIds.has(project.id)"
								@open="openProject"
								@delete="removeProject"
							/>
						</div>
						<div
							v-else-if="!loading"
							class="grid min-h-[360px] place-items-center content-center gap-2.5 text-center text-[var(--el-text-color-secondary)]"
						>
							<span class="grid h-16 w-16 place-items-center rounded-xl bg-[var(--el-fill-color-light)] text-[var(--el-color-primary)]"
								><el-icon :size="30"><FolderOpened /></el-icon
							></span>
							<strong class="text-[var(--el-text-color-primary)]">{{ t('aiTender.noBidProjects') }}</strong>
							<p class="m-0 text-[13px]">{{ t('aiTender.uploadATenderDocumentToCreateAProject') }}</p>
						</div>
					</main>

					<footer
						v-if="pagination.total > 0"
						class="mt-5 flex shrink-0 items-center justify-between gap-4 border-t border-[var(--el-border-color-extra-light)] pt-5 max-[720px]:flex-col"
					>
						<span class="text-sm text-[var(--el-text-color-secondary)]">{{ t('aiTender.projectCount', { count: pagination.total }) }}</span>
						<PagePagination
							:current="pagination.current"
							:size="pagination.size"
							:total="pagination.total"
							:page-sizes="pagination.pageSizes"
							layout="sizes, prev, pager, next, jumper"
							@size-change="changeSize"
							@current-change="changePage"
						/>
					</footer>
				</section>
			</div>
		</div>
	</div>
</template>
