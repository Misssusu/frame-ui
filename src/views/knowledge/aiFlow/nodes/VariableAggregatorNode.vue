<script setup lang="ts">
import { computed, inject } from 'vue';
import type { NodeOfType } from '../types/node';
import { flowDesignerContextKey } from '../types/designer';

defineOptions({ name: 'VariableAggregatorNode' });

const props = defineProps<{ node: NodeOfType<'variableAggregator'> }>();
const parent = inject(flowDesignerContextKey, null);
const sourceNode = computed(() => parent?.nodes.find((node) => node.id === props.node.variableAggregatorParams?.sourceNodeId));
const mappingCount = computed(() => props.node.variableAggregatorParams?.mappings?.length || 0);
</script>

<template>
	<div class="px-3 pb-3 text-xs">
		<div class="rounded-md border border-emerald-100 bg-emerald-50 px-3 py-2 dark:border-emerald-900 dark:bg-emerald-950/40">
			<div class="flex items-center justify-between gap-2 text-emerald-800 dark:text-emerald-300">
				<span class="truncate">{{ sourceNode?.name || $t('aiFlowMessages.noSourceNodeSelected') }}</span>
				<span class="shrink-0">{{ mappingCount }} {{ $t('aiFlowMessages.items') }} </span>
			</div>
			<div class="mt-2 flex items-center justify-between border-t border-emerald-100 pt-2 text-slate-500 dark:border-emerald-900 dark:text-slate-400">
				<span> {{ $t('aiFlowMessages.waitingForActiveBranches') }} </span>
				<code>result · Object</code>
			</div>
		</div>
	</div>
</template>
