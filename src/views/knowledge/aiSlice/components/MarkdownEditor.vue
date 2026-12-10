<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { nextTick, onBeforeUnmount, onMounted, shallowRef, useTemplateRef, watch } from 'vue';
import { storeToRefs } from 'pinia';
import Cherry from 'cherry-markdown';
import 'cherry-markdown/dist/cherry-markdown.min.css';
import type { CherryOptions } from 'cherry-markdown/types/cherry';
import { useThemeConfig } from '/@/stores/themeConfig';

const props = withDefaults(
	defineProps<{
		modelValue?: string;
		height?: string;
		disabled?: boolean;
	}>(),
	{
		modelValue: '',
		height: 'calc(100vh - 190px)',
		disabled: false,
	}
);

const emit = defineEmits<{
	'update:modelValue': [value: string];
}>();

const storesThemeConfig = useThemeConfig();
const { themeConfig } = storeToRefs(storesThemeConfig);

const containerRef = useTemplateRef<HTMLElement>('containerRef');
const cherryInstance = shallowRef<Cherry | null>(null);
const isReady = shallowRef(false);

// latestValue 缓存当前内容，用于初始化与去重；syncingFromProps 标记「正在由 props 回写编辑器」，避免 setValue 触发 afterChange 形成 v-model 回环
let latestValue = props.modelValue || '';
let syncingFromProps = false;

const destroyCherry = () => {
	cherryInstance.value?.destroy?.();
	cherryInstance.value = null;
	isReady.value = false;
};

async function initCherry() {
	destroyCherry();
	await nextTick();

	if (!containerRef.value) return;

	const isDark = themeConfig.value.isDark;
	const themeMode = isDark ? 'dark' : 'light';
	const cherryConfig: CherryOptions = {
		el: containerRef.value,
		value: latestValue,
		toolbars: {
			toolbar: [],
		},
		editor: {
			defaultModel: 'editOnly',
			writingStyle: 'normal',
			height: props.height,
			convertWhenPaste: true,
			codemirror: {
				lineNumbers: false,
				lineWrapping: true,
			},
		},
		engine: {
			global: {
				flowSessionContext: true,
			},
			syntax: {
				codeBlock: {
					lineNumber: true,
					copyCode: true,
					theme: themeMode,
				} as any,
				table: {
					enableChart: false,
					selfClosing: false,
				},
				header: {
					anchorStyle: 'none',
				},
			},
		},
		themeSettings: {
			themeList: [
				{ className: 'light', label: t('knowledgeAiSlice.light') },
				{ className: 'dark', label: t('knowledgeAiSlice.dark') },
			],
			mainTheme: themeMode,
			codeBlockTheme: themeMode,
			inlineCodeTheme: isDark ? 'red' : 'black',
		},
		callback: {
			afterChange: (text: string) => {
				if (syncingFromProps) return;
				latestValue = text;
				emit('update:modelValue', text);
			},
		},
	};

	cherryInstance.value = new Cherry(cherryConfig);
	await nextTick();
	(cherryInstance.value?.getCodeMirror?.() as { refresh?: () => void } | undefined)?.refresh?.();
	isReady.value = true;
}

watch(
	() => props.modelValue,
	(value) => {
		const nextValue = value || '';
		if (nextValue === latestValue) return;

		latestValue = nextValue;
		if (!cherryInstance.value) return;

		syncingFromProps = true;
		cherryInstance.value.setValue(nextValue, true);
		void nextTick(() => {
			syncingFromProps = false;
		});
	}
);

watch(
	() => themeConfig.value.isDark,
	() => {
		void initCherry();
	}
);

onMounted(() => {
	void initCherry();
});

onBeforeUnmount(() => {
	destroyCherry();
});
</script>

<template>
	<div
		ref="containerRef"
		class="slice-markdown-editor"
		:class="{ 'slice-markdown-editor--ready': isReady }"
		:style="{ height }"
		:inert="disabled"
		:aria-disabled="disabled"
	></div>
</template>

<style scoped lang="scss">
.slice-markdown-editor {
	width: 100%;
	min-height: 360px;
	visibility: hidden;
	opacity: 0;
	transition: opacity 0.12s ease;

	&.slice-markdown-editor--ready {
		visibility: visible;
		opacity: 1;
	}

	:deep(.cherry) {
		height: 100%;
		border: 1px solid var(--el-border-color-light);
		border-radius: 8px;
		box-shadow: none;
		background: var(--el-bg-color);
	}

	:deep(.cherry-editor),
	:deep(.CodeMirror) {
		height: 100%;
		background: var(--el-bg-color);
		color: var(--el-text-color-primary);
	}

	:deep(.CodeMirror-scroll) {
		min-height: 100%;
	}

	:deep(.CodeMirror-lines) {
		padding: 24px 0;
	}

	:deep(.CodeMirror pre.CodeMirror-line),
	:deep(.CodeMirror pre.CodeMirror-line-like) {
		padding: 0 32px;
		line-height: 1.75;
		font-size: 15px;
	}
}
</style>
