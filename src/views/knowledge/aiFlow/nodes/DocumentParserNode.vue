<template>
	<div>
		<div class="py-2 px-3">
			<div class="input-params">
				<div class="flex items-center mb-1 py-0.5 px-2.5 text-xs text-gray-800 rounded bg-gray-100">
					<svg-icon :size="24" class="text-[#2970ff] font-bold" name="local-var" />
					<span class="px-1 mr-1 text-[10px] font-bold bg-white rounded">fileUrl</span>
				</div>
			</div>
			<div class="flex items-center mb-1 py-0.5 px-2.5 text-xs text-gray-800 rounded bg-gray-100">
				<svg-icon :size="24" class="text-[#2970ff] font-bold" name="local-file" />
				<span class="text-gray-500 font-medium">{{ parseStrategyText }}</span>
			</div>
		</div>
	</div>
</template>

<script setup lang="ts">
import { i18n } from '/@/i18n';
import type { NodeOfType } from '../types/node';

defineOptions({ name: 'DocumentParserNode' });
const props = defineProps<{ node: NodeOfType<'documentParser'> }>();

const parseStrategyText = computed(() => {
	const strategy = props.node.documentParserParams?.parseStrategy || 'AUTO';
	const strategyMap: Record<string, string> = {
		AUTO: i18n.global.t('aiFlowMessages.automaticParsing'),
		STANDARD: i18n.global.t('aiFlowMessages.standardParsing'),
		AI: i18n.global.t('aiFlowMessages.aiParsing'),
	};
	return strategyMap[strategy] || i18n.global.t('aiFlowMessages.automaticParsing');
});
</script>
