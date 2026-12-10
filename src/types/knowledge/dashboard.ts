/**
 * Dashboard TypeScript类型定义
 */

// ==================== 日期范围 ====================
export interface DateRange {
	startDate: string;
	endDate: string;
}

export type DateRangePreset = 'today' | 'last7days' | 'last30days' | 'last90days' | 'custom';

// ==================== 核心指标 ====================
export interface DashboardOverview {
	totalChats: number; // 总对话次数
	totalTokens: number; // 总Token消耗
	activeUsers: number; // 活跃用户数
	avgResponseTime: number; // 平均响应时间(ms)
	growthRate: {
		chats: number; // 对话次数环比增长率(%)
		tokens: number; // Token消耗环比增长率(%)
		users: number; // 用户数环比增长率(%)
	};
}

// ==================== Token趋势 ====================
export interface TokenTrendData {
	dates: string[]; // 日期数组
	promptTokens: number[]; // 输入Token数组
	completionTokens: number[]; // 输出Token数组
	totalTokens: number[]; // 总Token数组
}

// ==================== 用户排名 ====================
export interface UserRankingItem {
	username: string; // 用户名
	chatCount: number; // 对话次数
	totalTokens: number; // Token消耗总量
	rank: number; // 排名
}

export interface UserRankingData {
	users: UserRankingItem[];
}

// ==================== 模型分布 ====================
export interface ModelDistributionItem {
	model: string; // 模型名称
	count: number; // 调用次数
	tokens: number; // Token消耗
	percentage: number; // 占比(%)
}

export interface ModelDistributionData {
	models: ModelDistributionItem[];
}

// ==================== LLM状态 ====================
export interface LLMStatusItem {
	status: string; // 状态码 (0/1/2/3/9)
	statusName: string; // 状态名称
	count: number; // 数量
	percentage: number; // 占比(%)
}

export interface LLMStatusData {
	statuses: LLMStatusItem[];
	successRate: number; // 成功率(%)
}

// ==================== 知识库使用 ====================
export interface DatasetUsageItem {
	datasetId: number; // 知识库ID
	datasetName: string; // 知识库名称
	usageCount: number; // 使用次数
	avgSuitability: number; // 平均匹配度
}

export interface DatasetUsageData {
	datasets: DatasetUsageItem[];
}

// ==================== 热力图 ====================
export interface HeatmapDataPoint {
	dayOfWeek: number; // 星期 (1-7)
	hour: number; // 小时 (0-23)
	count: number; // 对话次数
}

export interface HeatmapData {
	data: HeatmapDataPoint[];
}

// ==================== 响应时间 ====================
export interface ResponseTimeItem {
	model: string; // 模型名称
	min: number; // 最小值(ms)
	q1: number; // 下四分位数(ms)
	median: number; // 中位数(ms)
	q3: number; // 上四分位数(ms)
	max: number; // 最大值(ms)
	outliers: number[]; // 异常值数组
}

export interface ResponseTimeData {
	models: ResponseTimeItem[];
}

// ==================== 网络搜索 ====================
export interface WebSearchData {
	withSearch: number; // 使用搜索的次数
	total: number; // 总次数
	usageRate: number; // 使用率(%)
}
