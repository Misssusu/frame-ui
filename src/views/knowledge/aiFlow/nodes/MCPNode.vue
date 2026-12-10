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
			<div v-for="name in mcpNames" :key="name" class="flex items-center mb-1 py-0.5 px-2.5 text-xs text-gray-800 rounded bg-gray-100">
				<svg-icon :size="24" class="text-[#2970ff] font-bold" name="local-mcp" />
				<span class="text-gray-500 font-medium">{{ name }}</span>
			</div>
			<div v-if="!mcpNames.length" class="flex items-center mb-1 py-0.5 px-2.5 text-xs text-gray-800 rounded bg-gray-100">
				<svg-icon :size="24" class="text-[#2970ff] font-bold" name="local-mcp" />
				<span class="text-gray-500 font-medium">{{ $t('aiFlowMessages.noServiceSelected') }}</span>
			</div>
		</div>
	</div>
</template>

<script setup lang="ts">
import type { NodeOfType } from '../types/node';

defineOptions({ name: 'McpNode' });
const props = defineProps<{ node: NodeOfType<'mcp'> }>();
const inputParams = computed(() => props.node.inputParams ?? []);
const mcpNames = computed(() =>
	String(props.node.mcpParams?.mcpName || props.node.mcpParams?.mcpId || '')
		.split(',')
		.filter(Boolean)
);
</script>
