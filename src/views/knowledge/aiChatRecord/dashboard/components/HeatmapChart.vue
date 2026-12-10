<template>
	<div class="w-full h-80">
		<v-chart v-if="data?.data?.length" :option="chartOption" autoresize />
		<div v-else class="flex items-center justify-center h-full text-base-content/50">{{ $t('aiChatRecordUi.noData') }}</div>
	</div>
</template>

<script setup lang="ts">
import { i18n } from '/@/i18n';

import { computed } from 'vue';
import VChart from 'vue-echarts';
import { use } from 'echarts/core';
import { HeatmapChart } from 'echarts/charts';
import { GridComponent, TooltipComponent, VisualMapComponent } from 'echarts/components';
import { CanvasRenderer } from 'echarts/renderers';
import type { HeatmapData } from '/@/types/knowledge/dashboard';

use([HeatmapChart, GridComponent, TooltipComponent, VisualMapComponent, CanvasRenderer]);

interface Props {
	data: HeatmapData | null;
}

const props = defineProps<Props>();

const chartOption = computed(() => {
	if (!props.data?.data?.length) return {};

	const hours = Array.from({ length: 24 }, (_, i) => `${i}:00`);
	const days = [
		i18n.global.t('aiChatRecordUi.monday'),
		i18n.global.t('aiChatRecordUi.tuesday'),
		i18n.global.t('aiChatRecordUi.wednesday'),
		i18n.global.t('aiChatRecordUi.thursday'),
		i18n.global.t('aiChatRecordUi.friday'),
		i18n.global.t('aiChatRecordUi.saturday'),
		i18n.global.t('aiChatRecordUi.sunday'),
	];

	// 转换数据格式 [hour, dayOfWeek, count]
	const heatmapData = props.data.data.map((item) => [item.hour, item.dayOfWeek - 1, item.count]);

	// 获取最大值用于颜色映射
	const maxValue = Math.max(...props.data.data.map((item) => item.count));

	return {
		tooltip: {
			position: 'top',
			formatter: (params: any) => {
				const [hour, day, count] = params.data;
				return i18n.global.t('aiChatRecordUi.p0P1BrActivityP2', { p0: days[day], p1: hours[hour], p2: count });
			},
			backgroundColor: 'rgba(255, 255, 255, 0.95)',
			borderRadius: 8,
			padding: 12,
			textStyle: { color: '#333' },
		},
		grid: {
			left: '10%',
			right: '10%',
			top: '5%',
			bottom: '10%',
			containLabel: true,
		},
		xAxis: {
			type: 'category',
			data: hours,
			splitArea: {
				show: true,
			},
			axisLine: {
				show: false,
			},
			axisTick: {
				show: false,
			},
		},
		yAxis: {
			type: 'category',
			data: days,
			splitArea: {
				show: true,
			},
			axisLine: {
				show: false,
			},
			axisTick: {
				show: false,
			},
		},
		visualMap: {
			min: 0,
			max: maxValue,
			calculable: true,
			orient: 'horizontal',
			left: 'center',
			bottom: '0%',
			inRange: {
				color: ['#f0f9ff', '#bae6fd', '#7dd3fc', '#38bdf8', '#0ea5e9', '#0284c7', '#0369a1'],
			},
		},
		series: [
			{
				name: i18n.global.t('aiChatRecordUi.activity'),
				type: 'heatmap',
				data: heatmapData,
				label: {
					show: false,
				},
				emphasis: {
					itemStyle: {
						shadowBlur: 10,
						shadowColor: 'rgba(0, 0, 0, 0.5)',
					},
				},
			},
		],
	};
});
</script>
