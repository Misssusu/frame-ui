<template>
	<div class="w-full h-80">
		<v-chart v-if="data?.models?.length" :option="chartOption" autoresize />
		<div v-else class="flex items-center justify-center h-full text-base-content/50">{{ $t('aiChatRecordUi.noData') }}</div>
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
import type { ModelDistributionData } from '/@/types/knowledge/dashboard';

use([PieChart, TooltipComponent, LegendComponent, CanvasRenderer]);

interface Props {
	data: ModelDistributionData | null;
}

const props = defineProps<Props>();

const chartOption = computed(() => {
	if (!props.data?.models?.length) return {};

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
				name: i18n.global.t('aiChatRecordUi.modelUsage'),
				type: 'pie',
				radius: ['40%', '70%'],
				roseType: 'area',
				center: ['50%', '45%'],
				data: props.data.models.map((m) => ({
					value: m.count,
					name: m.model,
				})),
				label: {
					formatter: '{b}\n{d}%',
				},
				itemStyle: {
					borderRadius: 8,
				},
			},
		],
	};
});
</script>
