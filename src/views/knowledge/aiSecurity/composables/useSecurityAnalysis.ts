import { i18n } from '/@/i18n';
const t = (key: string, params?: Record<string, unknown>) => i18n.global.t(key, params ?? {});
/**
 * AI 安全分析核心逻辑 Composable
 */

import { ref, computed } from 'vue';
import { useMessage } from '/@/hooks/message';
import { Local } from '/@/utils/storage';
import { analyzeImage as analyzeImageApi } from '/@/api/knowledge/aiSecurity';
import type { BackendAnalysisResult, HazardItem, SecurityLevel, VisualizationMode } from '../types';

export function useSecurityAnalysis() {
	// === 状态 ===
	const uploadedImage = ref('');
	const isAnalyzing = ref(false);
	const analysisResult = ref<BackendAnalysisResult | null>(null);
	const analysisId = ref('');
	const highlightedRisk = ref<HazardItem | null>(null);
	const visualizationMode = ref<VisualizationMode>('area');
	const securityLevel = ref<SecurityLevel>('1');

	// === 计算属性 ===
	const hasImage = computed(() => !!uploadedImage.value);
	const canAnalyze = computed(() => hasImage.value && !isAnalyzing.value);

	const highRiskCount = computed(() => {
		if (!analysisResult.value?.hazards) return 0;
		return analysisResult.value.hazards.filter((h) => h.risk.severity.toUpperCase() === 'HIGH').length;
	});

	const mediumRiskCount = computed(() => {
		if (!analysisResult.value?.hazards) return 0;
		return analysisResult.value.hazards.filter((h) => h.risk.severity.toUpperCase() === 'MEDIUM').length;
	});

	const lowRiskCount = computed(() => {
		if (!analysisResult.value?.hazards) return 0;
		return analysisResult.value.hazards.filter((h) => h.risk.severity.toUpperCase() === 'LOW').length;
	});

	// === 方法 ===

	/**
	 * 设置上传的图片
	 */
	function setImage(base64: string) {
		uploadedImage.value = base64;
		analysisResult.value = null;
		highlightedRisk.value = null;
		useMessage().success(t('aiSecurityUi.imageLoaded'));
	}

	/**
	 * 重置所有状态
	 */
	function reset() {
		uploadedImage.value = '';
		analysisResult.value = null;
		highlightedRisk.value = null;
		analysisId.value = '';
	}

	/**
	 * 执行安全分析
	 */
	async function analyze() {
		if (!canAnalyze.value) {
			if (!hasImage.value) {
				useMessage().warning(t('aiSecurityUi.uploadAnImageFirst'));
			}
			return;
		}

		isAnalyzing.value = true;
		try {
			const modelName = Local.get('selectedAiModel:Chat:vision')?.name || Local.get('selectedAiModel:Vision')?.name || 'standard';
			const { data } = await analyzeImageApi({
				imageBase64: uploadedImage.value,
				modelName,
				securityLevel: securityLevel.value,
			});

			const backendData: BackendAnalysisResult = JSON.parse(data);
			analysisId.value = `analysis_${Date.now()}`;
			analysisResult.value = backendData;
			useMessage().success(t('aiSecurityUi.safetyAnalysisComplete'));
		} catch (error) {
			useMessage().error(t('aiSecurityUi.analysisFailedTryAgain'));
			console.error('Analysis error:', error);
		} finally {
			isAnalyzing.value = false;
		}
	}

	/**
	 * 设置高亮风险项
	 */
	function highlightRisk(hazard: HazardItem | null) {
		highlightedRisk.value = hazard;
	}

	/**
	 * 切换风险项高亮状态
	 */
	function toggleRiskHighlight(hazard: HazardItem) {
		highlightedRisk.value = highlightedRisk.value?.id === hazard.id ? null : hazard;
	}

	/**
	 * 设置可视化模式
	 */
	function setVisualizationMode(mode: VisualizationMode) {
		visualizationMode.value = mode;
	}

	/**
	 * 设置安全级别
	 */
	function setSecurityLevel(level: SecurityLevel) {
		securityLevel.value = level;
	}

	return {
		// 状态
		uploadedImage,
		isAnalyzing,
		analysisResult,
		analysisId,
		highlightedRisk,
		visualizationMode,
		securityLevel,
		// 计算属性
		hasImage,
		canAnalyze,
		highRiskCount,
		mediumRiskCount,
		lowRiskCount,
		// 方法
		setImage,
		reset,
		analyze,
		highlightRisk,
		toggleRiskHighlight,
		setVisualizationMode,
		setSecurityLevel,
	};
}
