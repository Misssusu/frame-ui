<template>
	<div class="panel-content">
		<div class="mb-2 panel-section">
			<div class="panel-header">
				<span> {{ $t('aiFlowMessages.subflowConfiguration') }} </span>
			</div>

			<div class="param-item">
				<el-form label-width="100px" label-position="left">
					<el-form-item :label="$t('aiFlowMessages.targetWorkflow')">
						<el-select
							v-model="selectedFlowId"
							:placeholder="$t('aiFlowMessages.selectAnEnabledSubflow')"
							class="w-full"
							filterable
							@change="handleFlowChange"
						>
							<el-option v-for="flow in flowOptions" :key="flow.id" :label="flow.name" :value="String(flow.id)">
								<span style="float: left">{{ flow.name }}</span>
								<span style="float: right; color: #8492a6; font-size: 13px">{{ flow.id }}</span>
							</el-option>
						</el-select>
					</el-form-item>
				</el-form>
			</div>
		</div>

		<div class="mb-2 panel-section">
			<div class="panel-header">
				<span> {{ $t('aiFlowMessages.parameterMappings') }} </span>
			</div>

			<div v-if="!selectedFlowId" class="py-4 text-center text-sm text-gray-400">{{ $t('aiFlowMessages.selectATargetWorkflowFirst') }}</div>
			<div v-else-if="targetStartParams.length === 0" class="py-4 text-center text-sm text-gray-400">
				{{ $t('aiFlowMessages.theTargetWorkflowStartNodeHasNoInputParameters') }}
			</div>
			<div v-else class="params-list">
				<div v-for="(mapping, index) in node.subFlowParams.paramMappings" :key="`${mapping.name}-${index}`" class="mb-2">
					<div class="param-item">
						<el-row :gutter="12">
							<el-col :span="9">
								<el-input :model-value="mapping.label || mapping.name" disabled />
							</el-col>
							<el-col :span="15">
								<el-select v-model="mapping.type" :placeholder="$t('aiFlowMessages.selectAnUpstreamVariable')" class="w-full">
									<el-option-group v-for="item in previousOutputParams" :key="item.name" :label="item.name">
										<el-option v-for="param in item.list" :key="`${item.id}.${param.name}`" :label="param.name" :value="`${item.id}.${param.name}`" />
									</el-option-group>
								</el-select>
							</el-col>
						</el-row>
					</div>
				</div>
			</div>
		</div>

		<div class="mb-2 panel-section">
			<div class="panel-header">
				<span> {{ $t('aiFlowMessages.outputSettings') }} </span>
			</div>
			<div class="param-item">
				<div class="flex items-center">
					<span class="mr-2"> {{ $t('aiFlowMessages.streamingOutput') }} </span>
					<el-switch v-model="streamEnabled" />
					<span class="ml-2 text-xs text-gray-400"> {{ $t('aiFlowMessages.showSubflowOutputDuringExecution') }} </span>
				</div>
			</div>
		</div>

		<div class="panel-section">
			<div class="panel-header">
				<span> {{ $t('aiFlowMessages.outputVariables') }} </span>
			</div>
			<div class="params-list">
				<div class="mb-2">
					<div class="param-item">
						<el-row :gutter="12">
							<el-col :span="12">
								<el-input value="result" disabled />
							</el-col>
							<el-col :span="12">
								<el-input value="Object" disabled />
							</el-col>
						</el-row>
					</div>
				</div>
			</div>
		</div>
	</div>
</template>

<script setup lang="ts">
defineOptions({ name: 'SubFlowPanel' });

import { computed, inject, nextTick, onMounted, ref, toRef, watch } from 'vue';
import { getObj, listEnabledFlows, type IOrchestrationItem } from '/@/api/knowledge/aiFlow';
import type { NodeOfType } from '../types/node';
import { useNodePanel } from './composables';

const props = defineProps<{ node: NodeOfType<'subFlow'> }>();

const parent = inject<any>('parent', null);
const flowOptions = ref<IOrchestrationItem[]>([]);
const targetStartParams = ref<Array<{ name: string; type?: string }>>([]);
const { outputParams, previousOutputParams, validate, updateValidationStatus } = useNodePanel(toRef(props, 'node'));

const currentFlowId = computed(() => String(parent?.id ?? ''));
const selectedFlowId = computed({
	get: () => String(props.node.subFlowParams?.flowId || ''),
	set: (value: string) => {
		props.node.subFlowParams.flowId = value;
	},
});
const streamEnabled = computed({
	get: () => props.node.subFlowParams?.stream ?? true,
	set: (value: boolean) => {
		if (props.node.subFlowParams) {
			props.node.subFlowParams.stream = value;
		}
	},
});

function ensureDefaults() {
	if (!props.node.subFlowParams) {
		props.node.subFlowParams = {
			flowId: '',
			flowName: '',
			stream: true,
			paramMappings: [],
		};
	} else if (props.node.subFlowParams.stream === undefined) {
		props.node.subFlowParams.stream = true;
	}
	outputParams.value.splice(0, outputParams.value.length, {
		name: 'result',
		type: 'Object',
	});
}

async function fetchFlowOptions() {
	try {
		const flows = await listEnabledFlows();
		flowOptions.value = (flows || []).filter((item: IOrchestrationItem) => String(item.id) !== currentFlowId.value);
	} catch {
		flowOptions.value = [];
	}
}

function parseStartNodeParams(dsl: string) {
	if (!dsl) {
		return [];
	}
	try {
		const parsed = JSON.parse(dsl);
		const startNode = (parsed.nodes || []).find((item: any) => item.type === 'start');
		return startNode?.inputParams || [];
	} catch {
		return [];
	}
}

async function handleFlowChange(flowId: string) {
	const current = flowOptions.value.find((item) => String(item.id) === String(flowId));
	const existingMappings = new Map(
		(props.node.subFlowParams?.paramMappings || [])
			.filter((item: { name: string; type: string }) => item?.name)
			.map((item: { name: string; type: string }) => [item.name, item.type || ''])
	);
	props.node.subFlowParams.flowName = current?.name || '';
	targetStartParams.value = [];
	props.node.subFlowParams.paramMappings = [];

	if (!flowId) {
		nextTick(() => updateValidationStatus());
		return;
	}

	try {
		const { data } = await getObj(flowId);
		targetStartParams.value = parseStartNodeParams(data?.dsl);
		props.node.subFlowParams.paramMappings = targetStartParams.value.map((item) => ({
			name: item.type || item.name || '',
			label: item.name || item.type || '',
			type: existingMappings.get(item.type || item.name || '') || '',
		}));
	} catch {
		targetStartParams.value = [];
		props.node.subFlowParams.paramMappings = [];
	}

	nextTick(() => updateValidationStatus());
}

watch(
	() => props.node.subFlowParams?.paramMappings,
	() => updateValidationStatus(),
	{ deep: true }
);

onMounted(async () => {
	ensureDefaults();
	await fetchFlowOptions();
	if (selectedFlowId.value) {
		await handleFlowChange(selectedFlowId.value);
	} else {
		nextTick(() => updateValidationStatus());
	}
});

defineExpose({ validate });
</script>
