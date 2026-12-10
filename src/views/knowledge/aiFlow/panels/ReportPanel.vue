<template>
	<div class="panel-content">
		<!-- 输入变量部分 -->
		<InputParamsEditor v-model="inputParams" :previous-output-params="previousOutputParams" @add="addParam" @remove="removeParam" />

		<!-- 报告配置部分 -->
		<div class="mb-2 panel-section">
			<div class="panel-header">
				<span> {{ $t('aiFlowMessages.reportConfiguration') }} </span>
			</div>

			<el-form label-position="top">
				<div class="mb-2 param-item">
					<div class="flex items-center">
						<span class="mr-2"> {{ $t('aiFlowMessages.reportTemplate') }} </span>
						<el-select
							v-model="node.reportParams.reportId"
							:placeholder="$t('aiFlowMessages.selectAReportTemplate')"
							class="flex-1"
							filterable
							@change="onReportChange"
						>
							<el-option v-for="report in reportList" :key="report.id" :label="report.reportTitle" :value="report.id">
								<span style="float: left">{{ report.reportTitle }}</span>
								<span style="float: right; color: #8492a6; font-size: 13px">{{ report.id }}</span>
							</el-option>
						</el-select>
					</div>
				</div>
				<div class="mb-2 param-item">
					<div class="flex items-center">
						<span class="mr-2"> {{ $t('aiFlowMessages.languageModel') }} </span>
						<model-select
							v-model="node.reportParams.model"
							:type="[AiModelType.Chat]"
							class="flex-1"
							:placeholder="$t('aiFlowMessages.selectALanguageModel')"
						/>
					</div>
				</div>
				<div class="mb-2 param-item">
					<div class="flex items-center">
						<span class="mr-2"> {{ $t('aiFlowMessages.aiRefinement') }} </span>
						<el-radio-group v-model="node.reportParams.polish">
							<el-radio v-for="(item, index) in yes_no_type" :key="index" :value="item.value" border>{{ item.label }}</el-radio>
						</el-radio-group>
					</div>
				</div>
				<div class="mb-2 param-item">
					<div class="flex items-center">
						<span class="mr-2"> {{ $t('aiFlowMessages.requestPrompt') }} </span>
						<code-editor
							v-model="node.reportParams.prompt"
							:variables="inputParams"
							:json="false"
							:readonly="false"
							theme="nord"
							height="120px"
							class="flex-1"
						/>
					</div>
				</div>
			</el-form>
		</div>

		<!-- 输出变量部分 -->
		<div class="panel-section">
			<div class="flex items-center justify-between panel-header">
				<span> {{ $t('aiFlowMessages.outputVariables') }} </span>
				<el-button type="primary" size="small" @click="addOutput">
					<el-icon>
						<Plus />
					</el-icon>
					{{ $t('aiFlowMessages.add') }}
				</el-button>
			</div>

			<div class="params-list">
				<div v-for="(output, index) in outputParams" :key="index" class="mb-2">
					<div class="param-item">
						<el-row :gutter="12">
							<el-col :span="9">
								<el-input v-model="output.name" :placeholder="$t('aiFlowMessages.variableNameDescription')" />
							</el-col>
							<el-col :span="12">
								<el-select v-model="output.type" :placeholder="$t('aiFlowMessages.variableTypeDescription')" class="w-full">
									<el-option :label="$t('aiFlowMessages.text')" value="string" />
									<el-option :label="$t('aiFlowMessages.number')" value="number" />
									<el-option :label="$t('aiFlowMessages.boolean')" value="boolean" />
									<el-option :label="$t('aiFlowMessages.object')" value="object" />
									<el-option :label="$t('aiFlowMessages.array')" value="array" />
								</el-select>
							</el-col>
							<el-col :span="3">
								<el-button @click="removeOutput(index)">
									<el-icon>
										<Delete />
									</el-icon>
								</el-button>
							</el-col>
						</el-row>
					</div>
				</div>
			</div>
		</div>
	</div>
</template>

<script setup lang="ts">
defineOptions({ name: 'ReportPanel' });

import { ref, computed, toRef, onMounted, nextTick, watch } from 'vue';
import { Plus, Delete } from '@element-plus/icons-vue';
import { fetchList } from '/@/api/knowledge/aiReportConf';
import { useDict } from '/@/hooks/dict';
import { AiModelType } from '/@/utils/aiModel';
import type { NodeOfType } from '../types/node';
import { useNodePanel } from './composables';
import CodeEditor from '../components/CodeEditor.vue';
import ModelSelect from '../components/ModelSelect.vue';
import InputParamsEditor from './components/InputParamsEditor.vue';

const props = defineProps<{ node: NodeOfType<'report'> }>();
const { yes_no_type } = useDict('yes_no_type');
const { inputParams, outputParams, previousOutputParams, addParam, removeParam, addOutput, removeOutput, validate, updateValidationStatus } =
	useNodePanel(toRef(props, 'node'));

const reportList = ref<any[]>([]);
const selectedReport = computed(() => reportList.value.find((item: any) => String(item.id) === String(props.node.reportParams?.reportId)));

async function fetchReportList() {
	try {
		const { data } = await fetchList({ current: 1, size: 999 });
		reportList.value = data?.records || data || [];
	} catch {
		reportList.value = [];
	}
}

function onReportChange() {
	if (selectedReport.value) {
		props.node.reportParams.reportTitle = selectedReport.value.reportTitle;
	}
}

onMounted(async () => {
	if (!props.node.reportParams) {
		props.node.reportParams = { reportId: '', reportTitle: '', model: '', prompt: '${arg1}', polish: '1' };
	}
	if (!inputParams.value.length) {
		inputParams.value.push({ name: 'arg1', type: '' });
	}
	await fetchReportList();
	if (!outputParams.value.length) {
		outputParams.value.push(
			{ name: 'url', type: 'string' },
			{ name: 'content', type: 'string' },
			{ name: 'reportId', type: 'string' },
			{ name: 'reportTitle', type: 'string' }
		);
	}
	nextTick(() => updateValidationStatus());
});

watch(
	[inputParams, () => props.node.reportParams?.reportId, () => props.node.reportParams?.model, () => props.node.reportParams?.prompt],
	() => updateValidationStatus(),
	{ deep: true }
);

defineExpose({ validate });
</script>
