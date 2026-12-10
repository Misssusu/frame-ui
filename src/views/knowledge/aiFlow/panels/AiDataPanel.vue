<template>
	<div class="panel-content">
		<InputParamsEditor
			v-model="inputParams"
			:fixed-names="['question']"
			:source-placeholders="{ question: $t('aiFlowMessages.selectTheQuestionSource') }"
			:previous-output-params="previousOutputParams"
			@add="addParam"
			@remove="removeParam"
		/>

		<div class="mb-2 panel-section">
			<div class="panel-header">
				<span> {{ $t('aiFlowMessages.queryDataset') }} </span>
			</div>
			<el-select
				v-model="node.aiDataParams.dataId"
				class="w-full"
				filterable
				:placeholder="$t('aiFlowMessages.selectAQueryDataset')"
				@change="handleDataChange"
			>
				<el-option v-for="item in dataList" :key="item.dataId" :label="item.datasetName" :value="item.dataId">
					<span style="float: left">{{ item.datasetName }}</span>
					<span style="float: right; color: #8492a6; font-size: 13px">{{ item.dsName }}</span>
				</el-option>
			</el-select>
		</div>

		<div class="mb-2 panel-section">
			<div class="panel-header">
				<span> {{ $t('aiFlowMessages.modelConfiguration') }} </span>
			</div>
			<div class="param-item">
				<div class="flex items-center">
					<span class="mr-2"> {{ $t('aiFlowMessages.languageModel') }} </span>
					<model-select
						v-model="node.aiDataParams.model"
						:type="[AiModelType.Chat]"
						class="flex-1"
						:placeholder="$t('aiFlowMessages.selectALanguageModel')"
					/>
				</div>
			</div>
		</div>

		<div class="mb-2 panel-section">
			<div class="panel-header">
				<span> {{ $t('aiFlowMessages.questionTemplate') }} </span>
			</div>
			<code-editor v-model="node.aiDataParams.prompt" :variables="inputParams" :json="false" :readonly="false" theme="nord" height="120px" />
		</div>

		<div class="panel-section">
			<div class="panel-header">
				<span> {{ $t('aiFlowMessages.outputVariables') }} </span>
			</div>
			<div class="params-list">
				<div v-for="(output, index) in outputParams" :key="index" class="mb-2">
					<div class="param-item">
						<el-row :gutter="12">
							<el-col :span="9">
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
defineOptions({ name: 'AiDataPanel' });

import { computed, nextTick, onMounted, ref, toRef, watch } from 'vue';
import { fetchList } from '/@/api/knowledge/aiData';
import { AiModelType } from '/@/utils/aiModel';
import CodeEditor from '../components/CodeEditor.vue';
import ModelSelect from '../components/ModelSelect.vue';
import type { NodeOfType } from '../types/node';
import { useNodePanel } from './composables';

interface AiDataOption {
	dataId: string | number;
	datasetName: string;
	dsName?: string;
}

const props = defineProps<{ node: NodeOfType<'aiData'> }>();

if (!props.node.aiDataParams) {
	props.node.aiDataParams = {
		dataId: '',
		datasetName: '',
		model: '',
		prompt: '${question}',
	};
}

const { addParam, removeParam, inputParams, outputParams, previousOutputParams, validate, updateValidationStatus } = useNodePanel(
	toRef(props, 'node')
);
const dataList = ref<AiDataOption[]>([]);
const questionParam = computed(() => inputParams.value.find((param) => param.name === 'question'));

ensureDefaultParams();

function ensureDefaultParams() {
	if (!questionParam.value) {
		inputParams.value.push({ name: 'question', type: '' });
	}
	if (!outputParams.value.length) {
		outputParams.value.push({ name: 'content', type: 'String' }, { name: 'result', type: 'String' });
	}
}

async function loadDataList() {
	try {
		const { data } = await fetchList({ current: 1, size: 999 });
		dataList.value = data?.records || data || [];
	} catch {
		dataList.value = [];
	}
}

function handleDataChange() {
	const selected = dataList.value.find((item) => String(item.dataId) === String(props.node.aiDataParams.dataId));
	props.node.aiDataParams.datasetName = selected?.datasetName || '';
	updateValidationStatus();
}

watch(
	[inputParams, () => props.node.aiDataParams?.dataId, () => props.node.aiDataParams?.model, () => props.node.aiDataParams?.prompt],
	() => updateValidationStatus(),
	{ deep: true }
);

onMounted(async () => {
	await loadDataList();
	handleDataChange();
	nextTick(() => updateValidationStatus());
});

defineExpose({ validate });
</script>
