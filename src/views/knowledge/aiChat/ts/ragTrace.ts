export type RagTraceStageStatus = 'STARTED' | 'COMPLETED' | 'FAILED';

export interface RagTraceCandidate {
	candidateId: string;
	embeddingId?: string;
	documentId?: string;
	sliceId?: string;
	content: string;
	score?: number;
	recallRank?: number;
	rerankRank?: number;
	rankDelta?: number;
}

export interface RagTraceError {
	code: string;
	message: string;
}

export interface RagTraceEvent {
	version: number;
	traceId: string;
	sequence: number;
	stage: string;
	status: RagTraceStageStatus;
	timestamp: number;
	durationMs?: number;
	data?: Record<string, unknown>;
	error?: RagTraceError;
}

export interface RagTraceState {
	traceId: string;
	events: RagTraceEvent[];
	status: 'running' | 'completed' | 'failed' | 'interrupted';
	updatedAt: number;
}

export const reduceRagTraceEvent = (current: RagTraceState | undefined, event: RagTraceEvent): RagTraceState => {
	const previous = current?.traceId === event.traceId ? current : undefined;
	const previousEvents = previous?.events || [];
	const events = [...previousEvents.filter((item) => item.sequence !== event.sequence), event].sort((left, right) => left.sequence - right.sequence);
	const status = events.some((item) => item.status === 'FAILED')
		? 'failed'
		: previous?.status === 'completed' || previous?.status === 'interrupted'
		? previous.status
		: 'running';

	return {
		traceId: event.traceId,
		events,
		status,
		updatedAt: event.timestamp,
	};
};
