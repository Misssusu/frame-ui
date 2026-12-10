<template>
	<div class="panel-content">
		<!-- 开场白配置 -->
		<div class="panel-section">
			<div class="flex items-center justify-between panel-header">
				<span class="flex items-center gap-1">
					{{ $t('aiFlowMessages.enableGreeting') }}
					<el-tooltip :content="$t('aiFlowMessages.usersSeeThisWelcomeMessageAtTheStart')" placement="top">
						<el-icon class="cursor-help">
							<QuestionFilled />
						</el-icon>
					</el-tooltip>
				</span>
				<el-switch v-model="enablePrologue" />
			</div>

			<template v-if="enablePrologue">
				<div class="mb-2 flex items-center gap-1 text-sm text-gray-600 dark:text-gray-300">
					<span> {{ $t('aiFlowMessages.greetingText') }} </span>
					<el-tooltip :content="$t('aiFlowMessages.supportsMarkdownListItemsAppearAsQuickActionsInTheIntegrationWindow')" placement="top">
						<el-icon class="cursor-help">
							<QuestionFilled />
						</el-icon>
					</el-tooltip>
				</div>
				<el-input v-model="prologue" type="textarea" :rows="5" resize="vertical" :placeholder="DEFAULT_PROLOGUE" />
			</template>
		</div>

		<!-- 变量列表区域 -->
		<div class="panel-section">
			<div class="flex items-center justify-between panel-header">
				<span> {{ $t('aiFlowMessages.variableList') }} </span>
				<el-button type="primary" size="small" @click="addOutput">
					<el-icon>
						<Plus />
					</el-icon>
					{{ $t('aiFlowMessages.add') }}
				</el-button>
			</div>

			<div class="params-list">
				<div v-for="(param, index) in inputParams" :key="index" class="mb-2">
					<div class="param-item">
						<div class="flex items-center justify-between">
							<div>
								<div>
									<el-tag type="primary" size="small">
										{{ getInputTypeLabel(param.inputType) }}
									</el-tag>
									<el-text> ｜ </el-text>
									<el-tag :type="param.required ? 'danger' : 'info'" size="small">
										{{ param.required ? $t('aiFlowMessages.required') : $t('aiFlowMessages.optional') }}
									</el-tag>
									<el-text> ｜ </el-text>
									<el-text> {{ param.name }} ({{ param.type }}) </el-text>
								</div>
							</div>
							<div v-if="!param.disabled" class="flex gap-2">
								<el-button type="primary" size="small" @click="editParam(index)">
									<el-icon>
										<Edit />
									</el-icon>
								</el-button>
								<el-button size="small" @click="removeOutput(index)">
									<el-icon>
										<Delete />
									</el-icon>
								</el-button>
							</div>
						</div>
					</div>
				</div>
			</div>
		</div>

		<!-- 变量编辑对话框 -->
		<el-dialog
			v-model="editDialogVisible"
			:title="isEdit ? $t('aiFlowMessages.editVariable') : $t('aiFlowMessages.addVariable')"
			width="600px"
			destroy-on-close
		>
			<el-form ref="paramForm" :model="editingParam" :rules="rules" label-position="top">
				<el-form-item :label="$t('aiFlowMessages.displayName')" prop="name">
					<el-input v-model="editingParam.name" :placeholder="$t('aiFlowMessages.enterTheDisplayName')" />
				</el-form-item>

				<el-form-item :label="$t('aiFlowMessages.startVariableKeyLabel')" prop="type">
					<el-input v-model="editingParam.type" :placeholder="$t('aiFlowMessages.enterTheVariableName')" />
				</el-form-item>

				<el-form-item :label="$t('aiFlowMessages.inputType')" prop="inputType">
					<el-select v-model="editingParam.inputType" class="w-full" @change="handleEditInputTypeChange">
						<el-option v-for="item in inputTypeDict" :key="item.value" :label="item.label" :value="item.value" />
					</el-select>
				</el-form-item>

				<el-form-item :label="$t('aiFlowMessages.requiredField')" prop="required">
					<el-select v-model="editingParam.required" class="w-full">
						<el-option :value="false" :label="$t('aiFlowMessages.no')" />
						<el-option :value="true" :label="$t('aiFlowMessages.yes')" />
					</el-select>
				</el-form-item>

				<!-- 选项编辑表单 -->
				<template v-if="editingParam.inputType === 'select'">
					<el-divider content-position="left"> {{ $t('aiFlowMessages.optionSettings') }} </el-divider>
					<div class="options-list">
						<div v-for="(option, index) in editingParam.editingOptions" :key="index" class="mb-2">
							<el-row :gutter="12">
								<el-col :span="9">
									<el-form-item
										:prop="'editingOptions.' + index + '.label'"
										:rules="{ required: true, message: $t('aiFlowMessages.enterTheOptionName'), trigger: 'blur' }"
									>
										<el-input v-model="option.label" :placeholder="$t('aiFlowMessages.enterTheOptionName')" />
									</el-form-item>
								</el-col>
								<el-col :span="12">
									<el-form-item
										:prop="'editingOptions.' + index + '.value'"
										:rules="{ required: true, message: $t('aiFlowMessages.enterTheOptionValue'), trigger: 'blur' }"
									>
										<el-input v-model="option.value" :placeholder="$t('aiFlowMessages.enterTheOptionValue')" />
									</el-form-item>
								</el-col>
								<el-col :span="3">
									<el-button @click="removeOption(index)">
										<el-icon>
											<Delete />
										</el-icon>
									</el-button>
								</el-col>
							</el-row>
						</div>
						<el-button type="primary" @click="addOption">
							<el-icon>
								<Plus />
							</el-icon>
							{{ $t('aiFlowMessages.addOption') }}
						</el-button>
					</div>
				</template>
			</el-form>

			<template #footer>
				<div class="flex justify-end gap-2">
					<el-button @click="editDialogVisible = false"> {{ $t('aiFlowMessages.cancel') }} </el-button>
					<el-button type="primary" @click="handleSave"> {{ $t('aiFlowMessages.ok') }} </el-button>
				</div>
			</template>
		</el-dialog>
	</div>
</template>

<script setup lang="ts">
import { i18n } from '/@/i18n';
defineOptions({ name: 'StartPanel' });

import { Delete, Edit, Plus, QuestionFilled } from '@element-plus/icons-vue';
import { computed, nextTick, onMounted, reactive, ref, toRef, useTemplateRef, watch } from 'vue';
import type { FormInstance, FormRules } from 'element-plus';
import type { NodeOfType } from '../types/node';
import { useNodePanel } from './composables';
import { mapStartOutputParams } from '../utils/flowTemplates';

const DEFAULT_PROLOGUE = "Hi! I'm your assistant. What can I do for you?";

interface InputOption {
	label: string;
	value: string;
}

interface StartInputParam {
	name: string;
	type: string;
	value?: string;
	required: boolean;
	inputType: string;
	options: InputOption[];
	editingOptions?: InputOption[];
	disabled?: boolean;
}

interface EditingParam extends StartInputParam {
	editingOptions: InputOption[];
}

const props = defineProps<{ node: NodeOfType<'start'> }>();
const paramFormRef = useTemplateRef<FormInstance>('paramForm');

const { inputParams, outputParams, validate, updateValidationStatus } = useNodePanel(toRef(props, 'node'));

const enablePrologue = computed({
	get: () => Boolean(props.node?.enablePrologue),
	set: (value: boolean) => {
		props.node.enablePrologue = value;
	},
});

const prologue = computed({
	get: () => (typeof props.node?.prologue === 'string' ? props.node.prologue : ''),
	set: (value: string) => {
		props.node.prologue = value;
	},
});

const inputTypeDict = [
	{
		get label() {
			return i18n.global.t('aiFlowMessages.inputField');
		},
		value: 'input',
	},
	{
		get label() {
			return i18n.global.t('aiFlowMessages.selectField');
		},
		value: 'select',
	},
	{
		get label() {
			return i18n.global.t('aiFlowMessages.numberField');
		},
		value: 'number',
	},
	{
		get label() {
			return i18n.global.t('aiFlowMessages.textArea');
		},
		value: 'textarea',
	},
	{
		get label() {
			return i18n.global.t('aiFlowMessages.file');
		},
		value: 'file',
	},
	{
		get label() {
			return i18n.global.t('aiFlowMessages.imagePdf');
		},
		value: 'image',
	},
];

const editDialogVisible = ref(false);
const isEdit = ref(false);
const editingParamIndex = ref(-1);

function createEditingParam(): EditingParam {
	return {
		name: '',
		type: '',
		value: '',
		required: false,
		inputType: 'input',
		options: [],
		editingOptions: [],
	};
}

function normalizeInputParam(param: Partial<StartInputParam>): StartInputParam {
	return {
		name: param.name ?? '',
		type: param.type ?? '',
		value: param.value ?? '',
		required: Boolean(param.required),
		inputType: param.inputType ?? 'input',
		options: [...(param.options ?? [])],
		disabled: Boolean(param.disabled),
	};
}

const editingParam = reactive<EditingParam>(createEditingParam());

const rules: FormRules = {
	name: [
		{
			required: true,
			get message() {
				return i18n.global.t('aiFlowMessages.enterTheDisplayName');
			},
			trigger: 'blur',
		},
		{
			min: 2,
			max: 20,
			get message() {
				return i18n.global.t('aiFlowMessages.use2To20Characters');
			},
			trigger: 'blur',
		},
	],
	type: [
		{
			required: true,
			get message() {
				return i18n.global.t('aiFlowMessages.enterTheVariableName');
			},
			trigger: 'blur',
		},
		{
			pattern: /^[a-zA-Z][a-zA-Z0-9_]*$/,
			get message() {
				return i18n.global.t('aiFlowMessages.theVariableNameMustStartWithALetterAndContainOnlyLettersNumbersAndUnderscores');
			},
			trigger: 'blur',
		},
	],
	inputType: [
		{
			required: true,
			get message() {
				return i18n.global.t('aiFlowMessages.selectAnInputType');
			},
			trigger: 'change',
		},
	],
	required: [
		{
			required: true,
			get message() {
				return i18n.global.t('aiFlowMessages.selectWhetherTheFieldIsRequired');
			},
			trigger: 'change',
		},
	],
};

function assignEditingParam(param: EditingParam) {
	editingParam.name = param.name;
	editingParam.type = param.type;
	editingParam.value = param.value ?? '';
	editingParam.required = param.required;
	editingParam.inputType = param.inputType;
	editingParam.options = [...param.options];
	editingParam.editingOptions = [...param.editingOptions];
	editingParam.disabled = param.disabled;
}

function serializeEditingParam(): StartInputParam {
	return {
		name: editingParam.name,
		type: editingParam.type,
		value: editingParam.value,
		required: editingParam.required,
		inputType: editingParam.inputType,
		options: editingParam.inputType === 'select' ? [...editingParam.editingOptions] : [],
		disabled: editingParam.disabled,
	};
}

function syncOutputParams() {
	outputParams.value.splice(0, outputParams.value.length, ...mapStartOutputParams(inputParams.value));
}

function addOutput() {
	isEdit.value = false;
	editingParamIndex.value = -1;
	assignEditingParam(createEditingParam());
	editDialogVisible.value = true;
}

function editParam(index: number) {
	isEdit.value = true;
	editingParamIndex.value = index;
	const param = normalizeInputParam((inputParams.value as StartInputParam[])[index] || {});
	assignEditingParam({
		...param,
		editingOptions: [...(param.options || [])].map((option) => ({ ...option })),
	});
	editDialogVisible.value = true;
}

function handleEditInputTypeChange() {
	if (editingParam.inputType === 'select' && editingParam.editingOptions.length === 0) {
		editingParam.options = [];
	}
}

function removeOutput(index: number) {
	inputParams.value.splice(index, 1);
}

async function handleSave() {
	const valid = await paramFormRef.value?.validate().catch(() => false);
	if (!valid) {
		return;
	}

	const nextParam = serializeEditingParam();
	if (isEdit.value && editingParamIndex.value >= 0) {
		inputParams.value[editingParamIndex.value] = nextParam;
	} else {
		inputParams.value.push(nextParam);
	}

	editDialogVisible.value = false;
}

function addOption() {
	editingParam.editingOptions.push({
		label: '',
		value: '',
	});
}

function removeOption(index: number) {
	editingParam.editingOptions.splice(index, 1);
}

function getInputTypeLabel(type?: string) {
	return inputTypeDict.find((item) => item.value === type)?.label || i18n.global.t('aiFlowMessages.inputField');
}

watch(
	inputParams,
	(params) => {
		const normalizedParams = (params as StartInputParam[]).map((param) => normalizeInputParam(param));
		const changed = JSON.stringify(params) !== JSON.stringify(normalizedParams);
		if (changed) {
			inputParams.value.splice(0, inputParams.value.length, ...normalizedParams);
			return;
		}
		syncOutputParams();
		updateValidationStatus();
	},
	{ deep: true }
);

onMounted(() => {
	syncOutputParams();
	nextTick(() => updateValidationStatus());
});

defineExpose({ validate });
</script>
