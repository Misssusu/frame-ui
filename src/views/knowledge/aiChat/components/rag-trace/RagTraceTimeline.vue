<template>
	<div class="flex h-full min-h-0 flex-col">
		<div v-if="filteredStages.length" class="grid min-h-0 flex-1 md:grid-cols-[270px_minmax(0,1fr)]">
			<div class="min-h-0 overflow-y-auto border-b border-base-300/70 bg-base-100 md:border-b-0 md:border-r dark:border-base-300/40">
				<RagTraceStageList :stages="filteredStages" :selected-stage="selectedStage" @select="selectedStage = $event" />
			</div>
			<div class="min-h-0 overflow-y-auto bg-base-100">
				<RagTraceStageDetail v-if="selectedStageView" :stage="selectedStageView" />
			</div>
		</div>

		<div v-else class="flex min-h-0 flex-1 items-center justify-center bg-base-100">
			<el-empty :description="$t('aiChatUi.noMatchingTraceNodes')" :image-size="72">
				<el-button @click="emit('reset-filter')">{{ $t('aiChatUi.clearFilters') }}</el-button>
			</el-empty>
		</div>

		<details v-if="answer" class="group shrink-0 border-t border-base-300/70 bg-base-100 dark:border-base-300/40">
			<summary class="flex h-12 cursor-pointer list-none items-center gap-2 px-5 text-xs">
				<span class="h-2 w-2 shrink-0 rounded-full bg-primary" />
				<span class="shrink-0 font-semibold text-base-content">{{ $t('aiChatUi.currentAnswer') }}</span>
				<span v-if="traceStatus === 'running'" class="shrink-0 text-[10px] text-gray-500 dark:text-gray-400">{{
					$t('aiChatUi.generatingLive')
				}}</span>
				<span class="min-w-0 flex-1 truncate text-gray-500 dark:text-gray-400">{{ answerPreview }}</span>
				<el-icon class="shrink-0 transition-transform group-open:rotate-180"><ArrowDown /></el-icon>
			</summary>
			<div class="max-h-48 overflow-y-auto border-t border-base-300/50 px-5 py-3 dark:border-base-300/30">
				<div class="whitespace-pre-wrap break-words text-xs leading-6 text-gray-700 dark:text-gray-300">{{ answer }}</div>
			</div>
		</details>
	</div>
</template>

<script setup lang="ts">
import { ArrowDown } from '@element-plus/icons-vue';
import { watchImmediate } from '@vueuse/core';
import { computed, shallowRef } from 'vue';
import type { RagTraceEvent, RagTraceState } from '../../ts/ragTrace';
import RagTraceStageDetail from './RagTraceStageDetail.vue';
import RagTraceStageList from './RagTraceStageList.vue';
import { buildRagTraceStages, type RagTraceStageFilter } from './ragTraceStages';

const props = defineProps<{
	events: RagTraceEvent[];
	answer?: string;
	traceStatus: RagTraceState['status'];
	activeFilter: RagTraceStageFilter;
}>();

const emit = defineEmits<{
	(e: 'reset-filter'): void;
}>();

const selectedStage = shallowRef<string>();
const stages = computed(() => buildRagTraceStages(props.events, props.traceStatus));
const answerPreview = computed(() => props.answer?.replace(/\s+/g, ' ').trim() || '');
const filteredStages = computed(() => {
	return stages.value.filter((stage) => {
		const matchesStatus =
			props.activeFilter === 'all' ||
			(props.activeFilter === 'executed' && stage.status === 'executed') ||
			(props.activeFilter === 'skipped' && stage.status === 'skipped') ||
			(props.activeFilter === 'anomaly' && (stage.status === 'degraded' || stage.status === 'failed'));
		return matchesStatus;
	});
});
const selectedStageView = computed(() => filteredStages.value.find((stage) => stage.stage === selectedStage.value));

watchImmediate(filteredStages, (currentStages) => {
	if (currentStages.some((stage) => stage.stage === selectedStage.value)) return;
	const preferredStage =
		currentStages.find((stage) => stage.status === 'running') ||
		currentStages.find((stage) => stage.status === 'failed') ||
		currentStages.find((stage) => stage.status === 'degraded') ||
		currentStages.find((stage) => stage.status === 'executed' && stage.stage !== 'CONFIG') ||
		currentStages.find((stage) => stage.status === 'executed') ||
		currentStages[0];
	selectedStage.value = preferredStage?.stage;
});
</script>
