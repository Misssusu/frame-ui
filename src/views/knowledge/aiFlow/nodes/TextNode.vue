<template>
	<div>
		<div class="py-2 px-3">
			<div class="input-params">
				<div
					v-for="(param, index) in inputParams"
					:key="index"
					class="flex items-center mb-1 py-0.5 px-2.5 text-xs text-gray-800 rounded bg-gray-100"
				>
					<svg-icon :size="24" class="text-[#2970ff] font-bold" name="local-var" />
					<span class="px-1 mr-1 text-[10px] font-bold bg-white rounded">{{ param.name }}</span>
				</div>
			</div>
			<!-- 显示文本内容预览 -->
			<div v-if="node.textParams && node.textParams.content" class="text-preview">
				<div class="text-content">
					{{ getPreviewText(node.textParams.content) }}
				</div>
			</div>
		</div>
	</div>
</template>

<script setup lang="ts">
import { i18n } from '/@/i18n';
import type { NodeOfType } from '../types/node';

defineOptions({ name: 'TextNode' });
const props = defineProps<{ node: NodeOfType<'text'> }>();
const inputParams = computed(() => props.node.inputParams ?? []);

function getPreviewText(content: string) {
	if (!content) return i18n.global.t('aiFlowMessages.textContentNotConfigured');
	const maxLength = 50;
	return content.length > maxLength ? content.substring(0, maxLength) + '...' : content;
}
</script>

<style scoped>
.text-preview {
	margin-top: 8px;
	padding: 6px 8px;
	background-color: #f8f9fa;
	border-radius: 4px;
	border-left: 3px solid #409eff;
}

.text-content {
	font-size: 12px;
	color: #666;
	line-height: 1.4;
	word-break: break-word;
}
</style>
