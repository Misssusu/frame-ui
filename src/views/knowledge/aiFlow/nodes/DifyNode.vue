<template>
	<div>
		<div class="py-2 px-3" v-if="node.difyParams">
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
			<div class="flex items-center mb-1 py-0.5 px-2.5 text-xs text-gray-800 rounded bg-gray-100" v-if="node.difyParams.baseUrl">
				<svg-icon :size="24" class="text-[#2970ff] font-bold" name="local-dify" />
				<span class="text-gray-500 font-medium">{{ formatBaseUrl(node.difyParams.baseUrl) }}</span>
			</div>
		</div>
	</div>
</template>

<script setup lang="ts">
import type { NodeOfType } from '../types/node';

defineOptions({ name: 'DifyNode' });
const props = defineProps<{ node: NodeOfType<'dify'> }>();
const inputParams = computed(() => props.node.inputParams ?? []);

function formatBaseUrl(url: string) {
	if (!url) return '';
	try {
		const urlObj = new URL(url);
		return urlObj.hostname;
	} catch {
		return url.replace(/^https?:\/\//, '').replace(/\/$/, '');
	}
}
</script>
