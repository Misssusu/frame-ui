<template>
	<div class="panel-content">
		<!-- 输入变量部分 -->
		<div class="mb-2 panel-section">
			<div class="flex items-center justify-between panel-header">
				<span> {{ $t('aiFlowMessages.variableInput') }} </span>
			</div>

			<div class="params-list">
				<div class="mb-2">
					<div class="param-item">
						<el-row :gutter="12">
							<el-col :span="9">
								<el-input v-model="fileUrlParam.name" disabled />
							</el-col>
							<el-col :span="15">
								<el-select v-model="fileUrlParam.type" :placeholder="$t('aiFlowMessages.selectTheFileUrlField')" class="w-full">
									<el-option-group v-for="item in previousOutputParams" :key="item.name" :label="item.name">
										<el-option v-for="param in item.list" :key="param.name" :label="param.name" :value="`${item.id}.${param.name}`" />
									</el-option-group>
								</el-select>
							</el-col>
						</el-row>
					</div>
				</div>
			</div>
		</div>

		<!-- 文档解析配置部分 -->
		<div class="mb-2 panel-section">
			<div class="panel-header">
				<span> {{ $t('aiFlowMessages.documentParsing') }} </span>
			</div>

			<el-form label-position="top">
				<div class="param-item mb-2">
					<div class="flex flex-col">
						<span class="mb-2 text-sm font-medium"> {{ $t('aiFlowMessages.parsingStrategy') }} </span>
						<el-radio-group v-model="node.documentParserParams.parseStrategy" class="flex flex-col items-start">
							<el-radio value="AUTO" class="mb-2">
								<span class="font-medium"> {{ $t('aiFlowMessages.automaticParsing') }} </span>
								<span class="ml-2 text-xs text-gray-500"> {{ $t('aiFlowMessages.useStandardParsingFirstUseAiIfStandardParsingFails') }} </span>
							</el-radio>
							<el-radio value="STANDARD" class="mb-2">
								<span class="font-medium"> {{ $t('aiFlowMessages.standardParsing') }} </span>
								<span class="ml-2 text-xs text-gray-500"> {{ $t('aiFlowMessages.useApachePoiAndPdfboxOnly') }} </span>
							</el-radio>
							<el-radio value="AI">
								<span class="font-medium"> {{ $t('aiFlowMessages.aiParsing') }} </span>
								<span class="ml-2 text-xs text-gray-500"> {{ $t('aiFlowMessages.useAnAiVisionModelPdfOnly') }} </span>
							</el-radio>
						</el-radio-group>
					</div>
				</div>
				<div class="param-item mb-2">
					<el-alert :title="$t('aiFlowMessages.supportedFileFormats')" type="info" :closable="false">
						<template #default>
							<div class="text-xs">
								<div class="mb-1">{{ $t('aiFlowMessages.wordDocumentsDocDocx') }}</div>
								<div class="mb-1">{{ $t('aiFlowMessages.excelSpreadsheetsXlsXlsx') }}</div>
								<div class="mb-1">• PowerPoint：.ppt, .pptx</div>
								<div>{{ $t('aiFlowMessages.pdfDocumentsPdf') }}</div>
							</div>
						</template>
					</el-alert>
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
								<el-input value="result" disabled />
							</el-col>
							<el-col :span="12">
								<el-input value="String" disabled />
							</el-col>
						</el-row>
					</div>
				</div>
			</div>
		</div>
	</div>
</template>

<script setup lang="ts">
defineOptions({ name: 'DocumentParserPanel' });

import { computed, nextTick, onMounted, toRef, watch } from 'vue';
import type { NodeOfType } from '../types/node';
import { useNodePanel } from './composables';

const props = defineProps<{ node: NodeOfType<'documentParser'> }>();

if (!props.node.documentParserParams) {
	props.node.documentParserParams = {
		parseStrategy: 'AUTO',
	};
}

const { inputParams, outputParams, previousOutputParams, validate, updateValidationStatus } = useNodePanel(toRef(props, 'node'));

if (!inputParams.value.find((param) => param.name === 'fileUrl')) {
	inputParams.value.push({ name: 'fileUrl', type: '' });
}

const selectedFileUrlParam = computed(() => inputParams.value.find((param) => param.name === 'fileUrl'));
const fileUrlParam = computed(() => selectedFileUrlParam.value || { name: 'fileUrl', type: '' });

watch(inputParams, () => updateValidationStatus(), { deep: true });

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
:deep(.el-radio) {
	height: auto;
	margin-right: 0;
	white-space: normal;
	line-height: 1.5;
}

:deep(.el-radio__label) {
	white-space: normal;
	line-height: 1.5;
}
</style>
