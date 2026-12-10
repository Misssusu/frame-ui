import { ref } from 'vue';
import type { DateRange, DateRangePreset } from '/@/types/knowledge/dashboard';
import {
	getDashboardOverview,
	getTokenTrend,
	getUserRanking,
	getModelDistribution,
	getLLMStatus,
	getDatasetUsage,
	getHeatmapData,
	getResponseTime,
	getWebSearchUsage,
} from '/@/api/knowledge/dashboard';

/**
 * Dashboard状态管理
 */
export function useDashboard() {
	// ==================== 状态 ====================
	const loading = ref(false);
	const dateRange = ref<DateRange>({
		startDate: getDateString(-7),
		endDate: getDateString(0),
	});

	// 各图表数据
	const overviewData = ref<any>(null);
	const tokenTrendData = ref<any>(null);
	const userRankingData = ref<any>(null);
	const modelDistData = ref<any>(null);
	const llmStatusData = ref<any>(null);
	const datasetUsageData = ref<any>(null);
	const heatmapData = ref<any>(null);
	const responseTimeData = ref<any>(null);
	const webSearchData = ref<any>(null);

	// ==================== 方法 ====================

	// 设置日期范围预设
	function setDateRangePreset(preset: DateRangePreset) {
		switch (preset) {
			case 'today':
				dateRange.value = {
					startDate: getDateString(0),
					endDate: getDateString(0),
				};
				break;
			case 'last7days':
				dateRange.value = {
					startDate: getDateString(-7),
					endDate: getDateString(0),
				};
				break;
			case 'last30days':
				dateRange.value = {
					startDate: getDateString(-30),
					endDate: getDateString(0),
				};
				break;
			case 'last90days':
				dateRange.value = {
					startDate: getDateString(-90),
					endDate: getDateString(0),
				};
				break;
		}
		refreshAll();
	}

	// 刷新所有数据
	async function refreshAll() {
		loading.value = true;
		try {
			await Promise.all([
				fetchOverview(),
				fetchTokenTrend(),
				fetchUserRanking(),
				fetchModelDistribution(),
				fetchLLMStatus(),
				fetchDatasetUsage(),
				fetchHeatmap(),
				fetchResponseTime(),
				fetchWebSearch(),
			]);
		} catch (error) {
			console.error('Failed to refresh dashboard data:', error);
		} finally {
			loading.value = false;
		}
	}

	// 获取概览数据
	async function fetchOverview() {
		try {
			const res = await getDashboardOverview(dateRange.value);
			overviewData.value = res.data;
		} catch (error) {
			console.error('Failed to fetch overview data:', error);
		}
	}

	// 获取Token趋势
	async function fetchTokenTrend() {
		try {
			const res = await getTokenTrend({ ...dateRange.value, interval: 'day' });
			tokenTrendData.value = res.data;
		} catch (error) {
			console.error('Failed to fetch token trend data:', error);
		}
	}

	// 获取用户排名
	async function fetchUserRanking() {
		try {
			const res = await getUserRanking({ ...dateRange.value, limit: 10, orderBy: 'chats' });
			userRankingData.value = res.data;
		} catch (error) {
			console.error('Failed to fetch user ranking data:', error);
		}
	}

	// 获取模型分布
	async function fetchModelDistribution() {
		try {
			const res = await getModelDistribution(dateRange.value);
			modelDistData.value = res.data;
		} catch (error) {
			console.error('Failed to fetch model distribution data:', error);
		}
	}

	// 获取LLM状态
	async function fetchLLMStatus() {
		try {
			const res = await getLLMStatus(dateRange.value);
			llmStatusData.value = res.data;
		} catch (error) {
			console.error('Failed to fetch LLM status data:', error);
		}
	}

	// 获取知识库使用
	async function fetchDatasetUsage() {
		try {
			const res = await getDatasetUsage(dateRange.value);
			datasetUsageData.value = res.data;
		} catch (error) {
			console.error('Failed to fetch dataset usage data:', error);
		}
	}

	// 获取热力图
	async function fetchHeatmap() {
		try {
			const res = await getHeatmapData(dateRange.value);
			heatmapData.value = res.data;
		} catch (error) {
			console.error('Failed to fetch heatmap data:', error);
		}
	}

	// 获取响应时间
	async function fetchResponseTime() {
		try {
			const res = await getResponseTime(dateRange.value);
			responseTimeData.value = res.data;
		} catch (error) {
			console.error('Failed to fetch response time data:', error);
		}
	}

	// 获取网络搜索
	async function fetchWebSearch() {
		try {
			const res = await getWebSearchUsage(dateRange.value);
			webSearchData.value = res.data;
		} catch (error) {
			console.error('Failed to fetch web search data:', error);
		}
	}

	// ==================== 工具函数 ====================
	function getDateString(daysOffset: number): string {
		const date = new Date();
		date.setDate(date.getDate() + daysOffset);
		return date.toISOString().split('T')[0];
	}

	function formatNumber(num: number): string {
		if (num >= 1000000) return (num / 1000000).toFixed(1) + 'M';
		if (num >= 1000) return (num / 1000).toFixed(1) + 'K';
		return num.toString();
	}

	return {
		loading,
		dateRange,
		overviewData,
		tokenTrendData,
		userRankingData,
		modelDistData,
		llmStatusData,
		datasetUsageData,
		heatmapData,
		responseTimeData,
		webSearchData,
		setDateRangePreset,
		refreshAll,
		formatNumber,
	};
}
