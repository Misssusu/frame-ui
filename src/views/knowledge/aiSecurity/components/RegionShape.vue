<template>
	<g>
		<!-- 矩形区域 -->
		<rect 
			v-if="region.shape === 'rect'"
			:x="region.x * width"
			:y="region.y * height"
			:width="region.w * width"
			:height="region.h * height"
			:fill="isHovered ? getRiskColor(hazard?.risk?.severity || 'MEDIUM', 0.25) : 'transparent'"
			:stroke="isSelected ? 'rgb(59 130 246)' : getRiskColor(hazard?.risk?.severity || 'MEDIUM', 1)"
			:stroke-width="isSelected ? 6 : (isHovered ? 4 : 2.5)"
			class="cursor-pointer transition-all duration-200"
			style="filter: drop-shadow(0px 1px 3px rgba(0,0,0,0.6))"
			@mouseenter="handleMouseEnter"
			@mouseleave="handleMouseLeave"
			@click="handleClick"
		/>
		<!-- 圆形区域 -->
		<circle 
			v-else-if="region.shape === 'circle'"
			:cx="region.x * width"
			:cy="region.y * height"
			:r="region.w * width / 2"
			:fill="isHovered ? getRiskColor(hazard?.risk?.severity || 'MEDIUM', 0.25) : 'transparent'"
			:stroke="isSelected ? 'rgb(59 130 246)' : getRiskColor(hazard?.risk?.severity || 'MEDIUM', 1)"
			:stroke-width="isSelected ? 6 : (isHovered ? 4 : 2.5)"
			class="cursor-pointer transition-all duration-200"
			style="filter: drop-shadow(0px 1px 3px rgba(0,0,0,0.6))"
			@mouseenter="handleMouseEnter"
			@mouseleave="handleMouseLeave"
			@click="handleClick"
		/>
		<!-- 多边形区域 -->
		<polygon 
			v-else-if="region.shape === 'poly' && region.points"
			:points="region.points.map((p: number[]) => `${p[0] * width},${p[1] * height}`).join(' ')"
			:fill="isHovered ? getRiskColor(hazard?.risk?.severity || 'MEDIUM', 0.25) : 'transparent'"
			:stroke="isSelected ? 'rgb(59 130 246)' : getRiskColor(hazard?.risk?.severity || 'MEDIUM', 1)"
			:stroke-width="isSelected ? 6 : (isHovered ? 4 : 2.5)"
			class="cursor-pointer transition-all duration-200"
			style="filter: drop-shadow(0px 1px 3px rgba(0,0,0,0.6))"
			@mouseenter="handleMouseEnter"
			@mouseleave="handleMouseLeave"
			@click="handleClick"
		/>
	</g>
</template>

<script setup lang="ts" name="RegionShape">
import type { BackendAnalysisResult } from '/@/api/knowledge/aiSecurity'

interface Props {
	region: BackendAnalysisResult['regions'][0]
	hazard?: BackendAnalysisResult['hazards'][0] | null
	width: number
	height: number
	isSelected: boolean
	isHovered: boolean
}

const props = defineProps<Props>()

const emit = defineEmits<{
	hover: [hazardId: string | null]
	select: [hazardId: string | null]
}>()

const getRiskColor = (severity: string, opacity: number = 1): string => {
	const colors = {
		HIGH: `rgba(239, 68, 68, ${opacity})`, // red-500
		MEDIUM: `rgba(245, 158, 11, ${opacity})`, // amber-500
		LOW: `rgba(34, 197, 94, ${opacity})`, // green-500
	}
	return colors[severity as keyof typeof colors] || `rgba(107, 114, 128, ${opacity})` // gray-500
}

const handleMouseEnter = () => {
	emit('hover', props.region.id)
}

const handleMouseLeave = () => {
	emit('hover', null)
}

const handleClick = (e: Event) => {
	e.stopPropagation()
	emit('select', props.region.id)
}
</script>
