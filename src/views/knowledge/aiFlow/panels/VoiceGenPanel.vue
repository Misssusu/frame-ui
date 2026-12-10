<template>
	<div class="panel-content">
		<!-- 变量输入部分 -->
		<div class="mb-2 panel-section">
			<div class="flex items-center justify-between panel-header">
				<span> {{ $t('aiFlowMessages.variableInput') }} </span>
			</div>

			<div class="params-list">
				<!-- input 参数绑定 -->
				<div class="mb-2">
					<div class="param-item">
						<el-row :gutter="12">
							<el-col :span="9">
								<el-input v-model="inputTextParam.name" disabled />
							</el-col>
							<el-col :span="15">
								<el-select v-model="inputTextParam.type" :placeholder="$t('aiFlowMessages.selectAnInputTextSource')" class="w-full">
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

		<!-- 语音生成配置部分 -->
		<div class="mb-2 panel-section">
			<div class="panel-header">
				<span> {{ $t('aiFlowMessages.generationSettings') }} </span>
			</div>

			<el-form label-position="top">
				<div class="mb-2 param-item">
					<div class="flex items-center">
						<span class="mr-2"> {{ $t('aiFlowMessages.ttsModel') }} </span>
						<el-input :model-value="QWEN_TTS_MODEL_NAME" disabled class="flex-1" />
					</div>
				</div>
				<div class="mb-2 param-item">
					<div class="flex items-center">
						<span class="mr-2"> {{ $t('aiFlowMessages.voice') }} </span>
						<el-select v-model="node.voiceGenParams.voice" :placeholder="$t('aiFlowMessages.selectAVoice')" class="flex-1">
							<el-option v-for="voice in voiceOptions" :key="voice.value" :label="voice.label" :value="voice.value" />
						</el-select>
					</div>
				</div>
				<div class="mb-2 param-item">
					<div class="flex items-center w-full">
						<span class="mr-2 whitespace-nowrap"> {{ $t('aiFlowMessages.speechRate') }} </span>
						<el-slider v-model="node.voiceGenParams.speed" :min="0.5" :max="2.0" :step="0.1" show-input class="voice-slider min-w-0 flex-1" />
					</div>
				</div>
				<div class="mb-2 param-item">
					<div class="flex items-center w-full">
						<span class="mr-2 whitespace-nowrap"> {{ $t('aiFlowMessages.volumeGain') }} </span>
						<el-slider v-model="node.voiceGenParams.gain" :min="-10" :max="10" :step="1" show-input class="voice-slider min-w-0 flex-1" />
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
								<el-input value="audioUrl" disabled />
							</el-col>
							<el-col :span="12">
								<el-input value="String" disabled />
							</el-col>
						</el-row>
					</div>
				</div>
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
defineOptions({ name: 'VoiceGenPanel' });

import { computed, nextTick, onMounted, toRef, watch } from 'vue';
import { getVoiceOptions } from '/@/utils/aiModel';
import type { NodeOfType } from '../types/node';
import { useNodePanel } from './composables';

const props = defineProps<{ node: NodeOfType<'voiceGen'> }>();

const QWEN_TTS_MODEL_ALIAS = 'Aliyun:qwen3-tts-flash-realtime';
const QWEN_TTS_MODEL_NAME = 'qwen3-tts-flash-realtime';
const QWEN_TTS_PROVIDER = 'Aliyun';
const DEFAULT_TTS_VOICE = 'Cherry';
const MIN_SPEECH_RATE = 0.5;
const MAX_SPEECH_RATE = 2.0;
const MIN_GAIN = -10;
const MAX_GAIN = 10;

if (!props.node.voiceGenParams) {
	props.node.voiceGenParams = {
		model: QWEN_TTS_MODEL_ALIAS,
		voice: DEFAULT_TTS_VOICE,
		speed: 1.0,
		gain: 0,
	};
}

const { inputParams, outputParams, previousOutputParams, validate, updateValidationStatus } = useNodePanel(toRef(props, 'node'));

if (!inputParams.value.find((param) => param.name === 'input')) {
	inputParams.value.push({ name: 'input', type: '' });
}

const getQwenTtsVoiceOptions = () => getVoiceOptions(QWEN_TTS_PROVIDER, QWEN_TTS_MODEL_NAME);

const voiceOptions = computed(getQwenTtsVoiceOptions);

const selectedInputTextParam = computed(() => inputParams.value.find((param) => param.name === 'input'));
const inputTextParam = computed(() => selectedInputTextParam.value || { name: 'input', type: '' });

const clampNumber = (value: unknown, min: number, max: number, fallback: number) => {
	const numericValue = Number(value);
	if (!Number.isFinite(numericValue)) {
		return fallback;
	}
	return Math.min(max, Math.max(min, numericValue));
};

function syncQwenTtsParams() {
	props.node.voiceGenParams.model = QWEN_TTS_MODEL_ALIAS;

	const availableVoices = getQwenTtsVoiceOptions();
	const selectedVoice = props.node.voiceGenParams.voice;
	if (!availableVoices.some((voice) => voice.value === selectedVoice)) {
		props.node.voiceGenParams.voice = DEFAULT_TTS_VOICE;
	}

	props.node.voiceGenParams.speed = clampNumber(props.node.voiceGenParams.speed, MIN_SPEECH_RATE, MAX_SPEECH_RATE, 1.0);
	props.node.voiceGenParams.gain = Math.round(clampNumber(props.node.voiceGenParams.gain, MIN_GAIN, MAX_GAIN, 0));
}

syncQwenTtsParams();

watch(inputParams, () => updateValidationStatus(), { deep: true });

onMounted(() => {
	outputParams.value.splice(0, outputParams.value.length, { name: 'audioUrl', type: 'String' }, { name: 'result', type: 'String' });
	nextTick(() => updateValidationStatus());
});

defineExpose({ validate });
</script>

<style scoped>
.voice-slider :deep(.el-slider__input) {
	width: 130px;
}
</style>
