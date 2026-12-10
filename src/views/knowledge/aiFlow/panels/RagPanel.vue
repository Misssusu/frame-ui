<template>
	<div class="panel-content">
		<!-- 输入变量部分 -->
		<InputParamsEditor v-model="inputParams" :previous-output-params="previousOutputParams" @add="addParam" @remove="removeParam" />

		<!-- 知识库选择 -->
		<div class="mb-2 panel-section">
			<div class="panel-header">
				<span> {{ $t('aiFlowMessages.knowledgeBase') }} </span>
			</div>
			<el-select v-model="selectedDatasetIds" multiple filterable class="w-full" :placeholder="$t('aiFlowMessages.selectAKnowledgeBase')">
				<el-option v-for="dataset in datasetList" :key="dataset.id" :value="String(dataset.id)" :label="dataset.name" />
			</el-select>
			<p class="mt-2 text-xs text-gray-500 dark:text-gray-400">{{ $t('aiFlowMessages.multiKnowledgeHint') }}</p>
			<p v-if="selectedDatasetIds.length" class="mt-1 text-xs text-gray-500 dark:text-gray-400">
				{{ $t('aiFlowMessages.firstKnowledgeBase')
				}}{{ datasetList.find((item) => String(item.id) === selectedDatasetIds[0])?.name || selectedDatasetIds[0] }}
			</p>
		</div>

		<div class="mb-2 panel-section">
			<div class="panel-header">{{ $t('aiFlowMessages.retrieveOnly') }} <tip :content="$t('aiFlowMessages.ifEnabledOnlyQueryVectors')" /></div>
			<el-radio-group v-model="node.ragParams.onlyRecall">
				<el-radio border value="0"> {{ $t('aiFlowMessages.no') }} </el-radio>
				<el-radio border value="1"> {{ $t('aiFlowMessages.yes') }} </el-radio>
			</el-radio-group>
		</div>

		<div class="mb-2 panel-section">
			<div class="panel-header">
				<span> {{ $t('aiFlowMessages.prompt') }} </span>
			</div>
			<code-editor v-model="node.ragParams.prompt" :variables="inputParams" :json="false" :readonly="false" theme="nord" height="250px" />
		</div>

		<!-- 输出变量 -->
		<div class="panel-section">
			<div class="panel-header">
				<span> {{ $t('aiFlowMessages.outputVariables') }} </span>
			</div>
			<div class="params-list">
				<div v-for="(output, index) in outputParams" :key="index" class="mb-2">
					<div class="param-item">
						<el-row :gutter="12">
							<el-col :span="10">
								<el-text> {{ $t('aiFlowMessages.variableName') }} </el-text>
								<el-tag>{{ output.name }}</el-tag>
							</el-col>
							<el-col :span="2">
								<el-text>|</el-text>
							</el-col>
							<el-col :span="11">
								<el-text> {{ $t('aiFlowMessages.variableType') }} </el-text>
								<el-tag>{{ output.type }}</el-tag>
							</el-col>
						</el-row>
					</div>
				</div>
			</div>
		</div>
	</div>
</template>

<script setup lang="ts">
import InputParamsEditor from './components/InputParamsEditor.vue';
defineOptions({ name: 'RagPanel' });

import { computed, ref, toRef, onMounted, nextTick } from 'vue';

import { fetchDataList } from '/@/api/knowledge/aiDataset';
import CodeEditor from '/@/views/knowledge/aiFlow/components/CodeEditor.vue';
import type { NodeOfType } from '../types/node';
import { useNodePanel } from './composables';

const props = defineProps<{ node: NodeOfType<'rag'> }>();
const { inputParams, outputParams, previousOutputParams, addParam, removeParam, validate, updateValidationStatus } = useNodePanel(
	toRef(props, 'node')
);

const datasetList = ref<{ id: string | number; name: string }[]>([]);

async function loadDbList() {
	const { data } = await fetchDataList();
	datasetList.value = data;
}

const selectedDatasetIds = computed<string[]>({
	get: () => (props.node.ragParams.datasetIds ?? (props.node.ragParams.datasetId ? [props.node.ragParams.datasetId] : [])).map(String),
	set: (ids) => {
		props.node.ragParams.datasetIds = ids;
		props.node.ragParams.datasetName = ids.map((id) => datasetList.value.find((dataset) => String(dataset.id) === id)?.name || id).join('、');
		delete props.node.ragParams.datasetId;
	},
});

onMounted(async () => {
	await loadDbList();
	nextTick(() => updateValidationStatus());
});

defineExpose({ validate });
</script>
