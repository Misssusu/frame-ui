<template>
	<button
		@click="togglePlayPause"
		class="btn btn-ghost btn-xs btn-circle tooltip"
		:data-tip="uiPlaying ? $t('aiChatUi.pause') : $t('aiChatUi.play')"
		:disabled="isLocked"
		:aria-busy="isLocked"
	>
		<!-- 播放图标 -->
		<svg v-if="!uiPlaying" xmlns="http://www.w3.org/2000/svg" class="w-4 h-4" fill="none" viewBox="0 0 24 24" stroke="currentColor">
			<path
				stroke-linecap="round"
				stroke-linejoin="round"
				stroke-width="2"
				d="M14.752 11.168l-3.197-2.132A1 1 0 0010 9.87v4.263a1 1 0 001.555.832l3.197-2.132a1 1 0 000-1.664z"
			/>
			<path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M21 12a9 9 0 11-18 0 9 9 0 0118 0z" />
		</svg>
		<!-- 暂停图标 -->
		<svg v-else xmlns="http://www.w3.org/2000/svg" class="w-4 h-4" fill="none" viewBox="0 0 24 24" stroke="currentColor">
			<path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M10 9v6m4-6v6m7-3a9 9 0 11-18 0 9 9 0 0118 0z" />
		</svg>
	</button>
</template>

<script setup lang="ts">
import { i18n } from '/@/i18n';

import { genTts, type VoiceCompletionParams } from '/@/api/knowledge/aiGen';
import { startRealtimeTtsSession, appendRealtimeTtsText, stopRealtimeTtsSession, subscribeRealtimeTtsEvents } from '/@/api/knowledge/aiChatAudio';
import { useMessage } from '/@/hooks/message';
import { isPreviewMode, PREVIEW_MOCK_AUDIO_URL, showPreviewMockMessage } from '/@/views/knowledge/utils/previewMock';
import { MAX_TTS_TEXT_LENGTH, getAiChatVoiceOptions, resolveDefaultVoiceModel, VOICE_TYPE_TTS, type AiChatVoiceModel } from '../../ts/voiceModel';

type StreamAudioEvent = {
	seq: number;
	data: string;
	sampleRate: number;
	channels: number;
	bitsPerSample: number;
};

type PlaybackMode = 'idle' | 'streaming' | 'local' | 'preview';

const PCM_SAMPLE_RATE = 24000;
const PCM_CHANNELS = 1;
const PCM_BITS_PER_SAMPLE = 16;

const props = defineProps({
	text: { type: String, required: true },
});

const message = useMessage();
const isPlaying = ref(false);
const uiPlaying = ref(false);
const isLocked = ref(false);
const playbackMode = ref<PlaybackMode>('idle');
const isStreaming = ref(false);
const streamCompleted = ref(false);
const streamController = ref<AbortController | null>(null);
const audioContext = ref<AudioContext | null>(null);
const nextPlaybackTime = ref(0);
const activeSourceCount = ref(0);
const streamCompleteTimer = ref<number | null>(null);
const currentVoiceModel = ref<AiChatVoiceModel | null>(null);
const previewAudio = ref<HTMLAudioElement | null>(null);
const localAudio = ref<HTMLAudioElement | null>(null);
const localAudioUrl = ref<string | null>(null);
const ttsSessionId = ref<string | null>(null);

const currentVoiceOptions = computed(() => {
	return getAiChatVoiceOptions(currentVoiceModel.value);
});

const clearStreamCompleteTimer = () => {
	if (streamCompleteTimer.value !== null) {
		window.clearTimeout(streamCompleteTimer.value);
		streamCompleteTimer.value = null;
	}
};

const finalizeStreamingPlayback = () => {
	clearStreamCompleteTimer();
	void cleanupStreamingAudio();
	isPlaying.value = false;
	uiPlaying.value = false;
	playbackMode.value = 'idle';
	isStreaming.value = false;
	streamCompleted.value = false;
	isLocked.value = false;
	nextPlaybackTime.value = 0;
	activeSourceCount.value = 0;
};

const scheduleStreamingFinalize = () => {
	clearStreamCompleteTimer();
	const context = audioContext.value;
	if (!context) {
		finalizeStreamingPlayback();
		return;
	}

	const remainingMs = Math.max((nextPlaybackTime.value - context.currentTime) * 1000, 0) + 50;
	streamCompleteTimer.value = window.setTimeout(() => {
		if (streamCompleted.value && activeSourceCount.value === 0) {
			finalizeStreamingPlayback();
		}
	}, remainingMs);
};

const togglePlayPause = async () => {
	if (isLocked.value) return;
	isLocked.value = true;

	try {
		if (uiPlaying.value) {
			uiPlaying.value = false;
			await pauseAudio();
		} else {
			// 先切换为暂停图标并锁定按钮，避免后端处理期间重复发起合成请求
			uiPlaying.value = true;
			await playAudio(props.text);
		}
	} catch (error) {
		isPlaying.value = false;
		uiPlaying.value = false;
		isLocked.value = false;
		message.error(resolveErrorMessage(error, i18n.global.t('aiChatUi.audioPlaybackFailed')));
	}
};

const resolveTtsModel = async () => {
	if (currentVoiceModel.value?.name) {
		return currentVoiceModel.value;
	}

	const model = await resolveDefaultVoiceModel(VOICE_TYPE_TTS);
	if (!model) {
		return null;
	}

	currentVoiceModel.value = model;
	return model;
};

const getVoiceParams = (input: string, model: AiChatVoiceModel): VoiceCompletionParams => {
	return {
		input,
		model: model.name,
		voice: currentVoiceOptions.value[0]?.value,
		stream: true,
	};
};

const playAudio = async (text: string) => {
	const normalizedText = text?.trim() || '';
	if (!normalizedText) {
		isPlaying.value = false;
		uiPlaying.value = false;
		isLocked.value = false;
		return;
	}

	if (normalizedText.length > MAX_TTS_TEXT_LENGTH) {
		message.warning(i18n.global.t('aiChatUi.speechSynthesisSupportsUpToP0CharactersShortenThe', { p0: MAX_TTS_TEXT_LENGTH }));
		isPlaying.value = false;
		uiPlaying.value = false;
		isLocked.value = false;
		return;
	}

	if (isPreviewMode) {
		await playPreviewAudio();
		return;
	}

	if (localAudio.value && playbackMode.value === 'local') {
		try {
			await localAudio.value.play();
			isPlaying.value = true;
			uiPlaying.value = true;
		} catch (error) {
			message.error(resolveErrorMessage(error, i18n.global.t('aiChatUi.localAudioPlaybackFailed')));
			finalizeLocalPlayback();
		} finally {
			isLocked.value = false;
		}
		return;
	}

	const model = await resolveTtsModel();
	if (model && model.provider !== 'DeepSeek') {
		await playStreamingAudio(normalizedText, model);
		return;
	}

	await playLocalAudio(normalizedText);
};

const finalizePreviewPlayback = () => {
	if (previewAudio.value?.ended) {
		previewAudio.value.currentTime = 0;
	}
	isPlaying.value = false;
	uiPlaying.value = false;
	isLocked.value = false;
	playbackMode.value = 'idle';
};

const playPreviewAudio = async () => {
	await cleanupStreamingAudio();
	cleanupLocalAudio();
	showPreviewMockMessage(i18n.global.t('aiChatUi.speechSynthesis'));

	if (!previewAudio.value) {
		const audio = new Audio(PREVIEW_MOCK_AUDIO_URL);
		audio.onended = finalizePreviewPlayback;
		audio.onerror = () => {
			finalizePreviewPlayback();
			message.error(i18n.global.t('aiChatUi.mockAudioPlaybackFailed'));
		};
		previewAudio.value = audio;
	}

	try {
		playbackMode.value = 'preview';
		await previewAudio.value.play();
		isPlaying.value = true;
		uiPlaying.value = true;
	} catch {
		finalizePreviewPlayback();
		message.error(i18n.global.t('aiChatUi.mockAudioPlaybackFailed'));
	} finally {
		isLocked.value = false;
	}
};

const playStreamingAudio = async (text: string, model: AiChatVoiceModel) => {
	if (audioContext.value && isStreaming.value && streamCompleted.value === false) {
		try {
			await audioContext.value.resume();
			isPlaying.value = true;
			uiPlaying.value = true;
		} catch {
			uiPlaying.value = false;
			message.error(i18n.global.t('aiChatUi.cannotResumePlayback'));
		} finally {
			isLocked.value = false;
		}
		return;
	}

	await cleanupStreamingAudio();
	cleanupLocalAudio();
	const voiceParams = getVoiceParams(text, model);

	streamController.value = new AbortController();
	streamCompleted.value = false;
	isStreaming.value = true;
	isPlaying.value = true;
	uiPlaying.value = true;
	playbackMode.value = 'streaming';

	try {
		audioContext.value = new AudioContext({ sampleRate: PCM_SAMPLE_RATE });
		nextPlaybackTime.value = audioContext.value.currentTime;
		await audioContext.value.resume();

		// 语音合成统一走 WebSocket 实时四端点
		await startRealtimeStreaming(voiceParams);
	} catch (error) {
		if (!isAbortError(error)) {
			message.error(resolveErrorMessage(error, i18n.global.t('aiChatUi.streamingAudioGenerationFailed')));
		}
		if (!streamCompleted.value) {
			await cleanupStreamingAudio();
			if (playbackMode.value === 'streaming') {
				playbackMode.value = 'idle';
			}
			isPlaying.value = false;
			uiPlaying.value = false;
		}
		isLocked.value = false;
	}
};

const finalizeLocalPlayback = () => {
	cleanupLocalAudio();
	isPlaying.value = false;
	uiPlaying.value = false;
	isLocked.value = false;
};

const playLocalAudio = async (text: string) => {
	await cleanupStreamingAudio();
	cleanupLocalAudio();

	try {
		const { data: audioBase64 } = await genTts(text);
		if (!audioBase64 || typeof audioBase64 !== 'string') {
			throw new Error(i18n.global.t('aiChatUi.localSpeechSynthesisReturnedNoValidAudio'));
		}

		const audioBytes = base64ToUint8Array(audioBase64);
		const audioBuffer = new ArrayBuffer(audioBytes.byteLength);
		new Uint8Array(audioBuffer).set(audioBytes);
		const audioUrl = URL.createObjectURL(new Blob([audioBuffer], { type: 'audio/wav' }));
		const audio = new Audio(audioUrl);

		localAudioUrl.value = audioUrl;
		localAudio.value = audio;
		playbackMode.value = 'local';
		audio.onended = finalizeLocalPlayback;
		audio.onerror = () => {
			finalizeLocalPlayback();
			message.error(i18n.global.t('aiChatUi.localAudioPlaybackFailed'));
		};

		await audio.play();
		isPlaying.value = true;
		uiPlaying.value = true;
	} catch (error) {
		finalizeLocalPlayback();
		message.error(resolveErrorMessage(error, i18n.global.t('aiChatUi.localSpeechSynthesisFailed')));
	} finally {
		isLocked.value = false;
	}
};

// 实时语音合成：复用实时四端点（start → 订阅 events → append 整段文本 → stop 收口）
const startRealtimeStreaming = async (voiceParams: VoiceCompletionParams) => {
	const { data } = await startRealtimeTtsSession({
		modelName: voiceParams.model,
		voice: voiceParams.voice,
	});
	const sessionId = data?.sessionId;
	if (!sessionId) {
		throw new Error(i18n.global.t('aiChatUi.cannotCreateARealtimeSpeechSynthesisSession'));
	}
	ttsSessionId.value = sessionId;
	isLocked.value = false;

	void subscribeRealtimeTtsEvents(sessionId, {
		signal: streamController.value?.signal,
		onOpen: async () => {
			try {
				await appendRealtimeTtsText(sessionId, { text: voiceParams.input });
				// finish 输入，触发服务端冲刷尾部并在合成完成后结束事件流
				await stopRealtimeTtsSession(sessionId);
			} catch (error) {
				message.error(resolveErrorMessage(error, i18n.global.t('aiChatUi.cannotSubmitTextForSpeechSynthesis')));
			}
		},
		onAudio: (payload) => {
			appendPcmChunk({
				seq: 0,
				data: payload.audio,
				sampleRate: payload.sampleRate || PCM_SAMPLE_RATE,
				channels: payload.channels || PCM_CHANNELS,
				bitsPerSample: payload.bitsPerSample || PCM_BITS_PER_SAMPLE,
			});
		},
		onDone: () => {
			streamCompleted.value = true;
			if (activeSourceCount.value === 0) {
				finalizeStreamingPlayback();
			} else {
				scheduleStreamingFinalize();
			}
		},
		onError: (msg) => {
			if (!streamCompleted.value) {
				message.error(msg || i18n.global.t('aiChatUi.streamingAudioGenerationFailed'));
				void cleanupStreamingAudio();
				isPlaying.value = false;
				uiPlaying.value = false;
				playbackMode.value = 'idle';
			}
		},
	});
};

const pauseAudio = async () => {
	if (previewAudio.value && playbackMode.value === 'preview') {
		previewAudio.value.pause();
		isPlaying.value = false;
		uiPlaying.value = false;
		isLocked.value = false;
		return;
	}

	if (localAudio.value && playbackMode.value === 'local') {
		localAudio.value.pause();
		isPlaying.value = false;
		uiPlaying.value = false;
		isLocked.value = false;
		return;
	}

	if (audioContext.value && isStreaming.value) {
		try {
			await audioContext.value.suspend();
			isPlaying.value = false;
			uiPlaying.value = false;
			playbackMode.value = 'streaming';
		} finally {
			isLocked.value = false;
		}
		return;
	}

	isPlaying.value = false;
	uiPlaying.value = false;
	isLocked.value = false;
};

const appendPcmChunk = (payload: StreamAudioEvent) => {
	const context = audioContext.value;
	if (!context || !payload.data) {
		return;
	}

	const pcmBytes = base64ToUint8Array(payload.data);
	const audioBuffer = pcm16ToAudioBuffer(context, pcmBytes, payload.sampleRate || PCM_SAMPLE_RATE, payload.channels || PCM_CHANNELS);

	if (!audioBuffer) {
		return;
	}

	const source = context.createBufferSource();
	source.buffer = audioBuffer;
	source.connect(context.destination);

	const startAt = Math.max(nextPlaybackTime.value, context.currentTime);
	nextPlaybackTime.value = startAt + audioBuffer.duration;
	activeSourceCount.value += 1;

	source.onended = () => {
		activeSourceCount.value = Math.max(activeSourceCount.value - 1, 0);
		if (streamCompleted.value && activeSourceCount.value === 0) {
			finalizeStreamingPlayback();
		}
	};

	source.start(startAt);
};

function base64ToUint8Array(base64: string) {
	const bytes = atob(base64);
	return Uint8Array.from(bytes, (char) => char.charCodeAt(0));
}

function pcm16ToAudioBuffer(context: AudioContext, pcmBytes: Uint8Array, sampleRate: number, channels: number) {
	if (!pcmBytes.length) {
		return null;
	}

	const bytesPerSample = PCM_BITS_PER_SAMPLE / 8;
	const frameCount = Math.floor(pcmBytes.byteLength / bytesPerSample / channels);
	if (!frameCount) {
		return null;
	}

	const view = new DataView(pcmBytes.buffer, pcmBytes.byteOffset, pcmBytes.byteLength);
	const buffer = context.createBuffer(channels, frameCount, sampleRate);

	for (let channel = 0; channel < channels; channel++) {
		const channelData = buffer.getChannelData(channel);
		for (let frame = 0; frame < frameCount; frame++) {
			const sampleIndex = (frame * channels + channel) * bytesPerSample;
			channelData[frame] = view.getInt16(sampleIndex, true) / 32768;
		}
	}

	return buffer;
}

function isAbortError(error: unknown) {
	return error instanceof DOMException && error.name === 'AbortError';
}

function resolveErrorMessage(error: unknown, fallback: string) {
	if (error instanceof Error && error.message) {
		return error.message;
	}

	if (error && typeof error === 'object') {
		if ('msg' in error && typeof error.msg === 'string') {
			return error.msg;
		}
		if ('message' in error && typeof error.message === 'string') {
			return error.message;
		}
	}

	return fallback;
}

const cleanupStreamingAudio = async () => {
	clearStreamCompleteTimer();
	streamController.value?.abort();
	streamController.value = null;

	// 结束实时语音合成会话（已结束的会话会忽略错误）
	if (ttsSessionId.value) {
		const sessionId = ttsSessionId.value;
		ttsSessionId.value = null;
		stopRealtimeTtsSession(sessionId).catch(() => undefined);
	}

	if (audioContext.value) {
		try {
			await audioContext.value.close();
		} catch {
			// ignore close errors
		}
		audioContext.value = null;
	}

	isStreaming.value = false;
	streamCompleted.value = false;
	nextPlaybackTime.value = 0;
	activeSourceCount.value = 0;
	if (playbackMode.value === 'streaming') {
		playbackMode.value = 'idle';
	}
	if (!isPlaying.value) {
		uiPlaying.value = false;
	}
};

const cleanupPreviewAudio = () => {
	if (!previewAudio.value) {
		return;
	}

	previewAudio.value.pause();
	previewAudio.value.onended = null;
	previewAudio.value.onerror = null;
	previewAudio.value = null;
	if (playbackMode.value === 'preview') {
		playbackMode.value = 'idle';
	}
};

const cleanupLocalAudio = () => {
	if (localAudio.value) {
		localAudio.value.pause();
		localAudio.value.onended = null;
		localAudio.value.onerror = null;
		localAudio.value = null;
	}

	if (localAudioUrl.value) {
		URL.revokeObjectURL(localAudioUrl.value);
		localAudioUrl.value = null;
	}

	if (playbackMode.value === 'local') {
		playbackMode.value = 'idle';
	}
};

const cleanupAudio = async () => {
	cleanupPreviewAudio();
	cleanupLocalAudio();
	await cleanupStreamingAudio();
	isPlaying.value = false;
	uiPlaying.value = false;
	playbackMode.value = 'idle';
	isLocked.value = false;
};

onUnmounted(() => {
	void cleanupAudio();
});
</script>
