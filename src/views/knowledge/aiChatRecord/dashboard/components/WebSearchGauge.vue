<template>
	<div class="w-full h-80">
		<v-chart v-if="data" :option="chartOption" autoresize />
		<div v-else class="flex items-center justify-center h-full text-base-content/50">{{ $t('aiChatRecordUi.noData') }}</div>
	</div>
</template>

<script setup lang="ts">
import { i18n } from '/@/i18n';

import { computed } from 'vue';
import VChart from 'vue-echarts';
import { use } from 'echarts/core';
import { GaugeChart } from 'echarts/charts';
import { TooltipComponent } from 'echarts/components';
import { CanvasRenderer } from 'echarts/renderers';
import type { WebSearchData } from '/@/types/knowledge/dashboard';

use([GaugeChart, TooltipComponent, CanvasRenderer]);

interface Props {
	data: WebSearchData | null;
}

const props = defineProps<Props>();

const chartOption = computed(() => {
	if (!props.data) return {};

	return {
		tooltip: {
			formatter: '{a} <br/>{b} : {c}%',
			backgroundColor: 'rgba(255, 255, 255, 0.95)',
			borderRadius: 8,
			padding: 12,
			textStyle: { color: '#333' },
		},
		series: [
			{
				name: i18n.global.t('aiChatRecordUi.webSearchUsageRate'),
				type: 'gauge',
				startAngle: 180,
				endAngle: 0,
				min: 0,
				max: 100,
				splitNumber: 10,
				itemStyle: {
					color: '#3B82F6',
				},
				progress: {
					show: true,
					width: 18,
				},
				pointer: {
					show: true,
					length: '70%',
					width: 6,
				},
				axisLine: {
					lineStyle: {
						width: 18,
						color: [
							[0.3, '#10B981'],
							[0.7, '#F59E0B'],
							[1, '#EF4444'],
						],
					},
				},
				axisTick: {
					distance: -20,
					splitNumber: 5,
					lineStyle: {
						width: 1,
						color: '#999',
					},
				},
				splitLine: {
					distance: -25,
					length: 10,
					lineStyle: {
						width: 2,
						color: '#999',
					},
				},
				axisLabel: {
					distance: -35,
					color: '#999',
					fontSize: 12,
				},
				anchor: {
					show: true,
					showAbove: true,
					size: 20,
					itemStyle: {
						borderWidth: 8,
						borderColor: '#3B82F6',
					},
				},
				title: {
					show: false,
				},
				detail: {
					valueAnimation: true,
					width: '60%',
					lineHeight: 40,
					borderRadius: 8,
					offsetCenter: [0, '80%'],
					fontSize: 28,
					fontWeight: 'bold',
					formatter: '{value}%',
					color: '#3B82F6',
				},
				data: [
					{
						value: props.data.usageRate,
						name: i18n.global.t('aiChatRecordUi.usageRate'),
					},
				],
			},
		],
	};
});
</script>
