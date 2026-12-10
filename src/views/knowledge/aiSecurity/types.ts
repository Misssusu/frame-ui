/**
 * AI 安全分析模块类型定义
 */

// 风险严重程度
export type RiskSeverity = 'HIGH' | 'MEDIUM' | 'LOW';

// 安全级别
export type SecurityLevel = '1' | '3' | '5';

// 可视化模式
export type VisualizationMode = 'area' | 'heatmap';

// 当前选择的视觉模型（页面展示所需的最小字段）
export interface AiSecurityModel {
	id: string;
	name: string;
}

// 风险项
export interface HazardItem {
	id: string;
	hazard: string;
	risk: {
		severity: RiskSeverity;
		likelihood: RiskSeverity;
		reason: string;
	};
	decide_controls: string[];
}

// 区域项
export interface RegionItem {
	id: string;
	shape: 'rect' | 'poly';
	x?: number;
	y?: number;
	w?: number;
	h?: number;
	points?: number[][];
}

// 后端分析结果
export interface BackendAnalysisResult {
	caption: string;
	isConstructionScene: boolean;
	hazards: HazardItem[];
	regions: RegionItem[];
}

// 安全级别选项
export interface SecurityLevelOption {
	value: SecurityLevel;
	label: string;
}
