<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { computed } from 'vue';
import { CircleCheckFilled, Delete, Document, RefreshRight } from '@element-plus/icons-vue';
import { marked } from 'marked';
import DOMPurify from 'dompurify';
import type { SliceItem } from '/@/api/knowledge/aiSlice';

const props = defineProps<{ slice: SliceItem }>();
const emit = defineEmits<{
	open: [];
	retrain: [];
	delete: [];
}>();

const title = computed(() => (props.slice.answerText ? props.slice.content : props.slice.name));
const previewText = computed(() => {
	const html = marked.parse(props.slice.answerText || props.slice.content || '', { async: false, breaks: true }) as string;
	const fragment = DOMPurify.sanitize(html, { RETURN_DOM_FRAGMENT: true });
	// 卡片仅展示连续文本，完整的 Markdown 排版仍由详情抽屉负责。
	fragment.querySelectorAll('p, div, br, li, pre, th, td, h1, h2, h3, h4, h5, h6, blockquote').forEach((element) => {
		element.append(' ');
	});
	return (fragment.textContent || '').replace(/\s+/g, ' ').trim();
});
</script>

<template>
	<article
		class="slice-card min-w-0 cursor-pointer rounded-[8px] border border-br-light bg-[var(--el-bg-color)] px-4 pb-2 pt-3 transition-colors hover:border-primary-light-5 focus-within:border-primary"
		@click="emit('open')"
	>
		<div class="flex h-6 min-w-0 items-center gap-3">
			<button
				type="button"
				class="flex min-w-0 flex-1 items-center gap-3 rounded text-left outline-none focus-visible:ring-2 focus-visible:ring-primary"
				:aria-label="t('knowledgeAiSlice.viewChunk', { title: title || '' })"
				@click.stop="emit('open')"
			>
				<el-icon class="shrink-0 text-primary dark:text-blue-400" :size="24"><Document /></el-icon>
				<span class="truncate text-[15px] font-semibold text-[var(--el-text-color-primary)]" :title="title">{{ title }}</span>
			</button>
			<span
				v-if="slice.sliceStatus === '1'"
				class="flex shrink-0 items-center gap-1 rounded bg-green-50 px-2 py-0.5 text-xs font-medium leading-5 text-green-700 dark:bg-green-900/30 dark:text-green-400"
			>
				<el-icon :size="14"><CircleCheckFilled /></el-icon> {{ t('knowledgeAiSlice.trained') }}
			</span>
		</div>

		<p class="mt-2.5 line-clamp-3 h-[72px] break-words text-[16px] leading-6 text-gray-600 dark:text-gray-300">{{ previewText }}</p>

		<div class="mt-2 flex flex-wrap items-center justify-between gap-x-3 border-t border-gray-100 pt-1.5 dark:border-gray-700">
			<div class="flex items-center gap-1.5 whitespace-nowrap text-[13px] text-gray-500 dark:text-gray-400">
				<span>{{ t('knowledgeAiSlice.characterCount', { count: slice.charCount }) }} </span>
				<span aria-hidden="true">·</span>
				<span> {{ t('knowledgeAiSlice.hitCount', { count: slice.hitCount }) }} </span>
			</div>
			<div class="flex shrink-0 items-center gap-3">
				<el-button
					v-auth="'knowledge_aiSlice_del'"
					text
					size="small"
					:icon="RefreshRight"
					class="!px-1 !text-gray-500 hover:!text-primary dark:!text-gray-400 dark:hover:!text-primary"
					@click.stop="emit('retrain')"
				>
					{{ t('knowledgeAiSlice.retrain') }}
				</el-button>
				<el-button
					v-auth="'knowledge_aiSlice_del'"
					text
					size="small"
					:icon="Delete"
					class="!ml-0 !px-1 !text-gray-500 hover:!text-red-500 dark:!text-gray-400 dark:hover:!text-red-400"
					@click.stop="emit('delete')"
				>
					{{ t('knowledgeAiSlice.delete') }}
				</el-button>
			</div>
		</div>
	</article>
</template>
