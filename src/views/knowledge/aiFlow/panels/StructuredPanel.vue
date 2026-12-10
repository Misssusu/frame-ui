<template>
	<div class="panel-content">
		<!-- 变量输入部分 -->
		<InputParamsEditor v-model="inputParams" :previous-output-params="previousOutputParams" @add="addParam" @remove="removeParam" />

		<!-- 对话消息部分 -->
		<div class="mb-2 panel-section">
			<div class="flex justify-between items-center panel-header">
				<span> {{ $t('aiFlowMessages.chatMessages') }} </span>
				<el-button type="primary" size="small" @click="addMessage">
					<el-icon>
						<Plus />
					</el-icon>
					{{ $t('aiFlowMessages.add') }}
				</el-button>
			</div>
			<div class="param-item">
				<el-draggable v-model="messages" :animation="200" item-key="index" handle=".drag-handle" class="w-full">
					<template #item="{ element: message, index }">
						<div class="mb-2">
							<div style="display: flex; align-items: center; margin-bottom: 5px">
								<el-icon class="cursor-move drag-handle">
									<Rank />
								</el-icon>
								<el-select v-model="message.role" class="w-full mr-4">
									<el-option v-for="option in roleOptions" :key="option.value" :label="option.label" :value="option.value" />
								</el-select>
								<el-button v-if="index !== 0" @click="removeMessage(index)">
									<el-icon>
										<Delete />
									</el-icon>
								</el-button>
							</div>
							<code-editor v-model="message.content" :variables="inputParams" :json="false" :readonly="false" theme="nord" height="80px" />
						</div>
					</template>
				</el-draggable>
			</div>
		</div>

		<!-- 模型参数配置 -->
		<div class="mb-2 panel-section">
			<div class="panel-header">
				<span> {{ $t('aiFlowMessages.modelConfiguration') }} </span>
			</div>

			<el-form label-position="top">
				<div class="param-item mb-2">
					<div class="flex items-center">
						<span class="mr-2"> {{ $t('aiFlowMessages.multimodalLabel') }} </span>
						<el-radio-group v-model="modelConfig.isVision" @change="onVisionChange">
							<el-radio value="0"> {{ $t('aiFlowMessages.no') }} </el-radio>
							<el-radio value="1"> {{ $t('aiFlowMessages.yes') }} </el-radio>
						</el-radio-group>
					</div>
				</div>
				<div class="param-item mb-2">
					<div class="flex items-center">
						<span class="mr-2"> {{ $t('aiFlowMessages.languageModel') }} </span>
						<model-select
							v-model="modelConfig.model"
							:key="modelSelectKey"
							:type="modelConfig.isVision === '1' ? [AiModelType.Chat] : undefined"
							:vision-only="modelConfig.isVision === '1'"
							class="flex-1"
						/>
					</div>
				</div>
			</el-form>
		</div>

		<!-- 输出字段定义部分（新增） -->
		<div class="mb-2 panel-section">
			<div class="flex justify-between items-center panel-header">
				<span> {{ $t('aiFlowMessages.outputFieldDefinitions') }} </span>
				<el-button type="primary" size="small" @click="addJsonField">
					<el-icon>
						<Plus />
					</el-icon>
					{{ $t('aiFlowMessages.addField') }}
				</el-button>
			</div>

			<div class="params-list">
				<div v-for="(field, index) in jsonFields" :key="index" class="mb-2">
					<div class="param-item">
						<el-row :gutter="12">
							<el-col :span="7">
								<el-input v-model="field.name" :placeholder="$t('aiFlowMessages.fieldNameForExampleName')" />
							</el-col>
							<el-col :span="6">
								<el-select v-model="field.type" :placeholder="$t('aiFlowMessages.type')" class="w-full">
									<el-option label="String" value="String" />
									<el-option label="Number" value="Number" />
									<el-option label="Boolean" value="Boolean" />
									<el-option label="Object" value="Object" />
									<el-option label="Array" value="Array" />
								</el-select>
							</el-col>
							<el-col :span="8">
								<el-input v-model="field.description" :placeholder="$t('aiFlowMessages.descriptionOptional')" />
							</el-col>
							<el-col :span="3">
								<el-button @click="removeJsonField(index)">
									<el-icon>
										<Delete />
									</el-icon>
								</el-button>
							</el-col>
						</el-row>
					</div>
				</div>
			</div>

			<!-- JSON Schema 预览 -->
			<div v-if="jsonFields.length > 0" class="json-schema-preview">
				<div class="preview-header">
					<el-icon><Document /></el-icon>
					<span> {{ $t('aiFlowMessages.jsonSchemaPreview') }} </span>
				</div>
				<el-scrollbar max-height="200px">
					<pre class="schema-code">{{ generatedSchema }}</pre>
				</el-scrollbar>
			</div>
		</div>

		<!-- 输出变量部分 -->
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
import { i18n } from '/@/i18n';
defineOptions({ name: 'StructuredPanel' });

import { Delete, Document, Plus, Rank } from '@element-plus/icons-vue';
import { computed, nextTick, onMounted, reactive, ref, toRef, watch } from 'vue';
import { AiModelType } from '/@/utils/aiModel';
import ElDraggable from 'vuedraggable';
import CodeEditor from '../components/CodeEditor.vue';
import ModelSelect from '../components/ModelSelect.vue';
import type { NodeOfType } from '../types/node';
import { useNodePanel } from './composables';

interface MessageItem {
	role: string;
	content: string;
}

interface ModelConfig {
	model: string;
	isVision: string;
	max_tokens: number;
	temperature: number;
	top_p: number;
	frequency_penalty: number;
	presence_penalty: number;
	stream: boolean;
}

interface JsonField {
	name: string;
	type: string;
	description?: string;
}

const props = defineProps<{ node: NodeOfType<'structured'> }>();

if (!props.node.structuredParams) {
	props.node.structuredParams = {};
}

const { inputParams, outputParams, previousOutputParams, addParam, removeParam, validate, updateValidationStatus } = useNodePanel(
	toRef(props, 'node')
);

const messages = ref<MessageItem[]>(
	(
		props.node.structuredParams.messages || [
			{
				role: 'user',
				content: '${arg1}',
			},
		]
	).map((message: MessageItem) => ({
		role: message.role,
		content: message.content,
	}))
);

const modelConfig = reactive<ModelConfig>({
	model: '',
	max_tokens: 4096,
	temperature: 0.7,
	top_p: 1,
	frequency_penalty: 0,
	presence_penalty: 0,
	stream: true,
	...props.node.structuredParams.modelConfig,
	isVision: String(props.node.structuredParams.modelConfig?.isVision ?? '0'),
});

const jsonFields = ref<JsonField[]>(
	(
		props.node.structuredParams.jsonFields || [
			{
				name: 'name',
				type: 'String',
				get description() {
					return i18n.global.t('aiFlowMessages.name');
				},
			},
			{
				name: 'age',
				type: 'Number',
				get description() {
					return i18n.global.t('aiFlowMessages.age');
				},
			},
		]
	).map((field: JsonField) => ({
		name: field.name,
		type: field.type,
		description: field.description,
	}))
);

const roleOptions = [
	{ value: 'user', label: 'user' },
	{ value: 'system', label: 'system' },
	{ value: 'assistant', label: 'assistant' },
];

const modelSelectKey = ref(0);

const generatedSchema = computed(() => {
	const schema: Record<string, string> = {};

	jsonFields.value.forEach((field) => {
		if (!field.name) {
			return;
		}

		let typeValue = 'string';
		switch (field.type) {
			case 'Number':
				typeValue = 'number';
				break;
			case 'Boolean':
				typeValue = 'boolean';
				break;
			case 'Object':
				typeValue = 'object';
				break;
			case 'Array':
				typeValue = 'array';
				break;
			default:
				typeValue = 'string';
		}

		schema[field.name] = typeValue;
		if (field.description) {
			schema[`${field.name}_description`] = field.description;
		}
	});

	return JSON.stringify(schema, null, 2);
});

watch(
	messages,
	(value) => {
		props.node.structuredParams.messages = value.map((message) => ({
			role: message.role,
			content: message.content,
		}));
		updateValidationStatus();
	},
	{ deep: true }
);

watch(
	modelConfig,
	(value) => {
		props.node.structuredParams.modelConfig = { ...value };
		updateValidationStatus();
	},
	{ deep: true }
);

watch(
	jsonFields,
	(value) => {
		props.node.structuredParams.jsonFields = value.map((field) => ({
			name: field.name,
			type: field.type,
			description: field.description,
		}));
		updateValidationStatus();
	},
	{ deep: true }
);

function addMessage() {
	messages.value.push({
		role: 'user',
		content: '',
	});
}

function removeMessage(index: number) {
	if (messages.value.length > 1) {
		messages.value.splice(index, 1);
	}
}

function onVisionChange() {
	modelConfig.model = '';
	modelSelectKey.value += 1;
}

function addJsonField() {
	jsonFields.value.push({
		name: `field${jsonFields.value.length + 1}`,
		type: 'String',
		description: '',
	});
}

function removeJsonField(index: number) {
	jsonFields.value.splice(index, 1);
}

onMounted(() => {
	props.node.structuredParams.messages = messages.value.map((message) => ({
		role: message.role,
		content: message.content,
	}));
	props.node.structuredParams.modelConfig = { ...modelConfig };
	props.node.structuredParams.jsonFields = jsonFields.value.map((field) => ({
		name: field.name,
		type: field.type,
		description: field.description,
	}));
	nextTick(() => updateValidationStatus());
});

defineExpose({ validate });
</script>

<style scoped>
.cursor-move {
	margin-right: 10px;
}

.json-schema-preview {
	margin-top: 16px;
	padding: 12px;
	background-color: #f5f7fa;
	border-radius: 4px;
	border: 1px solid #e4e7ed;
}

.preview-header {
	display: flex;
	align-items: center;
	gap: 8px;
	margin-bottom: 8px;
	font-weight: 600;
	color: #409eff;
	font-size: 13px;
}

.schema-code {
	margin: 0;
	padding: 8px;
	background-color: #fff;
	border-radius: 4px;
	font-family: 'Courier New', monospace;
	font-size: 12px;
	line-height: 1.6;
	color: #333;
	overflow-x: auto;
}
</style>
