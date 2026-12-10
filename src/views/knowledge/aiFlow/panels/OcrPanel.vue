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
								<el-input v-model="imageUrlParam.name" disabled />
							</el-col>
							<el-col :span="15">
								<el-select v-model="imageUrlParam.type" :placeholder="$t('aiFlowMessages.selectAnImageField')" class="w-full">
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

		<!-- OCR 配置部分 -->
		<div class="mb-2 panel-section">
			<div class="panel-header">
				<span> {{ $t('aiFlowMessages.ocrConfiguration') }} </span>
			</div>

			<el-form label-position="top">
				<div class="param-item mb-2">
					<div class="flex items-center">
						<span class="mr-2"> {{ $t('aiFlowMessages.ocrTemplate') }} </span>
						<el-select v-model="node.ocrParams.ocrId" :placeholder="$t('aiFlowMessages.selectAnOcrTemplate')" class="flex-1" @change="onOcrChange">
							<el-option v-for="ocr in ocrList" :key="ocr.id" :label="ocr.ocrTitle" :value="String(ocr.id)">
								<span style="float: left">{{ ocr.ocrTitle }}</span>
							</el-option>
						</el-select>
					</div>
				</div>
				<div class="param-item mb-2">
					<div class="flex items-center">
						<span class="mr-2"> {{ $t('aiFlowMessages.advancedParsing') }} </span>
						<el-radio-group v-model="node.ocrParams.higherAnalyze">
							<el-radio value="0"> {{ $t('aiFlowMessages.close') }} </el-radio>
							<el-radio value="1"> {{ $t('aiFlowMessages.enable') }} </el-radio>
						</el-radio-group>
					</div>
				</div>
				<div v-if="node.ocrParams.higherAnalyze === '1'" class="param-item mb-2">
					<div class="flex items-center">
						<span class="mr-2"> {{ $t('aiFlowMessages.chatModel') }} </span>
						<model-select v-model="node.ocrParams.chatModelName" class="flex-1" :placeholder="$t('aiFlowMessages.selectAChatModel')" />
					</div>
				</div>
				<div class="param-item mb-2">
					<div class="flex items-center">
						<span class="mr-2"> {{ $t('aiFlowMessages.visionModel') }} </span>
						<model-select
							v-model="node.ocrParams.visionModelName"
							:type="[AiModelType.Chat]"
							vision-only
							class="flex-1"
							:placeholder="$t('aiFlowMessages.selectAVisionModel')"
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
defineOptions({ name: 'OcrPanel' });

import { computed, nextTick, onMounted, ref, toRef, watch } from 'vue';
import { fetchList } from '/@/api/knowledge/ocr';
import { AiModelType } from '/@/utils/aiModel';
import ModelSelect from '../components/ModelSelect.vue';
import type { NodeOfType } from '../types/node';
import { useNodePanel } from './composables';

interface OcrField {
	name: string;
	type: string;
	description?: string;
}

interface OcrMarker {
	name?: string;
	type?: string;
	description?: string;
}

interface OcrItem {
	id: string | number;
	ocrTitle?: string;
	ocrMarked?: string | { markerList?: OcrMarker[] };
}

const props = defineProps<{ node: NodeOfType<'ocr'> }>();

if (!props.node.ocrParams) {
	props.node.ocrParams = {
		ocrId: '',
		ocrTitle: '',
		higherAnalyze: '0',
		chatModelName: '',
		visionModelName: '',
	};
}
if (!Array.isArray(props.node.ocrParams.ocrFields)) {
	props.node.ocrParams.ocrFields = [];
}

const { inputParams, outputParams, previousOutputParams, validate, updateValidationStatus } = useNodePanel(toRef(props, 'node'));

if (!inputParams.value.find((param) => param.name === 'imageUrl')) {
	inputParams.value.push({ name: 'imageUrl', type: '' });
}

const ocrList = ref<OcrItem[]>([]);
const selectedOcr = computed(() => ocrList.value.find((ocr) => String(ocr.id) === String(props.node.ocrParams?.ocrId || '')));
const selectedImageUrlParam = computed(() => inputParams.value.find((param) => param.name === 'imageUrl'));
const imageUrlParam = computed(() => selectedImageUrlParam.value || { name: 'imageUrl', type: '' });

function parseOcrFields(ocrMarked: OcrItem['ocrMarked']): OcrField[] {
	if (!ocrMarked) {
		return [];
	}
	try {
		const marked = typeof ocrMarked === 'string' ? JSON.parse(ocrMarked) : ocrMarked;
		const markerList = Array.isArray(marked?.markerList) ? marked.markerList : [];
		return markerList
			.filter((marker) => marker?.name?.trim())
			.map((marker) => ({
				name: marker.name!.trim(),
				type: marker.type || 'String',
				description: marker.description,
			}));
	} catch {
		return [];
	}
}

function syncOcrConfigFromSelected(clearWhenMissing = true) {
	if (selectedOcr.value) {
		props.node.ocrParams.ocrTitle = selectedOcr.value.ocrTitle || '';
		props.node.ocrParams.ocrFields = parseOcrFields(selectedOcr.value.ocrMarked);
		return;
	}
	if (clearWhenMissing) {
		props.node.ocrParams.ocrTitle = '';
		props.node.ocrParams.ocrFields = [];
	}
}

async function loadOcrList() {
	try {
		const { data } = await fetchList({ size: 100 });
		ocrList.value = data?.records || [];
	} catch {
		ocrList.value = [];
	}
}

function onOcrChange() {
	syncOcrConfigFromSelected();
	updateValidationStatus();
}

watch([inputParams, () => props.node.ocrParams?.ocrId], () => updateValidationStatus(), { deep: true });

onMounted(async () => {
	outputParams.value.splice(0, outputParams.value.length, {
		name: 'result',
		type: 'Object',
	});
	await loadOcrList();
	syncOcrConfigFromSelected(false);
	nextTick(() => updateValidationStatus());
});

defineExpose({ validate });
</script>
