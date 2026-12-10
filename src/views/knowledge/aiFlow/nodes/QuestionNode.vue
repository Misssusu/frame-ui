<template>
	<div class="text-xs">
		<!-- 输入参数展示 -->
		<div class="py-2 px-3">
			<div v-for="(param, index) in inputParams" :key="index" class="flex items-center mb-1 py-0.5 px-2.5 text-xs text-gray-800 rounded bg-gray-100">
				<svg-icon :size="24" class="text-[#2970ff] font-bold" name="local-var" />
				<span class="text-gray-500 mr-1">{{ param.name }}</span>
			</div>

			<div class="flex items-center mb-1 py-0.5 px-2.5 text-xs text-gray-800 rounded bg-gray-100">
				<svg-icon :size="24" class="text-[#2970ff] font-bold" name="local-llm" />
				<span class="text-gray-500 font-medium">{{ node.questionParams?.modelConfig?.model || $t('aiFlowMessages.modelNotConfigured') }}</span>
			</div>
		</div>
		<!-- 分类列表展示 -->
		<div class="node-info">
			<div class="info-item">
				<div class="categories-list">
					<div v-for="(item, index) in node.questionParams?.categories || []" :key="index" class="category-item">
						<div class="category-header">
							<span class="category-name">{{ $t('aiFlowMessages.categoryValue', [item.name || index + 1]) }}</span>
							<span class="category-index">{{ item.value }}</span>
						</div>
					</div>
				</div>
			</div>
		</div>
	</div>
</template>

<script setup lang="ts">
import type { NodeOfType } from '../types/node';

defineOptions({ name: 'QuestionNode' });
const props = defineProps<{ node: NodeOfType<'question'> }>();
const inputParams = computed(() => props.node.inputParams ?? []);
</script>

<style lang="scss" scoped>
.node-info {
	padding: 5px 10px;
	box-sizing: border-box;
	width: 100%;

	.info-item {
		width: 100%;

		.categories-list {
			width: 100%;

			.category-item {
				width: 100%;
				padding: 4px 8px;
				box-sizing: border-box;
				background: #f8fafc;
				margin-bottom: 8px;
				border: 1px solid #e2e8f0;
				border-radius: 4px;

				.category-header {
					display: flex;
					justify-content: space-between;
					align-items: center;
					margin-bottom: 4px;

					.category-name {
						font-weight: 500;
						color: #1e293b;
					}

					.category-index {
						font-size: 11px;
						color: #64748b;
						background: #e2e8f0;
						padding: 2px 6px;
						border-radius: 10px;
					}
				}

				.category-desc {
					color: #64748b;
					font-size: 11px;
					padding: 2px 0;
				}
			}
		}
	}
}
</style>
