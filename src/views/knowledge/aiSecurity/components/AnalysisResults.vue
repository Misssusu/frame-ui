<script setup lang="ts" name="AnalysisResults">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { ArrowDown, ArrowUp, CircleCheckFilled, Location, WarningFilled } from '@element-plus/icons-vue';
import type { BackendAnalysisResult, HazardItem } from '../types';
import { getRiskBadgeClass, getRiskLevelText } from '../constants';

interface Props {
	analysisData: BackendAnalysisResult;
	analysisId?: string;
	highlightedRiskId?: string;
}

const props = defineProps<Props>();

const emit = defineEmits<{
	riskHighlight: [hazard: HazardItem | null];
	reportExport: [format: 'pdf' | 'json'];
}>();

const expandedRiskId = shallowRef<string | null>(null);

const highRiskCount = computed(() => props.analysisData.hazards.filter((hazard) => hazard.risk.severity === 'HIGH').length);
const mediumRiskCount = computed(() => props.analysisData.hazards.filter((hazard) => hazard.risk.severity === 'MEDIUM').length);
const lowRiskCount = computed(() => props.analysisData.hazards.filter((hazard) => hazard.risk.severity === 'LOW').length);

const riskStats = computed(() => [
	{
		get label() {
			return t('aiSecurityUi.totalRisks');
		},
		value: props.analysisData.hazards.length,
		valueClass: 'text-base-content',
	},
	{
		get label() {
			return t('aiSecurityUi.highRisk');
		},
		value: highRiskCount.value,
		valueClass: 'text-error',
	},
	{
		get label() {
			return t('aiSecurityUi.mediumRisk');
		},
		value: mediumRiskCount.value,
		valueClass: 'text-warning',
	},
	{
		get label() {
			return t('aiSecurityUi.lowRisk');
		},
		value: lowRiskCount.value,
		valueClass: 'text-success',
	},
]);

watch(
	() => props.analysisData.hazards.map((hazard) => hazard.id).join('|'),
	() => {
		expandedRiskId.value = props.analysisData.hazards[0]?.id ?? null;
	},
	{ immediate: true }
);

function toggleRiskExpansion(riskId: string) {
	expandedRiskId.value = expandedRiskId.value === riskId ? null : riskId;
}

function highlightRisk(hazard: HazardItem) {
	const isHighlighted = props.highlightedRiskId === hazard.id;
	emit('riskHighlight', isHighlighted ? null : hazard);
}
</script>

<template>
	<div class="flex h-full min-h-0 flex-col overflow-hidden">
		<div class="grid flex-none grid-cols-4 divide-x divide-base-300/70 border-b border-base-300/70 bg-base-100">
			<div v-for="stat in riskStats" :key="stat.label" class="px-3 py-4 text-center">
				<p class="m-0 text-xs text-base-content/55">{{ stat.label }}</p>
				<p class="mt-1 text-xl font-bold" :class="stat.valueClass">{{ stat.value }}</p>
			</div>
		</div>

		<div class="flex-1 overflow-y-auto p-4">
			<div v-if="!analysisData.isConstructionScene" class="alert alert-warning border border-warning/25 bg-warning/10 shadow-none">
				<el-icon class="shrink-0 text-warning" size="20"><WarningFilled /></el-icon>
				<div>
					<h3 class="font-semibold">{{ t('aiSecurityUi.imageOutsideTheTargetScope') }}</h3>
					<p class="mt-1 text-sm leading-6 text-base-content/65">{{ analysisData.caption }}</p>
					<p class="mt-2 text-xs text-base-content/50">{{ t('aiSecurityUi.uploadAConstructionWorkplacePhotoAndAnalyzeItAgain') }}</p>
				</div>
			</div>

			<template v-else>
				<section class="border-b border-base-300/70 pb-4">
					<div class="mb-2 flex items-center gap-2">
						<el-icon class="text-success"><CircleCheckFilled /></el-icon>
						<h3 class="m-0 text-sm font-semibold text-base-content">{{ t('aiSecurityUi.sceneRecognition') }}</h3>
					</div>
					<p class="m-0 text-sm leading-6 text-base-content/65">{{ analysisData.caption }}</p>
				</section>

				<section class="pt-4">
					<h3 class="mb-3 text-sm font-semibold text-base-content">{{ t('aiSecurityUi.riskList') }}</h3>

					<div v-if="analysisData.hazards.length > 0" class="overflow-hidden rounded-lg border border-base-300/80">
						<article v-for="hazard in analysisData.hazards" :key="hazard.id" class="border-b border-base-300/70 last:border-b-0">
							<div class="flex items-center gap-2 px-3 py-3" :class="{ 'bg-primary/5': expandedRiskId === hazard.id }">
								<button type="button" class="flex min-w-0 flex-1 items-center gap-3 text-left" @click="toggleRiskExpansion(hazard.id)">
									<el-icon class="shrink-0" :class="hazard.risk.severity === 'HIGH' ? 'text-error' : 'text-warning'"><WarningFilled /></el-icon>
									<span class="shrink-0 text-xs font-semibold text-base-content/60">{{ hazard.id }}</span>
									<span class="min-w-0 flex-1 truncate text-sm font-semibold text-base-content">{{ hazard.hazard }}</span>
									<span class="badge badge-sm shrink-0" :class="getRiskBadgeClass(hazard.risk.severity)">{{
										getRiskLevelText(hazard.risk.severity)
									}}</span>
									<el-icon class="shrink-0 text-base-content/45"><ArrowUp v-if="expandedRiskId === hazard.id" /><ArrowDown v-else /></el-icon>
								</button>
								<button
									type="button"
									class="btn btn-xs btn-ghost shrink-0 gap-1 text-primary"
									:class="{ 'bg-primary/10': highlightedRiskId === hazard.id }"
									@click="highlightRisk(hazard)"
								>
									<el-icon><Location /></el-icon>
									<span class="hidden 2xl:inline">{{ t('aiSecurityUi.locate') }}</span>
								</button>
							</div>

							<div v-if="expandedRiskId === hazard.id" class="border-t border-base-300/70 bg-base-200/35 px-4 py-4">
								<div class="mb-4">
									<h4 class="mb-2 text-xs font-semibold text-base-content/55">{{ t('aiSecurityUi.riskDescription') }}</h4>
									<p class="m-0 text-sm leading-6 text-base-content/75">{{ hazard.risk.reason }}</p>
								</div>

								<div>
									<h4 class="mb-2 text-xs font-semibold text-base-content/55">{{ t('aiSecurityUi.recommendedAction') }}</h4>
									<ol class="m-0 space-y-2 p-0">
										<li
											v-for="(measure, index) in hazard.decide_controls"
											:key="`${hazard.id}-${index}`"
											class="flex items-start gap-2 text-sm leading-6 text-base-content/75"
										>
											<span
												class="mt-0.5 flex h-5 w-5 shrink-0 items-center justify-center rounded-full bg-primary/10 text-xs font-semibold text-primary"
												>{{ index + 1 }}</span
											>
											<span>{{ measure }}</span>
										</li>
									</ol>
								</div>
							</div>
						</article>
					</div>

					<div v-else class="flex flex-col items-center justify-center py-12 text-center text-base-content/55">
						<el-icon class="mb-3 text-success" size="36"><CircleCheckFilled /></el-icon>
						<p class="text-sm">{{ t('aiSecurityUi.noSafetyRisksFoundInThisAnalysis') }}</p>
					</div>
				</section>
			</template>
		</div>
	</div>
</template>
