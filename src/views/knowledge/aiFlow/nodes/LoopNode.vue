<template>
	<div>
		<div class="py-2 px-3">
			<!-- 输入参数 -->
			<div class="mb-1">
				<div
					v-for="(param, index) in inputParams"
					:key="index"
					class="flex items-center mb-1 py-0.5 px-2.5 text-xs text-gray-800 rounded bg-gray-100"
				>
					<svg-icon :size="24" class="text-[#2970ff] font-bold mr-1.5" name="local-var" />
					<span class="px-1 mr-1 text-[10px] font-bold bg-white rounded">{{ param.name }}</span>
				</div>
			</div>

			<!-- 循环次数 -->
			<div class="flex items-center mb-1 py-0.5 px-2.5 text-xs text-gray-800 rounded bg-gray-100">
				<svg-icon :size="24" class="text-[#2970ff] font-bold mr-1.5" name="local-loop" />
				<span class="text-gray-500 font-medium">
					{{ $t('aiFlowMessages.maximumIterations') }} {{ node.loopParams?.maxIterations || 10 }} {{ $t('aiFlowMessages.iterations') }}
				</span>
			</div>

			<!-- 循环体节点 -->
			<div class="flex items-center mb-1 py-0.5 px-2.5 text-xs text-gray-800 rounded bg-gray-100">
				<svg-icon :size="20" class="text-[#2970ff] font-bold mr-1.5" name="local-node" />
				<span :class="['font-medium truncate min-w-0 flex-1', hasInvalidChildNodes ? 'text-red-500' : 'text-gray-500']">{{ loopBodyText }}</span>
			</div>
		</div>
	</div>
</template>

<script setup lang="ts">
import { i18n } from '/@/i18n';
import type { NodeOfType } from '../types/node';

defineOptions({ name: 'LoopNode' });
const props = defineProps<{ node: NodeOfType<'loop'> }>();
const LOOP_UNSUPPORTED_CHILD_NODE_TYPES = new Set(['start', 'end', 'loop', 'switch', 'question']);
const inputParams = computed(() => props.node.inputParams || []);
const childNodes = computed(() => props.node.loopParams?.childNodes || []);
const hasUnsupportedChildNode = computed(() =>
	childNodes.value.some((childNode: { type?: string }) => !childNode?.type || LOOP_UNSUPPORTED_CHILD_NODE_TYPES.has(childNode.type.toLowerCase()))
);
const hasInvalidChildNodes = computed(() => childNodes.value.length > 1 || hasUnsupportedChildNode.value);
const loopBodyText = computed(() => {
	if (childNodes.value.length === 0) return i18n.global.t('aiFlowMessages.loopBodyNotConfigured');
	if (childNodes.value.length > 1) return i18n.global.t('aiFlowMessages.loopBodyValueNodesKeepOnlyOne', [childNodes.value.length]);
	const childNode = childNodes.value[0];
	if (!childNode?.type || LOOP_UNSUPPORTED_CHILD_NODE_TYPES.has(childNode.type.toLowerCase()))
		return i18n.global.t('aiFlowMessages.loopBodyBusinessNodesOnly');
	return i18n.global.t('aiFlowMessages.loopBodyValue', [childNode?.name || childNode?.type || i18n.global.t('aiFlowMessages.unnamedNode')]);
});
</script>
