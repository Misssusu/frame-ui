<template>
	<div>
		<div class="py-2 px-3" v-if="node.cozeParams">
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
			<div class="flex items-center mb-1 py-0.5 px-2.5 text-xs text-gray-800 rounded bg-gray-100" v-if="node.cozeParams.botId">
				<svg-icon :size="24" class="text-[#2970ff] font-bold" name="local-coze" />
				<span class="text-gray-500 font-medium">{{ formatBotId(node.cozeParams.botId) }}</span>
			</div>
		</div>
	</div>
</template>

<script setup lang="ts">
import type { NodeOfType } from '../types/node';

defineOptions({ name: 'CozeNode' });
const props = defineProps<{ node: NodeOfType<'coze'> }>();
const inputParams = computed(() => props.node.inputParams ?? []);

function formatBotId(botId: string) {
	if (!botId) return '';
	return botId.length > 10 ? botId.substring(0, 10) + '...' : botId;
}
</script>
