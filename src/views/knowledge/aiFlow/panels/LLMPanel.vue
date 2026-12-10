<template>
	<div class="panel-content">
		<!-- 输入变量部分 -->
		<InputParamsEditor v-model="inputParams" :previous-output-params="previousOutputParams" @add="addParam" @remove="removeParam" />

		<!-- 消息列表部分 -->
		<div class="mb-2 panel-section">
			<div class="flex items-center justify-between panel-header">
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
								<VariableInsertButton class="mr-2" :previous-output-params="previousOutputParams" @pick="insertVariable(index, $event)" />
								<el-button v-if="index !== 0" @click="removeMessage(index)">
									<el-icon>
										<Delete />
									</el-icon>
								</el-button>
							</div>
							<code-editor
								:ref="(el) => setMessageEditor(index, el)"
								v-model="message.content"
								:variables="inputParams"
								:json="false"
								:readonly="false"
								theme="nord"
								height="80px"
							/>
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
				<div class="mb-2 param-item">
					<div class="flex items-center">
						<span class="mr-2"> {{ $t('aiFlowMessages.multimodalLabel') }} </span>
						<el-radio-group v-model="modelConfig.isVision" @change="onVisionChange">
							<el-radio value="0"> {{ $t('aiFlowMessages.no') }} </el-radio>
							<el-radio value="1"> {{ $t('aiFlowMessages.yes') }} </el-radio>
						</el-radio-group>
					</div>
				</div>
				<div class="mb-2 param-item">
					<div class="flex items-center">
						<span class="mr-2"> {{ $t('aiFlowMessages.languageModel') }} </span>
						<model-select
							v-model="modelConfig.model"
							:key="modelSelectKey"
							:type="llmModelTypes"
							:vision-only="modelConfig.isVision === '1'"
							class="flex-1"
						/>
					</div>
				</div>
				<div class="mb-2 param-item">
					<div class="flex items-center">
						<span class="mr-2"> {{ $t('aiFlowMessages.webSearch') }} </span>
						<el-switch v-model="modelConfig.webSearch" />
					</div>
				</div>
				<template v-if="modelConfig.isVision === '1'">
					<div class="mb-2 param-item">
						<div class="flex items-center">
							<span class="mr-2"> {{ $t('aiFlowMessages.multimodalInput') }} </span>
							<el-select v-model="modelConfig.mediaInput" :placeholder="$t('aiFlowMessages.selectAnImagePdfVariable')" class="flex-1">
								<el-option v-for="param in mediaInputParams" :key="param.name" :label="param.name" :value="param.name" />
							</el-select>
						</div>
					</div>
				</template>
			</el-form>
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
import VariableInsertButton from '../components/VariableInsertButton.vue';
defineOptions({ name: 'LlmPanel' });

import { Delete, Plus, Rank } from '@element-plus/icons-vue';
import { computed, nextTick, onMounted, reactive, ref, shallowRef, toRef, watch } from 'vue';
import { AiModelType } from '/@/utils/aiModel';
import ElDraggable from 'vuedraggable';
import ModelSelect from '../components/ModelSelect.vue';
import CodeEditor from '../components/CodeEditor.vue';
import type { NodeOfType } from '../types/node';
import { useNodePanel } from './composables';

interface MessageItem {
	role: string;
	content: string;
}

interface ModelConfig {
	model: string;
	isVision: string;
	webSearch: boolean;
	max_tokens: number;
	temperature: number;
	top_p: number;
	frequency_penalty?: number;
	presence_penalty?: number;
	mediaInput?: string;
}

const props = defineProps<{ node: NodeOfType<'llm'> }>();
const llmParams = (props.node.llmParams ??= {});

if (!llmParams.messages?.length) {
	llmParams.messages = [
		{
			role: 'USER',
			content: '',
		},
	];
}

if (!llmParams.modelConfig) {
	llmParams.modelConfig = {};
}

const { inputParams, outputParams, previousOutputParams, addParam, removeParam, bindInputSource, validate, updateValidationStatus } = useNodePanel(
	toRef(props, 'node')
);

const messageEditors = new Map<number, InstanceType<typeof CodeEditor>>();

function setMessageEditor(index: number, el: unknown) {
	if (el) messageEditors.set(index, el as InstanceType<typeof CodeEditor>);
	else messageEditors.delete(index);
}

function insertVariable(index: number, { source, outputName }: { source: string; outputName: string }) {
	messageEditors.get(index)?.insertText('${' + bindInputSource(source, outputName) + '}');
}

const mediaInputParams = computed(() => {
	const mediaOutputPaths = new Set(
		previousOutputParams.value.flatMap((node) =>
			node.list.filter((param) => param.inputType === 'image' && param.name).map((param) => `${node.id}.${param.name}`)
		)
	);
	return inputParams.value.filter((param) => param.name && param.type && mediaOutputPaths.has(param.type));
});

function normalizeMessageRole(role?: string) {
	const normalized = `${role || 'USER'}`.toUpperCase();
	if (normalized === 'ASSISTANT') {
		return 'AI';
	}
	return ['USER', 'SYSTEM', 'AI'].includes(normalized) ? normalized : 'USER';
}

const messages = ref<MessageItem[]>(
	llmParams.messages.map((message) => ({
		role: normalizeMessageRole(message.role),
		content: message.content ?? '',
	}))
);

const modelConfig = reactive<ModelConfig>({
	model: '',
	webSearch: false,
	max_tokens: 50,
	temperature: 0.7,
	top_p: 1,
	...llmParams.modelConfig,
	isVision: String(llmParams.modelConfig.isVision ?? '0'),
});

const roleOptions = [
	{ value: 'USER', label: 'USER' },
	{ value: 'SYSTEM', label: 'SYSTEM' },
	{ value: 'AI', label: 'ASSISTANT' },
];

const modelSelectKey = shallowRef(0);
const llmModelTypes = computed(() => (modelConfig.isVision === '1' ? [AiModelType.Chat] : [AiModelType.Chat, AiModelType.Reason]));

watch(
	messages,
	(value) => {
		llmParams.messages = value.map((message) => ({
			role: normalizeMessageRole(message.role),
			content: message.content,
		}));
		updateValidationStatus();
	},
	{ deep: true }
);

watch(mediaInputParams, (params) => {
	if (modelConfig.mediaInput && !params.some((param) => param.name === modelConfig.mediaInput)) {
		modelConfig.mediaInput = '';
	}
});

watch(
	modelConfig,
	(value) => {
		llmParams.modelConfig = { ...value };
		updateValidationStatus();
	},
	{ deep: true }
);

function addMessage() {
	messages.value.push({
		role: 'USER',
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
	if (modelConfig.isVision !== '1') {
		modelConfig.mediaInput = '';
	}
	modelSelectKey.value += 1;
}

onMounted(() => {
	llmParams.messages = messages.value.map((message) => ({
		role: normalizeMessageRole(message.role),
		content: message.content,
	}));
	llmParams.modelConfig = { ...modelConfig };
	nextTick(() => updateValidationStatus());
});

defineExpose({ validate });
</script>

<style scoped>
.cursor-move {
	margin-right: 10px;
}
</style>
