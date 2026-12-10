<template>
	<div class="panel-content">
		<!-- 输入变量部分 -->
		<InputParamsEditor v-model="inputParams" :previous-output-params="previousOutputParams" @add="addParam" @remove="removeParam" />

		<!-- Dify 服务配置 -->
		<div class="mb-2 panel-section">
			<div class="panel-header">
				<span> {{ $t('aiFlowMessages.difyServiceConfiguration') }} </span>
			</div>
			<div class="param-item">
				<el-form label-width="100px" label-position="left">
					<el-form-item :label="$t('aiFlowMessages.serviceUrl')" required>
						<el-input v-model="node.difyParams.baseUrl" placeholder="https://api.dify.ai/v1" />
					</el-form-item>
					<el-form-item label="API Key" required>
						<el-input v-model="node.difyParams.apiKey" placeholder="app-xxxxx" type="password" show-password />
					</el-form-item>
					<el-form-item :label="$t('aiFlowMessages.userId')" required>
						<el-select v-model="node.difyParams.userId" :placeholder="$t('aiFlowMessages.selectAUserIdVariable')" class="w-full">
							<el-option v-for="param in inputParams" :key="param.name" :label="param.name" :value="`\${${param.name}}`" />
						</el-select>
					</el-form-item>
					<el-form-item :label="$t('aiFlowMessages.timeout')">
						<el-input-number v-model="node.difyParams.timeoutSeconds" :min="10" :max="300" :step="10" />
					</el-form-item>
					<el-form-item :label="$t('aiFlowMessages.outputField')">
						<el-input v-model="node.difyParams.outputKey" placeholder="text" />
						<div class="mt-1 text-xs text-gray-400">{{ $t('aiFlowMessages.fieldToExtractFromTheDifyWorkflowOutputDefaultText') }}</div>
					</el-form-item>
				</el-form>
			</div>
		</div>

		<!-- 输入参数配置 -->
		<div class="mb-2 panel-section">
			<div class="flex items-center justify-between panel-header">
				<span> {{ $t('aiFlowMessages.workflowInputParameters') }} </span>
				<el-button type="primary" size="small" @click="addDifyInput">
					<el-icon>
						<Plus />
					</el-icon>
					{{ $t('aiFlowMessages.add') }}
				</el-button>
			</div>

			<div class="mb-2 text-sm text-gray-500">{{ $t('aiFlowMessages.mapDifyWorkflowInputVariables') }}</div>
			<div class="params-list">
				<div v-for="(input, index) in node.difyParams.inputs" :key="index" class="mb-2">
					<div class="param-item">
						<el-row :gutter="12">
							<el-col :span="9">
								<el-input v-model="input.key" :placeholder="$t('aiFlowMessages.difyVariableName')" />
							</el-col>
							<el-col :span="12">
								<el-select v-model="input.value" :placeholder="$t('aiFlowMessages.variableValue')" class="w-full">
									<el-option v-for="param in inputParams" :key="param.name" :label="param.name" :value="`\${${param.name}}`" />
								</el-select>
							</el-col>
							<el-col :span="3">
								<el-button @click="removeDifyInput(index)">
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

		<!-- 文件映射配置 -->
		<div class="mb-2 panel-section">
			<div class="flex items-center justify-between panel-header">
				<span> {{ $t('aiFlowMessages.fileMappings') }} </span>
				<el-button type="primary" size="small" @click="addFileMapping">
					<el-icon>
						<Plus />
					</el-icon>
					{{ $t('aiFlowMessages.add') }}
				</el-button>
			</div>
			<div class="mb-2 text-sm text-gray-500">{{ $t('aiFlowMessages.mapFileUrlsToDifyWorkflowFileInputs') }}</div>
			<div class="params-list">
				<div v-for="(fileMapping, index) in node.difyParams.fileMappings" :key="index" class="mb-2">
					<div class="param-item">
						<el-row :gutter="8">
							<el-col :span="6">
								<el-input v-model="fileMapping.key" :placeholder="$t('aiFlowMessages.difyVariableName')" />
							</el-col>
							<el-col :span="9">
								<el-select v-model="fileMapping.value" :placeholder="$t('aiFlowMessages.fileUrlVariable')" class="w-full">
									<el-option v-for="param in inputParams" :key="param.name" :label="param.name" :value="`\${${param.name}}`" />
								</el-select>
							</el-col>
							<el-col :span="6">
								<el-select v-model="fileMapping.type" :placeholder="$t('aiFlowMessages.type')" class="w-full">
									<el-option :label="$t('aiFlowMessages.document')" value="document" />
									<el-option :label="$t('aiFlowMessages.image')" value="image" />
								</el-select>
							</el-col>
							<el-col :span="3">
								<el-button @click="removeFileMapping(index)">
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

		<!-- 输出变量 -->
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
defineOptions({ name: 'DifyPanel' });

import { nextTick, onMounted, toRef, watch } from 'vue';
import { Plus, Delete } from '@element-plus/icons-vue';
import type { NodeOfType } from '../types/node';
import { useNodePanel } from './composables';

const props = defineProps<{ node: NodeOfType<'dify'> }>();
const DEFAULT_DIFY_BASE_URL = 'https://api.dify.ai/v1';

if (!props.node.difyParams) {
	props.node.difyParams = {
		baseUrl: DEFAULT_DIFY_BASE_URL,
		apiKey: '',
		inputs: [],
		userId: '',
		timeoutSeconds: 60,
		outputKey: 'text',
		fileMappings: [],
	};
} else {
	props.node.difyParams.inputs ||= [];
	props.node.difyParams.fileMappings ||= [];
	props.node.difyParams.outputKey ||= 'text';
	if (!props.node.difyParams.baseUrl?.trim()) {
		props.node.difyParams.baseUrl = DEFAULT_DIFY_BASE_URL;
	}
}

const { inputParams, outputParams, previousOutputParams, addParam, removeParam, validate, updateValidationStatus } = useNodePanel(
	toRef(props, 'node')
);

function addDifyInput() {
	props.node.difyParams.inputs.push({
		key: '',
		value: '',
	});
}

function removeDifyInput(index: number) {
	props.node.difyParams.inputs.splice(index, 1);
}

function addFileMapping() {
	props.node.difyParams.fileMappings.push({
		key: '',
		value: '',
		type: 'document',
	});
}

function removeFileMapping(index: number) {
	props.node.difyParams.fileMappings.splice(index, 1);
}

watch(
	[
		inputParams,
		() => props.node.difyParams?.baseUrl,
		() => props.node.difyParams?.apiKey,
		() => props.node.difyParams?.userId,
		() => props.node.difyParams?.inputs,
		() => props.node.difyParams?.fileMappings,
	],
	() => updateValidationStatus(),
	{ deep: true }
);

onMounted(() => {
	nextTick(() => updateValidationStatus());
});

defineExpose({ validate });
</script>
