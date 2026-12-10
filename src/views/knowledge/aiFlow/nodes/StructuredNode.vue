<template>
	<div>
		<div class="py-2 px-3">
			<!-- 输入参数 -->
			<div class="input-params">
				<div
					v-for="(param, index) in inputParams"
					:key="index"
					class="flex items-center mb-1 py-0.5 px-2.5 text-xs text-gray-800 rounded bg-gray-100"
				>
					<svg-icon :size="24" class="text-[#2970ff] font-bold mr-1.5" name="local-var" />
					<span class="px-1 mr-1 text-[10px] font-bold bg-white rounded">{{ param.name }}</span>
				</div>
			</div>

			<!-- 模型信息 -->
			<div class="flex items-center mb-1 py-0.5 px-2.5 text-xs text-gray-800 rounded bg-gray-100">
				<svg-icon :size="24" class="text-[#2970ff] font-bold mr-1.5" name="local-llm" />
				<span class="text-gray-500 font-medium">{{ node.structuredParams?.modelConfig?.model || $t('aiFlowMessages.modelNotConfigured') }}</span>
			</div>

			<!-- JSON 字段列表 -->
			<div v-if="node.structuredParams?.jsonFields?.length" class="json-fields">
				<div class="flex items-center mb-1.5 py-0.5 px-2.5 text-xs rounded json-header">
					<svg-icon :size="20" class="text-[#2970ff] font-bold mr-1.5" name="local-code" />
					<span class="text-gray-500 font-medium">JSON Schema</span>
				</div>
				<div v-for="(field, index) in node.structuredParams?.jsonFields || []" :key="index" class="field-item">
					<span class="field-name">{{ field.name }}</span>
					<span class="field-type">{{ field.type }}</span>
				</div>
			</div>
		</div>
	</div>
</template>

<script setup lang="ts">
import type { NodeOfType } from '../types/node';

defineOptions({ name: 'StructuredNode' });
const props = defineProps<{ node: NodeOfType<'structured'> }>();
const inputParams = computed(() => props.node.inputParams ?? []);
</script>

<style scoped>
.json-fields {
	margin-top: 6px;
	border-top: 1px solid #e4e7ed;
	padding-top: 6px;
}

.json-header {
	background-color: #ecf5ff;
	color: #409eff;
}

.field-item {
	display: flex;
	align-items: center;
	justify-content: space-between;
	padding: 4px 10px;
	margin-bottom: 2px;
	font-size: 11px;
	background-color: #f5f7fa;
	border-radius: 3px;
}

.field-name {
	font-weight: 600;
	color: #333;
}

.field-type {
	color: #909399;
	font-size: 10px;
	background-color: #e4e7ed;
	padding: 2px 6px;
	border-radius: 2px;
}
</style>
