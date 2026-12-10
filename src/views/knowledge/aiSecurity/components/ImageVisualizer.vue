<template>
	<div class="relative w-full h-full flex flex-col" ref="containerRef">
		<div class="relative w-full h-full overflow-hidden rounded-lg flex items-center justify-center" :style="containerStyle">
			<img
				:src="imageUrl"
				:alt="alt || t('aiSecurityUi.safetyAnalysisImage')"
				class="max-w-full max-h-full object-contain"
				@load="onImageLoad"
				@error="onImageError"
			/>

			<!-- 风险区域标记覆盖层 -->
			<div v-if="visualizationMode === 'area'" class="absolute top-0 left-0 right-0 bottom-0 pointer-events-none">
				<svg class="absolute w-full h-full pointer-events-auto" :viewBox="`0 0 ${imageWidth} ${imageHeight}`" @click="onBackgroundClick">
					<g v-for="region in regions" :key="region.id">
						<RegionShape
							:region="region"
							:hazard="getHazardById(region.id)"
							:width="imageWidth"
							:height="imageHeight"
							:is-selected="highlightedRiskId === region.id"
							:is-hovered="hoveredRiskId === region.id"
							@hover="onRiskHover"
							@select="onRiskClick"
						/>
					</g>
				</svg>

				<!-- 风险提示框 -->
				<div
					v-if="showRiskTooltip && hoveredRiskId"
					class="absolute rounded-md p-3 shadow-lg z-50 pointer-events-none border"
					style="background-color: var(--el-bg-color); border-color: var(--el-border-color-light)"
					:style="tooltipStyle"
				>
					<div v-if="hoveredRiskId && getHazardById(hoveredRiskId)">
						<h4 class="text-sm font-semibold text-[var(--el-text-color-primary)] m-0 mb-2">{{ getHazardById(hoveredRiskId)?.hazard }}</h4>
						<p class="text-xs text-[var(--el-text-color-regular)] m-0 mb-2 max-w-64 whitespace-normal">
							{{ getHazardById(hoveredRiskId)?.risk?.reason }}
						</p>
						<div class="flex justify-center">
							<el-tag :type="getRiskTagType(getHazardById(hoveredRiskId)?.risk?.severity || 'MEDIUM')" size="small">
								{{ getHazardById(hoveredRiskId)?.risk?.severity }}
							</el-tag>
						</div>
					</div>
				</div>
			</div>

			<!-- 热力图覆盖层 -->
			<div v-if="visualizationMode === 'heatmap'" class="absolute top-0 left-0 right-0 bottom-0 pointer-events-none">
				<canvas ref="heatmapCanvas" class="w-full h-full opacity-70" :width="imageWidth" :height="imageHeight"></canvas>
			</div>

			<!-- 加载状态 -->
			<div
				v-if="isLoading"
				class="absolute top-0 left-0 right-0 bottom-0 flex flex-col items-center justify-center z-50"
				style="background-color: rgba(var(--el-bg-color), 0.8); backdrop-filter: blur(4px)"
			>
				<el-icon class="animate-spin mb-3" size="32" style="color: #1d9bf0">
					<Loading />
				</el-icon>
				<p class="text-sm text-[var(--el-text-color-regular)] m-0">{{ t('aiSecurityUi.analyzingImage') }}</p>
			</div>
		</div>

		<!-- 图例 -->
		<div
			v-if="showLegend"
			class="absolute top-3 right-3 rounded-md p-3 backdrop-blur-sm border"
			style="background-color: rgba(var(--el-bg-color), 0.9); border-color: var(--el-border-color-light)"
		>
			<h4 class="text-xs font-semibold text-[var(--el-text-color-primary)] m-0 mb-2">{{ t('aiSecurityUi.riskLevelLegend') }}</h4>
			<div class="flex flex-col gap-1.5">
				<div class="flex items-center gap-2 text-xs text-[var(--el-text-color-regular)]">
					<div class="w-3 h-3 rounded-full" style="border: 1px solid #ef4444; background-color: #ef4444"></div>
					<span>{{ t('aiSecurityUi.highRisk') }}</span>
				</div>
				<div class="flex items-center gap-2 text-xs text-[var(--el-text-color-regular)]">
					<div class="w-3 h-3 rounded-full" style="border: 1px solid #f59e0b; background-color: #f59e0b"></div>
					<span>{{ t('aiSecurityUi.mediumRisk') }}</span>
				</div>
				<div class="flex items-center gap-2 text-xs text-[var(--el-text-color-regular)]">
					<div class="w-3 h-3 rounded-full" style="border: 1px solid #22c55e; background-color: #22c55e"></div>
					<span>{{ t('aiSecurityUi.lowRisk') }}</span>
				</div>
			</div>
		</div>
	</div>
</template>

<script setup lang="ts" name="ImageVisualizer">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { Loading } from '@element-plus/icons-vue';
import type { BackendAnalysisResult, HazardItem, VisualizationMode } from '../types';
import { getRiskBadgeClass, getRiskColor, HEAT_RGB, rgba } from '../constants';

// 导入RegionShape组件
import RegionShape from './RegionShape.vue';

interface Props {
	imageUrl: string;
	hazards?: HazardItem[];
	regions?: BackendAnalysisResult['regions'];
	visualizationMode: VisualizationMode;
	highlightedRiskId?: string;
	showLegend?: boolean;
	showRiskTooltip?: boolean;
	alt?: string;
	isLoading?: boolean;
	fullSize?: boolean;
}

const props = withDefaults(defineProps<Props>(), {
	hazards: () => [],
	regions: () => [],
	showLegend: true,
	showRiskTooltip: true,
	alt: '',
	isLoading: false,
	fullSize: false,
});

const emit = defineEmits(['riskClick', 'riskHover', 'imageLoad', 'imageError']);

// 响应式数据
const containerRef = ref<HTMLElement>();
const heatmapCanvas = ref<HTMLCanvasElement>();
const imageWidth = ref(0);
const imageHeight = ref(0);
const hoveredRiskId = ref<string | null>(null);
const tooltipStyle = ref({});

// 计算属性
const metrics = computed(() => {
	if (!imageWidth.value || !imageHeight.value) {
		return { naturalW: 0, naturalH: 0, drawW: 0, drawH: 0, offsetX: 0, offsetY: 0 };
	}

	const container = containerRef.value;
	if (!container) return { naturalW: 0, naturalH: 0, drawW: 0, drawH: 0, offsetX: 0, offsetY: 0 };

	const { width: cw, height: ch } = container.getBoundingClientRect();
	const { naturalWidth: naturalW, naturalHeight: naturalH } = { naturalWidth: imageWidth.value, naturalHeight: imageHeight.value };

	const sx = cw / naturalW;
	const sy = ch / naturalH;
	const scale = Math.min(sx, sy);
	const drawW = naturalW * scale;
	const drawH = naturalH * scale;
	const offsetX = (cw - drawW) / 2;
	const offsetY = (ch - drawH) / 2;

	return { naturalW, naturalH, drawW, drawH, offsetX, offsetY };
});

// 计算属性
const containerStyle = computed(() => {
	if (props.fullSize) {
		return {
			width: '100%',
			height: '100%',
			position: 'relative' as const,
			overflow: 'hidden',
			display: 'flex',
			alignItems: 'center',
			justifyContent: 'center',
		};
	}
	return {
		width: '100%',
		height: '100%',
		position: 'relative' as const,
		overflow: 'hidden',
		display: 'flex',
		alignItems: 'center',
		justifyContent: 'center',
	};
});

// 根据ID获取风险项
const getHazardById = (id: string) => {
	return props.hazards?.find((h) => h.id === id);
};

// 方法
const onImageLoad = (event: Event) => {
	const img = event.target as HTMLImageElement;
	imageWidth.value = img.naturalWidth;
	imageHeight.value = img.naturalHeight;
	emit('imageLoad', event);

	// 确保图片能够正确适应容器尺寸
	nextTick(() => {
		// 图片会自动通过CSS的object-contain适应容器
		// 不需要手动调整容器高度
	});

	// 如果是热力图模式，重新绘制热力图
	if (props.visualizationMode === 'heatmap') {
		nextTick(() => {
			drawHeatmap();
		});
	}
};

const onImageError = (event: Event) => {
	emit('imageError', event);
};

const getMarkerStyle = (hazard: HazardItem, index: number) => {
	const region = props.regions?.find((r) => r.id === hazard.id);
	if (!region) {
		// 如果没有位置信息，使用默认位置
		return {
			position: 'absolute' as const,
			top: `${20 + index * 10}%`,
			left: `${30 + index * 15}%`,
			width: '60px',
			height: '60px',
		};
	}

	// 根据实际位置信息计算样式
	const { x, y, w, h } = region;
	return {
		position: 'absolute' as const,
		left: `${x * 100}%`,
		top: `${y * 100}%`,
		width: `${w * 100}%`,
		height: `${h * 100}%`,
	};
};

const getRiskTagType = (level: string) => {
	switch (level?.toUpperCase()) {
		case 'HIGH':
			return 'danger';
		case 'MEDIUM':
			return 'warning';
		case 'LOW':
			return 'success';
		default:
			return 'info';
	}
};

const onRiskClick = (hazardId: string | null) => {
	const hazard = hazardId ? getHazardById(hazardId) : null;
	emit('riskClick', hazard);
};

const onRiskHover = (hazardId: string | null) => {
	hoveredRiskId.value = hazardId;
	const hazard = hazardId ? getHazardById(hazardId) : null;
	emit('riskHover', hazard);

	// 更新提示框位置
	if (hazardId && props.showRiskTooltip) {
		updateTooltipPosition(hazardId);
	}
};

const onBackgroundClick = () => {
	emit('riskClick', null);
};

const updateTooltipPosition = (hazardId: string) => {
	// 简单的提示框定位逻辑
	tooltipStyle.value = {
		top: '20px',
		right: '20px',
		maxWidth: '300px',
	};
};

const drawHeatmap = () => {
	if (!heatmapCanvas.value || !imageWidth.value || !imageHeight.value) return;

	const canvas = heatmapCanvas.value;
	const ctx = canvas.getContext('2d');
	if (!ctx) return;

	// 设置画布尺寸
	canvas.width = imageWidth.value;
	canvas.height = imageHeight.value;

	// 创建热力图数据
	const heatmapData = createHeatmapData();

	// 绘制热力图
	drawHeatmapGradient(ctx, heatmapData);
};

const createHeatmapData = () => {
	// 创建基于风险位置的热力图数据
	const data: Array<{ x: number; y: number; value: number }> = [];

	props.hazards?.forEach((hazard) => {
		const region = props.regions?.find((r) => r.id === hazard.id);
		if (region) {
			const value = getRiskValue(hazard.risk.severity);
			// 计算区域中心点
			const centerX = region.x + region.w / 2;
			const centerY = region.y + region.h / 2;
			data.push({
				x: centerX * imageWidth.value,
				y: centerY * imageHeight.value,
				value: value,
			});
		}
	});

	return data;
};

const getRiskValue = (level: string) => {
	switch (level?.toUpperCase()) {
		case 'HIGH':
			return 1.0;
		case 'MEDIUM':
			return 0.6;
		case 'LOW':
			return 0.3;
		default:
			return 0.1;
	}
};

const drawHeatmapGradient = (ctx: CanvasRenderingContext2D, data: Array<{ x: number; y: number; value: number }>) => {
	// 清空画布
	ctx.clearRect(0, 0, imageWidth.value, imageHeight.value);

	// 为每个风险点绘制径向渐变
	props.hazards?.forEach((hazard) => {
		const region = props.regions?.find((r) => r.id === hazard.id);
		if (!region) return;

		const centerX = (region.x + region.w / 2) * imageWidth.value;
		const centerY = (region.y + region.h / 2) * imageHeight.value;

		// 根据风险等级确定半径
		const logicalRadius =
			hazard.risk.severity === 'HIGH'
				? imageWidth.value * 0.25
				: hazard.risk.severity === 'MEDIUM'
				? imageWidth.value * 0.18
				: imageWidth.value * 0.12;

		// 创建径向渐变
		const gradient = ctx.createRadialGradient(centerX, centerY, logicalRadius * 0.05, centerX, centerY, logicalRadius);

		const rgb = HEAT_RGB[hazard.risk.severity] || HEAT_RGB.MEDIUM;
		gradient.addColorStop(0.0, rgba(rgb, 0.8)); // 中心强度
		gradient.addColorStop(1.0, rgba(rgb, 0.0)); // 边缘透明

		// 绘制渐变圆形
		ctx.fillStyle = gradient;
		ctx.beginPath();
		ctx.arc(centerX, centerY, logicalRadius, 0, Math.PI * 2);
		ctx.fill();
	});
};

// 监听模式变化，重新绘制
watch(
	() => props.visualizationMode,
	() => {
		if (props.visualizationMode === 'heatmap') {
			nextTick(() => {
				drawHeatmap();
			});
		}
	}
);

// 监听风险数据变化
watch(
	() => [props.hazards, props.regions],
	() => {
		if (props.visualizationMode === 'heatmap') {
			nextTick(() => {
				drawHeatmap();
			});
		}
	},
	{ deep: true }
);

onMounted(() => {
	// 组件挂载后的初始化逻辑
});
</script>
