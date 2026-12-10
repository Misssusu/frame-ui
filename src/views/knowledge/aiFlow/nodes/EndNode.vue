<template>
	<div>
		<div class="py-2 px-3">
			<div v-for="(param, index) in inputParams" :key="index" class="flex items-center mb-1 py-0.5 px-2.5 text-xs text-gray-800 rounded bg-gray-100">
				<svg-icon :size="24" class="text-[#2970ff] font-bold" name="local-var" />
				<span class="text-gray-500 mr-1">{{ param.name }}</span>
			</div>
			<div v-if="!node.endParams?.template?.trim()" class="text-red-500 text-xs mt-1">{{ $t('aiFlowMessages.templateNotConfigured') }}</div>
		</div>
	</div>
</template>

<script setup lang="ts">
import type { NodeOfType } from '../types/node';

defineOptions({ name: 'EndNode' });
const props = defineProps<{ node: NodeOfType<'end'> }>();
const inputParams = computed(() => props.node.inputParams ?? []);
</script>
