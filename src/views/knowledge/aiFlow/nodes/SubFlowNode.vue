<template>
	<div v-if="node.subFlowParams" class="px-3 py-2">
		<div class="mb-1 flex items-center rounded bg-gray-100 px-2.5 py-0.5 text-xs text-gray-800">
			<svg-icon :size="24" class="font-bold text-[#2970ff]" name="local-subFlow" />
			<span class="font-medium text-gray-500">{{ node.subFlowParams.flowName || $t('aiFlowMessages.noSubflowSelected') }}</span>
		</div>
		<div class="flex items-center rounded bg-gray-100 px-2.5 py-0.5 text-xs text-gray-800">
			<svg-icon :size="24" class="font-bold text-[#2970ff]" name="local-var" />
			<span class="font-medium text-gray-500">
				{{ $t('aiFlowMessages.parameterMappings') }} {{ mappingCount }} {{ $t('aiFlowMessages.items') }}
			</span>
		</div>
	</div>
</template>

<script setup lang="ts">
import type { NodeOfType } from '../types/node';

defineOptions({ name: 'SubFlowNode' });

const props = defineProps<{ node: NodeOfType<'subFlow'> }>();

const mappingCount = computed(() => props.node.subFlowParams?.paramMappings?.length || 0);
</script>
