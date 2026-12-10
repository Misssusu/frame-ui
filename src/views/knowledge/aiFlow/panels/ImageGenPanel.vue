<template>
	<div class="panel-content">
		<InputParamsEditor
			v-model="inputParams"
			:fixed-names="['prompt', 'image']"
			:source-placeholders="{ prompt: $t('aiFlowMessages.selectThePromptSource'), image: $t('aiFlowMessages.optionalForImageToImageGeneration') }"
			:previous-output-params="previousOutputParams"
			@add="addParam"
			@remove="removeParam"
		/>

		<!-- 图片生成配置部分 -->
		<div class="mb-2 panel-section">
			<div class="panel-header">
				<span> {{ $t('aiFlowMessages.generationSettings') }} </span>
			</div>

			<el-form label-position="top">
				<div class="mb-2 param-item">
					<div class="flex items-center">
						<span class="mr-2"> {{ $t('aiFlowMessages.model') }} </span>
						<model-select
							v-model="node.imageGenParams.model"
							:type="[AiModelType.Image]"
							class="flex-1"
							:placeholder="$t('aiFlowMessages.selectAnImageGenerationModel')"
						/>
					</div>
				</div>
				<div class="mb-2 param-item">
					<div class="flex flex-col w-full">
						<span class="mb-2"> {{ $t('aiFlowMessages.positivePrompt') }} </span>
						<code-editor v-model="node.imageGenParams.prompt" :variables="inputParams" :json="false" :readonly="false" theme="nord" height="80px" />
					</div>
				</div>
				<div class="mb-2 param-item">
					<div class="flex flex-col w-full">
						<span class="mb-2"> {{ $t('aiFlowMessages.negativePrompt') }} </span>
						<code-editor
							v-model="node.imageGenParams.negativePrompt"
							:variables="inputParams"
							:json="false"
							:readonly="false"
							theme="nord"
							height="60px"
						/>
					</div>
				</div>
			</el-form>
		</div>

		<!-- 输出变量部分 -->
		<div class="panel-section">
			<div class="flex items-center justify-between panel-header">
				<span> {{ $t('aiFlowMessages.outputVariables') }} </span>
			</div>

			<div class="params-list">
				<div class="mb-2">
					<div class="param-item">
						<el-row :gutter="12">
							<el-col :span="12">
								<el-input value="imageUrl" disabled />
							</el-col>
							<el-col :span="12">
								<el-input value="String" disabled />
							</el-col>
						</el-row>
					</div>
				</div>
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
import InputParamsEditor from './components/InputParamsEditor.vue';
defineOptions({ name: 'ImageGenPanel' });

import { nextTick, onMounted, toRef } from 'vue';
import { AiModelType } from '/@/utils/aiModel';
import ModelSelect from '../components/ModelSelect.vue';
import CodeEditor from '/@/views/knowledge/aiFlow/components/CodeEditor.vue';
import type { NodeOfType } from '../types/node';
import { useNodePanel } from './composables';

const props = defineProps<{ node: NodeOfType<'imageGen'> }>();

if (!props.node.imageGenParams) {
	props.node.imageGenParams = {
		prompt: '',
		negativePrompt: '',
		model: '',
	};
}

const { addParam, removeParam, inputParams, outputParams, previousOutputParams, validate, updateValidationStatus } = useNodePanel(
	toRef(props, 'node')
);

if (!inputParams.value.find((param) => param.name === 'prompt')) {
	inputParams.value.push({ name: 'prompt', type: '' });
}

if (!inputParams.value.find((param) => param.name === 'image')) {
	inputParams.value.push({ name: 'image', type: '' });
}

onMounted(() => {
	outputParams.value.splice(0, outputParams.value.length, { name: 'imageUrl', type: 'String' }, { name: 'result', type: 'String' });
	nextTick(() => updateValidationStatus());
});

defineExpose({ validate });
</script>
