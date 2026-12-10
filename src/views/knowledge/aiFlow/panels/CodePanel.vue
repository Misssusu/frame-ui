<template>
	<div class="panel-content">
		<!-- 输入参数配置 -->
		<div class="mb-2 panel-section">
			<div class="flex items-center justify-between panel-header">
				<span> {{ $t('aiFlowMessages.inputVariables') }} </span>
				<el-button type="primary" size="small" @click="addParam">
					<el-icon>
						<Plus />
					</el-icon>
					{{ $t('aiFlowMessages.add') }}
				</el-button>
			</div>

			<div class="params-list">
				<div v-for="(param, index) in inputParams" :key="index" class="mb-4">
					<div class="param-item">
						<el-row :gutter="12">
							<el-col :span="9">
								<el-input v-model="param.name" :placeholder="$t('aiFlowMessages.variableNameDescription')" />
							</el-col>
							<el-col :span="12">
								<el-select v-model="param.type" :placeholder="$t('aiFlowMessages.variableValue')" class="w-full">
									<el-option-group v-for="item in previousOutputParams" :key="item.name" :label="item.name">
										<el-option v-for="param in item.list" :key="param.name" :label="param.name" :value="`${item.id}.${param.name}`" />
									</el-option-group>
								</el-select>
							</el-col>
							<el-col :span="3">
								<el-button @click="removeParam(index)">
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

		<!-- 代码编辑区域 -->
		<div class="mb-2 panel-section">
			<div class="panel-header">
				<span> {{ $t('aiFlowMessages.editCode') }} </span>
			</div>
			<code-editor v-model="node.codeParams.code" :variables="inputParams" :json="false" :readonly="false" theme="nord" height="250px" />
		</div>

		<!-- 输出参数配置 -->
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
defineOptions({ name: 'CodePanel' });

import { Plus, Delete } from '@element-plus/icons-vue';
import { nextTick, onMounted, toRef } from 'vue';
import CodeEditor from '/@/views/knowledge/aiFlow/components/CodeEditor.vue';
import type { NodeOfType } from '../types/node';
import { useNodePanel } from './composables';

const props = defineProps<{ node: NodeOfType<'code'> }>();

if (!props.node.codeParams) {
	props.node.codeParams = {
		code: 'function main(args){\n  return ""\n}',
	};
}

const { inputParams, outputParams, previousOutputParams, addParam, removeParam, validate, updateValidationStatus } = useNodePanel(
	toRef(props, 'node')
);

onMounted(() => {
	nextTick(() => updateValidationStatus());
});

defineExpose({ validate });
</script>
