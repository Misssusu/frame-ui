<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { computed, onMounted, shallowRef } from 'vue';
import { Collection, Delete, FolderOpened, UploadFilled } from '@element-plus/icons-vue';
import type { UploadFile, UploadFiles } from 'element-plus';
import { fetchDataList } from '/@/api/knowledge/aiDataset';
import { useMessage } from '/@/hooks/message';
import type { AiTenderDatasetOption, AiTenderId } from '/@/types/aiTender';
import { isPreviewMode } from '../../utils/previewMock';

interface Props {
	datasetIds: AiTenderId[];
	files: File[];
	disabled?: boolean;
	compact?: boolean;
}

interface Emits {
	'update:dataset-ids': [ids: AiTenderId[]];
	'update:files': [files: File[]];
}

const props = withDefaults(defineProps<Props>(), { disabled: false, compact: false });
const emit = defineEmits<Emits>();

const MAX_FILE_COUNT = 20;
const MAX_FILE_BYTES = 50 * 1024 * 1024;
const ACCEPTED_EXTENSIONS = new Set(['doc', 'docx', 'pdf', 'txt', 'md', 'markdown']);
const datasets = shallowRef<AiTenderDatasetOption[]>([]);
const loadingDatasets = shallowRef(false);
const totalBytes = computed(() => props.files.reduce((total, file) => total + file.size, 0));

onMounted(() => void loadDatasets());

async function loadDatasets(): Promise<void> {
	loadingDatasets.value = true;
	try {
		if (isPreviewMode) {
			datasets.value = [
				{
					id: 'preview-dataset-product',
					name: t('aiTender.domesticTerminalProductKnowledgeBase'),
					get description() {
						return t('aiTender.demoProductSpecificationsAndTestMaterials');
					},
					units: 36,
				},
				{
					id: 'preview-dataset-service',
					name: t('aiTender.implementationAndAfterSalesServiceCaseLibrary'),
					get description() {
						return t('aiTender.demoImplementationAndOperationsPlan');
					},
					units: 18,
				},
				{
					id: 'preview-dataset-company',
					name: t('aiTender.companyQualificationsAndProjectRecordsLibrary'),
					get description() {
						return t('aiTender.demoQualificationsAndProjectRecords');
					},
					units: 24,
				},
			];
			return;
		}
		const response = await fetchDataList();
		const values = Array.isArray(response.data) ? response.data : [];
		datasets.value = values.map((item: Record<string, unknown>) => ({
			id: String(item.id),
			name: String(item.name ?? t('aiTender.untitledKnowledgeBase')),
			description: item.description == null ? null : String(item.description),
			units: item.units == null ? null : Number(item.units),
		}));
	} catch {
		datasets.value = [];
	} finally {
		loadingDatasets.value = false;
	}
}

function updateDatasets(ids: Array<string | number>): void {
	emit('update:dataset-ids', ids.map(String));
}

function handleFileChange(uploadFile: UploadFile, uploadFiles: UploadFiles): void {
	if (!uploadFile.raw) return;
	const candidates = uploadFiles.reduce<File[]>((files, item) => {
		if (item.raw) files.push(item.raw);
		return files;
	}, []);
	if (candidates.length > MAX_FILE_COUNT) {
		useMessage().warning(t('aiTender.selectAtMostReferencesPerProject', { value0: MAX_FILE_COUNT }));
		return;
	}
	const invalid = candidates.find((file) => !validateFile(file));
	if (invalid) return;
	const unique = new Map<string, File>();
	for (const file of candidates) unique.set(`${file.name}:${file.size}:${file.lastModified}`, file);
	emit('update:files', [...unique.values()]);
}

function validateFile(file: File): boolean {
	const extension = file.name.split('.').pop()?.toLowerCase() ?? '';
	if (!ACCEPTED_EXTENSIONS.has(extension)) {
		useMessage().warning(t('aiTender.referencesSupportOnlyWordPdfTxtAndMarkdown'));
		return false;
	}
	if (!file.size || file.size > MAX_FILE_BYTES) {
		useMessage().warning(t('aiTender.eachReferenceMustContainContentAndMustNotExceed'));
		return false;
	}
	return true;
}

function removeFile(index: number): void {
	emit(
		'update:files',
		props.files.filter((_, fileIndex) => fileIndex !== index)
	);
}

function formatFileSize(size: number): string {
	if (size < 1024 * 1024) return `${Math.ceil(size / 1024)} KB`;
	return `${(size / 1024 / 1024).toFixed(1)} MB`;
}
</script>

<template>
	<section class="reference-picker" :class="{ 'flex h-full min-h-0 flex-col': compact }">
		<div v-if="!compact" class="mb-3 flex items-baseline justify-between gap-3">
			<div>
				<h3 class="m-0 text-sm font-semibold text-[var(--el-text-color-primary)]">{{ t('aiTender.relatedReferences') }}</h3>
				<p class="mb-0 mt-1 text-xs text-[var(--el-text-color-secondary)]">{{ t('aiTender.usedOnlyForOutlinesAndChapterWritingTenderAnalysis') }}</p>
			</div>
			<span class="shrink-0 text-[11px] text-[var(--el-text-color-placeholder)]">{{ t('aiTender.optional') }}</span>
		</div>

		<div
			class="grid min-h-0 grid-cols-2 gap-3 max-[720px]:grid-cols-1"
			:class="compact ? 'flex-1 content-center divide-x divide-[var(--el-border-color-extra-light)] max-[720px]:divide-x-0 max-[720px]:divide-y' : ''"
		>
			<div
				class="min-w-0"
				:class="
					compact
						? 'flex flex-col justify-center pr-5 max-[720px]:pb-4 max-[720px]:pr-0'
						: 'rounded-lg border border-[var(--el-border-color-lighter)] bg-[var(--el-fill-color-extra-light)] p-3'
				"
			>
				<div class="mb-3 flex items-center gap-2">
					<span v-if="!compact" class="grid size-8 place-items-center rounded-md bg-[var(--el-color-primary-light-9)] text-[var(--el-color-primary)]">
						<el-icon><Collection /></el-icon>
					</span>
					<strong class="block text-sm text-[var(--el-text-color-primary)]">{{ t('aiTender.selectFromKnowledgeBase') }}</strong>
				</div>
				<el-select
					:model-value="datasetIds"
					multiple
					filterable
					collapse-tags
					collapse-tags-tooltip
					:loading="loadingDatasets"
					:disabled="disabled"
					:placeholder="t('aiTender.selectKnowledgeBase')"
					class="w-full"
					@update:model-value="updateDatasets"
				>
					<el-option v-for="dataset in datasets" :key="dataset.id" :value="dataset.id" :label="dataset.name">
						<div class="flex items-center justify-between gap-3">
							<span class="truncate">{{ dataset.name }}</span>
							<small v-if="dataset.units != null" class="text-[var(--el-text-color-placeholder)]">{{
								t('aiTender.referenceFileCount', { count: dataset.units })
							}}</small>
						</div>
					</el-option>
				</el-select>
			</div>

			<div
				class="min-w-0"
				:class="
					compact
						? 'flex flex-col justify-center pl-5 max-[720px]:pl-0 max-[720px]:pt-4'
						: 'rounded-lg border border-[var(--el-border-color-lighter)] bg-[var(--el-fill-color-extra-light)] p-3'
				"
			>
				<div class="mb-3 flex items-center gap-2">
					<span v-if="!compact" class="grid size-8 place-items-center rounded-md bg-[var(--el-color-primary-light-9)] text-[var(--el-color-primary)]">
						<el-icon><FolderOpened /></el-icon>
					</span>
					<strong class="block text-sm text-[var(--el-text-color-primary)]">{{ t('aiTender.uploadReferences') }}</strong>
				</div>
				<el-upload
					class="w-full"
					multiple
					:auto-upload="false"
					:show-file-list="false"
					:limit="MAX_FILE_COUNT"
					:disabled="disabled"
					accept=".doc,.docx,.pdf,.txt,.md,.markdown"
					:on-change="handleFileChange"
				>
					<el-button class="!w-full" :icon="UploadFilled" :disabled="disabled">{{ t('aiTender.selectFile') }}</el-button>
				</el-upload>
			</div>
		</div>

		<div
			v-if="files.length"
			class="mt-2.5 rounded-lg border border-dashed border-[var(--el-border-color)] px-3 py-2"
			:class="{ 'max-h-24 shrink-0 overflow-y-auto': compact }"
		>
			<div class="mb-1.5 flex items-center justify-between text-[11px] text-[var(--el-text-color-secondary)]">
				<span>{{ t('aiTender.selectedReferenceCount', { count: files.length }) }}</span>
				<span>{{ formatFileSize(totalBytes) }}</span>
			</div>
			<div class="flex max-h-24 flex-col gap-1 overflow-y-auto">
				<div v-for="(file, index) in files" :key="`${file.name}:${file.lastModified}`" class="flex items-center gap-2 text-xs">
					<span class="min-w-0 flex-1 truncate text-[var(--el-text-color-regular)]" :title="file.name">{{ file.name }}</span>
					<span class="shrink-0 text-[var(--el-text-color-placeholder)]">{{ formatFileSize(file.size) }}</span>
					<el-button :icon="Delete" link type="danger" :disabled="disabled" :aria-label="t('aiTender.removeFile')" @click="removeFile(index)" />
				</div>
			</div>
		</div>
	</section>
</template>
