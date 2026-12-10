<template>
	<nav :aria-label="$t('aiChatUi.ragExecutionStages')">
		<button
			v-for="stage in stages"
			:key="stage.stage"
			type="button"
			class="group flex min-h-16 w-full items-start gap-2.5 border-b border-l-[3px] border-b-base-300/60 px-3 py-2.5 text-left transition-colors dark:border-b-base-300/30"
			:class="stage.stage === selectedStage ? 'border-l-primary bg-primary/[0.07]' : 'border-l-transparent hover:bg-base-200/55'"
			:aria-current="stage.stage === selectedStage ? 'step' : undefined"
			@click="emit('select', stage.stage)"
		>
			<span class="mt-0.5 flex h-4 w-4 shrink-0 items-center justify-center rounded-full bg-base-100 text-sm" :class="iconClass(stage.status)">
				<el-icon v-if="stage.status === 'executed'"><CircleCheckFilled /></el-icon>
				<el-icon v-else-if="stage.status === 'running'" class="animate-spin"><Loading /></el-icon>
				<el-icon v-else-if="stage.status === 'degraded'"><WarningFilled /></el-icon>
				<el-icon v-else-if="stage.status === 'failed'"><CircleCloseFilled /></el-icon>
				<el-icon v-else><Remove /></el-icon>
			</span>

			<span class="min-w-0 flex-1">
				<span class="flex items-center gap-1.5">
					<span class="flex h-5 min-w-5 items-center justify-center rounded bg-base-200 px-1 font-mono text-[10px] text-gray-500 dark:text-gray-400">
						{{ stage.index }}
					</span>
					<span class="truncate text-sm font-medium" :class="stage.status === 'skipped' ? 'text-gray-500 dark:text-gray-400' : 'text-base-content'">
						{{ stage.label }}
					</span>
					<span class="ml-auto shrink-0 font-mono text-[10px]" :class="statusTextClass(stage.status)">
						{{ stage.status === 'skipped' ? ragTraceStatusLabel[stage.status] : formatTraceDuration(stage.durationMs) }}
					</span>
				</span>
				<span class="mt-1 block truncate text-[11px] leading-4 text-gray-500 dark:text-gray-400">
					{{ stage.skipReason || stage.description }}
				</span>
			</span>
		</button>
	</nav>
</template>

<script setup lang="ts">
import { CircleCheckFilled, CircleCloseFilled, Loading, Remove, WarningFilled } from '@element-plus/icons-vue';
import type { RagTraceStageView, RagTraceStageViewStatus } from './ragTraceStages';
import { formatTraceDuration, ragTraceStatusLabel } from './ragTraceStages';

defineProps<{
	stages: RagTraceStageView[];
	selectedStage?: string;
}>();

const emit = defineEmits<{
	(e: 'select', stage: string): void;
}>();

const iconClass = (status: RagTraceStageViewStatus) =>
	({
		executed: 'text-success',
		running: 'text-primary',
		skipped: 'border border-gray-300 text-gray-400 dark:border-gray-600',
		degraded: 'text-warning',
		failed: 'text-error',
	}[status]);

const statusTextClass = (status: RagTraceStageViewStatus) =>
	({
		executed: 'text-gray-500 dark:text-gray-400',
		running: 'text-primary',
		skipped: 'text-gray-600 dark:text-gray-400',
		degraded: 'text-warning',
		failed: 'text-error',
	}[status]);
</script>
