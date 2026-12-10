<template>
	<div class="w-full h-96">
		<v-chart v-if="data" :option="chartOption" autoresize />
		<div v-else class="flex items-center justify-center h-full text-base-content/50">{{ $t('aiChatRecordUi.noData') }}</div>
	</div>
</template>

<script setup lang="ts">
import { i18n } from '/@/i18n';

import { computed } from 'vue';
import VChart from 'vue-echarts';
import { use } from 'echarts/core';
import { LineChart } from 'echarts/charts';
import { GridComponent, TooltipComponent, LegendComponent, DataZoomComponent } from 'echarts/components';
import { CanvasRenderer } from 'echarts/renderers';
import type { TokenTrendData } from '/@/types/knowledge/dashboard';

use([LineChart, GridComponent, TooltipComponent, LegendComponent, DataZoomComponent, CanvasRenderer]);

interface Props {
	data: TokenTrendData | null;
}

const props = defineProps<Props>();

const chartOption = computed(() => {
	if (!props.data) return {};

	return {
		tooltip: {
			trigger: 'axis',
			backgroundColor: 'rgba(255, 255, 255, 0.95)',
			borderRadius: 8,
			padding: 12,
			textStyle: { color: '#333' },
		},
		legend: {
			data: [i18n.global.t('aiChatRecordUi.inputTokens'), i18n.global.t('aiChatRecordUi.outputTokens'), i18n.global.t('aiChatRecordUi.totalTokens')],
			top: 10,
			right: 20,
		},
		grid: {
			left: '3%',
			right: '4%',
			bottom: '10%',
			top: '15%',
			containLabel: true,
		},
		xAxis: {
			type: 'category',
			boundaryGap: false,
			data: props.data.dates,
			axisLine: { show: false },
			axisTick: { show: false },
		},
		yAxis: {
			type: 'value',
			splitLine: {
				lineStyle: { color: '#ebeef5', type: 'dashed' },
			},
		},
		dataZoom: [
			{
				type: 'inside',
				start: 0,
				end: 100,
			},
			{
				start: 0,
				end: 100,
				height: 20,
				bottom: 10,
			},
		],
		series: [
			{
				name: i18n.global.t('aiChatRecordUi.inputTokens'),
				type: 'line',
				smooth: true,
				data: props.data.promptTokens,
				itemStyle: { color: '#3B82F6' },
				areaStyle: {
					color: {
						type: 'linear',
						x: 0,
						y: 0,
						x2: 0,
						y2: 1,
						colorStops: [
							{ offset: 0, color: 'rgba(59, 130, 246, 0.3)' },
							{ offset: 1, color: 'rgba(59, 130, 246, 0.05)' },
						],
					},
				},
			},
			{
				name: i18n.global.t('aiChatRecordUi.outputTokens'),
				type: 'line',
				smooth: true,
				data: props.data.completionTokens,
				itemStyle: { color: '#F59E0B' },
				areaStyle: {
					color: {
						type: 'linear',
						x: 0,
						y: 0,
						x2: 0,
						y2: 1,
						colorStops: [
							{ offset: 0, color: 'rgba(245, 158, 11, 0.3)' },
							{ offset: 1, color: 'rgba(245, 158, 11, 0.05)' },
						],
					},
				},
			},
			{
				name: i18n.global.t('aiChatRecordUi.totalTokens'),
				type: 'line',
				smooth: true,
				data: props.data.totalTokens,
				itemStyle: { color: '#10B981' },
				lineStyle: { type: 'dashed' },
			},
		],
	};
});
</script>
