<template>
	<div @click.capture="handleFileDownload" ref="containerRef" :class="['ai-md', { 'ai-md--ready': isReady }]"></div>
</template>

<script setup lang="ts">
import { parseAgentFileLink, replaceAgentFileLinks } from './agentFileLinks';
import { ref, onMounted, onBeforeUnmount, watch, nextTick } from 'vue';
import { useI18n } from 'vue-i18n';

const { t, locale } = useI18n();

import Cherry from 'cherry-markdown';
import 'cherry-markdown/dist/cherry-markdown.min.css';
import { useThemeConfig } from '/@/stores/themeConfig';
import { storeToRefs } from 'pinia';
import type { CherryOptions } from 'cherry-markdown/types/cherry';

// 获取主题配置
const storesThemeConfig = useThemeConfig();
const { themeConfig } = storeToRefs(storesThemeConfig);

const props = withDefaults(defineProps<{ source?: string; inner_suffix?: boolean; agentFiles?: boolean }>(), {
	source: '',
});

const emit = defineEmits<{ 'file-download': [path: string] }>();
let fileLinkObserver: MutationObserver | undefined;

const replaceFileLinks = () => {
	if (props.agentFiles && containerRef.value) replaceAgentFileLinks(containerRef.value, window.location.origin);
};

const handleFileDownload = (event: MouseEvent) => {
	if (!props.agentFiles || !(event.target instanceof Element)) return;
	const target = event.target.closest<HTMLElement>('button[data-agent-file], a[href]');
	if (!target || !containerRef.value?.contains(target)) return;
	const file = target.matches('button[data-agent-file]')
		? { path: target.dataset.agentFile }
		: parseAgentFileLink(target.getAttribute('href') || '', window.location.origin);
	if (!file) return;
	event.preventDefault();
	event.stopPropagation();
	if (file.path) emit('file-download', file.path);
};

// Cherry Markdown 实例
const cherryInstance = ref<Cherry | null>(null);
// 容器引用
const containerRef = ref<HTMLElement | null>(null);
// 初始化完成前隐藏容器，避免刷新时出现默认白底闪烁
const isReady = ref(false);

const handleImageError = (e: Event) => {
	if (e.target instanceof HTMLImageElement) {
		e.target.style.display = 'none';
	}
};

// 监听主题变化
watch([() => themeConfig.value.isDark, locale], () => {
	initCherryInstance();
});

// 监听内容变化
watch(
	() => props.source,
	() => {
		if (cherryInstance.value) {
			cherryInstance.value.setValue(props.source);
		}
	}
);

// 初始化Cherry实例
async function initCherryInstance() {
	isReady.value = false;

	// 销毁旧实例
	if (cherryInstance.value) {
		cherryInstance.value.destroy?.();
		cherryInstance.value = null;
	}

	// 创建新实例
	await nextTick();

	if (!containerRef.value) return;

	fileLinkObserver?.disconnect();
	containerRef.value.removeEventListener('error', handleImageError, true);

	// 创建唯一ID
	const uniqueId = `markdown-container-${Date.now()}-${Math.random().toString(36).substring(2, 9)}`;
	containerRef.value.id = uniqueId;

	const isDark = themeConfig.value.isDark;
	const themeMode = isDark ? 'dark' : 'light';

	const cherryConfig: CherryOptions = {
		id: uniqueId,
		locale: locale.value === 'en' ? 'en_US' : 'zh_CN',
		value: props.source || '',
		toolbars: {
			toolbar: [],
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
				{ className: 'light', label: t('mdRenderer.light') },
				{ className: 'dark', label: t('mdRenderer.dark') },
			],
			mainTheme: themeMode,
			codeBlockTheme: themeMode,
			inlineCodeTheme: isDark ? 'red' : 'black',
		},
		isPreviewOnly: true,
	};

	cherryInstance.value = new Cherry(cherryConfig);
	replaceFileLinks();
	if (props.agentFiles) {
		fileLinkObserver = new MutationObserver(replaceFileLinks);
		fileLinkObserver.observe(containerRef.value, { childList: true, subtree: true, attributes: true, attributeFilter: ['href'] });
	}
	containerRef.value.addEventListener('error', handleImageError, true);

	await nextTick();
	isReady.value = true;
}

onMounted(() => {
	void initCherryInstance();
});

onBeforeUnmount(() => {
	fileLinkObserver?.disconnect();
	containerRef.value?.removeEventListener('error', handleImageError, true);
	cherryInstance.value?.destroy?.();
	cherryInstance.value = null;
});
</script>

<style scoped lang="scss">
.ai-md {
	:deep(.agent-file-download) {
		color: inherit;
		font: inherit;
		text-decoration: underline;
		cursor: pointer;
		background: transparent;
		border: 0;
		padding: 0;
	}

	width: 100%;
	visibility: hidden;
	opacity: 0;
	transition: opacity 0.12s ease;

	&.ai-md--ready {
		visibility: visible;
		opacity: 1;
	}

	:deep(.cherry) {
		display: block;
		height: auto;
		min-height: 0;
		background: transparent;
		box-shadow: none;
	}

	:deep(.cherry .cherry-previewer),
	:deep(.cherry-markdown) {
		height: auto;
		min-height: 0;
		background: transparent;
	}

	:deep(.cherry.cherry--no-toolbar .cherry-editor),
	:deep(.cherry.cherry--no-toolbar .cherry-previewer) {
		max-height: none;
		min-height: 0;
	}

	// 基础样式重置
	// 移除预览区域的左侧边框
	:deep(.cherry-previewer) {
		border-left: none !important;
	}

	:deep(.cherry-markdown) {
		// 段落间距
		p {
			margin-bottom: 0.75rem;
			line-height: 1.6;

			&:last-child {
				margin-bottom: 0;
			}
		}

		// 代码块样式
		pre {
			margin: 0.75rem 0;
			border-radius: 0.5rem;
			background: oklch(var(--b2));

			code {
				font-family: ui-monospace, SFMono-Regular, 'SF Mono', Menlo, Consolas, 'Liberation Mono', monospace;
				font-size: 0.875rem;
				line-height: 1.5;
			}
		}

		// 行内代码
		code:not(pre code) {
			padding: 0.125rem 0.375rem;
			border-radius: 0.25rem;
			background: oklch(var(--b3));
			color: oklch(var(--bc));
			font-size: 0.875em;
			font-family: ui-monospace, SFMono-Regular, 'SF Mono', Menlo, Consolas, 'Liberation Mono', monospace;
		}

		// 列表样式
		ul,
		ol {
			margin: 0.75rem 0;
			padding-left: 1.5rem;

			li {
				margin: 0.25rem 0;
			}
		}

		// 引用样式
		blockquote {
			margin: 0.75rem 0;
			padding-left: 1rem;
			border-left: 4px solid oklch(var(--p));
			color: oklch(var(--bc) / 0.7);
		}

		// 标题样式
		h1,
		h2,
		h3,
		h4,
		h5,
		h6 {
			margin-top: 1rem;
			margin-bottom: 0.5rem;
			font-weight: 600;
			line-height: 1.25;

			&:first-child {
				margin-top: 0;
			}
		}

		h1 {
			font-size: 1.5rem;
		}
		h2 {
			font-size: 1.375rem;
		}
		h3 {
			font-size: 1.25rem;
		}
		h4 {
			font-size: 1.125rem;
		}
		h5,
		h6 {
			font-size: 1rem;
		}

		// 链接样式
		a {
			color: oklch(var(--p));
			text-decoration: underline;

			&:hover {
				color: oklch(var(--pf));
			}
		}

		// 图片样式
		img {
			max-width: 100%;
			height: auto;
			border-radius: 0.5rem;
			margin: 0.75rem 0;

			// 隐藏加载失败的图片
			&[src=''],
			&:not([src]) {
				display: none !important;
			}
		}

		// 水平线
		hr {
			margin: 1rem 0;
			border: none;
			border-top: 1px solid oklch(var(--bc) / 0.2);
		}
	}
}
</style>

<!-- 表格样式 - 需要非 scoped 以正确覆盖 Cherry Markdown 默认样式 -->
<style lang="scss">
// 浅色模式表格样式
.ai-md .cherry-markdown {
	table,
	.cherry-table {
		width: 100% !important;
		margin: 0.75rem 0 !important;
		border-collapse: collapse !important;
		border: 1px solid #e4e7ed !important;
		border-radius: 0.5rem !important;
		overflow: hidden;

		th,
		td {
			padding: 0.75rem 1rem !important;
			border: 1px solid #e4e7ed !important;
			text-align: left !important;
		}

		th {
			background-color: #f5f7fa !important;
			font-weight: 600 !important;
			color: #303133 !important;
			border-bottom: 2px solid #dcdfe6 !important;
		}

		tbody tr:nth-child(even) {
			background-color: #fafafa !important;
		}

		tbody tr:hover {
			background-color: #f0f2f5 !important;
		}
	}

	.cherry-table-container {
		table,
		.cherry-table {
			th,
			td {
				padding: 0.75rem 1rem !important;
				border: 1px solid #e4e7ed !important;
			}

			th {
				background-color: #f5f7fa !important;
				font-weight: 600 !important;
				color: #303133 !important;
				border-bottom: 2px solid #dcdfe6 !important;
			}
		}
	}
}

// 深色模式表格样式
[data-theme='dark'] .ai-md .cherry-markdown,
.dark .ai-md .cherry-markdown {
	table,
	.cherry-table {
		border-color: #374151 !important;

		th,
		td {
			border-color: #374151 !important;
		}

		th {
			background-color: #374151 !important;
			color: #e5e7eb !important;
			border-bottom-color: #4b5563 !important;
		}

		tbody tr:nth-child(even) {
			background-color: rgba(255, 255, 255, 0.03) !important;
		}

		tbody tr:hover {
			background-color: rgba(255, 255, 255, 0.08) !important;
		}
	}

	.cherry-table-container {
		table,
		.cherry-table {
			th,
			td {
				border-color: #374151 !important;
			}

			th {
				background-color: #374151 !important;
				color: #e5e7eb !important;
				border-bottom-color: #4b5563 !important;
			}
		}
	}
}
</style>
