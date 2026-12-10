<template>
	<el-dialog
		v-model="visible"
		width="min(640px, calc(100vw - 32px))"
		draggable
		destroy-on-close
		:show-close="false"
		:close-on-click-modal="false"
		class="skill-upload-dialog"
	>
		<template #header="{ close }">
			<div class="flex items-start gap-3.5 p-5 pb-4 sm:items-center sm:px-7 sm:pt-6">
				<div
					class="flex items-center justify-center size-10 shrink-0 rounded-lg text-[22px] text-primary bg-primary-light-9 sm:size-11 dark:bg-blue-600/20"
				>
					<el-icon><UploadFilled /></el-icon>
				</div>
				<div class="flex-1 min-w-0">
					<h2 class="m-0 text-xl font-bold leading-7 text-gray-900 dark:text-slate-50">{{ t('aiSkillsUi.uploadASkillZipPackage') }}</h2>
					<p class="mt-1 mb-0 text-sm leading-5 text-slate-600 dark:text-slate-400">
						{{ t('aiSkillsUi.uploadsAreCheckedForJailbreakAndMiningRisksA') }}
					</p>
				</div>
				<el-button class="text-3xl text-slate-400" text circle :aria-label="t('aiSkillsUi.close')" @click="close">
					<el-icon><CircleClose /></el-icon>
				</el-button>
			</div>
		</template>

		<div class="grid gap-3">
			<el-upload
				ref="uploadRef"
				class="block skill-upload-drop"
				:class="{ 'is-risk': riskInfo, 'has-file': selectedFile }"
				drag
				:auto-upload="false"
				:limit="1"
				accept=".zip"
				:on-change="handleFileChange"
				:on-exceed="handleExceed"
				:on-remove="handleFileRemove"
			>
				<div class="flex min-h-[156px] flex-col items-center justify-center p-6 text-center">
					<div
						class="flex items-center justify-center w-14 h-10 rounded-lg text-[25px] text-blue-600 bg-blue-100 dark:text-blue-200 dark:bg-blue-600/25"
					>
						<el-icon><UploadFilled /></el-icon>
					</div>
					<div class="mt-3.5 text-base font-bold leading-6 text-gray-800 dark:text-slate-300">
						{{ t('aiSkillsUi.dragAZipFileHereOrSelectAFile') }}
					</div>
					<div class="mt-1 text-sm leading-5 text-slate-500 dark:text-slate-400">
						{{ t('aiSkillsUi.onlyZipSkillPackagesContainingSkillMdAreSupported') }}
					</div>
				</div>
			</el-upload>

			<div
				v-if="selectedFile"
				class="flex items-center gap-3 px-3.5 py-3 rounded-lg bg-slate-50 ring-1 ring-inset ring-slate-200 dark:bg-slate-900/45 dark:ring-slate-700"
			>
				<div class="flex items-center justify-center size-9 shrink-0 rounded-md text-slate-600 bg-slate-100 dark:text-slate-300 dark:bg-slate-800">
					<el-icon><Files /></el-icon>
				</div>
				<div class="flex-1 min-w-0">
					<div class="text-base font-bold leading-5 truncate text-gray-800 dark:text-slate-50">{{ selectedFile.name }}</div>
					<div class="mt-0.5 text-xs leading-4 text-slate-500 dark:text-slate-400">
						{{ selectedFileSize }} {{ t('aiSkillsUi.waitingForUploadAndCheck') }}
					</div>
				</div>
				<el-button text type="primary" :icon="RefreshRight" @click="clearSelectedFile">{{ t('aiSkillsUi.chooseAgain') }}</el-button>
			</div>

			<risk-alert v-if="riskInfo" :reason="riskInfo.reason" :matched-segments="riskInfo.matchedSegments" />
		</div>

		<template #footer>
			<div class="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between sm:gap-4">
				<div
					class="flex items-center gap-1.5 min-w-0 text-xs leading-4"
					:class="riskInfo ? 'text-amber-700 dark:text-amber-500' : 'text-slate-600 dark:text-slate-400'"
				>
					<el-icon class="shrink-0"><InfoFilled /></el-icon>
					<span class="min-w-0 sm:truncate">{{
						riskInfo ? t('aiSkillsUi.thisFileIsBlockedReplaceItOrCorrectThe') : t('aiSkillsUi.uploadsAreStoredOnlyAfterTheSecurityCheckPasses')
					}}</span>
				</div>
				<div class="flex justify-end gap-2.5 shrink-0">
					<el-button @click="visible = false">{{ t('aiSkillsUi.cancel') }}</el-button>
					<el-button type="primary" :loading="loading" :disabled="uploadDisabled" @click="handleUpload">{{
						t('aiSkillsUi.uploadAndCheck')
					}}</el-button>
				</div>
			</div>
		</template>
	</el-dialog>
</template>

<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { uploadSkill } from '/@/api/knowledge/aiSkills';
import { useMessage } from '/@/hooks/message';
import { CircleClose, Files, InfoFilled, RefreshRight, UploadFilled } from '@element-plus/icons-vue';
import type { UploadFile, UploadInstance, UploadRawFile } from 'element-plus';
import RiskAlert from './riskAlert.vue';

const emit = defineEmits(['refresh']);

interface SkillRiskInfo {
	reason: string;
	matchedSegments: string[];
}

const visible = shallowRef(false);
const loading = shallowRef(false);
const selectedFile = shallowRef<File | null>(null);
const uploadRef = shallowRef<UploadInstance>();
/** 风控拦截详情，非空时在弹窗内联展示 */
const riskInfo = shallowRef<SkillRiskInfo | null>(null);

const uploadDisabled = computed(() => !selectedFile.value || loading.value);
const selectedFileSize = computed(() => formatFileSize(selectedFile.value?.size || 0));

const openDialog = () => {
	visible.value = true;
	selectedFile.value = null;
	riskInfo.value = null;
	nextTick(() => {
		uploadRef.value?.clearFiles();
	});
};

const handleFileChange = (file: UploadFile) => {
	riskInfo.value = null;
	if (file.raw) {
		selectedFile.value = file.raw;
	}
};

const handleExceed = (files: File[]) => {
	clearSelectedFile();
	if (files[0]) {
		uploadRef.value?.handleStart(files[0] as UploadRawFile);
		selectedFile.value = files[0];
	}
};

const handleFileRemove = () => {
	selectedFile.value = null;
	riskInfo.value = null;
};

const clearSelectedFile = () => {
	selectedFile.value = null;
	riskInfo.value = null;
	uploadRef.value?.clearFiles();
};

const formatFileSize = (size: number) => {
	if (!size) {
		return '0 KB';
	}
	if (size < 1024 * 1024) {
		return `${Math.max(1, Math.round(size / 1024))} KB`;
	}
	return `${(size / 1024 / 1024).toFixed(2)} MB`;
};

const handleUpload = async () => {
	if (!selectedFile.value) {
		useMessage().warning(t('aiSkillsUi.selectAFileFirst'));
		return;
	}

	riskInfo.value = null;
	loading.value = true;
	try {
		await uploadSkill(selectedFile.value);
		useMessage().success(t('aiSkillsUi.uploadSuccessful'));
		visible.value = false;
		emit('refresh');
	} catch (err: any) {
		if (err?.data?.risky === true) {
			riskInfo.value = { reason: err.data.reason, matchedSegments: err.data.matchedSegments || [] };
		} else {
			useMessage().error(err.msg || t('aiSkillsUi.uploadFailed'));
		}
	} finally {
		loading.value = false;
	}
};

defineExpose({
	openDialog,
});
</script>

<!-- 仅保留 Element Plus 内部节点（el-dialog / el-upload-dragger）的必要覆盖，其余样式均用 Tailwind 原子类 -->
<style scoped>
:deep(.skill-upload-dialog) {
	overflow: hidden;
	border-radius: 8px;
	box-shadow: 0 18px 48px rgb(15 23 42 / 0.16);
}

:deep(.skill-upload-dialog .el-dialog__header) {
	margin: 0;
	padding: 0;
}

:deep(.skill-upload-dialog .el-dialog__body) {
	padding: 0 20px 18px;
}

:deep(.skill-upload-dialog .el-dialog__footer) {
	padding: 14px 20px 20px;
	background: #f8fafc;
}

@media (min-width: 640px) {
	:deep(.skill-upload-dialog .el-dialog__body) {
		padding: 0 28px 18px;
	}

	:deep(.skill-upload-dialog .el-dialog__footer) {
		padding: 16px 28px 22px;
	}
}

:deep(.skill-upload-drop .el-upload) {
	display: block;
	width: 100%;
}

:deep(.skill-upload-drop .el-upload-dragger) {
	width: 100%;
	min-height: 158px;
	padding: 0;
	border: 1px dashed #cbd5e1;
	border-radius: 8px;
	background: #f8fafc;
	transition: border-color 0.2s ease, background-color 0.2s ease, box-shadow 0.2s ease;
}

:deep(.skill-upload-drop .el-upload-dragger:hover) {
	border-color: var(--el-color-primary);
	background: #f6f9ff;
	box-shadow: inset 0 0 0 1px rgb(37 99 235 / 0.05);
}

:deep(.skill-upload-drop.is-risk .el-upload-dragger) {
	border-color: #fecaca;
	background: #fff7f7;
}

:deep(.skill-upload-drop.has-file .el-upload-dragger) {
	border-color: #bfdbfe;
	background: #eff6ff;
}

:global(.dark) :deep(.skill-upload-dialog) {
	box-shadow: 0 18px 48px rgb(0 0 0 / 0.45);
}

:global(.dark) :deep(.skill-upload-dialog .el-dialog__footer) {
	background: rgb(15 23 42 / 0.72);
}

:global(.dark) :deep(.skill-upload-drop .el-upload-dragger) {
	border-color: #475569;
	background: rgb(15 23 42 / 0.45);
}

:global(.dark) :deep(.skill-upload-drop .el-upload-dragger:hover),
:global(.dark) :deep(.skill-upload-drop.has-file .el-upload-dragger) {
	border-color: #60a5fa;
	background: rgb(30 41 59 / 0.72);
}

:global(.dark) :deep(.skill-upload-drop.is-risk .el-upload-dragger) {
	border-color: rgb(248 113 113 / 0.72);
	background: rgb(69 10 10 / 0.45);
}
</style>
