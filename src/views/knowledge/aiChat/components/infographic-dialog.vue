<template>
	<el-dialog v-model="visible" :title="dialogTitle" width="90%" :close-on-click-modal="false" @opened="handleDialogOpened" @close="handleDialogClose">
		<div class="flex gap-4 h-[60vh]">
			<!-- 左侧: 语法编辑器 -->
			<div class="flex flex-col flex-1 w-[40%]">
				<div class="mb-2 text-sm text-base-content/70">
					{{ mode === 'generate' ? $t('aiChatUi.syntaxPreview') : $t('aiChatUi.editInfographicSyntax') }}
					<span v-if="mode === 'generate' && generationStatus === 'loading'" class="ml-2 text-primary">{{ $t('aiChatUi.generating') }}</span>
					<span v-else-if="mode === 'generate' && generationStatus === 'success'" class="ml-2 text-success">{{ $t('aiChatUi.editable') }}</span>
				</div>
				<CodeEditor
					ref="codeEditorRef"
					v-model="editedSyntax"
					mode="javascript"
					:height="'100%'"
					theme="idea"
					:readonly="false"
					:options="{ lineNumbers: true }"
				/>
			</div>

			<!-- 右侧: 实时预览 -->
			<div class="flex flex-col flex-1">
				<div class="mb-2 text-sm text-base-content/70">{{ $t('aiChatUi.livePreview') }}</div>
				<div class="flex-1 overflow-hidden rounded-lg border-base-content/10">
					<infographic-renderer v-if="editedSyntax" ref="rendererRef" :syntax="editedSyntax" :show-actions="false" />
					<div v-else class="flex items-center justify-center h-full text-base-content/50">{{ $t('aiChatUi.noPreview') }}</div>
				</div>
			</div>
		</div>

		<!-- 底部操作按钮 -->
		<template #footer>
			<div class="flex items-center justify-between">
				<div class="text-sm text-base-content/70">
					{{ statusText }}
				</div>
				<div class="flex gap-2">
					<button @click="handleCopy" class="gap-2 btn btn-outline btn-sm" :disabled="!editedSyntax">
						<svg xmlns="http://www.w3.org/2000/svg" class="w-4 h-4" fill="none" viewBox="0 0 24 24" stroke="currentColor">
							<path
								stroke-linecap="round"
								stroke-linejoin="round"
								stroke-width="2"
								d="M8 16H6a2 2 0 01-2-2V6a2 2 0 012-2h8a2 2 0 012 2v2m-6 12h8a2 2 0 002-2v-8a2 2 0 00-2-2h-8a2 2 0 00-2 2v8a2 2 0 002 2z"
							/></svg
						>{{ $t('aiChatUi.copy') }}
					</button>
					<button @click="handleExport" class="gap-2 btn btn-outline btn-sm" :disabled="!editedSyntax">
						<svg xmlns="http://www.w3.org/2000/svg" class="w-4 h-4" fill="none" viewBox="0 0 24 24" stroke="currentColor">
							<path
								stroke-linecap="round"
								stroke-linejoin="round"
								stroke-width="2"
								d="M4 16v1a3 3 0 003 3h10a3 3 0 003-3v-1m-4-4l-4 4m0 0l-4-4m4 4V4"
							/></svg
						>{{ $t('aiChatUi.exportPNG') }}
					</button>
					<button v-if="mode === 'edit'" @click="handleSave" class="btn btn-primary btn-sm">{{ $t('aiChatUi.save') }}</button>
					<button @click="handleClose" class="btn btn-ghost btn-sm">{{ mode === 'edit' ? $t('aiChatUi.cancel') : $t('aiChatUi.close') }}</button>
				</div>
			</div>
		</template>
	</el-dialog>
</template>

<script setup lang="ts">
import { i18n } from '/@/i18n';

import InfographicRenderer from './infographic-renderer.vue';
import CodeEditor from '/@/components/CodeEditor/index.vue';
import { useMessage } from '/@/hooks/message';
import { Session } from '/@/utils/storage';
import { useEventSource, useClipboard, useVModel, useTimeoutFn, watchImmediate } from '@vueuse/core';
import { toPng } from 'html-to-image';
import type { ChatMessage } from '/@/types/knowledge/chat';
import { initSseConnection } from '/@/api/knowledge/chat';
import { extractInfographicSyntax } from '../ts/message';
import other from '/@/utils/other';

const props = withDefaults(
	defineProps<{
		modelValue: boolean;
		mode: 'generate' | 'edit';
		sourceMessage?: ChatMessage;
		syntax?: string;
	}>(),
	{ mode: 'generate' }
);

const emit = defineEmits<{
	'update:modelValue': [value: boolean];
	save: [syntax: string];
}>();

const visible = useVModel(props, 'modelValue', emit);

const dialogTitle = computed(() =>
	props.mode === 'generate' ? i18n.global.t('aiChatUi.generateInfographic') : i18n.global.t('aiChatUi.editInfographicSyntax2')
);
const isDark = computed(() => document.documentElement.getAttribute('data-theme') === 'dark');

const generationStatus = ref<'idle' | 'loading' | 'success' | 'error'>('idle');
const editedSyntax = ref('');
const errorMessage = ref('');
const messageKey = ref('');
const eventSourceRef = ref<EventSource | null>(null);
const codeEditorRef = ref();
const rendererRef = ref();

const GENERATION_TIMEOUT = 60000;

const statusText = computed(() => {
	if (props.mode === 'edit') return i18n.global.t('aiChatUi.syntaxChangesAppearInTheLivePreview');
	switch (generationStatus.value) {
		case 'loading':
			return i18n.global.t('aiChatUi.generatingPleaseWait');
		case 'success':
			return i18n.global.t('aiChatUi.generationCompleteYouCanEditOrCopyTheSyntax');
		case 'error':
			return i18n.global.t('aiChatUi.generationFailedTryAgain');
		default:
			return '';
	}
});

const handleDialogOpened = async () => {
	await nextTick();
	codeEditorRef.value?.refresh();
	if (props.mode === 'generate') {
		await triggerGeneration();
	}
};

watchImmediate(
	() => props.syntax,
	(newSyntax) => {
		if (props.mode === 'edit' && newSyntax) {
			editedSyntax.value = newSyntax;
		}
	}
);

watch(
	() => props.modelValue,
	(isOpen) => {
		if (isOpen && props.mode === 'edit' && props.syntax) {
			editedSyntax.value = props.syntax;
		}
	}
);

const { start: startGenerationTimeout, stop: stopGenerationTimeout } = useTimeoutFn(
	() => {
		if (generationStatus.value === 'loading') {
			generationStatus.value = 'error';
			errorMessage.value = i18n.global.t('aiChatUi.generationTimedOutTryAgain');
			eventSourceRef.value?.close();
			useMessage().error(i18n.global.t('aiChatUi.generationTimedOut'));
		}
	},
	GENERATION_TIMEOUT,
	{ immediate: false }
);

const triggerGeneration = async () => {
	if (!props.sourceMessage?.content?.trim()) {
		useMessage().warning(i18n.global.t('aiChatUi.theMessageIsEmptyCannotGenerateAnInfographic'));
		return;
	}

	generationStatus.value = 'loading';
	editedSyntax.value = '';
	errorMessage.value = '';

	startGenerationTimeout();

	try {
		const { data } = await initSseConnection({
			role: 'user',
			conversationId: `temp-infographic-${Date.now()}`,
			datasetId: '-9',
			content: props.sourceMessage.content,
		});
		messageKey.value = data;

		setupSseListener();

		const unwatch = watch(
			() => generationStatus.value,
			(status) => {
				if (status === 'success' || status === 'error') {
					stopGenerationTimeout();
					unwatch();
				}
			}
		);
	} catch (error: any) {
		stopGenerationTimeout();
		generationStatus.value = 'error';
		errorMessage.value = error.message || i18n.global.t('aiChatUi.networkRequestFailed');
		useMessage().error(i18n.global.t('aiChatUi.generationFailed') + errorMessage.value);
	}
};

const setupSseListener = () => {
	const token = Session.getToken();
	const tenant = Session.getTenant();
	const { eventSource, error } = useEventSource(
		`${baseURL}${other.adaptationUrl('/knowledge/chat/msg/list')}?access_token=${token}&TENANT-ID=${tenant}&key=${messageKey.value}`,
		[],
		{
			autoReconnect: {
				retries: 1,
				delay: 1000,
				onFailed() {
					generationStatus.value = 'error';
					errorMessage.value = i18n.global.t('aiChatUi.cannotConnectTryAgain');
				},
			},
		}
	);

	eventSourceRef.value = eventSource.value;

	eventSource.value?.addEventListener('message', (result) => {
		try {
			const resultData = JSON.parse(result.data);

			if (resultData.message === '[DONE]') {
				editedSyntax.value = extractInfographicSyntax(editedSyntax.value);
				generationStatus.value = 'success';
				eventSource.value?.close();
				return;
			}

			if (resultData.infographicSyntax) {
				editedSyntax.value += resultData.infographicSyntax;
			}
		} catch (err) {
			console.error(i18n.global.t('aiChatUi.cannotParseSSEMessage'), err);
		}
	});

	watch(error, (newError) => {
		if (newError) {
			generationStatus.value = 'error';
			errorMessage.value = i18n.global.t('aiChatUi.streamingError');
			eventSource.value?.close();
		}
	});
};

const { copy: copyToClipboard } = useClipboard({ legacy: true });

const handleCopy = async () => {
	try {
		await copyToClipboard(editedSyntax.value);
		useMessage().success(i18n.global.t('aiChatUi.syntaxCopiedToClipboard'));
	} catch {
		useMessage().error(i18n.global.t('aiChatUi.cannotCopy'));
	}
};

const handleExport = async () => {
	if (!editedSyntax.value) {
		useMessage().warning(i18n.global.t('aiChatUi.noContentToExport'));
		return;
	}
	if (props.mode === 'generate' && generationStatus.value !== 'success') {
		useMessage().warning(i18n.global.t('aiChatUi.waitForGenerationToFinishBeforeYouExport'));
		return;
	}

	const container = rendererRef.value?.$el?.querySelector('.infographic-container');
	if (!container) {
		useMessage().error(i18n.global.t('aiChatUi.cannotFindTheRenderContainer'));
		return;
	}

	try {
		const dataUrl = await toPng(container, {
			pixelRatio: 2,
			backgroundColor: isDark.value ? '#1f2937' : '#ffffff',
			skipFonts: true,
		});
		const link = document.createElement('a');
		link.download = `infographic-${Date.now()}.png`;
		link.href = dataUrl;
		link.click();
		useMessage().success(i18n.global.t('aiChatUi.pngExported'));
	} catch (error) {
		useMessage().error(i18n.global.t('aiChatUi.cannotExport'));
		console.error('Export error:', error);
	}
};

const handleSave = () => {
	emit('save', editedSyntax.value);
	visible.value = false;
};

const handleClose = () => {
	visible.value = false;
};

const handleDialogClose = () => {
	stopGenerationTimeout();
	eventSourceRef.value?.close();
	generationStatus.value = 'idle';
	editedSyntax.value = '';
	errorMessage.value = '';
};
</script>
