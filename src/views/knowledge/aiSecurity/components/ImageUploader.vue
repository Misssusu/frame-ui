<template>
	<label
		class="flex flex-col items-center justify-center h-full min-h-[400px] border-2 border-dashed border-base-300 rounded-lg cursor-pointer hover:border-primary hover:bg-base-200/50 transition-all"
		:class="{ 'border-primary bg-primary/5': isDragging }"
		@dragover.prevent="onDragOver"
		@dragleave="onDragLeave"
		@drop.prevent="handleDrop"
	>
		<input type="file" class="hidden" :accept="acceptedFormats" @change="handleFileSelect" />

		<div class="w-24 h-24 rounded-full bg-primary/10 flex items-center justify-center mb-6">
			<el-icon class="text-primary" size="48">
				<Upload />
			</el-icon>
		</div>
		<div class="text-center">
			<p class="text-lg font-semibold mb-2">{{ t('aiSecurityUi.uploadAWorkplacePhoto') }}</p>
			<p class="text-base mb-4 opacity-70">{{ t('aiSecurityUi.selectAFileOrDragItHereToUpload') }}</p>
			<div class="flex flex-wrap gap-2 justify-center">
				<span class="badge badge-outline">PNG</span>
				<span class="badge badge-outline">JPG</span>
				<span class="badge badge-outline">{{ t('aiSecurityUi.maximum') }} {{ maxSizeMB }}MB</span>
			</div>
		</div>
	</label>
</template>

<script setup lang="ts" name="ImageUploader">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { Upload } from '@element-plus/icons-vue';
import { useMessage } from '/@/hooks/message';
import { ACCEPTED_FORMATS, MAX_FILE_SIZE_MB } from '../constants';

interface Props {
	acceptedFormats?: string;
	maxSizeMB?: number;
}

const props = withDefaults(defineProps<Props>(), {
	acceptedFormats: ACCEPTED_FORMATS,
	maxSizeMB: MAX_FILE_SIZE_MB,
});

const emit = defineEmits<{
	upload: [base64: string];
}>();

const isDragging = ref(false);

function onDragOver() {
	isDragging.value = true;
}

function onDragLeave() {
	isDragging.value = false;
}

function handleDrop(event: DragEvent) {
	isDragging.value = false;
	const files = event.dataTransfer?.files;
	if (files && files.length > 0) {
		processFile(files[0]);
	}
}

function handleFileSelect(event: Event) {
	const input = event.target as HTMLInputElement;
	if (input.files && input.files.length > 0) {
		processFile(input.files[0]);
		// 重置 input 以便可以重复选择同一文件
		input.value = '';
	}
}

function processFile(file: File) {
	// 验证文件类型
	if (!file.type.startsWith('image/')) {
		useMessage().error(t('aiSecurityUi.onlyImageFilesAreSupported'));
		return;
	}

	// 验证文件格式
	const acceptedTypes = props.acceptedFormats.split(',').map((t) => t.trim());
	if (!acceptedTypes.includes(file.type)) {
		useMessage().error(t('aiSecurityUi.unsupportedImageFormat'));
		return;
	}

	// 验证文件大小
	if (file.size / 1024 / 1024 > props.maxSizeMB) {
		useMessage().error(t('aiSecurityUi.imageSizeCannotExceedMb', { size: props.maxSizeMB }));
		return;
	}

	// 转换为 base64
	const reader = new FileReader();
	reader.onload = (e) => {
		const result = e.target?.result as string;
		if (result) {
			emit('upload', result);
		}
	};
	reader.onerror = () => {
		useMessage().error(t('aiSecurityUi.failedToReadTheImage'));
	};
	reader.readAsDataURL(file);
}
</script>
