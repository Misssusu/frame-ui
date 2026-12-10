<template>
	<div class="panel-content">
		<!-- 输入参数配置 -->
		<div class="panel-section mb-2">
			<div class="panel-header flex justify-between items-center">
				<span> {{ $t('aiFlowMessages.inputVariables') }} </span>
				<el-button type="primary" size="small" @click="addParam">
					<el-icon>
						<Plus />
					</el-icon>
					{{ $t('aiFlowMessages.add') }}
				</el-button>
			</div>

			<div class="params-list">
				<div v-for="(param, index) in inputParams" :key="index" class="mb-2">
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
		<div class="panel-section mb-2">
			<div class="panel-header">
				<span> {{ $t('aiFlowMessages.branchConditionCode') }} </span>
			</div>
			<div class="mb-2 text-xs leading-5 text-gray-500">
				{{ $t('aiFlowMessages.returnASingleBranchValueForExample') }} <code>return 1;</code>
				{{ $t('aiFlowMessages.orReturnAnArrayToRunMultipleBranchesInParallelForExample') }} <code>return [0, 1];</code>。
			</div>
			<code-editor v-model="node.switchParams.code" :variables="inputParams" :json="false" :readonly="false" theme="nord" height="250px" />
		</div>

		<!-- 分支列表配置 -->
		<div class="panel-section mb-2">
			<div class="panel-header flex justify-between items-center">
				<span> {{ $t('aiFlowMessages.branchList') }} </span>
				<el-button type="primary" size="small" @click="addCase">
					<el-icon>
						<Plus />
					</el-icon>
					{{ $t('aiFlowMessages.add') }}
				</el-button>
			</div>

			<div class="params-list">
				<div v-for="(item, index) in node.switchParams.cases" :key="index" class="mb-2">
					<div class="param-item">
						<el-row :gutter="12">
							<el-col :span="9">
								<el-input v-model="item.name" :placeholder="$t('aiFlowMessages.branchName')" />
							</el-col>
							<el-col :span="12">
								<el-input v-model="item.value" :placeholder="$t('aiFlowMessages.branchValue')" />
							</el-col>
							<el-col :span="3">
								<el-button @click="removeCase(index)">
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
defineOptions({ name: 'SwitchPanel' });

import { inject, nextTick, onMounted, toRef, watch } from 'vue';
import { Plus, Delete } from '@element-plus/icons-vue';
import CodeEditor from '/@/views/knowledge/aiFlow/components/CodeEditor.vue';
import type { NodeOfType } from '../types/node';
import { useNodePanel } from './composables';

const props = defineProps<{ node: NodeOfType<'switch'> }>();
const canvasParent = inject<any>('parent', null);

const { inputParams, outputParams, previousOutputParams, addParam, removeParam, validate, updateValidationStatus } = useNodePanel(
	toRef(props, 'node')
);

if (!props.node.switchParams) {
	props.node.switchParams = {
		code: '',
		cases: [],
	};
}

function addCase() {
	if (!props.node.switchParams.cases) {
		props.node.switchParams.cases = [];
	}
	props.node.switchParams.cases.push({
		name: `分支${props.node.switchParams.cases.length + 1}`,
		value: props.node.switchParams.cases.length,
	});

	nextTick(() => {
		canvasParent?.updateNodeConnections?.(props.node);
		updateValidationStatus();
	});
}

function removeCase(index: number) {
	props.node.switchParams.cases.splice(index, 1);

	nextTick(() => {
		canvasParent?.updateNodeConnections?.(props.node, index);
		updateValidationStatus();
	});
}

watch(
	() => props.node.switchParams?.cases,
	() => updateValidationStatus(),
	{ deep: true }
);

onMounted(() => {
	nextTick(() => updateValidationStatus());
});

defineExpose({ validate });
</script>

<style lang="scss" scoped>
/* 组件特定样式可以在这里添加 */
</style>
