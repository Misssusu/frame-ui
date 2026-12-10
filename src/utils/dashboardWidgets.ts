/** 首页展示与角色配置共用的工作台卡片定义。 */
export const dashboardWidgets: Record<string, { title: string; icon: string; description: string }> = {
	'audit-log': {
		title: '审计日志',
		icon: 'DocumentCopy',
		description: '审计日志列表',
	},
	calendar: {
		title: '日程管理',
		icon: 'Calendar',
		description: '日历组件展示',
	},
	'current-user': {
		title: '当前用户',
		icon: 'User',
		description: '获取当前用户信息展示',
	},
	'device-distribution': {
		title: '设备分布',
		icon: 'Monitor',
		description: '站点设备分布统计',
	},
	'favorite-flow': {
		title: '常用流程',
		icon: 'Star',
		description: '常用流程收藏',
	},
	'favorite-menu': {
		title: '常用功能',
		icon: 'Star',
		description: '常用功能收藏',
	},
	'flow-data': {
		title: '工作流信息',
		icon: 'PieChart',
		description: '获取工作流信息展示',
	},
	news: {
		title: '系统公告',
		icon: 'MuteNotification',
		description: '系统公告展示',
	},
	'popular-pages': {
		title: '热门页面',
		icon: 'TrendCharts',
		description: '站点热门页面访问排行',
	},
	'sys-log-line': {
		title: '请求折线图',
		icon: 'DocumentCopy',
		description: '折线图示例',
	},
	'sys-log': {
		title: '系统日志',
		icon: 'Monitor',
		description: '系统日志列表',
	},
};
