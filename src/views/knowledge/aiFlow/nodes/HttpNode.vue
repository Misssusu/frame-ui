<template>
	<div class="py-2 px-3" v-if="node.method || node.httpParams?.url">
		<div class="flex items-center mb-1 py-0.5 px-2.5 text-xs text-gray-800 rounded bg-gray-100 overflow-hidden">
			<span class="px-1 mr-1 text-[10px] font-bold bg-white rounded">{{ node.httpParams?.method || node.method }}</span>
			<span class="text-gray-500 font-medium">{{ node.httpParams?.url }}</span>
		</div>
	</div>
</template>

<script setup lang="ts">
import type { NodeOfType } from '../types/node';

defineOptions({ name: 'HttpNode' });
defineProps<{ node: NodeOfType<'http'> }>();
</script>
