<script setup lang="ts" name="AnalysisToolbar">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { PriceTag, TrendCharts, Search, Upload } from '@element-plus/icons-vue';
import { SECURITY_LEVELS } from '../constants';
import type { SecurityLevel, VisualizationMode } from '../types';

interface Props {
	visualizationMode: VisualizationMode;
	hasImage: boolean;
	isAnalyzing: boolean;
	hasResult: boolean;
	modelName: string;
	securityLevel: SecurityLevel;
}

const props = defineProps<Props>();

const emit = defineEmits<{
	'update:visualizationMode': [mode: VisualizationMode];
	analyze: [];
	reupload: [];
}>();

const securityLevelLabel = computed(() => SECURITY_LEVELS.find((level) => level.value === props.securityLevel)?.label ?? t('aiSecurityUi.notSet'));

function setMode(mode: VisualizationMode) {
	if (!props.hasImage) return;
	emit('update:visualizationMode', mode);
}

function onAnalyze() {
	emit('analyze');
}

function onReupload() {
	emit('reupload');
}
</script>

<template>
	<div class="flex-none p-4 sm:px-5 sm:py-4">
		<div class="flex flex-wrap items-center gap-3">
			<div class="tabs tabs-boxed shrink-0" :class="{ 'opacity-50': !hasImage }">
				<button
					class="tab gap-2"
					:class="{ 'tab-active': visualizationMode === 'area' }"
					:disabled="!hasImage"
					:aria-pressed="visualizationMode === 'area'"
					@click="setMode('area')"
				>
					<el-icon><PriceTag /></el-icon>
					<span>{{ t('aiSecurityUi.regionMarkers') }}</span>
				</button>
				<button
					class="tab gap-2"
					:class="{ 'tab-active': visualizationMode === 'heatmap' }"
					:disabled="!hasImage"
					:aria-pressed="visualizationMode === 'heatmap'"
					@click="setMode('heatmap')"
				>
					<el-icon><TrendCharts /></el-icon>
					<span>{{ t('aiSecurityUi.heatmap') }}</span>
				</button>
			</div>

			<div v-if="hasImage" class="flex min-w-0 flex-1 flex-wrap items-center gap-x-4 gap-y-1 text-xs text-base-content/55">
				<span class="min-w-0 truncate"
					>{{ t('aiSecurityUi.aiModel') }}<strong class="font-semibold text-base-content/80">{{ modelName }}</strong></span
				>
				<span
					>{{ t('aiSecurityUi.safetyLevel2') }}<strong class="font-semibold text-base-content/80">{{ securityLevelLabel }}</strong></span
				>
			</div>

			<div class="ml-auto flex shrink-0 gap-2">
				<button v-if="hasImage" class="btn btn-sm btn-outline gap-2" :disabled="isAnalyzing" @click="onReupload">
					<el-icon><Upload /></el-icon>
					<span class="hidden sm:inline">{{ t('aiSecurityUi.uploadAgain') }}</span>
				</button>
				<button class="btn btn-sm btn-primary gap-2" :class="{ loading: isAnalyzing }" :disabled="!hasImage || isAnalyzing" @click="onAnalyze">
					<el-icon v-if="!isAnalyzing"><Search /></el-icon>
					{{ isAnalyzing ? t('aiSecurityUi.analyzing') : hasResult ? t('aiSecurityUi.analyzeAgain') : t('aiSecurityUi.analyzeRisks') }}
				</button>
			</div>
		</div>
	</div>
</template>
