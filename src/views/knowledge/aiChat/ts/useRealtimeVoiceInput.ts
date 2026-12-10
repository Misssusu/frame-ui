import { i18n } from '/@/i18n';
import { ref } from 'vue';
import {
	appendRealtimeAudioChunk,
	startRealtimeAudioSession,
	stopRealtimeAudioSession,
	subscribeRealtimeAudioEvents,
	uploadSyncAudio,
} from '/@/api/knowledge/aiChatAudio';
import { appendPreviewMockText, isPreviewMode, showPreviewMockMessage } from '/@/views/knowledge/utils/previewMock';
import { usePcmRecorder } from './usePcmRecorder';
import { resolveDefaultVoiceModel, VOICE_TYPE_ASR } from './voiceModel';
import type { VoiceRecognitionModel } from '/@/types/knowledge/chat';

type UseRealtimeVoiceInputOptions = {
	getInput: () => string;
	setInput: (value: string) => void;
	onError: (message: string) => void;
	onAutoStop?: (message: string) => void;
};

type VoiceInputMode = 'idle' | 'local' | 'realtime';

const MAX_VOICE_RECORDING_SECONDS = 30;
const MAX_VOICE_RECORDING_MS = MAX_VOICE_RECORDING_SECONDS * 1000;

const toBase64AudioChunk = (chunk: Int16Array) => {
	return btoa(new Uint8Array(chunk.buffer).reduce((acc, item) => acc + String.fromCharCode(item), ''));
};

const getRecognitionText = (payload: any) => {
	if (!payload) {
		return '';
	}

	if (typeof payload === 'string') {
		try {
			const parsed = JSON.parse(payload);
			return parsed?.text || parsed?.transcript || payload;
		} catch {
			return payload;
		}
	}

	return payload.text || payload.transcript || '';
};

const getErrorMessage = (error: unknown, fallback: string) => {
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

export function useRealtimeVoiceInput(options: UseRealtimeVoiceInputOptions) {
	const recorder = usePcmRecorder();
	const currentVoiceModel = ref<VoiceRecognitionModel | null>(null);
	const isVoiceRecording = ref(false);
	const isVoiceProcessing = ref(false);
	const voiceStatusText = ref('');
	const voiceInputMode = ref<VoiceInputMode>('idle');
	const voiceBaseText = ref('');
	const committedSpeechText = ref('');
	const partialSpeechText = ref('');
	const realtimeAbortController = ref<AbortController | null>(null);
	const realtimeSessionId = ref('');
	const chunkSeq = ref(0);
	const voiceLimitTimer = ref<number | null>(null);
	let appendQueue: Promise<void> = Promise.resolve();
	let realtimeRunId = 0;

	const syncInput = () => {
		options.setInput(`${voiceBaseText.value}${committedSpeechText.value}${partialSpeechText.value}`);
	};

	const clearVoiceLimitTimer = () => {
		if (voiceLimitTimer.value !== null) {
			window.clearTimeout(voiceLimitTimer.value);
			voiceLimitTimer.value = null;
		}
	};

	const handleVoiceLimitReached = () => {
		if (!isVoiceRecording.value) {
			return;
		}

		const message = i18n.global.t('aiChatUi.speechRecognitionReachedTheP0SecondLimitAndStopped', { p0: MAX_VOICE_RECORDING_SECONDS });
		voiceStatusText.value = message;
		options.onAutoStop?.(message);
		if (voiceInputMode.value === 'local') {
			void stopLocalVoice();
			return;
		}

		void stopRealtimeVoice();
	};

	const startVoiceLimitTimer = () => {
		clearVoiceLimitTimer();
		voiceLimitTimer.value = window.setTimeout(handleVoiceLimitReached, MAX_VOICE_RECORDING_MS);
	};

	const resetRealtimeState = () => {
		realtimeRunId += 1;
		clearVoiceLimitTimer();
		realtimeAbortController.value?.abort();
		realtimeAbortController.value = null;
		realtimeSessionId.value = '';
		chunkSeq.value = 0;
		appendQueue = Promise.resolve();
		isVoiceRecording.value = false;
		isVoiceProcessing.value = false;
		voiceInputMode.value = 'idle';
		voiceStatusText.value = '';
	};

	const resolveVoiceModel = async () => {
		if (currentVoiceModel.value) {
			return currentVoiceModel.value;
		}

		currentVoiceModel.value = (await resolveDefaultVoiceModel(VOICE_TYPE_ASR)) as VoiceRecognitionModel | null;
		return currentVoiceModel.value;
	};

	const stopRealtimeVoice = async () => {
		if (recorder.isRecording.value) {
			await recorder.stop();
		}

		await appendQueue.catch(() => undefined);

		if (realtimeSessionId.value) {
			await stopRealtimeAudioSession(realtimeSessionId.value).catch(() => undefined);
		}

		resetRealtimeState();
	};

	const handleRealtimeError = (message: string) => {
		options.onError(message);
		void stopRealtimeVoice();
	};

	const queueRealtimeChunk = (chunk: Int16Array) => {
		if (!realtimeSessionId.value) {
			return;
		}

		appendQueue = appendQueue
			.then(async () => {
				chunkSeq.value += 1;
				await appendRealtimeAudioChunk(realtimeSessionId.value, {
					audio: toBase64AudioChunk(chunk),
					seq: chunkSeq.value,
				});
			})
			.catch((error) => {
				const message = error instanceof Error ? error.message : i18n.global.t('aiChatUi.cannotUploadRealtimeAudioChunk');
				handleRealtimeError(message);
			});
	};

	const startRealtimeVoice = async (model: VoiceRecognitionModel, baseText?: string) => {
		const runId = realtimeRunId + 1;
		realtimeRunId = runId;
		voiceBaseText.value = typeof baseText === 'string' ? baseText : options.getInput();
		committedSpeechText.value = '';
		partialSpeechText.value = '';
		syncInput();

		const { data } = await startRealtimeAudioSession({
			modelName: model.modelName,
			provider: model.provider,
		});

		const sessionId = data.sessionId;
		if (runId !== realtimeRunId) {
			if (sessionId) {
				await stopRealtimeAudioSession(sessionId).catch(() => undefined);
			}
			return;
		}

		realtimeSessionId.value = sessionId;
		const abortController = new AbortController();
		realtimeAbortController.value = abortController;
		isVoiceRecording.value = true;
		voiceInputMode.value = 'realtime';
		voiceStatusText.value = i18n.global.t('aiChatUi.recordingAndTranscribingInRealtime');

		void subscribeRealtimeAudioEvents(realtimeSessionId.value, {
			signal: abortController.signal,
			onText(payload) {
				partialSpeechText.value = getRecognitionText(payload);
				syncInput();
			},
			onCompleted(payload) {
				const transcript = getRecognitionText(payload) || partialSpeechText.value;
				if (transcript) {
					committedSpeechText.value += transcript;
				}
				partialSpeechText.value = '';
				syncInput();
			},
			onDone() {
				if (!abortController.signal.aborted) {
					voiceStatusText.value = '';
				}
			},
			onError(message) {
				if (abortController.signal.aborted) {
					return;
				}
				handleRealtimeError(message || i18n.global.t('aiChatUi.realtimeTranscriptionFailed'));
			},
		}).catch((error) => {
			if (abortController.signal.aborted) {
				return;
			}
			const message = error instanceof Error ? error.message : i18n.global.t('aiChatUi.realtimeTranscriptionFailed');
			handleRealtimeError(message);
		});

		try {
			await recorder.start((chunk) => {
				queueRealtimeChunk(chunk);
			});
			if (runId !== realtimeRunId || !isVoiceRecording.value || !realtimeSessionId.value) {
				if (recorder.isRecording.value) {
					await recorder.stop();
				}
				return;
			}
			startVoiceLimitTimer();
		} catch (error) {
			await stopRealtimeVoice();
			throw error;
		}
	};

	const startLocalVoice = async (baseText?: string) => {
		const runId = realtimeRunId + 1;
		realtimeRunId = runId;
		voiceBaseText.value = typeof baseText === 'string' ? baseText : options.getInput();

		await recorder.start();
		if (runId !== realtimeRunId) {
			if (recorder.isRecording.value) {
				await recorder.stop();
			}
			return;
		}

		isVoiceRecording.value = true;
		voiceInputMode.value = 'local';
		voiceStatusText.value = i18n.global.t('aiChatUi.recordingTranscriptionStartsWhenYouStop');
		startVoiceLimitTimer();
	};

	const stopLocalVoice = async () => {
		const runId = realtimeRunId;
		clearVoiceLimitTimer();
		isVoiceRecording.value = false;
		isVoiceProcessing.value = true;
		voiceStatusText.value = i18n.global.t('aiChatUi.transcribingAudio');

		try {
			const audioBlob = await recorder.stop();
			if (runId !== realtimeRunId) {
				return;
			}

			if (audioBlob.size <= 44) {
				throw new Error(i18n.global.t('aiChatUi.noValidAudioRecorded'));
			}

			const { data } = await uploadSyncAudio(await audioBlob.arrayBuffer(), currentVoiceModel.value?.name);
			if (runId !== realtimeRunId) {
				return;
			}

			const transcript = getRecognitionText(data);
			if (!transcript.trim()) {
				throw new Error(i18n.global.t('aiChatUi.transcriptionReturnedNoValidResult'));
			}

			options.setInput(`${voiceBaseText.value}${transcript}`);
		} catch (error) {
			if (runId === realtimeRunId) {
				options.onError(getErrorMessage(error, i18n.global.t('aiChatUi.transcriptionFailed')));
			}
		} finally {
			if (runId === realtimeRunId) {
				resetRealtimeState();
			}
		}
	};

	const handleVoiceButtonClick = async (baseText?: string) => {
		if (isVoiceProcessing.value) {
			return;
		}

		if (isVoiceRecording.value) {
			if (voiceInputMode.value === 'local') {
				await stopLocalVoice();
				return;
			}

			await stopRealtimeVoice();
			return;
		}

		if (isPreviewMode) {
			const currentText = typeof baseText === 'string' ? baseText : options.getInput();
			options.setInput(appendPreviewMockText(currentText));
			showPreviewMockMessage(i18n.global.t('aiChatUi.speechRecognition'));
			return;
		}

		isVoiceProcessing.value = true;
		try {
			const model = await resolveVoiceModel();
			if (model && model.provider !== 'DeepSeek') {
				await startRealtimeVoice(model, baseText);
				return;
			}

			await startLocalVoice(baseText);
		} catch (error) {
			options.onError(getErrorMessage(error, i18n.global.t('aiChatUi.cannotStartRecording')));
		} finally {
			isVoiceProcessing.value = false;
		}
	};

	const cleanupRealtimeVoice = async () => {
		await stopRealtimeVoice();
		currentVoiceModel.value = null;
		committedSpeechText.value = '';
		partialSpeechText.value = '';
		voiceBaseText.value = '';
	};

	return {
		currentVoiceModel,
		isVoiceRecording,
		isVoiceProcessing,
		voiceStatusText,
		handleVoiceButtonClick,
		cleanupRealtimeVoice,
	};
}
