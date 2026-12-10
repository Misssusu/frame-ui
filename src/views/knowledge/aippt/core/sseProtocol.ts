import { i18n } from '/@/i18n';
const t = (key: string, params?: Record<string, unknown>) => i18n.global.t(key, params ?? {});
import type { AipptSseEventType } from '/@/types/aippt';

export interface AipptRawSseMessage {
	event: string;
	data: string;
}

export interface AipptParsedSseEnvelope {
	type: AipptSseEventType;
	data: unknown;
}

export class AipptSseProtocolError extends Error {
	readonly code: 'INVALID_EVENT' | 'EVENT_TYPE_MISMATCH';

	constructor(code: 'INVALID_EVENT' | 'EVENT_TYPE_MISMATCH', message: string) {
		super(message);
		this.name = 'AipptSseProtocolError';
		this.code = code;
	}
}

export function parseAipptSseEnvelope(message: AipptRawSseMessage): AipptParsedSseEnvelope {
	let value: unknown;
	try {
		value = JSON.parse(message.data) as unknown;
	} catch {
		throw new AipptSseProtocolError('INVALID_EVENT', t('aippt.theGenerationServiceReturnedAnEventThatCannotBe'));
	}
	if (!isRecord(value) || !isEventType(value.type) || !isTimestamp(value.timestamp) || !('data' in value)) {
		throw new AipptSseProtocolError('INVALID_EVENT', t('aippt.theGenerationServiceReturnedAnInvalidEvent'));
	}
	if (message.event !== value.type) throw new AipptSseProtocolError('EVENT_TYPE_MISMATCH', t('aippt.generationEventTypesDoNotMatch'));
	return { type: value.type, data: value.data };
}

function isRecord(value: unknown): value is Record<string, unknown> {
	return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function isEventType(value: unknown): value is AipptSseEventType {
	return ['OUTLINE_CHUNK', 'OUTLINE_DONE', 'SLIDES_CHUNK', 'CONTENT_PAGE_READY', 'SLIDE_READY', 'GENERATION_DONE', 'ERROR'].includes(String(value));
}

function isTimestamp(value: unknown): boolean {
	return (typeof value === 'number' && Number.isFinite(value) && value >= 0) || (typeof value === 'string' && /^\d+$/.test(value));
}
