<template>
	<el-dialog
		v-model="visible"
		:title="$t('aiChatUi.analysisPoster')"
		width="80%"
		:close-on-click-modal="false"
		@opened="handleDialogOpened"
		@close="handleDialogClose"
	>
		<div class="flex flex-col h-[70vh]">
			<!-- 加载状态 -->
			<div v-if="loading" class="flex flex-col items-center justify-center h-full gap-4">
				<span class="loading loading-spinner loading-lg text-primary"></span>
				<span class="text-base-content/70">{{ $t('aiChatUi.generatingPoster') }}</span>
			</div>

			<!-- HTML 海报渲染区域 -->
			<div v-else-if="htmlContent" ref="posterRef" class="flex-1 overflow-auto bg-white rounded-lg shadow-inner">
				<div class="p-6 poster-content" contenteditable="true" v-html="htmlContent"></div>
			</div>

			<!-- 无默认模板提示 -->
			<div v-else-if="noDefaultTemplate" class="flex flex-col items-center justify-center h-full gap-4 text-base-content/70">
				<svg xmlns="http://www.w3.org/2000/svg" class="w-16 h-16" fill="none" viewBox="0 0 24 24" stroke="currentColor">
					<path
						stroke-linecap="round"
						stroke-linejoin="round"
						stroke-width="1.5"
						d="M9 12h6m-6 4h6m2 5H7a2 2 0 01-2-2V5a2 2 0 012-2h5.586a1 1 0 01.707.293l5.414 5.414a1 1 0 01.293.707V19a2 2 0 01-2 2z"
					/>
				</svg>
				<p>{{ $t('aiChatUi.noDefaultPosterTemplate') }}</p>
				<p class="text-sm">{{ $t('aiChatUi.setADefaultTemplateInAIPoster') }}</p>
			</div>

			<!-- 错误提示 -->
			<div v-else-if="errorMessage" class="flex flex-col items-center justify-center h-full gap-4 text-error">
				<svg xmlns="http://www.w3.org/2000/svg" class="w-16 h-16" fill="none" viewBox="0 0 24 24" stroke="currentColor">
					<path stroke-linecap="round" stroke-linejoin="round" stroke-width="1.5" d="M12 8v4m0 4h.01M21 12a9 9 0 11-18 0 9 9 0 0118 0z" />
				</svg>
				<p>{{ errorMessage }}</p>
				<button @click="handleDialogOpened" class="btn btn-outline btn-sm">{{ $t('aiChatUi.retry') }}</button>
			</div>
		</div>

		<!-- 底部操作按钮 -->
		<template #footer>
			<div class="flex items-center justify-between">
				<div class="text-sm text-base-content/70">
					{{ statusText }}
				</div>
				<div class="flex gap-2">
					<button @click="handleExport" class="gap-2 btn btn-outline btn-sm" :disabled="!htmlContent || loading">
						<svg xmlns="http://www.w3.org/2000/svg" class="w-4 h-4" fill="none" viewBox="0 0 24 24" stroke="currentColor">
							<path
								stroke-linecap="round"
								stroke-linejoin="round"
								stroke-width="2"
								d="M4 16v1a3 3 0 003 3h10a3 3 0 003-3v-1m-4-4l-4 4m0 0l-4-4m4 4V4"
							/></svg
						>{{ $t('aiChatUi.exportPNG') }}
					</button>
					<button @click="visible = false" class="btn btn-ghost btn-sm">{{ $t('aiChatUi.close') }}</button>
				</div>
			</div>
		</template>
	</el-dialog>
</template>

<script setup lang="ts">
import { i18n } from '/@/i18n';

import { ElMessage } from 'element-plus';
import { toPng } from 'html-to-image';
import { fetchEventSource } from '@microsoft/fetch-event-source';
import { Session } from '/@/utils/storage';
import other from '/@/utils/other';
import { getDefault } from '/@/api/knowledge/aiPoster';
import type { ChatMessage } from '/@/types/knowledge/chat';

const props = defineProps<{
	modelValue: boolean;
	sourceMessage: ChatMessage;
	modelName?: string;
}>();

const emit = defineEmits(['update:modelValue']);

const visible = computed({
	get: () => props.modelValue,
	set: (val) => emit('update:modelValue', val),
});

const loading = ref(false);
const htmlContent = ref('');
const noDefaultTemplate = ref(false);
const errorMessage = ref('');
const statusText = ref('');
const posterRef = ref<HTMLElement | null>(null);
const defaultTemplate = ref<any>(null);

const handleDialogOpened = async () => {
	loading.value = true;
	htmlContent.value = '';
	noDefaultTemplate.value = false;
	errorMessage.value = '';
	statusText.value = i18n.global.t('aiChatUi.loadingDefaultTemplate');

	try {
		const { data } = await getDefault();
		if (!data) {
			noDefaultTemplate.value = true;
			loading.value = false;
			return;
		}

		defaultTemplate.value = data;
		statusText.value = i18n.global.t('aiChatUi.generatingPoster');
		await generatePoster();
	} catch {
		errorMessage.value = i18n.global.t('aiChatUi.cannotLoadTemplateTryAgain');
		loading.value = false;
	}
};

const generatePoster = async () => {
	fetchEventSource(`${baseURL}${other.adaptationUrl('/knowledge/aiPoster/generate')}`, {
		method: 'POST',
		headers: {
			Authorization: 'Bearer ' + Session.getToken(),
			'Content-Type': 'application/json',
		},
		body: JSON.stringify({
			templateId: defaultTemplate.value.id,
			prompt: props.sourceMessage.content,
			qrCode: '',
			modelName: props.modelName || '',
		}),
		openWhenHidden: true,
		onmessage(msg) {
			loading.value = false;
			htmlContent.value += JSON.parse(msg.data).message;
		},
		onclose() {
			htmlContent.value = htmlContent.value.replace(/```[\w]*\n?|\n?```/g, '');
			statusText.value = i18n.global.t('aiChatUi.posterGenerated2');
			ElMessage.success(i18n.global.t('aiChatUi.posterGenerated'));
		},
		onerror(err: any) {
			loading.value = false;
			errorMessage.value = i18n.global.t('aiChatUi.cannotGeneratePoster') + err;
			throw err;
		},
	});
};

const handleExport = async () => {
	const posterContent = posterRef.value?.querySelector('.poster-content') as HTMLElement;
	if (!posterContent) {
		ElMessage.error(i18n.global.t('aiChatUi.cannotExportPosterContentWasNotFound'));
		return;
	}

	try {
		const dataUrl = await toPng(posterContent, { cacheBust: true, pixelRatio: 2 });
		const link = document.createElement('a');
		link.download = `analysis-poster-${Date.now()}.png`;
		link.href = dataUrl;
		link.click();
		ElMessage.success(i18n.global.t('aiChatUi.exportComplete'));
	} catch {
		ElMessage.error(i18n.global.t('aiChatUi.cannotExport'));
	}
};

const handleDialogClose = () => {
	htmlContent.value = '';
	loading.value = false;
	noDefaultTemplate.value = false;
	errorMessage.value = '';
	statusText.value = '';
};
</script>

<style scoped>
.poster-content {
	width: 100%;
	min-height: 400px;
}

/* Dark mode support */
[data-theme='dark'] .poster-content {
	background-color: #1e2732;
}
</style>
