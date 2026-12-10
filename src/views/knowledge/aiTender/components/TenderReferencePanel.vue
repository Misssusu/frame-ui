<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { computed, shallowRef, watch } from 'vue';
import { Delete, Document, Loading } from '@element-plus/icons-vue';
import type { AiTenderId, AiTenderReference } from '/@/types/aiTender';
import TenderReferencePicker from './TenderReferencePicker.vue';

interface Props {
	references: AiTenderReference[];
	autoIllustration: boolean;
	saving?: boolean;
	disabled?: boolean;
}

interface Emits {
	'save-datasets': [ids: AiTenderId[]];
	'upload-files': [files: File[]];
	remove: [referenceId: AiTenderId];
	'toggle-auto': [enabled: boolean];
}

const props = withDefaults(defineProps<Props>(), { saving: false, disabled: false });
const emit = defineEmits<Emits>();
const datasetIds = shallowRef<AiTenderId[]>([]);
const pendingFiles = shallowRef<File[]>([]);
const datasetReferences = computed(() => props.references.filter((item) => item.referenceType === 'DATASET'));
const fileReferences = computed(() => props.references.filter((item) => item.referenceType === 'FILE'));

watch(
	datasetReferences,
	(values) => {
		datasetIds.value = values.map((item) => String(item.datasetId));
	},
	{ immediate: true }
);

function saveDatasets(): void {
	emit('save-datasets', datasetIds.value);
}

function uploadFiles(): void {
	if (!pendingFiles.value.length) return;
	emit('upload-files', pendingFiles.value);
	pendingFiles.value = [];
}

function statusLabel(reference: AiTenderReference): string {
	if (reference.status === 'PARSING') return t('aiTender.parsing');
	if (reference.status === 'FAILED') return t('aiTender.parseFailed');
	return t('aiTender.ready');
}

function statusType(reference: AiTenderReference): 'success' | 'info' | 'danger' {
	if (reference.status === 'PARSING') return 'info';
	if (reference.status === 'FAILED') return 'danger';
	return 'success';
}
</script>

<template>
	<section class="flex min-h-0 flex-1 flex-col gap-4 overflow-y-auto pr-1">
		<div class="rounded-[10px] border border-[var(--el-border-color-lighter)] bg-[var(--el-bg-color)] p-4">
			<div class="flex items-center justify-between gap-4">
				<div>
					<strong class="block text-sm text-[var(--el-text-color-primary)]">{{ t('aiTender.automaticIllustrations') }}</strong>
					<span class="mt-1 block text-xs text-[var(--el-text-color-secondary)]">{{
						t('aiTender.generateAnInfographicOnlyWhenNewTextContainsA')
					}}</span>
				</div>
				<el-switch
					:model-value="autoIllustration"
					:disabled="disabled || saving"
					inline-prompt
					:active-text="t('aiTender.on')"
					:inactive-text="t('aiTender.off')"
					@update:model-value="emit('toggle-auto', Boolean($event))"
				/>
			</div>
		</div>

		<div class="rounded-[10px] border border-[var(--el-border-color-lighter)] bg-[var(--el-bg-color)] p-4">
			<TenderReferencePicker
				:dataset-ids="datasetIds"
				:files="pendingFiles"
				:disabled="disabled || saving"
				@update:dataset-ids="datasetIds = $event"
				@update:files="pendingFiles = $event"
			/>
			<div class="mt-3 flex justify-end gap-2">
				<el-button :disabled="disabled || saving" @click="saveDatasets">{{ t('aiTender.saveKnowledgeBaseSelection') }}</el-button>
				<el-button type="primary" :disabled="disabled || saving || !pendingFiles.length" @click="uploadFiles">{{
					t('aiTender.uploadSelectedFiles')
				}}</el-button>
			</div>
		</div>

		<div class="rounded-[10px] border border-[var(--el-border-color-lighter)] bg-[var(--el-bg-color)] p-4">
			<div class="mb-3 flex items-center justify-between">
				<h3 class="m-0 text-sm font-semibold text-[var(--el-text-color-primary)]">{{ t('aiTender.currentReferences') }}</h3>
				<span class="text-[11px] text-[var(--el-text-color-placeholder)]">
					{{ t('aiTender.referenceCounts', { datasets: datasetReferences.length, files: fileReferences.length }) }}</span
				>
			</div>
			<div v-if="references.length" class="grid grid-cols-2 gap-2 max-[760px]:grid-cols-1">
				<div
					v-for="reference in references"
					:key="reference.id"
					class="flex min-w-0 items-center gap-3 rounded-lg border border-[var(--el-border-color-extra-light)] bg-[var(--el-fill-color-extra-light)] px-3 py-2.5"
				>
					<span class="grid size-8 shrink-0 place-items-center rounded-md bg-[var(--el-bg-color)] text-[var(--el-color-primary)]">
						<el-icon :class="{ 'is-loading': reference.status === 'PARSING' }">
							<Loading v-if="reference.status === 'PARSING'" />
							<Document v-else />
						</el-icon>
					</span>
					<div class="min-w-0 flex-1">
						<strong class="block truncate text-xs text-[var(--el-text-color-primary)]" :title="reference.datasetName || reference.fileName || ''">
							{{ reference.datasetName || reference.fileName }}
						</strong>
						<span class="mt-0.5 block text-[11px] text-[var(--el-text-color-secondary)]">
							{{ reference.referenceType === 'DATASET' ? t('aiTender.knowledgeBase') : t('aiTender.projectFiles2') }}
						</span>
					</div>
					<el-tag size="small" effect="light" :type="statusType(reference)">{{ statusLabel(reference) }}</el-tag>
					<el-button
						:icon="Delete"
						link
						type="danger"
						:disabled="disabled || saving"
						:aria-label="t('aiTender.deleteReference')"
						@click="emit('remove', reference.id)"
					/>
				</div>
			</div>
			<el-empty v-else :image-size="56" :description="t('aiTender.noReferencesAdded')" />
		</div>
	</section>
</template>
