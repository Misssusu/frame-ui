<script setup lang="ts" name="AiSecurity">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { DataAnalysis, Document, Download } from '@element-plus/icons-vue';
import { NextLoading } from '/@/utils/loading';
import { useMessage } from '/@/hooks/message';
import { useSecurityAnalysis } from './composables/useSecurityAnalysis';
import type { AiSecurityModel } from './types';
import WorkflowSteps from './components/WorkflowSteps.vue';
import ImageUploader from './components/ImageUploader.vue';
import AnalysisConfig from './components/AnalysisConfig.vue';
import AnalysisToolbar from './components/AnalysisToolbar.vue';
import ImageVisualizer from './components/ImageVisualizer.vue';
import AnalysisResults from './components/AnalysisResults.vue';

const TEST_IMAGE_URL = 'https://minio.frame.vip/oss/202509/ai-security.png';

const selectedModelName = shallowRef(t('aiSecurityUi.aiVisionModel'));

const {
	uploadedImage,
	isAnalyzing,
	analysisResult,
	analysisId,
	highlightedRisk,
	visualizationMode,
	securityLevel,
	hasImage,
	setImage,
	reset,
	analyze,
	highlightRisk,
	toggleRiskHighlight,
} = useSecurityAnalysis();

const workflowStep = computed<1 | 2 | 3>(() => {
	if (analysisResult.value) return 3;
	if (hasImage.value) return 2;
	return 1;
});

function onModelChange(model: AiSecurityModel | null) {
	selectedModelName.value = model?.name || t('aiSecurityUi.aiVisionModel');
}

function onReportExport(format: 'pdf' | 'json') {
	useMessage().info(t('aiSecurityUi.exportingTheReport', { format: format.toUpperCase() }));
}

onMounted(() => {
	NextLoading.done();
});
</script>

<template>
	<div class="layout-padding">
		<div class="layout-padding-auto layout-padding-view !overflow-x-hidden !overflow-y-auto">
			<header class="mb-4 flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
				<div>
					<h1 class="mb-1 text-2xl font-bold tracking-tight text-base-content">{{ t('aiSecurityUi.workplaceSafetyAnalysis') }}</h1>
					<p class="text-sm text-base-content/55">{{ t('aiSecurityUi.uploadASitePhotoAndConfigureDetectionRulesTo') }}</p>
				</div>
				<a :href="TEST_IMAGE_URL" target="_blank" rel="noopener noreferrer" class="btn btn-sm btn-outline gap-2 self-start">
					<el-icon><Download /></el-icon> {{ t('aiSecurityUi.downloadTestImage') }}
				</a>
			</header>

			<WorkflowSteps class="mb-4" :active-step="workflowStep" />

			<div class="grid grid-cols-1 gap-4 lg:h-[calc(100vh-260px)] lg:min-h-[620px] lg:grid-cols-[minmax(0,1fr)_minmax(360px,420px)]">
				<section class="flex min-h-[620px] min-w-0 flex-col overflow-hidden rounded-xl border border-base-300/70 bg-base-100 lg:min-h-0">
					<AnalysisToolbar
						v-model:visualization-mode="visualizationMode"
						:has-image="hasImage"
						:is-analyzing="isAnalyzing"
						:has-result="Boolean(analysisResult)"
						:model-name="selectedModelName"
						:security-level="securityLevel"
						@analyze="analyze"
						@reupload="reset"
					/>

					<div class="h-px flex-none bg-base-300/70"></div>

					<div class="min-h-0 flex-1 overflow-y-auto p-3 sm:p-4">
						<ImageUploader v-if="!hasImage" @upload="setImage" />

						<div v-else class="relative h-full min-h-[480px] w-full overflow-hidden rounded-lg border border-base-300/80 bg-base-200/40">
							<ImageVisualizer
								:image-url="uploadedImage"
								:hazards="analysisResult?.hazards || []"
								:regions="analysisResult?.regions || []"
								:visualization-mode="visualizationMode"
								:highlighted-risk-id="highlightedRisk?.id"
								:is-loading="isAnalyzing"
								:full-size="true"
								@risk-click="toggleRiskHighlight"
								@risk-hover="highlightRisk"
							/>
						</div>
					</div>
				</section>

				<aside class="flex min-h-[620px] min-w-0 flex-col gap-4 overflow-hidden lg:min-h-0">
					<template v-if="!analysisResult">
						<AnalysisConfig v-model:security-level="securityLevel" @model-change="onModelChange" />

						<section
							class="flex min-h-[280px] flex-1 flex-col items-center justify-center rounded-xl border border-base-300/70 bg-base-100 p-8 text-center"
						>
							<div class="mb-4 flex h-16 w-16 items-center justify-center rounded-full bg-base-200 text-base-content/35">
								<el-icon size="30"><Document /></el-icon>
							</div>
							<h2 class="mb-2 text-base font-semibold text-base-content">{{ t('aiSecurityUi.waitingForAnalysisResults') }}</h2>
							<p class="max-w-64 text-sm leading-6 text-base-content/55">
								{{
									hasImage
										? t('aiSecurityUi.confirmTheDetectionConfigurationThenSelectAnalyzeRisksTo')
										: t('aiSecurityUi.uploadAWorkplacePhotoThenConfigureTheModelAnd')
								}}
							</p>
							<div class="mt-5 flex items-center gap-2 text-xs text-base-content/45">
								<el-icon><DataAnalysis /></el-icon> {{ t('aiSecurityUi.resultsShowRiskCountsLocationsAndRecommendedActions') }}
							</div>
						</section>
					</template>

					<section v-else class="min-h-0 flex-1 overflow-hidden rounded-xl border border-base-300/70 bg-base-100">
						<AnalysisResults
							:analysis-data="analysisResult"
							:analysis-id="analysisId"
							:highlighted-risk-id="highlightedRisk?.id"
							@risk-highlight="highlightRisk"
							@report-export="onReportExport"
						/>
					</section>
				</aside>
			</div>
		</div>
	</div>
</template>
