<template>
	<el-drawer
		:model-value="modelValue"
		:size="drawerSize"
		:with-header="false"
		:destroy-on-close="false"
		class="rag-trace-drawer"
		@update:model-value="emit('update:modelValue', $event)"
	>
		<div class="flex h-full min-h-0 flex-col bg-base-100">
			<header class="shrink-0 border-b border-base-300/70 bg-base-100 px-5 pb-3.5 pt-4 dark:border-base-300/40">
				<div class="flex items-start gap-3">
					<div class="min-w-0 flex-1">
						<div class="flex flex-wrap items-center gap-2">
							<h2 class="text-base font-semibold tracking-tight text-base-content">{{ $t('aiChatUi.ragExecutionTrace') }}</h2>
							<span v-if="state" class="rounded px-1.5 py-0.5 text-[10px] font-medium" :class="statusClass">
								{{ statusLabel }}
							</span>
						</div>
						<p class="mt-1 text-xs text-gray-500 dark:text-gray-400">{{ $t('aiChatUi.visibleOnlyInThisSession') }}</p>
					</div>

					<div class="flex shrink-0 items-center gap-1">
						<button
							type="button"
							class="flex h-8 w-8 items-center justify-center rounded-md text-gray-500 transition-colors hover:bg-base-200 hover:text-base-content dark:text-gray-400"
							:aria-label="$t('aiChatUi.closeExecutionTrace')"
							@click="emit('update:modelValue', false)"
						>
							<el-icon :size="18"><Close /></el-icon>
						</button>
					</div>
				</div>

				<div
					v-if="state"
					class="mt-3 flex h-9 items-center overflow-x-auto rounded-md border border-base-300/70 bg-base-200/30 text-[11px] text-gray-600 dark:border-base-300/40 dark:text-gray-400"
					:aria-label="$t('aiChatUi.filterByExecutionStatus')"
				>
					<button
						v-for="filter in headerFilters"
						:key="filter.value"
						type="button"
						class="flex h-full shrink-0 items-center gap-1.5 border-r border-base-300/70 px-3 transition-colors dark:border-base-300/40"
						:class="
							activeFilter === filter.value
								? 'bg-primary/10 font-medium text-primary'
								: 'hover:bg-base-200 hover:text-base-content dark:hover:bg-base-200/60'
						"
						:aria-pressed="activeFilter === filter.value"
						@click="activeFilter = filter.value"
					>
						<span v-if="filter.dotClass" class="h-1.5 w-1.5 rounded-full" :class="filter.dotClass" />
						<span>{{ filter.label }}</span>
					</button>
					<span class="shrink-0 px-3 font-mono">{{ totalDuration }}</span>
				</div>
			</header>

			<div class="min-h-0 flex-1">
				<RagTraceTimeline
					v-if="state"
					:events="state.events"
					:answer="answer"
					:trace-status="state.status"
					:active-filter="activeFilter"
					@reset-filter="activeFilter = 'all'"
				/>
				<div v-else class="flex h-full items-center justify-center text-sm text-gray-600 dark:text-gray-400">{{ $t('aiChatUi.noTraceData') }}</div>
			</div>
		</div>
	</el-drawer>
</template>

<script setup lang="ts">
import { i18n } from '/@/i18n';

import { Close } from '@element-plus/icons-vue';
import { useMediaQuery } from '@vueuse/core';
import { computed, shallowRef, watch } from 'vue';
import type { RagTraceState } from '../../ts/ragTrace';
import { buildRagTraceStages, formatTraceDuration, RAG_TRACE_STAGE_DEFINITIONS, type RagTraceStageFilter } from './ragTraceStages';
import RagTraceTimeline from './RagTraceTimeline.vue';

const props = defineProps<{
	modelValue: boolean;
	state?: RagTraceState;
	answer?: string;
}>();

const emit = defineEmits<{
	(e: 'update:modelValue', value: boolean): void;
}>();

const isMobile = useMediaQuery('(max-width: 767px)');
const drawerSize = computed(() => (isMobile.value ? '100%' : 'min(820px, 100%)'));
const stageCount = RAG_TRACE_STAGE_DEFINITIONS.length;
const activeFilter = shallowRef<RagTraceStageFilter>('all');
const stages = computed(() => buildRagTraceStages(props.state?.events || [], props.state?.status));
const statusCounts = computed(() => ({
	executed: stages.value.filter((stage) => stage.status === 'executed').length,
	skipped: stages.value.filter((stage) => stage.status === 'skipped').length,
	anomaly: stages.value.filter((stage) => stage.status === 'degraded' || stage.status === 'failed').length,
}));
const headerFilters = computed(() => [
	{
		value: 'all' as const,
		get label() {
			return i18n.global.t('aiChatUi.nodesP0', { p0: stageCount });
		},
		dotClass: '',
	},
	{
		value: 'executed' as const,
		get label() {
			return i18n.global.t('aiChatUi.executedP0', { p0: statusCounts.value.executed });
		},
		dotClass: 'bg-success',
	},
	{
		value: 'skipped' as const,
		get label() {
			return i18n.global.t('aiChatUi.notExecutedP0', { p0: statusCounts.value.skipped });
		},
		dotClass: 'bg-gray-400',
	},
	...(statusCounts.value.anomaly
		? [
				{
					value: 'anomaly' as const,
					get label() {
						return i18n.global.t('aiChatUi.abnormalP0', { p0: statusCounts.value.anomaly });
					},
					dotClass: 'bg-error',
				},
		  ]
		: []),
]);
watch(
	() => props.state?.traceId,
	() => {
		activeFilter.value = 'all';
	}
);
const totalDuration = computed(() => {
	const events = props.state?.events || [];
	if (!events.length) return '—';
	const timestamps = events.map((event) => Number(event.timestamp)).filter((timestamp) => Number.isFinite(timestamp));
	if (timestamps.length > 1) {
		return formatTraceDuration(Math.max(...timestamps) - Math.min(...timestamps));
	}
	const durations = events.map((event) => event.durationMs).filter((duration): duration is number => duration !== undefined);
	return formatTraceDuration(durations.length ? Math.max(...durations) : undefined);
});
const statusLabel = computed(
	() =>
		({
			running: i18n.global.t('aiChatUi.running'),
			completed: i18n.global.t('aiChatUi.complete'),
			failed: i18n.global.t('aiChatUi.executionFailed'),
			interrupted: i18n.global.t('aiChatUi.stopped'),
		}[props.state?.status || 'running'])
);
const statusClass = computed(() =>
	props.state?.status === 'failed'
		? 'bg-error/10 text-error'
		: props.state?.status === 'interrupted'
		? 'bg-warning/10 text-warning'
		: props.state?.status === 'completed'
		? 'bg-success/10 text-success'
		: 'bg-primary/10 text-primary'
);
</script>

<style>
.rag-trace-drawer .el-drawer__body {
	padding: 0;
	overflow: hidden;
}
</style>
