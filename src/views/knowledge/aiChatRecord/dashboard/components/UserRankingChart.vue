<template>
	<div class="w-full h-80">
		<v-chart v-if="data?.users?.length" :option="chartOption" autoresize />
		<div v-else class="flex items-center justify-center h-full text-base-content/50">{{ $t('aiChatRecordUi.noData') }}</div>
	</div>
</template>

<script setup lang="ts">
import { computed } from 'vue';
import VChart from 'vue-echarts';
import { use } from 'echarts/core';
import { BarChart } from 'echarts/charts';
import { GridComponent, TooltipComponent } from 'echarts/components';
import { CanvasRenderer } from 'echarts/renderers';
import type { UserRankingData } from '/@/types/knowledge/dashboard';

use([BarChart, GridComponent, TooltipComponent, CanvasRenderer]);

interface Props {
	data: UserRankingData | null;
}

const props = defineProps<Props>();

const chartOption = computed(() => {
	if (!props.data?.users?.length) return {};

	const users = props.data.users.slice(0, 10);
	const colors = ['#8B5CF6', '#A78BFA', '#C4B5FD'];

	return {
		tooltip: {
			trigger: 'axis',
			axisPointer: { type: 'shadow' },
			backgroundColor: 'rgba(255, 255, 255, 0.95)',
			borderRadius: 8,
			padding: 12,
			textStyle: { color: '#333' },
		},
		grid: {
			left: '15%',
			right: '10%',
			top: '5%',
			bottom: '5%',
			containLabel: true,
		},
		xAxis: {
			type: 'value',
			axisLine: { show: false },
			axisTick: { show: false },
			splitLine: {
				lineStyle: { color: '#ebeef5', type: 'dashed' },
			},
		},
		yAxis: {
			type: 'category',
			data: users.map((u) => u.username),
			inverse: true,
			axisLine: { show: false },
			axisTick: { show: false },
		},
		series: [
			{
				type: 'bar',
				data: users.map((u, index) => ({
					value: u.chatCount,
					itemStyle: {
						color: {
							type: 'linear',
							x: 0,
							y: 0,
							x2: 1,
							y2: 0,
							colorStops: [
								{ offset: 0, color: colors[Math.min(index, 2)] },
								{ offset: 1, color: colors[Math.min(index, 2)] + 'aa' },
							],
						},
					},
				})),
				label: {
					show: true,
					position: 'right',
					formatter: '{c}',
				},
				barWidth: 20,
			},
		],
	};
});
</script>
