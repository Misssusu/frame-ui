<template>
	<div v-if="candidates.length" class="mt-5">
		<div class="mb-2 flex items-center justify-between">
			<h4 class="text-xs font-semibold text-base-content">{{ title }}</h4>
			<span class="text-[10px] text-gray-500 dark:text-gray-400">{{ $t('aiChatUi.resultsCount', { count: candidates.length }) }}</span>
		</div>
		<div class="overflow-hidden rounded-md border border-base-300/70 dark:border-base-300/40">
			<div
				class="grid grid-cols-[32px_minmax(0,1fr)_62px_16px] gap-2 border-b border-base-300/60 bg-base-200/40 px-3 py-2 text-[10px] text-gray-500 dark:border-base-300/30 dark:text-gray-400"
			>
				<span>#</span>
				<span>{{ $t('aiChatUi.chunk') }}</span>
				<span class="text-right">{{ $t('aiChatUi.similarity') }}</span>
				<span />
			</div>
			<details
				v-for="(candidate, index) in orderedCandidates"
				:key="candidate.candidateId || index"
				class="group border-t border-base-300/60 first:border-t-0 dark:border-base-300/30"
			>
				<summary
					class="grid cursor-pointer list-none grid-cols-[32px_minmax(0,1fr)_62px_16px] items-center gap-2 px-3 py-2.5 text-xs hover:bg-base-200/35"
				>
					<span class="font-mono text-[11px] text-gray-600 dark:text-gray-400">{{ displayRank(candidate, index) }}</span>
					<span class="flex min-w-0 items-center gap-2">
						<span class="truncate text-base-content">{{ candidate.sliceId || candidate.embeddingId || candidate.candidateId }}</span>
						<span
							v-if="candidate.rankDelta"
							class="shrink-0 rounded px-1 py-0.5 text-[9px]"
							:class="candidate.rankDelta > 0 ? 'bg-success/10 text-success' : 'bg-warning/10 text-warning'"
						>
							{{ candidate.rankDelta > 0 ? `↑${candidate.rankDelta}` : `↓${Math.abs(candidate.rankDelta)}` }}
						</span>
					</span>
					<span class="text-right font-mono text-[11px]" :class="candidate.score === undefined ? 'text-gray-400' : 'text-primary'">
						{{ candidate.score === undefined ? '—' : Number(candidate.score).toFixed(4) }}
					</span>
					<el-icon class="transition-transform group-open:rotate-180"><ArrowDown /></el-icon>
				</summary>
				<div class="border-t border-base-300/60 bg-base-200/25 px-3 py-3 dark:border-base-300/30">
					<div class="mb-2 flex flex-wrap gap-x-4 gap-y-1 font-mono text-[10px] text-gray-500 dark:text-gray-400">
						<span v-if="candidate.documentId">document={{ candidate.documentId }}</span>
						<span v-if="candidate.embeddingId">embedding={{ candidate.embeddingId }}</span>
						<span v-if="candidate.recallRank">{{ $t('aiChatUi.retrievalRank', { value: candidate.recallRank }) }}</span>
						<span v-if="candidate.rerankRank">{{ $t('aiChatUi.rerankRank', { value: candidate.rerankRank }) }}</span>
					</div>
					<div class="whitespace-pre-wrap break-words text-xs leading-6 text-gray-700 dark:text-gray-300">
						{{ candidate.content }}
					</div>
				</div>
			</details>
		</div>
	</div>
</template>

<script setup lang="ts">
import { i18n } from '/@/i18n';

import { ArrowDown } from '@element-plus/icons-vue';
import type { RagTraceCandidate } from '../../ts/ragTrace';

const props = withDefaults(
	defineProps<{
		candidates: RagTraceCandidate[];
		title?: string;
	}>(),
	{
		get title() {
			return i18n.global.t('aiChatUi.returnedChunks');
		},
	}
);

const orderedCandidates = computed(() =>
	[...props.candidates].sort((left, right) => (left.rerankRank || left.recallRank || 0) - (right.rerankRank || right.recallRank || 0))
);

const displayRank = (candidate: RagTraceCandidate, index: number) => `#${candidate.rerankRank || candidate.recallRank || index + 1}`;
</script>
