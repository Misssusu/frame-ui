<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { computed, ref, watch } from 'vue';
import { ArrowDown, Document } from '@element-plus/icons-vue';
import type { AiSliceRecallResult } from '/@/api/knowledge/aiSlice';

interface Props {
	results: AiSliceRecallResult[];
	selectedSliceId?: string | number;
	query: string;
}

interface Emits {
	select: [sliceId: string | number];
}

interface ContentPart {
	text: string;
	highlighted: boolean;
}

const props = defineProps<Props>();
const emit = defineEmits<Emits>();
const metadataVisible = ref(false);

const selectedResult = computed(() => props.results.find((item) => item.sliceId === props.selectedSliceId) ?? props.results[0]);
const selectedRank = computed(
	() =>
		Math.max(
			0,
			props.results.findIndex((item) => item.sliceId === selectedResult.value?.sliceId)
		) + 1
);
const highlightedContent = computed(() => splitContent(selectedResult.value?.content ?? '', props.query));

watch(
	() => props.selectedSliceId,
	() => {
		metadataVisible.value = false;
	}
);

function splitContent(content: string, query: string): ContentPart[] {
	const keyword = query.trim();
	if (!keyword) return [{ text: content, highlighted: false }];

	const escapedKeyword = keyword.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
	const matcher = new RegExp(`(${escapedKeyword})`, 'gi');
	return content
		.split(matcher)
		.filter(Boolean)
		.map((text) => ({ text, highlighted: text.toLocaleLowerCase() === keyword.toLocaleLowerCase() }));
}

function documentName(result: AiSliceRecallResult): string {
	return result.documentName || t('knowledgeAiDataset.untitledDocument');
}

function documentType(result: AiSliceRecallResult): string {
	const extension = documentName(result).split('.').pop();
	return extension && extension !== documentName(result) ? extension.toUpperCase() : t('knowledgeAiDataset.document');
}

function contentPreview(content: string): string {
	return content.replace(/\s+/g, ' ').trim();
}

function formatScore(score: string): string {
	const numericScore = Number.parseFloat(score);
	return Number.isFinite(numericScore) ? `${numericScore.toFixed(2)}%` : score;
}
</script>

<template>
	<div class="recall-result-container">
		<section class="recall-result-panel grid h-[28rem] overflow-hidden border-y border-[var(--el-border-color-lighter)] bg-[var(--el-bg-color)]">
			<div class="flex min-h-0 flex-col border-r border-[var(--el-border-color-lighter)]">
				<div
					class="grid grid-cols-[3.25rem_minmax(0,1fr)_5.5rem] items-center bg-[var(--el-fill-color-extra-light)] px-3 py-2.5 text-xs text-[var(--el-text-color-secondary)]"
				>
					<span> {{ t('knowledgeAiDataset.no') }} </span>
					<span> {{ t('knowledgeAiDataset.documentAndChunkPreview') }} </span>
					<span class="text-right"> {{ t('knowledgeAiDataset.similarity') }} </span>
				</div>

				<div class="min-h-0 flex-1 overflow-y-auto">
					<button
						v-for="(result, index) in results"
						:key="result.sliceId"
						type="button"
						class="group grid w-full grid-cols-[3.25rem_minmax(0,1fr)_5.5rem] items-center border-b border-[var(--el-border-color-extra-light)] px-3 py-3 text-left transition-colors hover:bg-[var(--el-fill-color-light)] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-[var(--el-color-primary-light-3)]"
						:class="
							result.sliceId === selectedResult?.sliceId
								? 'border-l-[3px] border-l-[var(--el-color-primary)] bg-[var(--el-color-primary-light-9)] pl-[9px]'
								: 'border-l-[3px] border-l-transparent pl-[9px]'
						"
						:aria-pressed="result.sliceId === selectedResult?.sliceId"
						@click="emit('select', result.sliceId)"
					>
						<span
							class="text-sm"
							:class="
								result.sliceId === selectedResult?.sliceId ? 'font-medium text-[var(--el-color-primary)]' : 'text-[var(--el-text-color-regular)]'
							"
						>
							{{ index + 1 }}
						</span>
						<span class="min-w-0 pr-3">
							<span class="flex min-w-0 items-center gap-2">
								<span
									class="grid size-7 shrink-0 place-items-center rounded-md bg-emerald-50 text-emerald-600 dark:bg-emerald-950/40 dark:text-emerald-400"
								>
									<el-icon><Document /></el-icon>
								</span>
								<strong class="truncate text-sm font-medium text-[var(--el-text-color-primary)]" :title="documentName(result)">
									{{ documentName(result) }}
								</strong>
							</span>
							<span class="mt-1 block truncate text-xs text-[var(--el-text-color-secondary)]" :title="contentPreview(result.content)">
								{{ contentPreview(result.content) }}
							</span>
						</span>
						<strong
							class="text-right text-sm font-medium tabular-nums"
							:class="result.sliceId === selectedResult?.sliceId ? 'text-[var(--el-color-primary)]' : 'text-[var(--el-text-color-primary)]'"
						>
							{{ formatScore(result.score) }}
						</strong>
					</button>
				</div>
			</div>

			<article v-if="selectedResult" class="flex min-h-0 flex-col px-5 py-4">
				<header class="flex items-start justify-between gap-4 border-b border-[var(--el-border-color-lighter)] pb-4">
					<div class="flex min-w-0 items-start gap-3">
						<span
							class="grid size-9 shrink-0 place-items-center rounded-lg bg-emerald-50 text-lg text-emerald-600 dark:bg-emerald-950/40 dark:text-emerald-400"
						>
							<el-icon><Document /></el-icon>
						</span>
						<div class="min-w-0">
							<h3 class="m-0 truncate text-base font-semibold text-[var(--el-text-color-primary)]" :title="documentName(selectedResult)">
								{{ documentName(selectedResult) }}
							</h3>
							<p class="mt-1 text-xs text-[var(--el-text-color-secondary)]">
								{{ documentType(selectedResult) }} · {{ t('knowledgeAiDataset.retrievedChunkRank', { rank: selectedRank }) }}
							</p>
						</div>
					</div>
					<div class="shrink-0 text-right">
						<span class="text-xs text-[var(--el-text-color-secondary)]"> {{ t('knowledgeAiDataset.similarity') }} </span>
						<strong class="ml-2 text-base font-semibold text-[var(--el-color-primary)] tabular-nums">{{ formatScore(selectedResult.score) }}</strong>
					</div>
				</header>

				<div class="min-h-0 flex-1 overflow-y-auto py-4">
					<p class="m-0 whitespace-pre-wrap break-words text-sm leading-7 text-[var(--el-text-color-primary)]">
						<span
							v-for="(part, index) in highlightedContent"
							:key="`${index}-${part.text}`"
							:class="part.highlighted ? 'rounded-sm bg-[var(--el-color-primary-light-8)] px-0.5' : ''"
						>
							{{ part.text }}
						</span>
					</p>
				</div>

				<footer class="border-t border-[var(--el-border-color-lighter)] pt-3">
					<button
						type="button"
						class="flex items-center gap-1.5 text-xs text-[var(--el-text-color-regular)] transition-colors hover:text-[var(--el-color-primary)] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--el-color-primary-light-5)]"
						:aria-expanded="metadataVisible"
						@click="metadataVisible = !metadataVisible"
					>
						<el-icon class="transition-transform" :class="metadataVisible ? 'rotate-180' : ''"><ArrowDown /></el-icon>
						{{ metadataVisible ? t('knowledgeAiDataset.hideMetadata') : t('knowledgeAiDataset.viewMetadata') }}
					</button>
					<pre
						v-if="metadataVisible"
						class="mt-3 max-h-32 overflow-auto rounded-md bg-[var(--el-fill-color-light)] p-3 text-xs leading-5 whitespace-pre-wrap break-all text-[var(--el-text-color-regular)]"
						>{{ selectedResult.metadata || t('knowledgeAiDataset.noMetadata') }}</pre
					>
				</footer>
			</article>
		</section>
	</div>
</template>

<style scoped>
.recall-result-container {
	container-type: inline-size;
}

.recall-result-panel {
	grid-template-columns: minmax(18rem, 38%) minmax(0, 1fr);
}

@container (max-width: 46rem) {
	.recall-result-panel {
		grid-template-columns: minmax(0, 1fr);
		height: auto;
	}

	.recall-result-panel > :first-child {
		border-right: 0;
		border-bottom: 1px solid var(--el-border-color-lighter);
	}
}
</style>
