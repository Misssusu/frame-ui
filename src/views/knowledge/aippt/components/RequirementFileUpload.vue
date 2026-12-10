<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { shallowRef } from 'vue';
import { Document, View } from '@element-plus/icons-vue';
import { parseAipptRequirementFile } from '/@/api/knowledge/aippt';
import UploadFile from '/@/components/Upload/index.vue';
import { useMessage } from '/@/hooks/message';
import type { AipptRequirementFile } from '/@/types/aippt';

interface Props {
	disabled?: boolean;
}

withDefaults(defineProps<Props>(), { disabled: false });
const emit = defineEmits<{ parsed: [file: AipptRequirementFile] }>();
const model = defineModel<AipptRequirementFile | null>({ required: true });
const parsing = shallowRef(false);
const uploadValue = shallowRef('');
const uploadKey = shallowRef(0);
const previewVisible = shallowRef(false);

async function handleUploadChange(_value: string, files: Array<Record<string, unknown>>): Promise<void> {
	const latest = files.at(-1);
	const fileName = String(latest?.fileName ?? latest?.name ?? '');
	const fileUrl = String(latest?.fileUrl ?? '');
	if (!fileName || !fileUrl) return;
	parsing.value = true;
	try {
		const response = await parseAipptRequirementFile({ fileName, fileUrl });
		model.value = response.data;
		emit('parsed', response.data);
		useMessage().success(t('aippt.requirementFileParsed'));
	} catch (error: unknown) {
		model.value = null;
		uploadKey.value += 1;
		useMessage().error(getErrorMessage(error, t('aippt.failedToParseFile')));
	} finally {
		parsing.value = false;
	}
}

function getErrorMessage(error: unknown, fallback: string): string {
	if (error instanceof Error && error.message) return error.message;
	if (!error || typeof error !== 'object') return fallback;
	const record = error as Record<string, unknown>;
	if (typeof record.msg === 'string' && record.msg) return record.msg;
	if (typeof record.message === 'string' && record.message) return record.message;
	return fallback;
}

function removeFile(): void {
	model.value = null;
	uploadKey.value += 1;
}
</script>

<template>
	<div class="w-full">
		<div v-if="model" class="rounded-md border border-[var(--el-border-color)] p-3">
			<div class="flex items-center gap-2">
				<el-icon><Document /></el-icon>
				<span class="min-w-0 flex-1 truncate">{{ model.fileName }}</span>
				<span class="text-xs text-[var(--el-text-color-secondary)]">{{ t('aippt.characterCount', { count: model.characterCount }) }}</span>
				<el-button link type="primary" :icon="View" @click="previewVisible = true">{{ t('aippt.view') }}</el-button>
				<el-button v-if="!disabled" link type="danger" @click="removeFile">{{ t('aippt.delete') }}</el-button>
			</div>
		</div>
		<UploadFile
			v-else
			:key="uploadKey"
			v-model="uploadValue"
			type="default"
			:limit="1"
			:file-size="5"
			:file-type="['doc', 'docx', 'txt', 'md', 'markdown']"
			:disabled="disabled || parsing"
			@change="handleUploadChange"
		/>
		<div class="mt-1 text-xs text-[var(--el-text-color-secondary)]">{{ t('aippt.wordTxtAndMarkdownMaximum5MbPerFile') }}</div>
		<el-dialog v-model="previewVisible" :title="t('aippt.requirementFileContent')" width="720px">
			<el-input :model-value="model?.content" type="textarea" :rows="18" readonly />
		</el-dialog>
	</div>
</template>
