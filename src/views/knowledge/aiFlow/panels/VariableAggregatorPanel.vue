<script setup lang="ts">
import { computed, inject, nextTick, onMounted, toRef, watch } from 'vue';
import VariableAggregatorMappingEditor from './components/VariableAggregatorMappingEditor.vue';
import type { NodeOfType, VariableAggregatorMapping } from '../types/node';
import { flowDesignerContextKey } from '../types/designer';
import { useNodePanel } from './composables';
import {
	getAggregatorBranchVariables,
	getAggregatorSourceNodes,
	normalizeMappings,
	validateVariableAggregatorTopology,
} from '../utils/variableAggregator';
import { getUpstreamNodes } from '../utils/workflowGraph';

defineOptions({ name: 'VariableAggregatorPanel' });

const props = defineProps<{ node: NodeOfType<'variableAggregator'> }>();
const parent = inject(flowDesignerContextKey, null);

props.node.variableAggregatorParams ??= { sourceNodeId: '', mappings: [] };
props.node.variableAggregatorParams.mappings = normalizeMappings(props.node.variableAggregatorParams.mappings || []);
props.node.outputParams = [{ name: 'result', type: 'Object' }];

const { validate, updateValidationStatus } = useNodePanel(toRef(props, 'node'));

const sourceNodes = computed(() => getAggregatorSourceNodes(parent?.nodes || [], props.node.id));
const selectedSource = computed(() => sourceNodes.value.find((node) => node.id === props.node.variableAggregatorParams?.sourceNodeId));
const branchVariables = computed(() =>
	getAggregatorBranchVariables(parent?.nodes || [], parent?.connections || [], props.node, selectedSource.value)
);
const mappings = computed<VariableAggregatorMapping[]>({
	get: () => props.node.variableAggregatorParams?.mappings || [],
	set: (value) => {
		if (props.node.variableAggregatorParams) props.node.variableAggregatorParams.mappings = value;
	},
});
const validationErrors = computed(() => validateVariableAggregatorTopology(props.node, parent?.nodes || [], parent?.connections || []));
const generalValidationErrors = computed(() => validationErrors.value.filter((error) => !/^mappings\.\d+\./.test(error.field)));

watch(
	() => props.node.variableAggregatorParams,
	() => updateValidationStatus(),
	{ deep: true }
);

watch(
	() => [parent?.nodes, parent?.connections],
	() => updateValidationStatus(),
	{ deep: true }
);

/** 未绑定来源且上游只有一个未被其他聚合节点占用的分支节点时，自动绑定。 */
function inferSourceNode() {
	const config = props.node.variableAggregatorParams;
	if (!config || config.sourceNodeId) return;
	const boundSourceIds = new Set(
		(parent?.nodes || []).filter((item) => item.type === 'variableAggregator').map((item) => item.variableAggregatorParams?.sourceNodeId)
	);
	const candidates = getUpstreamNodes(parent?.nodes || [], parent?.connections || [], props.node.id).filter(
		(item) => (item.type === 'switch' || item.type === 'question') && !boundSourceIds.has(item.id)
	);
	if (candidates.length === 1) config.sourceNodeId = candidates[0].id;
}

onMounted(() => {
	inferSourceNode();
	nextTick(updateValidationStatus);
});

defineExpose({ validate });
</script>

<template>
	<div class="panel-content">
		<div class="panel-section mb-3">
			<div class="panel-header">{{ $t('aiFlowMessages.sourceNode') }}</div>
			<div class="text-xs leading-5 text-slate-500 dark:text-slate-400">
				{{ $t('aiFlowMessages.selectABranchOrClassificationNodeAllItsBranchesMustFirstConvergeAtThisNode') }}
			</div>
			<el-select v-model="node.variableAggregatorParams.sourceNodeId" filterable :placeholder="$t('aiFlowMessages.selectASourceNode')" class="w-full">
				<el-option v-for="source in sourceNodes" :key="source.id" :label="source.name || source.id" :value="source.id">
					<div class="flex items-center justify-between gap-3">
						<span>{{ source.name || source.id }}</span>
						<el-tag size="small" effect="plain">{{
							source.type === 'switch' ? $t('aiFlowMessages.multipleBranches') : $t('aiFlowMessages.singleBranch')
						}}</el-tag>
					</div>
				</el-option>
			</el-select>
		</div>

		<div class="panel-section mb-3">
			<VariableAggregatorMappingEditor v-model="mappings" :branches="branchVariables" :errors="validationErrors" />
		</div>

		<div v-if="generalValidationErrors.length" class="mb-3 space-y-2">
			<el-alert
				v-for="item in generalValidationErrors"
				:key="`${item.field}:${item.message}`"
				:title="item.message"
				type="error"
				:closable="false"
				show-icon
			/>
		</div>

		<div class="panel-section">
			<div class="panel-header">{{ $t('aiFlowMessages.outputVariables') }}</div>
			<div class="rounded-lg border border-emerald-200 bg-emerald-50 px-4 py-3 dark:border-emerald-900 dark:bg-emerald-950/40">
				<div class="flex items-center justify-between">
					<code class="font-mono text-sm font-semibold text-emerald-800 dark:text-emerald-300">result</code>
					<el-tag type="success" effect="plain">Object</el-tag>
				</div>
				<div class="mt-2 text-xs leading-5 text-emerald-700 dark:text-emerald-400">
					{{ $t('aiFlowMessages.inactiveBranchFieldsRemainNullAfterAllActiveBranchesFinishDownstreamNodesRunOnce') }}
				</div>
			</div>
		</div>
	</div>
</template>
