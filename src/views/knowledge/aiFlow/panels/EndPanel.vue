<template>
	<div class="panel-content">
		<div class="panel-section">
			<div class="panel-header flex justify-between items-center">
				<span> {{ $t('aiFlowMessages.outputVariablesTemplateReferencesAndBlockingResultFields') }} </span>
				<el-button v-if="parent.isFlow" type="primary" size="small" @click="addParam">
					<el-icon>
						<Plus />
					</el-icon>
					{{ $t('aiFlowMessages.addOutput') }}
				</el-button>
			</div>

			<p class="mb-2">
				<el-text size="small" type="info">{{ $t('aiFlowMessages.templateInputsHint') }}</el-text>
			</p>
			<!-- 输出变量列表 -->
			<div class="params-list">
				<div v-for="(param, index) in inputParams" :key="index" class="mb-2">
					<div class="param-item">
						<el-row :gutter="12">
							<el-col :span="9">
								<el-input
									v-model="param.name"
									:disabled="!parent.isFlow"
									:readonly="templateInputState.names.includes(param.name || '')"
									:placeholder="$t('aiFlowMessages.variableNameCannotBeContent')"
								/>
							</el-col>
							<el-col :span="12">
								<el-select
									v-model="param.type"
									:aria-invalid="!!inputSourceErrors[param.name || '']"
									:aria-required="templateInputState.names.includes(param.name || '')"
									:placeholder="$t('aiFlowMessages.variableValue')"
									class="w-full"
								>
									<el-option-group v-for="item in previousOutputParams" :key="item.name" :label="item.name">
										<el-option v-for="param in item.list" :key="param.name" :label="param.name" :value="`${item.id}.${param.name}`" />
									</el-option-group>
								</el-select>
							</el-col>
							<el-col :span="3">
								<el-button
									v-if="parent.isFlow && index > 0"
									:disabled="templateInputState.names.includes(param.name || '')"
									@click="removeParam(index)"
								>
									<el-icon>
										<Delete />
									</el-icon>
								</el-button>
							</el-col>
						</el-row>
						<p v-if="inputSourceErrors[param.name || '']" role="alert">
							<el-text type="danger" size="small">{{ inputSourceErrors[param.name || ''] }}</el-text>
						</p>
						<el-text v-if="templateInputState.unusedNames.includes(param.name || '')" size="small" type="info">{{
							$t('aiFlowMessages.templateInputUnused')
						}}</el-text>
					</div>
				</div>
			</div>
		</div>

		<div class="panel-section">
			<div class="flex items-center justify-between panel-header">
				<span> {{ $t('aiFlowMessages.outputTemplateRequired') }} </span>
				<VariableInsertButton v-if="parent.isFlow" :previous-output-params="previousOutputParams" @pick="insertVariable" />
			</div>
			<code-editor
				ref="templateEditor"
				v-model="template"
				:variables="inputParams"
				:json="false"
				:readonly="!parent.isFlow"
				theme="nord"
				height="180px"
			/>
			<div class="mt-2 text-xs">
				<el-tag v-for="(ref, index) in refsWithMode" :key="index" :type="ref.streaming ? 'success' : 'info'" size="small" class="mr-1 mb-1">
					{{ '${' + ref.variableName + (ref.propertyPath ? (ref.propertyPath.startsWith('[') ? '' : '.') + ref.propertyPath : '') + '}'
					}}{{ ref.nodeId && ref.field ? ' -> ' + ref.nodeId + '.' + ref.field : '' }} ·
					{{ ref.streaming ? $t('aiFlowMessages.streamingDescription') : $t('aiFlowMessages.finalValue') }}
				</el-tag>
			</div>
		</div>
	</div>
</template>

<script setup lang="ts">
defineOptions({ name: 'EndPanel' });

import { Plus, Delete } from '@element-plus/icons-vue';
import { computed, nextTick, toRef, useTemplateRef } from 'vue';
import VariableInsertButton from '../components/VariableInsertButton.vue';
import type { NodeOfType } from '../types/node';
import { useNodePanel } from './composables';
import { useEndTemplate } from './composables/useEndTemplate';
import CodeEditor from '../components/CodeEditor.vue';

const props = defineProps<{ node: NodeOfType<'end'> }>();
const {
	parent,
	templateInputState,
	inputSourceErrors,
	inputParams,
	previousOutputParams,
	addParam,
	removeParam,
	bindInputSource,
	validate,
	updateValidationStatus,
} = useNodePanel(toRef(props, 'node'));
const templateEditor = useTemplateRef<InstanceType<typeof CodeEditor>>('templateEditor');

function insertVariable({ source, outputName }: { source: string; outputName: string }) {
	templateEditor.value?.insertText('${' + bindInputSource(source, outputName) + '}');
}

if (!props.node.endParams) {
	props.node.endParams = { template: '${result}' };
} else if (!props.node.endParams.template) {
	props.node.endParams.template = '${result}';
}

const template = computed({
	get: () => props.node?.endParams?.template ?? '',
	set: (value: string) => {
		if (!props.node.endParams) {
			props.node.endParams = { template: '' };
		}
		props.node.endParams.template = value;
	},
});
const allNodes = computed(() => parent.value?.nodes || []);
const { refsWithMode } = useEndTemplate(toRef(props, 'node'), allNodes);

nextTick(() => updateValidationStatus());

defineExpose({ validate });
</script>
