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
			<div v-if="node.voiceGenParams?.model" class="flex items-center mb-1 py-0.5 px-2.5 text-xs text-gray-800 rounded bg-gray-100">
				<svg-icon :size="24" class="text-[#2970ff] font-bold" name="local-llm" />
				<span class="text-gray-500 font-medium">{{ node.voiceGenParams.model || $t('aiFlowMessages.noModelSelected') }}</span>
			</div>
			<div v-if="node.voiceGenParams?.voice" class="flex items-center mb-1 py-0.5 px-2.5 text-xs text-gray-800 rounded bg-gray-100">
				<svg-icon :size="24" class="text-[#2970ff] font-bold" name="local-var" />
				<span class="text-gray-500 font-medium">{{ node.voiceGenParams.voice }}</span>
			</div>
		</div>
	</div>
</template>

<script setup lang="ts">
import type { NodeOfType } from '../types/node';

defineOptions({ name: 'VoiceGenNode' });
const props = defineProps<{ node: NodeOfType<'voiceGen'> }>();
const inputParams = computed(() => props.node.inputParams ?? []);
</script>
