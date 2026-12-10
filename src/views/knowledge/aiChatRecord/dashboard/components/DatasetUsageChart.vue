<template>
	<div class="w-full h-80">
		<v-chart v-if="data?.datasets?.length" :option="chartOption" autoresize />
		<div v-else class="flex items-center justify-center h-full text-base-content/50">{{ $t('aiChatRecordUi.noData') }}</div>
	</div>
</template>

<script setup lang="ts">
import { i18n } from '/@/i18n';

import { computed } from 'vue';
import VChart from 'vue-echarts';
import { use } from 'echarts/core';
import { BarChart, LineChart } from 'echarts/charts';
import { GridComponent, TooltipComponent, LegendComponent } from 'echarts/components';
import { CanvasRenderer } from 'echarts/renderers';
import type { DatasetUsageData } from '/@/types/knowledge/dashboard';

use([BarChart, LineChart, GridComponent, TooltipComponent, LegendComponent, CanvasRenderer]);

interface Props {
	data: DatasetUsageData | null;
}

const props = defineProps<Props>();

const chartOption = computed(() => {
	if (!props.data?.datasets?.length) return {};

	const datasets = props.data.datasets;
	const names = datasets.map((d) => d.datasetName);
	const usageCounts = datasets.map((d) => d.usageCount);
	const avgSuitability = datasets.map((d) => d.avgSuitability);

	return {
		tooltip: {
			trigger: 'axis',
			axisPointer: { type: 'cross' },
			backgroundColor: 'rgba(255, 255, 255, 0.95)',
			borderRadius: 8,
			padding: 12,
			textStyle: { color: '#333' },
		},
		legend: {
			data: [i18n.global.t('aiChatRecordUi.usageCount'), i18n.global.t('aiChatRecordUi.averageMatchScore')],
			top: 5,
		},
		grid: {
			left: '3%',
			right: '4%',
			bottom: '3%',
			top: '15%',
			containLabel: true,
		},
		xAxis: {
			type: 'category',
			data: names,
			axisLine: { show: false },
			axisTick: { show: false },
		},
		yAxis: [
			{
				type: 'value',
				name: i18n.global.t('aiChatRecordUi.usageCount'),
				splitLine: {
					lineStyle: { color: '#ebeef5', type: 'dashed' },
				},
			},
			{
				type: 'value',
				name: i18n.global.t('aiChatRecordUi.matchScore'),
				min: 0,
				max: 100,
				splitLine: { show: false },
			},
		],
		series: [
			{
				name: i18n.global.t('aiChatRecordUi.usageCount'),
				type: 'bar',
				data: usageCounts,
				itemStyle: {
					color: '#3B82F6',
				},
			},
			{
				name: i18n.global.t('aiChatRecordUi.averageMatchScore'),
				type: 'line',
				yAxisIndex: 1,
				data: avgSuitability,
				itemStyle: {
					color: '#10B981',
				},
				lineStyle: {
					width: 2,
				},
			},
		],
	};
});
</script>
