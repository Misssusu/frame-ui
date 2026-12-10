import { i18n } from '/@/i18n';
const t = (key: string, params?: Record<string, unknown>) => i18n.global.t(key, params ?? {});
/**
 * AI 安全分析模块常量和工具函数
 */

import type { RiskSeverity, SecurityLevelOption } from './types';

// 安全级别选项
export const SECURITY_LEVELS: SecurityLevelOption[] = [
	{
		value: '1',
		get label() {
			return t('aiSecurityUi.lowLenientDetection');
		},
	},
	{
		value: '3',
		get label() {
			return t('aiSecurityUi.mediumStandardDetection');
		},
	},
	{
		value: '5',
		get label() {
			return t('aiSecurityUi.highStrictDetection');
		},
	},
];

// 文件上传配置
export const ACCEPTED_FORMATS = 'image/png,image/jpg,image/jpeg';
export const MAX_FILE_SIZE_MB = 5;

// 风险等级配置
export const RISK_CONFIG: Record<RiskSeverity, { color: string; text: string; badgeClass: string }> = {
	HIGH: {
		color: '#ef4444',
		get text() {
			return t('aiSecurityUi.highRisk');
		},
		badgeClass: 'badge-error',
	},
	MEDIUM: {
		color: '#f59e0b',
		get text() {
			return t('aiSecurityUi.mediumRisk');
		},
		badgeClass: 'badge-warning',
	},
	LOW: {
		color: '#22c55e',
		get text() {
			return t('aiSecurityUi.lowRisk');
		},
		badgeClass: 'badge-success',
	},
};

// 热力图 RGB 颜色
export const HEAT_RGB: Record<RiskSeverity, [number, number, number]> = {
	HIGH: [239, 68, 68],
	MEDIUM: [245, 158, 11],
	LOW: [34, 197, 94],
};

// === 工具函数 ===

/**
 * 获取风险等级文本
 */
export function getRiskLevelText(severity: string): string {
	const upper = severity?.toUpperCase() as RiskSeverity;
	return RISK_CONFIG[upper]?.text ?? severity ?? t('aiSecurityUi.unknown');
}

/**
 * 获取风险等级 badge class
 */
export function getRiskBadgeClass(severity: string): string {
	const upper = severity?.toUpperCase() as RiskSeverity;
	return RISK_CONFIG[upper]?.badgeClass ?? 'badge-ghost';
}

/**
 * 获取风险等级颜色
 */
export function getRiskColor(severity: string, opacity = 1): string {
	const upper = severity?.toUpperCase() as RiskSeverity;
	const color = RISK_CONFIG[upper]?.color ?? '#6b7280';
	if (opacity === 1) return color;
	// 转换为 rgba
	const hex = color.replace('#', '');
	const r = parseInt(hex.slice(0, 2), 16);
	const g = parseInt(hex.slice(2, 4), 16);
	const b = parseInt(hex.slice(4, 6), 16);
	return `rgba(${r}, ${g}, ${b}, ${opacity})`;
}

/**
 * 生成 rgba 颜色字符串
 */
export function rgba(rgb: [number, number, number], a: number): string {
	return `rgba(${rgb[0]},${rgb[1]},${rgb[2]},${a})`;
}
