<template>
	<div class="panel-content">
		<!-- 输入参数配置 -->
		<div class="mb-2 panel-section">
			<div class="flex justify-between items-center panel-header">
				<span> {{ $t('aiFlowMessages.inputVariables') }} </span>
			</div>

			<div class="params-list">
				<div class="mb-2">
					<div class="param-item">
						<el-row :gutter="12">
							<el-col :span="9">
								<el-input v-model="inputParam.name" disabled />
							</el-col>
							<el-col :span="15">
								<el-select v-model="inputParam.type" :placeholder="$t('aiFlowMessages.selectAnInputSource')" class="w-full">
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

		<!-- 分类列表配置 -->
		<div class="mb-4 panel-section">
			<div class="flex justify-between items-center panel-header">
				<span> {{ $t('aiFlowMessages.questionClassification') }} </span>
				<el-button type="primary" size="small" @click="addClass">
					<el-icon>
						<Plus />
					</el-icon>
					{{ $t('aiFlowMessages.add') }}
				</el-button>
			</div>

			<div class="params-list">
				<div v-for="(item, index) in node.questionParams?.categories" :key="index" class="mb-2">
					<div class="param-item">
						<el-row :gutter="12">
							<el-col :span="9">
								<el-input v-model="item.name" :placeholder="$t('aiFlowMessages.categoryName')" disabled>
									<template #prepend> {{ $t('aiFlowMessages.category') }} </template>
								</el-input>
							</el-col>
							<el-col :span="12">
								<el-input v-model="item.value" :placeholder="$t('aiFlowMessages.enterTheTopic')" />
							</el-col>
							<el-col :span="3">
								<el-button @click="removeClass(index)">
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

		<!-- 模型参数配置 -->
		<div class="mb-4 panel-section">
			<div class="panel-header">
				<span> {{ $t('aiFlowMessages.modelConfiguration') }} </span>
			</div>

			<el-form label-position="top">
				<div class="param-item mb-2">
					<div class="flex items-center">
						<span class="mr-2"> {{ $t('aiFlowMessages.routingModel') }} </span>
						<model-select v-model="modelConfig.model" :type="[AiModelType.Chat]" class="flex-1" />
					</div>
				</div>
				<!-- 高级参数默认折叠；展开前不渲染数字框，避免打开面板就改写已保存的取值 -->
				<el-collapse v-model="advancedOpen">
					<el-collapse-item :title="$t('aiFlowMessages.advancedParameters')" name="advanced">
						<div v-if="advancedOpen.includes('advanced')" class="param-item mb-2">
							<el-row :gutter="12">
								<el-col :span="8">
									<el-form-item :label="$t('aiFlowMessages.maximumTokens')">
										<el-input-number v-model="modelConfig.max_tokens" :min="1" class="w-full" />
									</el-form-item>
								</el-col>
								<el-col :span="8">
									<el-form-item label="Temperature">
										<el-input-number v-model="modelConfig.temperature" :min="0" :max="2" :step="0.1" class="w-full" />
									</el-form-item>
								</el-col>
								<el-col :span="8">
									<el-form-item label="Top P">
										<el-input-number v-model="modelConfig.top_p" :min="0" :max="1" :step="0.1" class="w-full" />
									</el-form-item>
								</el-col>
							</el-row>
						</div>
					</el-collapse-item>
				</el-collapse>
			</el-form>
		</div>

		<!-- 输出变量展示 -->
		<div class="panel-section">
			<div class="panel-header">
				<span> {{ $t('aiFlowMessages.outputVariables') }} </span>
			</div>

			<div class="params-list">
				<div v-for="(output, index) in outputParams" :key="index" class="mb-4">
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
defineOptions({ name: 'QuestionPanel' });

import { computed, inject, nextTick, onMounted, reactive, ref, toRef, watch } from 'vue';
import { Plus, Delete } from '@element-plus/icons-vue';
import { AiModelType } from '/@/utils/aiModel';
import ModelSelect from '../components/ModelSelect.vue';
import type { NodeOfType } from '../types/node';
import { useNodePanel } from './composables';

const props = defineProps<{ node: NodeOfType<'question'> }>();
const canvasParent = inject<any>('parent', null);

if (!props.node.questionParams) {
	props.node.questionParams = {
		modelConfig: {
			model: '',
			max_tokens: 50,
			temperature: 0.7,
			top_p: 1,
		},
		categories: [],
	};
} else {
	props.node.questionParams.modelConfig ??= {
		model: '',
		max_tokens: 50,
		temperature: 0.7,
		top_p: 1,
	};
	props.node.questionParams.categories ??= [];
}

const { inputParams, outputParams, previousOutputParams, validate, updateValidationStatus } = useNodePanel(toRef(props, 'node'));

if (!inputParams.value.find((param) => param.name === 'question')) {
	inputParams.value.push({ name: 'question', type: '' });
}

const modelConfig = reactive({
	model: '',
	max_tokens: 50,
	temperature: 0.7,
	top_p: 1,
	...props.node.questionParams.modelConfig,
});

props.node.questionParams.modelConfig = modelConfig;

const advancedOpen = ref<string[]>([]);

const selectedQuestionParam = computed(() => inputParams.value.find((param) => param.name === 'question'));
const inputParam = computed(() => selectedQuestionParam.value || { name: 'question', type: '' });

function addClass() {
	props.node.questionParams.categories.push({
		name: `${props.node.questionParams.categories.length + 1}`,
		value: '',
	});

	nextTick(() => {
		canvasParent?.updateNodeConnections?.(props.node);
		updateValidationStatus();
	});
}

function removeClass(index: number) {
	props.node.questionParams.categories.splice(index, 1);

	nextTick(() => {
		canvasParent?.updateNodeConnections?.(props.node, index);
		updateValidationStatus();
	});
}

watch(inputParams, () => updateValidationStatus(), { deep: true });

watch(
	modelConfig,
	() => {
		props.node.questionParams.modelConfig = modelConfig;
		updateValidationStatus();
	},
	{ deep: true }
);

watch(
	() => props.node.questionParams.categories,
	() => updateValidationStatus(),
	{ deep: true }
);

onMounted(() => {
	nextTick(() => updateValidationStatus());
});

defineExpose({ validate });
</script>
