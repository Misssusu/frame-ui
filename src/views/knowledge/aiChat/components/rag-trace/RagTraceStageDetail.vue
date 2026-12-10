<template>
	<div class="min-h-full px-6 py-5">
		<div class="flex items-start gap-3">
			<div class="min-w-0 flex-1">
				<div class="flex flex-wrap items-center gap-2">
					<span class="font-mono text-sm font-semibold text-primary">{{ stage.index }}</span>
					<h3 class="text-base font-semibold text-base-content">{{ stage.label }}</h3>
					<span class="rounded px-1.5 py-0.5 text-[10px] font-medium" :class="statusBadgeClass">
						{{ ragTraceStatusLabel[stage.status] }}
					</span>
				</div>
				<p class="mt-1.5 text-xs text-gray-500 dark:text-gray-400">{{ stage.description }}</p>
			</div>
			<span class="shrink-0 font-mono text-xs text-gray-500 dark:text-gray-400">
				{{ stage.status === 'skipped' ? '—' : formatTraceDuration(stage.durationMs) }}
			</span>
		</div>

		<div
			v-if="stage.status === 'skipped' && !stage.steps?.length"
			class="mt-5 flex gap-2 border-y border-base-300/70 py-3 text-xs text-gray-600 dark:border-base-300/40 dark:text-gray-400"
		>
			<el-icon class="mt-0.5 shrink-0"><InfoFilled /></el-icon>
			<span>{{ stage.skipReason }}</span>
		</div>

		<div v-if="stage.error" class="mt-4 flex gap-2 rounded-md bg-error/10 px-3 py-2.5 text-xs text-error">
			<el-icon class="mt-0.5 shrink-0"><CircleCloseFilled /></el-icon>
			<div>
				<div>{{ stage.error.message }}</div>
				<div class="mt-1 font-mono text-[10px] opacity-70">{{ stage.error.code }}</div>
			</div>
		</div>

		<div v-if="degradations.length" class="mt-4 space-y-2">
			<div
				v-for="(degradation, index) in degradations"
				:key="`${degradation.code}-${index}`"
				class="flex gap-2 rounded-md bg-warning/10 px-3 py-2.5 text-xs text-warning"
			>
				<el-icon class="mt-0.5 shrink-0"><WarningFilled /></el-icon>
				<div>
					<div>{{ degradation.message }}</div>
					<div class="mt-1 font-mono text-[10px] opacity-70">{{ degradation.code }}</div>
				</div>
			</div>
		</div>

		<div v-if="stage.steps?.length" class="mt-5">
			<h4 class="mb-2 text-xs font-semibold text-base-content">{{ $t('aiChatUi.executionDetails') }}</h4>
			<div class="divide-y divide-base-300/50 rounded-md border border-base-300/70 dark:divide-base-300/30 dark:border-base-300/40">
				<div v-for="step in stage.steps" :key="step.stage" class="flex items-start gap-2.5 px-3 py-2.5">
					<span class="mt-0.5 flex h-4 w-4 shrink-0 items-center justify-center rounded-full text-sm" :class="substepIconClass(step.status)">
						<el-icon v-if="step.status === 'executed'"><CircleCheckFilled /></el-icon>
						<el-icon v-else-if="step.status === 'running'" class="animate-spin"><Loading /></el-icon>
						<el-icon v-else-if="step.status === 'degraded'"><WarningFilled /></el-icon>
						<el-icon v-else-if="step.status === 'failed'"><CircleCloseFilled /></el-icon>
						<el-icon v-else><Remove /></el-icon>
					</span>
					<div class="min-w-0 flex-1">
						<div class="flex items-center gap-2">
							<span class="text-xs font-medium" :class="step.status === 'skipped' ? 'text-gray-500 dark:text-gray-400' : 'text-base-content'">
								{{ step.label }}
							</span>
							<span class="text-[10px]" :class="substepStatusClass(step.status)">{{ ragTraceStatusLabel[step.status] }}</span>
							<span class="ml-auto shrink-0 font-mono text-[10px] text-gray-500 dark:text-gray-400">
								{{ step.status === 'skipped' ? '—' : formatTraceDuration(step.durationMs) }}
							</span>
						</div>
						<p class="mt-1 text-[11px] leading-4 text-gray-500 dark:text-gray-400">{{ step.skipReason || step.description }}</p>
					</div>
				</div>
			</div>
		</div>

		<dl v-if="detailEntries.length" class="mt-5 grid grid-cols-1 border-y border-base-300/70 sm:grid-cols-2 dark:border-base-300/40">
			<div
				v-for="([key, value], index) in detailEntries"
				:key="key"
				class="grid min-w-0 grid-cols-[84px_1fr] gap-2 border-b border-base-300/50 py-3 text-xs last:border-b-0 sm:odd:pr-5 sm:even:border-l sm:even:pl-5 dark:border-base-300/30"
				:class="{ 'sm:border-b-0': index >= detailEntries.length - 2 }"
			>
				<dt class="text-gray-500 dark:text-gray-400">{{ dataLabel(key) }}</dt>
				<dd class="break-words font-mono text-[11px] text-base-content">{{ formatValue(value) }}</dd>
			</div>
		</dl>

		<div v-if="sourceQuery" class="mt-5">
			<h4 class="mb-2 text-xs font-semibold text-base-content">{{ $t('aiChatUi.inputQuery') }}</h4>
			<div class="rounded-md bg-base-200/60 px-3 py-2 text-xs">{{ sourceQuery }}</div>
		</div>

		<div v-if="generatedQueries.length" class="mt-5">
			<div class="mb-2 flex items-center justify-between">
				<h4 class="text-xs font-semibold text-base-content">{{ $t('aiChatUi.queryVariants') }}</h4>
				<span class="text-[10px] text-gray-500 dark:text-gray-400">{{ $t('aiChatUi.resultsCount', { count: generatedQueries.length }) }}</span>
			</div>
			<div class="divide-y divide-base-300/50 rounded-md border border-base-300/70 dark:divide-base-300/30 dark:border-base-300/40">
				<div v-for="(query, index) in generatedQueries" :key="`${query.text}-${index}`" class="flex gap-3 px-3 py-2 text-xs">
					<span class="min-w-0 flex-1 break-words">{{ query.text }}</span>
					<span class="font-mono text-gray-500 dark:text-gray-400">×{{ query.weight }}</span>
				</div>
			</div>
		</div>

		<RagTraceCandidates :candidates="candidates" />
		<RagTraceCandidates :candidates="inputCandidates" :title="$t('aiChatUi.chunksSentToTheModel')" />

		<details v-if="promptCodes.length || technicalEntries.length" class="group mt-5 border-t border-base-300/70 pt-4">
			<summary class="flex cursor-pointer list-none items-center gap-2 text-xs font-medium text-gray-600 dark:text-gray-400">
				<el-icon><Connection /></el-icon>
				<span>{{ $t('aiChatUi.technicalDetails') }}</span>
				<el-icon class="ml-auto transition-transform group-open:rotate-180"><ArrowDown /></el-icon>
			</summary>
			<div class="mt-3 space-y-3 border-t border-base-300/50 pt-3 dark:border-base-300/30">
				<div v-if="promptCodes.length">
					<div class="mb-1.5 text-[10px] text-gray-500 dark:text-gray-400">{{ $t('aiChatUi.promptCode') }}</div>
					<div class="flex flex-wrap gap-1.5">
						<span v-for="code in promptCodes" :key="code" class="rounded bg-base-200/60 px-2 py-1 font-mono text-[10px]">
							{{ code }}
						</span>
					</div>
				</div>
				<div v-for="[key, value] in technicalEntries" :key="key" class="grid grid-cols-[88px_1fr] gap-2 text-[11px]">
					<span class="text-gray-500 dark:text-gray-400">{{ dataLabel(key) }}</span>
					<span class="break-all font-mono">{{ formatValue(value) }}</span>
				</div>
			</div>
		</details>
	</div>
</template>

<script setup lang="ts">
import { i18n } from '/@/i18n';

import { ArrowDown, CircleCheckFilled, CircleCloseFilled, Connection, InfoFilled, Loading, Remove, WarningFilled } from '@element-plus/icons-vue';
import type { RagTraceCandidate } from '../../ts/ragTrace';
import RagTraceCandidates from './RagTraceCandidates.vue';
import type { RagTraceStageView, RagTraceStageViewStatus } from './ragTraceStages';
import { formatTraceDuration, ragTraceStatusLabel } from './ragTraceStages';

const props = defineProps<{
	stage: RagTraceStageView;
}>();

const summaryKeys = new Set([
	'datasetId',
	'topK',
	'minScore',
	'embeddingModel',
	'rerankerEnabled',
	'rerankerModel',
	'standardAnswerEnabled',
	'synonymExpansionEnabled',
	'webSearchFallbackEnabled',
	'model',
	'dimensions',
	'resultCount',
	'inputCount',
	'variantCount',
	'enabled',
	'outcome',
	'candidateId',
	'score',
]);
const hiddenKeys = new Set(['candidates', 'degradations', 'inputCandidates', 'queries', 'promptCodes', 'degraded']);

const statusBadgeClass = computed(
	() =>
		({
			executed: 'bg-success/10 text-success',
			running: 'bg-primary/10 text-primary',
			skipped: 'bg-base-200 text-gray-500 dark:text-gray-400',
			degraded: 'bg-warning/10 text-warning',
			failed: 'bg-error/10 text-error',
		}[props.stage.status])
);
const detailEntries = computed(() =>
	Object.entries(props.stage.data).filter(([key, value]) => summaryKeys.has(key) && !hiddenKeys.has(key) && value !== undefined && value !== null)
);
const technicalEntries = computed(() =>
	Object.entries(props.stage.data).filter(([key, value]) => !summaryKeys.has(key) && !hiddenKeys.has(key) && value !== undefined && value !== null)
);
const degradations = computed(() =>
	Array.isArray(props.stage.data.degradations) ? (props.stage.data.degradations as Array<{ code: string; message: string }>) : []
);
const asCandidates = (value: unknown): RagTraceCandidate[] => (Array.isArray(value) ? (value as RagTraceCandidate[]) : []);
const candidates = computed(() => asCandidates(props.stage.data.candidates));
const inputCandidates = computed(() => asCandidates(props.stage.data.inputCandidates));
const promptCodes = computed(() => (Array.isArray(props.stage.data.promptCodes) ? (props.stage.data.promptCodes as string[]) : []));
const queries = computed(() =>
	Array.isArray(props.stage.data.queries) ? (props.stage.data.queries as Array<{ text: string; weight: number }>) : []
);
const sourceQuery = computed(() => (props.stage.stage === 'SYNONYM_RECALL' ? queries.value[0]?.text : undefined));
const generatedQueries = computed(() => (props.stage.stage === 'SYNONYM_RECALL' ? queries.value.slice(1) : queries.value));

const substepIconClass = (status: RagTraceStageViewStatus) =>
	({
		executed: 'text-success',
		running: 'text-primary',
		skipped: 'border border-gray-300 text-gray-400 dark:border-gray-600',
		degraded: 'text-warning',
		failed: 'text-error',
	}[status]);

const substepStatusClass = (status: RagTraceStageViewStatus) =>
	({
		executed: 'text-success',
		running: 'text-primary',
		skipped: 'text-gray-500 dark:text-gray-400',
		degraded: 'text-warning',
		failed: 'text-error',
	}[status]);

const formatValue = (value: unknown) => {
	if (typeof value === 'boolean') return value ? i18n.global.t('aiChatUi.yes') : i18n.global.t('aiChatUi.no');
	if (Array.isArray(value)) return value.map((item) => (typeof item === 'object' && item !== null ? JSON.stringify(item) : String(item))).join(', ');
	if (typeof value === 'object' && value !== null) return JSON.stringify(value);
	return String(value);
};

const dataLabel = (key: string) =>
	({
		datasetId: i18n.global.t('aiChatUi.knowledgeBase'),
		topK: 'Top K',
		minScore: i18n.global.t('aiChatUi.minimumSimilarity'),
		embeddingModel: i18n.global.t('aiChatUi.embeddingModel'),
		rerankerEnabled: i18n.global.t('aiChatUi.enableReranking'),
		rerankerModel: i18n.global.t('aiChatUi.rerankingModel'),
		standardAnswerEnabled: i18n.global.t('aiChatUi.standardQA'),
		synonymExpansionEnabled: i18n.global.t('aiChatUi.synonymExpansion'),
		webSearchFallbackEnabled: i18n.global.t('aiChatUi.webSearchFallback2'),
		model: i18n.global.t('aiChatUi.model'),
		inputLength: i18n.global.t('aiChatUi.inputLength'),
		dimensions: i18n.global.t('aiChatUi.vectorDimensions'),
		resultCount: i18n.global.t('aiChatUi.resultCount'),
		inputCount: i18n.global.t('aiChatUi.inputCount'),
		uniqueCount: i18n.global.t('aiChatUi.countAfterDeduplication'),
		decisions: i18n.global.t('aiChatUi.chunkDecision'),
		variantCount: i18n.global.t('aiChatUi.variantCount'),
		enabled: i18n.global.t('aiChatUi.enabled'),
		outcome: i18n.global.t('aiChatUi.result'),
		resultLength: i18n.global.t('aiChatUi.searchResultLength'),
		inputSource: i18n.global.t('aiChatUi.inputSource'),
		candidateId: i18n.global.t('aiChatUi.candidateIdentifier'),
		score: i18n.global.t('aiChatUi.similarity'),
	}[key] || key);
</script>
