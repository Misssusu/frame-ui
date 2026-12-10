<template>
	<div class="w-full h-64">
		<v-chart v-if="data?.statuses?.length" :option="chartOption" autoresize />
		<div v-else class="flex items-center justify-center h-full text-base-content/50">{{ $t('aiChatRecordUi.noData') }}</div>

		<!-- 成功率显示 -->
		<div v-if="data?.successRate !== undefined" class="text-center mt-4">
			<div class="text-sm text-base-content/60">{{ $t('aiChatRecordUi.successRate') }}</div>
			<div class="text-2xl font-bold text-success">{{ data.successRate.toFixed(1) }}%</div>
		</div>
	</div>
</template>

<script setup lang="ts">
import { i18n } from '/@/i18n';

import { computed } from 'vue';
import VChart from 'vue-echarts';
import { use } from 'echarts/core';
import { PieChart } from 'echarts/charts';
import { TooltipComponent, LegendComponent } from 'echarts/components';
import { CanvasRenderer } from 'echarts/renderers';
import type { LLMStatusData } from '/@/types/knowledge/dashboard';

use([PieChart, TooltipComponent, LegendComponent, CanvasRenderer]);

interface Props {
	data: LLMStatusData | null;
}

const props = defineProps<Props>();

// 状态颜色映射
const statusColors: Record<string, string> = {
	'0': '#9CA3AF', // 未使用 - 灰色
	'1': '#10B981', // 已使用 - 绿色
	'2': '#EF4444', // 敏感词 - 红色
	'3': '#F59E0B', // 用量受限 - 橙色
	'9': '#DC2626', // 失败 - 深红色
};

const chartOption = computed(() => {
	if (!props.data?.statuses?.length) return {};

	return {
		tooltip: {
			trigger: 'item',
			formatter: '{a} <br/>{b}: {c} ({d}%)',
			backgroundColor: 'rgba(255, 255, 255, 0.95)',
			borderRadius: 8,
			padding: 12,
			textStyle: { color: '#333' },
		},
		legend: {
			bottom: 10,
			left: 'center',
		},
		series: [
			{
				name: i18n.global.t('aiChatRecordUi.llmStatus'),
				type: 'pie',
				radius: ['50%', '70%'],
				center: ['50%', '40%'],
				data: props.data.statuses.map((s) => ({
					value: s.count,
					name: s.statusName,
					itemStyle: {
						color: statusColors[s.status] || '#9CA3AF',
					},
				})),
				label: {
					formatter: '{b}\n{d}%',
				},
				emphasis: {
					itemStyle: {
						shadowBlur: 10,
						shadowOffsetX: 0,
						shadowColor: 'rgba(0, 0, 0, 0.5)',
					},
				},
			},
		],
	};
});
</script>
