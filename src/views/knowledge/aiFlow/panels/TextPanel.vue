<template>
	<div class="panel-content">
		<InputParamsEditor v-model="inputParams" :previous-output-params="previousOutputParams" @add="addParam" @remove="removeParam" />

		<!-- 文本内容编辑 -->
		<div class="mb-2 panel-section">
			<div class="flex items-center justify-between panel-header">
				<span> {{ $t('aiFlowMessages.textContent') }} </span>
				<VariableInsertButton :previous-output-params="previousOutputParams" @pick="insertVariable" />
			</div>
			<div class="text-editor">
				<code-editor
					ref="contentEditor"
					v-model="node.textParams.content"
					:variables="inputParams"
					:json="false"
					:readonly="false"
					theme="nord"
					height="180px"
				/>
			</div>
			<div class="text-tips">
				<el-alert
					:title="$t('aiFlowMessages.thisNodeReturnsTheFixedTextYouSetSuchAsAWorkflowMessageOrExplanation')"
					type="info"
					:closable="false"
					show-icon
				/>
			</div>
		</div>

		<!-- 输出变量配置 -->
		<div class="mb-2 panel-section">
			<div class="panel-header">
				<span> {{ $t('aiFlowMessages.outputVariables') }} </span>
			</div>
			<div class="params-list">
				<div v-for="(param, index) in outputParams" :key="index" class="mb-2">
					<div class="param-item readonly">
						<el-row :gutter="12">
							<el-col :span="9">
								<el-input v-model="param.name" :disabled="true" :placeholder="$t('aiFlowMessages.variableNameDescription')" />
							</el-col>
							<el-col :span="12">
								<el-input v-model="param.type" :disabled="true" :placeholder="$t('aiFlowMessages.variableTypeDescription')" />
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
import VariableInsertButton from '../components/VariableInsertButton.vue';
defineOptions({ name: 'TextPanel' });

import { nextTick, onMounted, toRef, useTemplateRef } from 'vue';
import type { NodeOfType } from '../types/node';
import { useNodePanel } from './composables';
import CodeEditor from '/@/views/knowledge/aiFlow/components/CodeEditor.vue';

const props = defineProps<{ node: NodeOfType<'text'> }>();

if (!props.node.textParams) {
	props.node.textParams = { content: '' };
}

const { inputParams, outputParams, previousOutputParams, addParam, removeParam, bindInputSource, validate, updateValidationStatus } = useNodePanel(
	toRef(props, 'node')
);
const contentEditor = useTemplateRef<InstanceType<typeof CodeEditor>>('contentEditor');

function insertVariable({ source, outputName }: { source: string; outputName: string }) {
	contentEditor.value?.insertText('${' + bindInputSource(source, outputName) + '}');
}

onMounted(() => {
	outputParams.value.splice(0, outputParams.value.length, {
		name: 'result',
		type: 'String',
	});
	nextTick(() => updateValidationStatus());
});

defineExpose({ validate });
</script>

<style scoped>
.text-editor {
	margin-bottom: 12px;
}

.text-tips {
	margin-top: 8px;
}

.param-item.readonly {
	opacity: 0.6;
}

.param-item.readonly .el-input {
	background-color: #f5f7fa;
}
</style>
