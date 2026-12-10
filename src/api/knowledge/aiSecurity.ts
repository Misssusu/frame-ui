import request from '/@/utils/request';

// 安全分析请求参数接口
export interface AnalyzeImageRequest {
	imageUrl?: string;
	imageBase64?: string;
	modelName: string;
	visualizationMode?: 'area' | 'heatmap';
	securityLevel?: string;
}

// 风险项接口
export interface RiskItem {
	id: string;
	title: string;
	description: string;
	level: 'HIGH' | 'MEDIUM' | 'LOW';
	severity: 'HIGH' | 'MEDIUM' | 'LOW';
	likelihood: 'HIGH' | 'MEDIUM' | 'LOW';
	controlMeasures: string[];
	position?: {
		x: number;
		y: number;
		width: number;
		height: number;
	};
}

// 后台返回的原始数据结构
export interface BackendAnalysisResult {
	caption: string;
	isConstructionScene: boolean;
	hazards: Array<{
		id: string;
		hazard: string;
		risk: {
			severity: 'HIGH' | 'MEDIUM' | 'LOW';
			likelihood: 'HIGH' | 'MEDIUM' | 'LOW';
			reason: string;
		};
		decide_controls: string[];
	}>;
	regions: Array<{
		id: string;
		shape: 'rect' | 'poly';
		x?: number;
		y?: number;
		w?: number;
		h?: number;
		points?: number[][];
	}>;
}

// 总体风险评估接口
export interface OverallRisk {
	level: 'HIGH' | 'MEDIUM' | 'LOW';
	description: string;
	summary: string;
}

// 安全分析结果接口
export interface AnalysisResult {
	id: string;
	imageUrl: string;
	overallRisk: OverallRisk;
	risks: RiskItem[];
	analysisTime: string;
	aiService: string;
}

// 报告生成请求参数接口
export interface GenerateReportRequest {
	analysisId: string;
	format: 'pdf' | 'json';
}

/**
 * 分析图像中的安全风险
 * @param params 分析参数
 * @returns 分析结果
 */
export function analyzeImage(params: AnalyzeImageRequest) {
	return request({
		url: '/knowledge/completions/image/analyze',
		method: 'post',
		data: params,
	});
}
