<script setup lang="ts">
import { i18n } from '/@/i18n';
import { shallowRef, watch } from 'vue';
import UploadFile from '/@/components/Upload/index.vue';
import { useMessage } from '/@/hooks/message';
import type { MediaRef } from '../types/node';

interface UploadFileItem {
	fileUrl?: string;
	fileName?: string;
	fileType?: string;
	fileSize?: number;
	url?: string;
}

const MAX_TOTAL_BYTES = 10 * 1024 * 1024;
const MEDIA_FILE_TYPES = ['jpg', 'jpeg', 'png', 'pdf'];

const model = defineModel<MediaRef[]>({ default: () => [] });
const uploadValue = shallowRef('');
const mediaByUrl = new Map<string, MediaRef>();
const message = useMessage();
let syncingFromModel = false;

if (!Array.isArray(model.value)) {
	model.value = [];
}

function toUploadUrl(media: MediaRef): string {
	if (media.url) return media.url;
	return `?fileName=${encodeURIComponent(media.fileName)}&originalFileName=${encodeURIComponent(media.originalName)}`;
}

function toMediaRef(file: UploadFileItem): MediaRef | null {
	if (file.url && mediaByUrl.has(file.url)) {
		return mediaByUrl.get(file.url) || null;
	}
	if (!file.fileUrl || !file.fileName) return null;
	const media: MediaRef = {
		fileName: file.fileUrl,
		originalName: file.fileName,
		contentType: file.fileType || '',
		size: Number(file.fileSize || 0),
		url: file.url,
	};
	if (file.url) mediaByUrl.set(file.url, media);
	return media;
}

function handleChange(_value: string, files: UploadFileItem[]) {
	if (syncingFromModel) return;
	const accepted: MediaRef[] = [];
	const acceptedUrls: string[] = [];
	let totalBytes = 0;
	let exceeded = false;

	for (const file of files) {
		const media = toMediaRef(file);
		if (!media) continue;
		if (totalBytes + media.size > MAX_TOTAL_BYTES) {
			exceeded = true;
			continue;
		}
		totalBytes += media.size;
		accepted.push(media);
		acceptedUrls.push(toUploadUrl(media));
	}

	if (exceeded) {
		message.error(i18n.global.t('aiFlowMessages.theTotalSizeOfImagesAndPdfsMustNotExceed10Mb'));
		uploadValue.value = acceptedUrls.join(',');
	}
	model.value = accepted;
}

watch(
	model,
	(items) => {
		mediaByUrl.clear();
		const list = Array.isArray(items) ? items : [];
		list.forEach((item) => mediaByUrl.set(toUploadUrl(item), item));
		const next = list.length ? list.map(toUploadUrl).join(',') : '';
		if (uploadValue.value === next) return;
		syncingFromModel = true;
		uploadValue.value = next;
		queueMicrotask(() => {
			syncingFromModel = false;
		});
	},
	{ immediate: true, deep: true }
);
</script>

<template>
	<UploadFile v-model="uploadValue" :limit="5" :file-size="10" :max-total-size="10" :file-type="MEDIA_FILE_TYPES" @change="handleChange" />
</template>
