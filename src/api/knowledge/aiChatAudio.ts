import { fetchEventSource } from '@microsoft/fetch-event-source';
import request, { CommonHeaderEnum } from '/@/utils/request';
import other from '/@/utils/other';
import { Session } from '/@/utils/storage';

export interface RealtimeAudioStartPayload {
	modelName?: string;
	provider?: string;
}

export interface RealtimeAudioAppendPayload {
	audio: string;
	seq: number;
}

export function uploadSyncAudio(data: ArrayBuffer, modelName?: string) {
	return request<string>({
		url: '/knowledge/chat/audio',
		params: { modelName },
		timeout: 120000,
		method: 'post',
		data,
		headers: {
			[CommonHeaderEnum.ENC_FLAG]: 'false',
			'Content-Type': 'application/octet-stream',
		},
	});
}

export function startRealtimeAudioSession(data: RealtimeAudioStartPayload) {
	return request({
		url: '/knowledge/chat/audio/realtime/start',
		method: 'post',
		data,
	});
}

export function appendRealtimeAudioChunk(sessionId: string, data: RealtimeAudioAppendPayload) {
	return request({
		url: `/knowledge/chat/audio/realtime/${sessionId}/append`,
		method: 'post',
		data,
	});
}

export function stopRealtimeAudioSession(sessionId: string) {
	return request({
		url: `/knowledge/chat/audio/realtime/${sessionId}`,
		method: 'delete',
	});
}

type RealtimeAudioEventHandlers = {
	onText?: (payload: any) => void;
	onCompleted?: (payload: any) => void;
	onDone?: (payload: any) => void;
	onError?: (message: string) => void;
	signal?: AbortSignal;
};

export function subscribeRealtimeAudioEvents(sessionId: string, handlers: RealtimeAudioEventHandlers) {
	return fetchEventSource(
		`${request.defaults.baseURL}${other.adaptationUrl(`/knowledge/chat/audio/realtime/${sessionId}/events`)}`,
		{
			method: 'GET',
			headers: {
				Authorization: `Bearer ${Session.getToken()}`,
				'TENANT-ID': Session.getTenant(),
			},
			signal: handlers.signal,
			openWhenHidden: true,
			async onopen(response) {
				const contentType = response.headers.get('content-type') || '';
				if (!response.ok || !contentType.includes('text/event-stream')) {
					throw new Error('实时识别事件流连接失败');
				}
			},
			onmessage(event) {
				const payload = event.data ? JSON.parse(event.data) : {};
				if (event.event === 'text') handlers.onText?.(payload);
				if (event.event === 'completed') handlers.onCompleted?.(payload);
				if (event.event === 'done') handlers.onDone?.(payload);
				if (event.event === 'recognition-error') handlers.onError?.(payload.message || '实时识别失败');
			},
			onerror(error) {
				handlers.onError?.(error instanceof Error ? error.message : '实时识别连接异常');
				throw error;
			},
		},
	);
}

export interface RealtimeTtsStartPayload {
	modelName?: string;
	provider?: string;
	voice?: string;
	speechRate?: number;
	volume?: number;
	pitchRate?: number;
	mode?: string;
}

export function startRealtimeTtsSession(data: RealtimeTtsStartPayload) {
	return request({
		url: '/knowledge/chat/audio/tts/realtime/start',
		method: 'post',
		data,
	});
}

export function appendRealtimeTtsText(sessionId: string, data: { text: string }) {
	return request({
		url: `/knowledge/chat/audio/tts/realtime/${sessionId}/append`,
		method: 'post',
		data,
	});
}

export function stopRealtimeTtsSession(sessionId: string) {
	return request({
		url: `/knowledge/chat/audio/tts/realtime/${sessionId}`,
		method: 'delete',
	});
}

type RealtimeTtsEventHandlers = {
	onOpen?: () => void;
	onAudio?: (payload: any) => void;
	onCompleted?: (payload: any) => void;
	onDone?: (payload: any) => void;
	onError?: (message: string) => void;
	signal?: AbortSignal;
};

export function subscribeRealtimeTtsEvents(sessionId: string, handlers: RealtimeTtsEventHandlers) {
	return fetchEventSource(
		`${request.defaults.baseURL}${other.adaptationUrl(`/knowledge/chat/audio/tts/realtime/${sessionId}/events`)}`,
		{
			method: 'GET',
			headers: {
				Authorization: `Bearer ${Session.getToken()}`,
				'TENANT-ID': Session.getTenant(),
			},
			signal: handlers.signal,
			openWhenHidden: true,
			async onopen(response) {
				const contentType = response.headers.get('content-type') || '';
				if (!response.ok || !contentType.includes('text/event-stream')) {
					throw new Error('实时语音合成事件流连接失败');
				}
				handlers.onOpen?.();
			},
			onmessage(event) {
				const payload = event.data ? JSON.parse(event.data) : {};
				if (event.event === 'audio') handlers.onAudio?.(payload);
				if (event.event === 'completed') handlers.onCompleted?.(payload);
				if (event.event === 'done') handlers.onDone?.(payload);
				if (event.event === 'synthesis-error') handlers.onError?.(payload.message || '实时语音合成失败');
			},
			onerror(error) {
				handlers.onError?.(error instanceof Error ? error.message : '实时语音合成连接异常');
				throw error;
			},
		},
	);
}
