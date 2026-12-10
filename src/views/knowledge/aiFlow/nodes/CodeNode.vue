<template>
	<div>
		<div class="py-2 px-3">
			<div v-for="(param, index) in inputParams" :key="index" class="flex items-center mb-1 py-0.5 px-2.5 text-xs text-gray-800 rounded bg-gray-100">
				<svg-icon :size="24" class="text-[#2970ff] font-bold" name="local-var" />
				<span class="text-gray-500 mr-1">{{ param.name }}</span>
			</div>
		</div>
	</div>
</template>

<script setup lang="ts">
import type { NodeOfType } from '../types/node';

defineOptions({ name: 'CodeNode' });
const props = defineProps<{ node: NodeOfType<'code'> }>();
const inputParams = computed(() => props.node.inputParams ?? []);
</script>
