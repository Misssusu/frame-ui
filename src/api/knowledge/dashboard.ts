import request from '/@/utils/request';
import type {
	DateRange,
	DashboardOverview,
	TokenTrendData,
	UserRankingData,
	ModelDistributionData,
	LLMStatusData,
	DatasetUsageData,
	HeatmapData,
	ResponseTimeData,
	WebSearchData,
} from '/@/types/knowledge/dashboard';

/**
 * AI Dashboard API接口
 * 根据 VITE_PREVIEW_MODEL 环境变量决定使用 Mock 数据或真实 API
 */

// 判断是否使用 Mock 数据（演示环境）
const isPreviewMode = import.meta.env.VITE_PREVIEW_MODEL === 'true';

// Mock数据生成辅助函数
function getDateArray(days: number): string[] {
	const dates: string[] = [];
	const now = new Date();
	for (let i = days - 1; i >= 0; i--) {
		const date = new Date(now);
		date.setDate(date.getDate() - i);
		dates.push(date.toISOString().split('T')[0]);
	}
	return dates;
}

function randomInt(min: number, max: number): number {
	return Math.floor(Math.random() * (max - min + 1)) + min;
}

// Mock: 获取核心指标概览
function getMockDashboardOverview() {
	return new Promise<{ data: DashboardOverview }>((resolve) => {
		setTimeout(() => {
			resolve({
				data: {
					totalChats: 15234,
					totalTokens: 3456789,
					activeUsers: 243,
					avgResponseTime: 1250,
					growthRate: {
						chats: 12.5,
						tokens: 8.3,
						users: 15.7,
					},
				},
			});
		}, 300);
	});
}

// 获取核心指标概览
export function getDashboardOverview(params: DateRange) {
	if (isPreviewMode) {
		return getMockDashboardOverview();
	}
	return request({
		url: '/knowledge/aiChatRecord/dashboard/overview',
		method: 'get',
		params,
	});
}

// Mock: 获取Token使用趋势
function getMockTokenTrend(params: DateRange & { interval?: 'day' | 'hour' }) {
	return new Promise<{ data: TokenTrendData }>((resolve) => {
		setTimeout(() => {
			const days = Math.ceil((new Date(params.endDate).getTime() - new Date(params.startDate).getTime()) / (1000 * 60 * 60 * 24)) + 1;
			const dates = getDateArray(days);

			resolve({
				data: {
					dates,
					promptTokens: dates.map(() => randomInt(10000, 50000)),
					completionTokens: dates.map(() => randomInt(20000, 80000)),
					totalTokens: dates.map(() => randomInt(30000, 130000)),
				},
			});
		}, 300);
	});
}

// 获取Token使用趋势
export function getTokenTrend(params: DateRange & { interval?: 'day' | 'hour' }) {
	if (isPreviewMode) {
		return getMockTokenTrend(params);
	}
	return request({
		url: '/knowledge/aiChatRecord/dashboard/token-trend',
		method: 'get',
		params,
	});
}

// Mock: 获取用户活跃度排名
function getMockUserRanking(params: DateRange & { limit?: number; orderBy?: 'chats' | 'tokens' }) {
	return new Promise<{ data: UserRankingData }>((resolve) => {
		setTimeout(() => {
			const users = [
				{ username: '张三', chatCount: 1234, totalTokens: 456789, rank: 1 },
				{ username: '李四', chatCount: 987, totalTokens: 234567, rank: 2 },
				{ username: '王五', chatCount: 765, totalTokens: 198765, rank: 3 },
				{ username: '赵六', chatCount: 654, totalTokens: 165432, rank: 4 },
				{ username: '钱七', chatCount: 543, totalTokens: 143210, rank: 5 },
				{ username: '孙八', chatCount: 432, totalTokens: 121098, rank: 6 },
				{ username: '周九', chatCount: 321, totalTokens: 98765, rank: 7 },
				{ username: '吴十', chatCount: 298, totalTokens: 87654, rank: 8 },
				{ username: '郑十一', chatCount: 276, totalTokens: 76543, rank: 9 },
				{ username: '王十二', chatCount: 254, totalTokens: 65432, rank: 10 },
			];

			resolve({
				data: {
					users: users.slice(0, params.limit || 10),
				},
			});
		}, 300);
	});
}

// 获取用户活跃度排名
export function getUserRanking(params: DateRange & { limit?: number; orderBy?: 'chats' | 'tokens' }) {
	if (isPreviewMode) {
		return getMockUserRanking(params);
	}
	return request({
		url: '/knowledge/aiChatRecord/dashboard/user-ranking',
		method: 'get',
		params,
	});
}

// Mock: 获取模型使用分布
function getMockModelDistribution() {
	return new Promise<{ data: ModelDistributionData }>((resolve) => {
		setTimeout(() => {
			resolve({
				data: {
					models: [
						{ model: 'GPT-4', count: 5432, tokens: 1234567, percentage: 35.6 },
						{ model: 'GPT-3.5', count: 3210, tokens: 765432, percentage: 21.1 },
						{ model: 'Claude-3', count: 2876, tokens: 654321, percentage: 18.9 },
						{ model: 'Gemini-Pro', count: 2109, tokens: 543210, percentage: 13.8 },
						{ model: 'LLaMA-2', count: 1543, tokens: 432109, percentage: 10.1 },
						{ model: '通义千问', count: 98, tokens: 87654, percentage: 0.5 },
					],
				},
			});
		}, 300);
	});
}

// 获取模型使用分布
export function getModelDistribution(params: DateRange) {
	if (isPreviewMode) {
		return getMockModelDistribution();
	}
	return request({
		url: '/knowledge/aiChatRecord/dashboard/model-distribution',
		method: 'get',
		params,
	});
}

// Mock: 获取LLM调用状态统计
function getMockLLMStatus() {
	return new Promise<{ data: LLMStatusData }>((resolve) => {
		setTimeout(() => {
			resolve({
				data: {
					statuses: [
						{ status: '1', statusName: '已使用', count: 14532, percentage: 95.4 },
						{ status: '0', statusName: '未使用', count: 345, percentage: 2.3 },
						{ status: '3', statusName: '用量受限', count: 234, percentage: 1.5 },
						{ status: '2', statusName: '敏感词', count: 87, percentage: 0.6 },
						{ status: '9', statusName: '失败', count: 36, percentage: 0.2 },
					],
					successRate: 95.4,
				},
			});
		}, 300);
	});
}

// 获取LLM调用状态统计
export function getLLMStatus(params: DateRange) {
	if (isPreviewMode) {
		return getMockLLMStatus();
	}
	return request({
		url: '/knowledge/aiChatRecord/dashboard/llm-status',
		method: 'get',
		params,
	});
}

// Mock: 获取知识库使用统计
function getMockDatasetUsage() {
	return new Promise<{ data: DatasetUsageData }>((resolve) => {
		setTimeout(() => {
			resolve({
				data: {
					datasets: [
						{ datasetId: 1, datasetName: '产品文档库', usageCount: 3456, avgSuitability: 0.87 },
						{ datasetId: 2, datasetName: '技术知识库', usageCount: 2876, avgSuitability: 0.82 },
						{ datasetId: 3, datasetName: '客服问答库', usageCount: 2345, avgSuitability: 0.79 },
						{ datasetId: 4, datasetName: '企业内部文档', usageCount: 1876, avgSuitability: 0.76 },
						{ datasetId: 5, datasetName: '行业标准库', usageCount: 1234, avgSuitability: 0.73 },
					],
				},
			});
		}, 300);
	});
}

// 获取知识库使用统计
export function getDatasetUsage(params: DateRange) {
	if (isPreviewMode) {
		return getMockDatasetUsage();
	}
	return request({
		url: '/knowledge/aiChatRecord/dashboard/dataset-usage',
		method: 'get',
		params,
	});
}

// Mock: 获取时段活跃度热力图数据
function getMockHeatmapData() {
	return new Promise<{ data: HeatmapData }>((resolve) => {
		setTimeout(() => {
			const heatmapData: HeatmapData['data'] = [];
			for (let day = 1; day <= 7; day++) {
				for (let hour = 0; hour < 24; hour++) {
					// 工作日白天活跃度高
					let count = 0;
					if (day <= 5) {
						// 工作日
						if (hour >= 9 && hour <= 18) {
							count = randomInt(50, 200);
						} else if (hour >= 19 && hour <= 22) {
							count = randomInt(20, 80);
						} else {
							count = randomInt(0, 20);
						}
					} else {
						// 周末
						if (hour >= 10 && hour <= 20) {
							count = randomInt(30, 100);
						} else {
							count = randomInt(0, 30);
						}
					}
					heatmapData.push({ dayOfWeek: day, hour, count });
				}
			}
			resolve({
				data: {
					data: heatmapData,
				},
			});
		}, 300);
	});
}

// 获取时段活跃度热力图数据
export function getHeatmapData(params: DateRange) {
	if (isPreviewMode) {
		return getMockHeatmapData();
	}
	return request({
		url: '/knowledge/aiChatRecord/dashboard/heatmap',
		method: 'get',
		params,
	});
}

// Mock: 获取响应时间统计
function getMockResponseTime() {
	return new Promise<{ data: ResponseTimeData }>((resolve) => {
		setTimeout(() => {
			resolve({
				data: {
					models: [
						{
							model: 'GPT-4',
							min: 800,
							q1: 1200,
							median: 1500,
							q3: 1800,
							max: 2500,
							outliers: [3000, 3200, 3500],
						},
						{
							model: 'GPT-3.5',
							min: 500,
							q1: 800,
							median: 1000,
							q3: 1300,
							max: 1800,
							outliers: [2000, 2100],
						},
						{
							model: 'Claude-3',
							min: 900,
							q1: 1300,
							median: 1600,
							q3: 2000,
							max: 2800,
							outliers: [3300, 3600],
						},
						{
							model: 'Gemini-Pro',
							min: 700,
							q1: 1100,
							median: 1400,
							q3: 1700,
							max: 2300,
							outliers: [2700],
						},
					],
				},
			});
		}, 300);
	});
}

// 获取响应时间统计
export function getResponseTime(params: DateRange) {
	if (isPreviewMode) {
		return getMockResponseTime();
	}
	return request({
		url: '/knowledge/aiChatRecord/dashboard/response-time',
		method: 'get',
		params,
	});
}

// Mock: 获取网络搜索使用情况
function getMockWebSearchUsage() {
	return new Promise<{ data: WebSearchData }>((resolve) => {
		setTimeout(() => {
			const withSearch = 4523;
			const total = 15234;
			resolve({
				data: {
					withSearch,
					total,
					usageRate: parseFloat(((withSearch / total) * 100).toFixed(1)),
				},
			});
		}, 300);
	});
}

// 获取网络搜索使用情况
export function getWebSearchUsage(params: DateRange) {
	if (isPreviewMode) {
		return getMockWebSearchUsage();
	}
	return request({
		url: '/knowledge/aiChatRecord/dashboard/web-search-usage',
		method: 'get',
		params,
	});
}
