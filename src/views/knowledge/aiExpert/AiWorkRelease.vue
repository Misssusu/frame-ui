<script setup lang="ts">
import {
	AI_WORK_PLATFORM,
	AI_WORK_RELEASE_STATUS,
	AI_WORK_PACKAGE_TYPE,
	AI_WORK_UPLOAD_ACCEPT,
	AI_WORK_UPLOAD_PATTERN,
	AI_WORK_MAX_UPLOAD_SIZE,
	AI_WORK_MAX_NOTES_LENGTH,
} from '/@/api/knowledge/ai-work-release.constants';
import AiWorkInstallLink from './AiWorkInstallLink.vue';
import { i18n } from '/@/i18n';
import { computed, reactive, ref } from 'vue';
import { useAsyncState } from '@vueuse/core';
import { useTable } from '/@/hooks/table';
import {
	deleteAiWorkRelease,
	fetchAiWorkReleasePage,
	publishAiWorkRelease,
	revokeAiWorkRelease,
	updateAiWorkRelease,
	uploadAiWorkRelease,
	type AiWorkRelease,
} from '/@/api/knowledge/AiWorkRelease';
import { useMessage, useMessageBox } from '/@/hooks/message';

const { t } = i18n.global;
const message = useMessage();

const filters = reactive({ platform: '', status: '' });
const state = reactive({
	queryForm: filters,
	pagination: { current: 1, size: 10, total: 0 },
	dataList: [] as AiWorkRelease[],
	loading: false,
	pageList: (params: Record<string, unknown>) =>
		fetchAiWorkReleasePage({
			...params,
			platform: params.platform || undefined,
			status: params.status || undefined,
		}),
});
const { getDataList, currentChangeHandle, sizeChangeHandle } = useTable(state);
const progress = ref(0);
const uploadOpen = ref(false);
const fileInput = ref<HTMLInputElement>();
const editing = ref<Pick<AiWorkRelease, 'id' | 'version' | 'releaseNotes'> | null>(null);

function errorText(error: unknown, fallback: string) {
	const value = error as { msg?: string; message?: string } | undefined;
	return value?.msg || value?.message || fallback;
}

function load() {
	if (!state.loading) getDataList(false);
}

function search() {
	if (!state.loading) getDataList();
}

function changePage(value: number) {
	if (!state.loading) currentChangeHandle(value);
}

function changeSize(value: number) {
	if (state.loading) return;
	state.pagination.current = 1;
	sizeChangeHandle(value);
}

function chooseFile() {
	if (busy.value) return;
	fileInput.value?.click();
}

function reset() {
	filters.platform = '';
	filters.status = '';
	search();
}

async function upload(event: Event) {
	const input = event.target as HTMLInputElement;
	const file = input.files?.[0];
	input.value = '';
	if (!file || busy.value) return;
	if (!AI_WORK_UPLOAD_PATTERN.test(file.name) || file.size > AI_WORK_MAX_UPLOAD_SIZE) {
		message.error(t('aiExpertUi.release.invalidFile'));
		return;
	}
	await executeUpload(0, file);
}

const { isLoading: uploading, execute: executeUpload } = useAsyncState(
	async (file: File) => {
		progress.value = 0;
		const { data } = await uploadAiWorkRelease(file, (percent) => (progress.value = percent));
		uploadOpen.value = false;
		message.success(t(data.status === AI_WORK_RELEASE_STATUS.PUBLISHED ? 'aiExpertUi.release.appended' : 'aiExpertUi.release.uploaded'));
		search();
	},
	undefined,
	{ immediate: false, onError: (error) => message.error(errorText(error, t('aiExpertUi.release.uploadFailed'))) }
);

async function run(action: () => Promise<unknown>, success: string, confirm: string) {
	if (busy.value) return;
	await executeAction(0, action, success, confirm);
}

const { isLoading: acting, execute: executeAction } = useAsyncState(
	async (action: () => Promise<unknown>, success: string, confirm: string) => {
		try {
			await useMessageBox().confirm(confirm);
		} catch {
			return;
		}
		await action();
		message.success(success);
		load();
	},
	undefined,
	{ immediate: false, onError: (error) => message.error(errorText(error, t('aiExpertUi.release.actionFailed'))) }
);

function edit(row: AiWorkRelease) {
	editing.value = { id: row.id, version: row.version, releaseNotes: row.releaseNotes ?? '' };
}

async function saveEdit() {
	if (!editing.value || busy.value) return;
	await executeSave(0, editing.value);
}

const { isLoading: saving, execute: executeSave } = useAsyncState(
	async ({ id, releaseNotes }: Pick<AiWorkRelease, 'id' | 'releaseNotes'>) => {
		await updateAiWorkRelease({ id, releaseNotes });
		message.success(t('aiExpertUi.release.saved'));
		editing.value = null;
		load();
	},
	undefined,
	{ immediate: false, onError: (error) => message.error(errorText(error, t('aiExpertUi.release.actionFailed'))) }
);
const busy = computed(() => state.loading || uploading.value || acting.value || saving.value);

const platformLabel = (value: string) => t(`aiExpertUi.release.platform_${value}`);
const statusLabel = (value: string) => t(`aiExpertUi.release.status_${value}`);
const statusType = (value: string) =>
	value === AI_WORK_RELEASE_STATUS.PUBLISHED ? 'success' : value === AI_WORK_RELEASE_STATUS.REVOKED ? 'info' : 'warning';
const formatSize = (bytes: number) => `${(bytes / 1024 / 1024).toFixed(1)} MB`;
</script>

<template>
	<div class="flex min-h-0 min-w-0 flex-1 flex-col">
		<el-form inline :disabled="busy" class="shrink-0" @submit.prevent="search">
			<el-form-item :label="$t('aiExpertUi.release.platform')">
				<el-select v-model="filters.platform" clearable class="!w-[140px]" :placeholder="$t('aiExpertUi.release.all')">
					<el-option v-for="value in AI_WORK_PLATFORM" :key="value" :value="value" :label="platformLabel(value)" />
				</el-select>
			</el-form-item>
			<el-form-item :label="$t('aiExpertUi.status')">
				<el-select v-model="filters.status" clearable class="!w-[140px]" :placeholder="$t('aiExpertUi.release.all')">
					<el-option v-for="value in AI_WORK_RELEASE_STATUS" :key="value" :value="value" :label="statusLabel(value)" />
				</el-select>
			</el-form-item>
			<el-form-item>
				<el-button type="primary" icon="Search" native-type="submit">{{ $t('aiExpertUi.search') }}</el-button>
				<el-button icon="Refresh" @click="reset">{{ $t('aiExpertUi.reset') }}</el-button>
			</el-form-item>
		</el-form>
		<div class="mb8 flex shrink-0 flex-wrap items-center gap-2">
			<el-button v-auth="'knowledge_ai_work_release_add'" type="primary" icon="Upload" :disabled="busy" @click="uploadOpen = true">
				{{ $t('aiExpertUi.release.upload') }}
			</el-button>
			<AiWorkInstallLink />
			<el-button class="!ml-0" icon="Refresh" :disabled="busy" @click="load">{{ $t('aiExpertUi.refresh') }}</el-button>
		</div>
		<div class="min-h-0 flex-1 overflow-hidden">
			<el-table height="100%" scrollbar-always-on v-loading="state.loading" :data="state.dataList" row-key="id" border>
				<el-table-column prop="version" :label="$t('aiExpertUi.release.version')" width="110" />
				<el-table-column :label="$t('aiExpertUi.release.platform')" width="100">
					<template #default="{ row }">{{ platformLabel(row.platform) }}</template>
				</el-table-column>
				<el-table-column :label="$t('aiExpertUi.release.packageType')" width="110">
					<template #default="{ row }">
						<el-tag :type="row.packageType === AI_WORK_PACKAGE_TYPE.BUNDLE ? 'primary' : 'info'">{{
							$t(`aiExpertUi.release.packageType_${row.packageType}`)
						}}</el-tag>
					</template>
				</el-table-column>
				<el-table-column :label="$t('aiExpertUi.status')" width="100">
					<template #default="{ row }">
						<el-tag :type="statusType(row.status)">{{ statusLabel(row.status) }}</el-tag>
					</template>
				</el-table-column>
				<el-table-column :label="$t('aiExpertUi.release.files')" width="150">
					<template #default="{ row }">{{ row.fileCount }} / {{ formatSize(row.totalSize) }}</template>
				</el-table-column>
				<el-table-column prop="releaseNotes" :label="$t('aiExpertUi.release.notes')" min-width="200" show-overflow-tooltip />
				<el-table-column prop="createTime" :label="$t('aiExpertUi.release.uploadedAt')" width="170" />
				<el-table-column prop="publishTime" :label="$t('aiExpertUi.release.publishedAt')" width="170" />
				<el-table-column prop="createBy" :label="$t('aiExpertUi.release.operator')" width="120" show-overflow-tooltip />
				<el-table-column :label="$t('aiExpertUi.actions')" width="220" fixed="right">
					<template #default="{ row }">
						<el-button
							v-if="row.status === AI_WORK_RELEASE_STATUS.DRAFT"
							v-auth="'knowledge_ai_work_release_edit'"
							icon="Promotion"
							text
							type="primary"
							:disabled="busy"
							@click="
								run(
									() => publishAiWorkRelease(row.id),
									$t('aiExpertUi.release.published'),
									$t('aiExpertUi.release.publishConfirm', { version: row.version, platform: platformLabel(row.platform) })
								)
							"
							>{{ $t('aiExpertUi.release.publish') }}</el-button
						>
						<el-button
							v-if="row.status === AI_WORK_RELEASE_STATUS.PUBLISHED"
							v-auth="'knowledge_ai_work_release_edit'"
							icon="RefreshLeft"
							text
							type="primary"
							:disabled="busy"
							@click="
								run(
									() => revokeAiWorkRelease(row.id),
									$t('aiExpertUi.release.revoked'),
									$t('aiExpertUi.release.revokeConfirm', { version: row.version, platform: platformLabel(row.platform) })
								)
							"
							>{{ $t('aiExpertUi.release.revoke') }}</el-button
						>
						<el-button v-auth="'knowledge_ai_work_release_edit'" text type="primary" icon="EditPen" :disabled="busy" @click="edit(row)">{{
							$t('aiExpertUi.edit')
						}}</el-button>
						<el-button
							v-auth="'knowledge_ai_work_release_del'"
							icon="Delete"
							text
							type="primary"
							:disabled="busy || row.status === AI_WORK_RELEASE_STATUS.PUBLISHED"
							@click="
								run(
									() => deleteAiWorkRelease(row.id),
									$t('aiExpertUi.release.deleted'),
									$t('aiExpertUi.release.deleteConfirm', { version: row.version, platform: platformLabel(row.platform) })
								)
							"
							>{{ $t('aiExpertUi.delete') }}</el-button
						>
					</template>
				</el-table-column>
			</el-table>
		</div>
		<pagination
			class="shrink-0"
			:current="state.pagination.current"
			:size="state.pagination.size"
			:total="state.pagination.total"
			:disabled="busy"
			@current-change="changePage"
			@size-change="changeSize"
		/>
		<el-dialog
			:model-value="uploadOpen"
			:title="$t('aiExpertUi.release.upload')"
			width="520px"
			:close-on-click-modal="!uploading"
			:close-on-press-escape="!uploading"
			:show-close="!uploading"
			@close="uploadOpen = false"
		>
			<p class="text-sm text-[var(--el-text-color-secondary)]">{{ $t('aiExpertUi.release.uploadHint') }}</p>
			<input ref="fileInput" type="file" class="hidden" :accept="AI_WORK_UPLOAD_ACCEPT" :disabled="uploading" @change="upload" />
			<template #footer>
				<el-button :disabled="uploading" @click="uploadOpen = false">{{ $t('aiExpertUi.release.cancel') }}</el-button>
				<el-button type="primary" :loading="uploading" @click="chooseFile">
					{{
						uploading
							? progress === 100
								? $t('aiExpertUi.release.verifying')
								: $t('aiExpertUi.release.uploading', { percent: progress })
							: $t('aiExpertUi.release.chooseFile')
					}}
				</el-button>
			</template>
		</el-dialog>
		<el-dialog
			:model-value="editing !== null"
			:title="$t('aiExpertUi.release.editTitle', { version: editing?.version })"
			width="520px"
			:close-on-click-modal="!saving"
			:close-on-press-escape="!saving"
			:show-close="!saving"
			@close="editing = null"
		>
			<el-form v-if="editing" label-position="top">
				<el-form-item :label="$t('aiExpertUi.release.notes')">
					<el-input v-model="editing.releaseNotes" type="textarea" :rows="6" :maxlength="AI_WORK_MAX_NOTES_LENGTH" show-word-limit />
				</el-form-item>
			</el-form>
			<template #footer>
				<el-button :disabled="saving" @click="editing = null">{{ $t('aiExpertUi.release.cancel') }}</el-button>
				<el-button type="primary" :loading="saving" @click="saveEdit">{{ $t('aiExpertUi.release.save') }}</el-button>
			</template>
		</el-dialog>
	</div>
</template>
