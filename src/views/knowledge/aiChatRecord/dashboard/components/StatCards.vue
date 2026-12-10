<template>
	<div class="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-4 gap-4">
		<!-- 总对话次数 -->
		<div class="stats shadow bg-primary text-white">
			<div class="stat">
				<div class="stat-figure text-white">
					<svg xmlns="http://www.w3.org/2000/svg" class="h-8 w-8" fill="none" viewBox="0 0 24 24" stroke="currentColor">
						<path
							stroke-linecap="round"
							stroke-linejoin="round"
							stroke-width="2"
							d="M8 12h.01M12 12h.01M16 12h.01M21 12c0 4.418-4.03 8-9 8a9.863 9.863 0 01-4.255-.949L3 20l1.395-3.72C3.512 15.042 3 13.574 3 12c0-4.418 4.03-8 9-8s9 3.582 9 8z"
						/>
					</svg>
				</div>
				<div class="stat-title text-white/70">{{ $t('aiChatRecordUi.totalConversations') }}</div>
				<div class="stat-value">{{ formatNumber(data?.totalChats || 0) }}</div>
				<div class="stat-desc text-white/60">
					<span class="text-white"> {{ formatGrowth(data?.growthRate?.chats) }} </span>{{ $t('aiChatRecordUi.comparedWithPreviousPeriod') }}
				</div>
			</div>
		</div>

		<!-- 总Token消耗 -->
		<div class="stats shadow bg-info text-white">
			<div class="stat">
				<div class="stat-figure text-white">
					<svg xmlns="http://www.w3.org/2000/svg" class="h-8 w-8" fill="none" viewBox="0 0 24 24" stroke="currentColor">
						<path
							stroke-linecap="round"
							stroke-linejoin="round"
							stroke-width="2"
							d="M9 7h6m0 10v-3m-3 3h.01M9 17h.01M9 14h.01M12 14h.01M15 11h.01M12 11h.01M9 11h.01M7 21h10a2 2 0 002-2V5a2 2 0 00-2-2H7a2 2 0 00-2 2v14a2 2 0 002 2z"
						/>
					</svg>
				</div>
				<div class="stat-title text-white/70">{{ $t('aiChatRecordUi.totalTokenUsage') }}</div>
				<div class="stat-value">{{ formatNumber(data?.totalTokens || 0) }}</div>
				<div class="stat-desc text-white/60">
					<span class="text-white"> {{ formatGrowth(data?.growthRate?.tokens) }} </span>{{ $t('aiChatRecordUi.comparedWithPreviousPeriod') }}
				</div>
			</div>
		</div>

		<!-- 活跃用户数 -->
		<div class="stats shadow bg-success text-white">
			<div class="stat">
				<div class="stat-figure text-white">
					<svg xmlns="http://www.w3.org/2000/svg" class="h-8 w-8" fill="none" viewBox="0 0 24 24" stroke="currentColor">
						<path
							stroke-linecap="round"
							stroke-linejoin="round"
							stroke-width="2"
							d="M17 20h5v-2a3 3 0 00-5.356-1.857M17 20H7m10 0v-2c0-.656-.126-1.283-.356-1.857M7 20H2v-2a3 3 0 015.356-1.857M7 20v-2c0-.656.126-1.283.356-1.857m0 0a5.002 5.002 0 019.288 0M15 7a3 3 0 11-6 0 3 3 0 016 0zm6 3a2 2 0 11-4 0 2 2 0 014 0zM7 10a2 2 0 11-4 0 2 2 0 014 0z"
						/>
					</svg>
				</div>
				<div class="stat-title text-white/70">{{ $t('aiChatRecordUi.activeUsers') }}</div>
				<div class="stat-value">{{ formatNumber(data?.activeUsers || 0) }}</div>
				<div class="stat-desc text-white/60">
					<span class="text-white"> {{ formatGrowth(data?.growthRate?.users) }} </span>{{ $t('aiChatRecordUi.comparedWithPreviousPeriod') }}
				</div>
			</div>
		</div>

		<!-- 平均响应时间 -->
		<div class="stats shadow bg-warning text-white">
			<div class="stat">
				<div class="stat-figure text-white">
					<svg xmlns="http://www.w3.org/2000/svg" class="h-8 w-8" fill="none" viewBox="0 0 24 24" stroke="currentColor">
						<path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M13 10V3L4 14h7v7l9-11h-7z" />
					</svg>
				</div>
				<div class="stat-title text-white/70">{{ $t('aiChatRecordUi.averageResponseTime') }}</div>
				<div class="stat-value text-2xl">{{ data?.avgResponseTime ? (data.avgResponseTime / 1000).toFixed(2) : 0 }}ms</div>
				<div class="stat-desc text-white/60">
					{{ getPerformanceLevel(data?.avgResponseTime) }}
				</div>
			</div>
		</div>
	</div>
</template>

<script setup lang="ts">
import { i18n } from '/@/i18n';

import type { DashboardOverview } from '/@/types/knowledge/dashboard';

interface Props {
	data: DashboardOverview | null;
}

defineProps<Props>();

// 格式化数字
function formatNumber(num: number): string {
	if (num >= 1000000) return (num / 1000000).toFixed(1) + 'M';
	if (num >= 1000) return (num / 1000).toFixed(1) + 'K';
	return num.toString();
}

// 格式化增长率
function formatGrowth(rate?: number): string {
	if (!rate) return '0%';
	return `${rate > 0 ? '+' : ''}${rate.toFixed(1)}%`;
}

// 获取性能等级
function getPerformanceLevel(time?: number): string {
	if (!time) return i18n.global.t('aiChatRecordUi.noData');
	if (time < 20000) return i18n.global.t('aiChatRecordUi.excellentPerformance');
	if (time < 50000) return i18n.global.t('aiChatRecordUi.goodPerformance');
	if (time < 60000) return i18n.global.t('aiChatRecordUi.averagePerformance');
	return i18n.global.t('aiChatRecordUi.poorPerformance');
}
</script>
