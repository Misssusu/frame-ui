<template>
	<div class="panel-content">
		<!-- 输入变量部分 -->
		<InputParamsEditor v-model="inputParams" :previous-output-params="previousOutputParams" @add="addParam" @remove="removeParam" />

		<!-- Coze 服务配置 -->
		<div class="mb-2 panel-section">
			<div class="panel-header">
				<span> {{ $t('aiFlowMessages.cozeServiceConfiguration') }} </span>
			</div>
			<div class="param-item">
				<el-form label-width="100px" label-position="left">
					<el-form-item :label="$t('aiFlowMessages.serviceUrl')">
						<el-select v-model="node.cozeParams.baseUrl" :placeholder="$t('aiFlowMessages.selectAServiceRegion')">
							<el-option :label="$t('aiFlowMessages.chinaApiCozeCn')" value="https://api.coze.cn" />
							<el-option :label="$t('aiFlowMessages.internationalApiCozeCom')" value="https://api.coze.com" />
						</el-select>
					</el-form-item>
					<el-form-item label="API Key">
						<el-input v-model="node.cozeParams.apiKey" placeholder="pat_xxxxxx" type="password" show-password />
					</el-form-item>
					<el-form-item label="Bot ID">
						<el-input v-model="node.cozeParams.botId" placeholder="Bot ID" />
					</el-form-item>
					<el-form-item :label="$t('aiFlowMessages.userId')">
						<el-select v-model="node.cozeParams.userId" :placeholder="$t('aiFlowMessages.selectAUserIdVariableOptional')" class="w-full" clearable>
							<el-option v-for="param in inputParams" :key="param.name" :label="param.name" :value="`\${${param.name}}`" />
						</el-select>
					</el-form-item>
					<el-form-item :label="$t('aiFlowMessages.timeout')">
						<el-input-number v-model="node.cozeParams.timeoutSeconds" :min="10" :max="300" :step="10" />
					</el-form-item>
					<el-form-item :label="$t('aiFlowMessages.outputField')">
						<el-input v-model="node.cozeParams.outputKey" placeholder="content" />
						<div class="mt-1 text-xs text-gray-400">{{ $t('aiFlowMessages.fieldToExtractFromTheCozeResponseDefaultContent') }}</div>
					</el-form-item>
				</el-form>
			</div>
		</div>

		<!-- Bot 输入参数配置 -->
		<div class="mb-2 panel-section">
			<div class="flex items-center justify-between panel-header">
				<span> {{ $t('aiFlowMessages.chatInputParameters') }} </span>
				<el-button type="primary" size="small" @click="addCozeInput">
					<el-icon>
						<Plus />
					</el-icon>
					{{ $t('aiFlowMessages.add') }}
				</el-button>
			</div>

			<div class="mb-2 text-sm text-gray-500">{{ $t('aiFlowMessages.mapVariablesToBotMessages') }}</div>
			<div class="params-list">
				<div v-for="(input, index) in node.cozeParams.inputs" :key="index" class="mb-2">
					<div class="param-item">
						<el-row :gutter="12">
							<el-col :span="9">
								<el-input v-model="input.key" :placeholder="$t('aiFlowMessages.paramName')" />
							</el-col>
							<el-col :span="12">
								<el-select v-model="input.value" :placeholder="$t('aiFlowMessages.variableValue')" class="w-full">
									<el-option v-for="param in inputParams" :key="param.name" :label="param.name" :value="`\${${param.name}}`" />
								</el-select>
							</el-col>
							<el-col :span="3">
								<el-button @click="removeCozeInput(index)">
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
defineOptions({ name: 'CozePanel' });

import { nextTick, onMounted, toRef, watch } from 'vue';
import { Plus, Delete } from '@element-plus/icons-vue';
import type { NodeOfType } from '../types/node';
import { useNodePanel } from './composables';

const props = defineProps<{ node: NodeOfType<'coze'> }>();

if (!props.node.cozeParams) {
	props.node.cozeParams = {
		baseUrl: 'https://api.coze.cn',
		apiKey: '',
		botId: '',
		userId: '',
		conversationId: '',
		timeoutSeconds: 60,
		inputs: [],
		outputKey: 'content',
	};
} else {
	props.node.cozeParams.inputs ||= [];
	props.node.cozeParams.outputKey ||= 'content';
	if (!props.node.cozeParams.baseUrl) {
		props.node.cozeParams.baseUrl = 'https://api.coze.cn';
	}
}

const { inputParams, outputParams, previousOutputParams, addParam, removeParam, validate, updateValidationStatus } = useNodePanel(
	toRef(props, 'node')
);

function addCozeInput() {
	props.node.cozeParams.inputs.push({
		key: props.node.cozeParams.inputs.length === 0 ? 'content' : '',
		value: '',
	});
}

function removeCozeInput(index: number) {
	props.node.cozeParams.inputs.splice(index, 1);
}

watch(
	[
		inputParams,
		() => props.node.cozeParams?.baseUrl,
		() => props.node.cozeParams?.apiKey,
		() => props.node.cozeParams?.botId,
		() => props.node.cozeParams?.userId,
		() => props.node.cozeParams?.inputs,
	],
	() => updateValidationStatus(),
	{ deep: true }
);

onMounted(() => {
	nextTick(() => updateValidationStatus());
});

defineExpose({ validate });
</script>
