import type { RagTraceEvent, RagTraceState } from './ragTrace';
import { reduceRagTraceEvent } from './ragTrace';

export const useRagTrace = () => {
	const traceStates = shallowRef<Record<string, RagTraceState>>({});

	const applyEvent = (messageKey: string, event: RagTraceEvent) => {
		if (!messageKey || !event?.traceId) return;
		traceStates.value = {
			...traceStates.value,
			[messageKey]: reduceRagTraceEvent(traceStates.value[messageKey], event),
		};
	};

	const complete = (messageKey?: string | number | null) => {
		const key = String(messageKey ?? '');
		const current = traceStates.value[key];
		if (!key || !current || current.status !== 'running') return;
		traceStates.value = {
			...traceStates.value,
			[key]: {
				...current,
				status: 'completed',
				updatedAt: Date.now(),
			},
		};
	};

	const finishWithStatus = (messageKey: string | number | null | undefined, status: 'failed' | 'interrupted') => {
		const key = String(messageKey ?? '');
		const current = traceStates.value[key];
		if (!key || !current || current.status !== 'running') return;
		traceStates.value = {
			...traceStates.value,
			[key]: {
				...current,
				status,
				updatedAt: Date.now(),
			},
		};
	};

	const remove = (messageKey?: string | number | null) => {
		const key = String(messageKey ?? '');
		if (!key || !traceStates.value[key]) return;
		const next = { ...traceStates.value };
		delete next[key];
		traceStates.value = next;
	};

	const clear = () => {
		traceStates.value = {};
	};

	return {
		traceStates,
		applyEvent,
		complete,
		fail: (messageKey?: string | number | null) => finishWithStatus(messageKey, 'failed'),
		interrupt: (messageKey?: string | number | null) => finishWithStatus(messageKey, 'interrupted'),
		remove,
		clear,
	};
};
