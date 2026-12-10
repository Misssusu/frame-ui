<template>
	<div class="layout-padding">
		<div class="layout-padding-auto layout-padding-view">
			<div class="flex h-full overflow-hidden">
				<!-- 左侧面板：语音配置 -->
				<aside
					class="flex flex-col flex-none h-full px-4 py-6 overflow-y-auto border-r w-72 bg-base-200/50 dark:bg-base-300/30 border-base-300/60 dark:border-base-content/10"
				>
					<div class="px-2 mb-8">
						<h2 class="text-lg font-bold tracking-tight text-base-content">{{ $t('aiChatUi.voiceConfiguration') }}</h2>
						<p class="mt-1 text-xs font-medium text-base-content/50">{{ $t('aiChatUi.voiceEngine') }}</p>
					</div>

					<div class="flex-1 px-2 space-y-6">
						<!-- 模型选择 -->
						<div class="space-y-2">
							<label class="text-xs font-semibold tracking-wider uppercase text-base-content/50">{{ $t('aiChatUi.model') }}</label>
							<el-input :model-value="selectedModel?.modelName || $t('aiChatUi.defaultLocalVoice')" disabled />
						</div>

						<!-- 音色选择 -->
						<div class="space-y-2" v-if="voices.length > 0">
							<label class="block text-xs font-semibold tracking-wider uppercase text-base-content/50">{{ $t('aiChatUi.voiceSelection') }}</label>
							<el-select v-model="selectedVoice" :placeholder="$t('aiChatUi.selectVoice')" class="w-full">
								<el-option v-for="voice in voices" :key="voice.value" :label="voice.label" :value="voice.value" />
							</el-select>
						</div>

						<!-- 倍速控制 -->
						<div v-if="selectedModel?.provider !== 'DeepSeek'" class="space-y-3">
							<div class="flex items-center justify-between">
								<label class="text-xs font-semibold tracking-wider uppercase text-base-content/50">{{ $t('aiChatUi.playbackSpeed') }}</label>
								<span class="text-xs font-bold text-primary bg-primary/10 px-2 py-0.5 rounded-full">{{ speechRate }}x</span>
							</div>
							<el-slider v-model="speechRate" :min="0.5" :max="2.0" :step="0.1" class="mx-1"></el-slider>
						</div>

						<!-- 音量增益 -->
						<div v-if="selectedModel?.provider !== 'DeepSeek'" class="space-y-3">
							<div class="flex items-center justify-between">
								<label class="text-xs font-semibold tracking-wider uppercase text-base-content/50">{{ $t('aiChatUi.volumeGain') }}</label>
								<span class="text-xs font-bold text-primary bg-primary/10 px-2 py-0.5 rounded-full">{{ volumeGain }} dB</span>
							</div>
							<el-slider v-model="volumeGain" :min="-10" :max="10" :step="1" class="mx-1"></el-slider>
						</div>
					</div>
				</aside>

				<!-- 中间面板：工作区 -->
				<section class="flex flex-col flex-1 gap-4 p-6 overflow-hidden bg-base-100 dark:bg-base-200/20">
					<!-- 音频播放器卡片（有音频时） -->
					<div
						v-if="generatedAudioUrl || selectedHistoryAudioUrl"
						class="p-4 border shadow-sm bg-base-100 dark:bg-base-300/20 rounded-xl border-base-300/40 dark:border-base-content/10"
					>
						<div class="flex items-center justify-between mb-4">
							<div class="flex items-center gap-3">
								<div class="flex items-center justify-center w-10 h-10 rounded-lg bg-primary/10 text-primary">
									<el-icon :size="20"><Headset /></el-icon>
								</div>
								<div>
									<h3 class="max-w-xs text-sm font-bold truncate text-base-content">{{ prompt || $t('aiChatUi.untitledAudio') }}</h3>
									<span
										v-if="selectedHistoryAudioUrl"
										class="text-[10px] px-1.5 py-0.5 bg-secondary/20 text-secondary rounded uppercase font-bold tracking-tight"
										>{{ $t('aiChatUi.history') }}</span
									>
								</div>
							</div>
							<button
								v-if="selectedHistoryAudioUrl"
								@click="
									selectedHistoryAudioUrl = null;
									selectedHistoryPrompt = null;
								"
								class="p-1.5 rounded-full hover:bg-base-200 dark:hover:bg-base-content/10 transition-colors text-base-content/40 hover:text-base-content"
							>
								<el-icon><Close /></el-icon>
							</button>
						</div>
						<audio controls :src="resolveAudioUrl(selectedHistoryAudioUrl || generatedAudioUrl)" class="w-full rounded-lg">
							{{ $t('aiChatUi.yourBrowserDoesNotSupportAudioPlayback') }}
						</audio>
					</div>

					<!-- 内容区：生成中 / 空状态 / 有音频时的占位 -->
					<div class="relative flex flex-col items-center justify-center flex-1 overflow-hidden bg-base-200/40 dark:bg-base-300/20 rounded-xl">
						<!-- 生成中状态 -->
						<template v-if="isGenerating">
							<el-icon class="mb-4 text-primary animate-spin" size="48"><Loading /></el-icon>
							<span class="font-medium text-base-content/60">{{ $t('aiChatUi.generatingAudio') }}</span>
						</template>

						<!-- 有音频时的波形占位 -->
						<template v-else-if="generatedAudioUrl || selectedHistoryAudioUrl">
							<div class="absolute inset-0 flex items-center justify-center pointer-events-none opacity-10">
								<div class="flex items-end w-full h-32 gap-1 px-12">
									<div
										v-for="(h, i) in [10, 30, 20, 60, 45, 80, 35, 15, 50, 25, 90, 40, 65, 55, 70, 38, 22, 75, 48, 32]"
										:key="i"
										class="flex-1 rounded-t-full bg-primary"
										:style="`height:${h}%`"
									></div>
								</div>
							</div>
							<div class="z-10 space-y-2 text-center">
								<div class="flex items-center justify-center mx-auto rounded-full w-14 h-14 bg-base-200 dark:bg-base-content/10 text-base-content/30">
									<el-icon size="28"><Microphone /></el-icon>
								</div>
								<p class="text-sm font-medium text-base-content/40">{{ $t('aiChatUi.waveformVisualization') }}</p>
							</div>
						</template>

						<!-- 空状态 -->
						<template v-else>
							<div class="absolute inset-0 opacity-[0.06] flex items-center justify-center pointer-events-none">
								<div class="flex items-end w-full h-32 gap-1 px-12">
									<div
										v-for="(h, i) in [10, 30, 20, 60, 45, 80, 35, 15, 50, 25, 90, 40, 65, 55, 70, 38, 22, 75, 48, 32]"
										:key="i"
										class="flex-1 rounded-t-full bg-primary"
										:style="`height:${h}%`"
									></div>
								</div>
							</div>
							<div class="z-10 space-y-2 text-center">
								<div class="flex items-center justify-center mx-auto rounded-full w-14 h-14 bg-base-200 dark:bg-base-content/10 text-base-content/30">
									<el-icon size="28"><Microphone /></el-icon>
								</div>
								<p class="text-sm font-medium text-base-content/40">{{ $t('aiChatUi.waveformPlaceholder') }}</p>
								<p class="text-xs text-base-content/30">{{ $t('aiChatUi.enterADescriptionAndClickGenerate') }}</p>
							</div>
						</template>
					</div>

					<!-- 底部输入区 -->
					<div class="space-y-2">
						<!-- 历史音频提示 -->
						<div v-if="selectedHistoryAudioUrl" class="flex items-center gap-2 px-1 text-xs font-medium text-base-content/50">
							<el-icon class="text-primary"><InfoFilled /></el-icon>{{ $t('aiChatUi.playingPreviousAudioEditTheDescriptionToRegenerate') }}
						</div>

						<!-- 输入框 -->
						<div
							class="relative flex items-center gap-2 p-2 pr-3 border shadow-md bg-base-100 dark:bg-base-300/30 rounded-xl border-base-300/40 dark:border-base-content/10"
						>
							<el-input
								v-model="prompt"
								:placeholder="$t('aiChatUi.describeTheAudioToGenerate')"
								class="flex-1 prompt-input"
								@keyup.enter.prevent="handlePromptEnter"
								autosize
								type="textarea"
								:maxlength="MAX_TTS_TEXT_LENGTH"
								:input-style="{
									border: 'none',
									boxShadow: 'none',
									padding: '10px 12px',
									lineHeight: '1.5',
									resize: 'none',
									backgroundColor: 'transparent',
									minHeight: '24px',
									maxHeight: '120px',
									fontSize: '15px',
								}"
								resize="none"
							/>
							<button
								@click="generateAudio"
								:disabled="!prompt.trim() || isGenerating"
								class="flex-shrink-0 transition-all shadow-md btn btn-primary btn-circle w-11 h-11 hover:shadow-lg hover:scale-105 active:scale-95 disabled:opacity-50 disabled:cursor-not-allowed"
							>
								<el-icon :size="20" v-if="isGenerating"><Loading /></el-icon>
								<el-icon :size="20" v-else><Promotion /></el-icon>
							</button>
						</div>
					</div>
				</section>

				<!-- 右侧面板：生成历史 -->
				<aside class="flex flex-col flex-none h-full border-l w-80 bg-base-200/30 dark:bg-base-300/20 border-base-300/60 dark:border-base-content/10">
					<HistoryPanel
						ref="historyPanelRef"
						:title="$t('aiChatUi.generationHistory')"
						material-type="Voice"
						@item-click="handleHistoryItemClick"
						:default-page-size="pageSize"
						:show-time-column="true"
					/>
				</aside>
			</div>
		</div>
	</div>
</template>

<script lang="ts" setup>
import { i18n } from '/@/i18n';

import { Promotion, InfoFilled, Headset, Loading, Close } from '@element-plus/icons-vue';
import { ElMessage } from 'element-plus';
import HistoryPanel, { type HistoryItem } from './components/widgets/historyPanel.vue';
import { genAudio, genTts } from '/@/api/knowledge/aiGen';
import { baseURL } from '/@/utils/globalProperties';
import type { VoiceOption } from '/@/utils/aiModel';
import {
	MAX_TTS_TEXT_LENGTH,
	parseVoiceExtData,
	getAiChatVoiceOptions,
	resolveDefaultVoiceModel,
	VOICE_TYPE_TTS,
	type AiChatVoiceModel,
} from './ts/voiceModel';
import { isPreviewMode, PREVIEW_MOCK_AUDIO_URL, resolvePreviewAudioUrl, showPreviewMockMessage } from '/@/views/knowledge/utils/previewMock';

// 麦克风图标（Element Plus 没有内置，用 Headset 替代）
const Microphone = Headset;

const MIN_SPEECH_RATE = 0.5;
const MAX_SPEECH_RATE = 2.0;

// 左侧面板: 控制数据
const selectedModel = ref<AiChatVoiceModel | null>(null);
const voices = computed<VoiceOption[]>(() => getAiChatVoiceOptions(selectedModel.value));
const selectedVoice = ref('');
const speechRate = ref(1.0);
const volumeGain = ref(0.0);

// 中间面板: 数据
const generatedAudioUrl = ref<string | null>(null);
const prompt = ref('');
const isGenerating = ref(false);
const selectedHistoryAudioUrl = ref<string | null>(null);
const selectedHistoryPrompt = ref<string | null>(null);

// 历史记录
const pageSize = ref(10);
const historyPanelRef = ref<InstanceType<typeof HistoryPanel> | null>(null);

const syncSelectedVoice = (preferredVoice?: string | null) => {
	const candidateVoice = preferredVoice ?? selectedVoice.value;
	if (candidateVoice && voices.value.some((voice) => voice.value === candidateVoice)) {
		selectedVoice.value = candidateVoice;
		return;
	}

	selectedVoice.value = voices.value[0]?.value || '';
};

const clampSpeechRate = (value: number) => {
	if (!Number.isFinite(value)) {
		return 1.0;
	}
	return Math.min(MAX_SPEECH_RATE, Math.max(MIN_SPEECH_RATE, value));
};

const resolveAudioUrl = (audioUrl?: string | null) => resolvePreviewAudioUrl(audioUrl, baseURL);

const loadDefaultTtsModel = async () => {
	const model = await resolveDefaultVoiceModel(VOICE_TYPE_TTS);
	selectedModel.value = model;
	syncSelectedVoice(model?.provider === 'DeepSeek' ? parseVoiceExtData(model.extData).timbre : undefined);
	return model;
};

// 处理回车键
const handlePromptEnter = (event: KeyboardEvent) => {
	if (event.shiftKey) return;
	generateAudio();
};

// 处理历史项目点击
const handleHistoryItemClick = (item: HistoryItem) => {
	if (item.localUrl) {
		selectedHistoryAudioUrl.value = item.localUrl;
		selectedHistoryPrompt.value = item.prompt || i18n.global.t('aiChatUi.audioHistory');
		prompt.value = item.prompt || '';
	} else {
		ElMessage.info(i18n.global.t('aiChatUi.thisRecordHasNoAudioFile'));
	}
};

watch(
	() => voices.value.map((voice) => voice.value).join('|'),
	() => {
		syncSelectedVoice();
	},
	{ immediate: true }
);

const resolveTtsModel = async () => {
	if (selectedModel.value?.name) {
		return selectedModel.value;
	}

	const model = await loadDefaultTtsModel();
	return model;
};

const resolveErrorMessage = (error: unknown, fallback: string) => {
	if (!error || typeof error !== 'object') {
		return fallback;
	}

	if ('msg' in error && typeof error.msg === 'string') {
		return error.msg;
	}

	if ('message' in error && typeof error.message === 'string') {
		return error.message;
	}

	return fallback;
};

const generateAudio = async () => {
	const normalizedPrompt = prompt.value.trim();
	if (!normalizedPrompt) {
		ElMessage.warning(i18n.global.t('aiChatUi.enterAnAudioDescription'));
		return;
	}

	if (normalizedPrompt.length > MAX_TTS_TEXT_LENGTH) {
		ElMessage.warning(i18n.global.t('aiChatUi.speechSynthesisSupportsUpToP0CharactersShortenThe', { p0: MAX_TTS_TEXT_LENGTH }));
		return;
	}

	if (isPreviewMode) {
		generatedAudioUrl.value = PREVIEW_MOCK_AUDIO_URL;
		selectedHistoryAudioUrl.value = null;
		selectedHistoryPrompt.value = null;
		showPreviewMockMessage(i18n.global.t('aiChatUi.speechSynthesis'));
		return;
	}

	// 先锁定提交按钮，模型查询和后端合成期间都不允许重复提交
	isGenerating.value = true;
	generatedAudioUrl.value = null;
	selectedHistoryAudioUrl.value = null;

	try {
		const currentModel = await resolveTtsModel();
		if (currentModel && !selectedVoice.value) {
			ElMessage.warning(i18n.global.t('aiChatUi.thisModelHasNoAvailableVoices'));
			return;
		}

		if (!currentModel) {
			const { data: audioBase64 } = await genTts(normalizedPrompt);
			if (!audioBase64 || typeof audioBase64 !== 'string') {
				throw new Error(i18n.global.t('aiChatUi.localSpeechSynthesisReturnedNoValidAudio'));
			}

			generatedAudioUrl.value = `data:audio/wav;base64,${audioBase64}`;
			ElMessage.success(i18n.global.t('aiChatUi.audioGenerated'));
			return;
		}

		const params = {
			model: currentModel.name,
			voice: selectedVoice.value,
			speed: currentModel.provider === 'DeepSeek' ? undefined : clampSpeechRate(speechRate.value),
			gain: currentModel.provider === 'DeepSeek' ? undefined : volumeGain.value,
			input: normalizedPrompt,
		};

		const { data: audioUrl } = await genAudio(params);
		if (audioUrl) {
			generatedAudioUrl.value = audioUrl;
			ElMessage.success(i18n.global.t('aiChatUi.audioGenerated'));
			historyPanelRef.value?.refreshHistory();
		} else {
			ElMessage.error(i18n.global.t('aiChatUi.cannotGenerateAudioTryAgainLater'));
		}
	} catch (error) {
		ElMessage.error(resolveErrorMessage(error, i18n.global.t('aiChatUi.anErrorOccurredDuringAudioGeneration')));
	} finally {
		isGenerating.value = false;
	}
};

onMounted(() => {
	if (!isPreviewMode) {
		void loadDefaultTtsModel();
	}
});
</script>
