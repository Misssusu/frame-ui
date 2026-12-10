<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { computed, type Component } from 'vue';
import { CircleCheck, Loading, Tickets, Warning } from '@element-plus/icons-vue';

const props = defineProps<{
	total: number;
	completed: number;
	error: number;
	inProgress: number;
}>();

type SummaryItem = {
	key: 'total' | 'completed' | 'error' | 'inProgress';
	label: string;
	value: number;
	icon: Component;
	isError?: boolean;
};

const summaryItems = computed<SummaryItem[]>(() => [
	{
		key: 'total',
		get label() {
			return t('aiProofreading.totalTasks');
		},
		value: props.total,
		icon: Tickets,
	},
	{
		key: 'completed',
		get label() {
			return t('aiProofreading.completed');
		},
		value: props.completed,
		icon: CircleCheck,
	},
	{
		key: 'error',
		get label() {
			return t('aiProofreading.taskError');
		},
		value: props.error,
		icon: Warning,
		isError: true,
	},
	{
		key: 'inProgress',
		get label() {
			return t('aiProofreading.inProgress');
		},
		value: props.inProgress,
		icon: Loading,
	},
]);
</script>

<template>
	<section class="history-summary" :aria-label="t('aiProofreading.proofreadingTaskStatistics')">
		<div v-for="item in summaryItems" :key="item.key" class="summary-item" :class="{ 'is-error': item.isError }">
			<el-icon class="summary-icon" :size="20">
				<component :is="item.icon" />
			</el-icon>
			<div class="summary-content">
				<span class="summary-label">{{ item.label }}</span>
				<strong class="summary-value">{{ item.value }}</strong>
			</div>
		</div>
	</section>
</template>

<style scoped lang="scss">
.history-summary {
	display: grid;
	grid-template-columns: repeat(4, minmax(0, 1fr));
	min-height: 84px;
	overflow: hidden;
	background: var(--el-bg-color);
	border: 1px solid var(--el-border-color-lighter);
	border-radius: 8px;
}

.summary-item {
	display: flex;
	align-items: center;
	justify-content: center;
	gap: 12px;
	padding: 16px 24px;

	& + & {
		border-left: 1px solid var(--el-border-color-lighter);
	}
}

.summary-icon {
	color: var(--el-color-primary);
}

.summary-content {
	display: flex;
	align-items: baseline;
	gap: 8px;
}

.summary-label {
	font-size: 13px;
	color: var(--el-text-color-secondary);
}

.summary-value {
	font-size: 24px;
	font-weight: 600;
	line-height: 1;
	color: var(--el-text-color-primary);
	font-variant-numeric: tabular-nums;
}

.summary-item.is-error {
	.summary-icon,
	.summary-value {
		color: var(--el-color-danger);
	}
}

@media (max-width: 1024px) {
	.history-summary {
		grid-template-columns: repeat(2, minmax(0, 1fr));
	}

	.summary-item:nth-child(3) {
		border-left: 0;
	}

	.summary-item:nth-child(n + 3) {
		border-top: 1px solid var(--el-border-color-lighter);
	}
}
</style>
