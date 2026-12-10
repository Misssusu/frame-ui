<template>
	<div class="text-xs">
		<div class="py-2 px-3">
			<div v-for="(param, index) in inputParams" :key="index" class="flex items-center mb-1 py-0.5 px-2.5 text-xs text-gray-800 rounded bg-gray-100">
				<svg-icon :size="24" class="text-[#2970ff] font-bold" name="local-var" />
				<span class="text-gray-500 mr-1">{{ param.name }}</span>
			</div>
		</div>
		<div class="node-info">
			<div class="info-item">
				<div class="cases-list">
					<div v-for="(item, index) in node.switchParams?.cases || []" :key="index" class="case-item">
						<div class="case-header">
							<span class="case-name">{{ item.name || $t('aiFlowMessages.branchValueMessage', [index + 1]) }}</span>
							<span class="case-index">{{ item.value }}</span>
						</div>
					</div>
				</div>
			</div>
		</div>
	</div>
</template>

<script setup lang="ts">
import type { NodeOfType } from '../types/node';

defineOptions({ name: 'SwitchNode' });
const props = defineProps<{ node: NodeOfType<'switch'> }>();
const inputParams = computed(() => props.node.inputParams ?? []);
</script>

<style lang="scss" scoped>
.node-info {
	padding: 5px 10px;
	box-sizing: border-box;
	width: 100%;
	.info-item {
		width: 100%;
		.cases-list {
			width: 100%;

			.case-item {
				width: 100%;
				padding: 2px 8px;
				box-sizing: border-box;
				background: #f8fafc;
				margin-bottom: 8px;
				border: 1px solid #e2e8f0;
				transition: all 0.2s ease;
				.case-header {
					display: flex;
					justify-content: space-between;
					align-items: center;
					margin-bottom: 4px;

					.case-name {
						font-weight: 500;
						color: #1e293b;
					}

					.case-index {
						font-size: 11px;
						color: #64748b;
						background: #e2e8f0;
						padding: 2px 6px;
						border-radius: 10px;
					}
				}

				.case-value {
					color: #64748b;
					font-size: 11px;
					white-space: nowrap;
					overflow: hidden;
					text-overflow: ellipsis;
					padding: 2px 0;
				}
			}
		}
	}
}

.empty-text {
	color: #999;
	font-style: italic;
}
</style>
