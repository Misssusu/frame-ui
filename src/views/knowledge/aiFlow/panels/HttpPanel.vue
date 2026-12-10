<template>
	<div class="panel-content">
		<!-- 输入变量部分 -->
		<InputParamsEditor v-model="inputParams" :previous-output-params="previousOutputParams" @add="addParam" @remove="removeParam" />

		<!-- 请求方法 -->
		<div class="mb-2 panel-section">
			<div class="panel-header">
				<span> {{ $t('aiFlowMessages.requestMethod') }} </span>
			</div>
			<div class="param-item">
				<el-row :gutter="12">
					<el-col :span="6">
						<el-select v-model="node.httpParams.method" class="w-full">
							<el-option value="GET" label="GET" />
							<el-option value="POST" label="POST" />
							<el-option value="PUT" label="PUT" />
							<el-option value="DELETE" label="DELETE" />
						</el-select>
					</el-col>
					<el-col :span="18">
						<code-editor v-model="node.httpParams.url" height="32px" :lineNumbers="false" mode="text/plain" :variables="inputParams" />
					</el-col>
				</el-row>
			</div>
		</div>

		<!-- 请求参数 -->
		<div class="mb-2 panel-section">
			<div class="flex items-center justify-between panel-header">
				<span> {{ $t('aiFlowMessages.requestParameters') }} </span>
				<el-button type="primary" size="small" @click="addHttpParam">
					<el-icon>
						<Plus />
					</el-icon>
					{{ $t('aiFlowMessages.add') }}
				</el-button>
			</div>

			<el-tabs v-model="activeTab">
				<el-tab-pane label="Params" name="params">
					<div class="params-list">
						<div v-for="(param, index) in node.httpParams.paramsParams" :key="index" class="mb-2">
							<div class="param-item">
								<el-row :gutter="12">
									<el-col :span="9">
										<el-input v-model="param.name" :placeholder="$t('aiFlowMessages.parameterName')" />
									</el-col>
									<el-col :span="12">
										<el-select v-model="param.type" :placeholder="$t('aiFlowMessages.variableValue')" class="w-full">
											<el-option v-for="input in inputParams" :key="input.name" :label="input.name" :value="input.name" />
										</el-select>
									</el-col>
									<el-col :span="3">
										<el-button @click="removeHttpParam(index)">
											<el-icon>
												<Delete />
											</el-icon>
										</el-button>
									</el-col>
								</el-row>
							</div>
						</div>
					</div>
				</el-tab-pane>

				<el-tab-pane label="Body" name="body" v-if="['POST', 'PUT'].includes(node.httpParams.method)">
					<el-radio-group v-model="node.httpParams.contentType" size="small" class="mb-2">
						<el-radio value="none"> {{ $t('aiFlowMessages.none') }} </el-radio>
						<el-radio value="application/x-www-form-urlencoded">Form Data</el-radio>
						<el-radio value="application/json">JSON</el-radio>
					</el-radio-group>

					<template v-if="node.httpParams.contentType === 'application/x-www-form-urlencoded'">
						<div class="params-list">
							<div v-for="(param, index) in node.httpParams.bodyParams" :key="index" class="mb-2">
								<div class="param-item">
									<el-row :gutter="12">
										<el-col :span="9">
											<el-input v-model="param.name" :placeholder="$t('aiFlowMessages.parameterName')" />
										</el-col>
										<el-col :span="12">
											<el-select v-model="param.type" :placeholder="$t('aiFlowMessages.variableValue')" class="w-full">
												<el-option v-for="input in inputParams" :key="input.name" :label="input.name" :value="input.name" />
											</el-select>
										</el-col>
										<el-col :span="3">
											<el-button @click="removeBody(index)">
												<el-icon>
													<Delete />
												</el-icon>
											</el-button>
										</el-col>
									</el-row>
								</div>
							</div>
						</div>
					</template>

					<template v-else-if="node.httpParams.contentType === 'application/json'">
						<el-row>
							<code-editor v-model="node.httpParams.jsonBody" theme="nord" :json="true" height="200px" :variables="inputParams" />
						</el-row>
					</template>
				</el-tab-pane>

				<el-tab-pane label="Headers" name="headers">
					<div class="params-list">
						<div v-for="(header, index) in node.httpParams.headerParams" :key="index" class="mb-2">
							<div class="param-item">
								<el-row :gutter="12">
									<el-col :span="9">
										<el-input v-model="header.name" :placeholder="$t('aiFlowMessages.headerName')" />
									</el-col>
									<el-col :span="12">
										<el-select v-model="header.type" :placeholder="$t('aiFlowMessages.variableValue')" class="w-full">
											<el-option v-for="input in inputParams" :key="input.name" :label="input.name" :value="input.name" />
										</el-select>
									</el-col>
									<el-col :span="3">
										<el-button @click="removeHeader(index)">
											<el-icon>
												<Delete />
											</el-icon>
										</el-button>
									</el-col>
								</el-row>
							</div>
						</div>
					</div>
				</el-tab-pane>
			</el-tabs>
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
defineOptions({ name: 'HttpPanel' });

import { ref, toRef, onMounted, nextTick } from 'vue';
import { watchImmediate } from '@vueuse/core';
import { Plus, Delete } from '@element-plus/icons-vue';
import CodeEditor from '../components/CodeEditor.vue';
import type { NodeOfType } from '../types/node';
import { useNodePanel } from './composables';

const props = defineProps<{ node: NodeOfType<'http'> }>();
const { inputParams, outputParams, previousOutputParams, addParam, removeParam, validate, updateValidationStatus } = useNodePanel(
	toRef(props, 'node')
);

const activeTab = ref('params');

watchImmediate(
	() => props.node.httpParams?.contentType,
	(val) => {
		if (val === 'application/json' && !props.node.httpParams.jsonBody) {
			props.node.httpParams.jsonBody = '{}';
		}
	}
);

function addHttpParam() {
	if (activeTab.value === 'params') {
		props.node.httpParams.paramsParams.push({});
	} else if (activeTab.value === 'headers') {
		props.node.httpParams.headerParams.push({});
	} else {
		props.node.httpParams.bodyParams.push({});
	}
}

function removeHttpParam(index: number) {
	if (activeTab.value === 'params') {
		props.node.httpParams.paramsParams.splice(index, 1);
	} else if (activeTab.value === 'headers') {
		props.node.httpParams.headerParams.splice(index, 1);
	} else {
		props.node.httpParams.bodyParams.splice(index, 1);
	}
}

function removeHeader(index: number) {
	props.node.httpParams.headerParams.splice(index, 1);
}

function removeBody(index: number) {
	props.node.httpParams.bodyParams.splice(index, 1);
}

onMounted(() => {
	nextTick(() => updateValidationStatus());
});

defineExpose({ validate });
</script>
