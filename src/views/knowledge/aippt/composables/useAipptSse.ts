import { i18n } from '/@/i18n';
const t = (key: string, params?: Record<string, unknown>) => i18n.global.t(key, params ?? {});
import { fetchEventSource } from '@microsoft/fetch-event-source';
import { onUnmounted, readonly, shallowRef } from 'vue';
import request, { CommonHeaderEnum } from '/@/utils/request';
import other from '/@/utils/other';
import { Session } from '/@/utils/storage';
import type {
	AipptContentPageProgress,
	AipptErrorResult,
	AipptGenerationDoneResult,
	AipptOutlineDoneResult,
	AipptOutlineGenerateDTO,
	AipptSlide,
	AipptSlidesGenerateDTO,
	AipptSseEventType,
} from '/@/types/aippt';
import { parseAipptSseEnvelope } from '../core/sseProtocol';
import { parseAipptSlide } from '../core/slideModel';
import { outlineToMarkdown } from '../core/outlineTextAnalysis';
import { buildPreviewSlides, createPreviewOutline } from '../mock/previewData';
import { isPreviewMode } from '../../utils/previewMock';
import {
	createAipptSseLifecycle,
	markAipptSseDone,
	markAipptSseError,
	markAipptSseUserCancelled,
	resolveAipptSseLifecycle,
	type AipptSseLifecycleState,
} from '../core/sseLifecycle';

interface OutlineStreamHandlers {
	onChunk: (chunk: string) => void;
	onDone: (result: AipptOutlineDoneResult) => void;
}

interface SlidesStreamHandlers {
	onChunk: (chunk: string) => void;
	onContentPage: (progress: AipptContentPageProgress) => void;
	onSlide: (slide: AipptSlide) => void;
	onDone: (result: AipptGenerationDoneResult) => void;
}

interface StreamDefinition {
	path: string;
	body: AipptOutlineGenerateDTO | AipptSlidesGenerateDTO;
	doneType: 'OUTLINE_DONE' | 'GENERATION_DONE';
	allowedTypes: AipptSseEventType[];
	onEvent: (type: AipptSseEventType, data: unknown) => void;
}

export class AipptSseError extends Error {
	readonly code: string;

	constructor(code: string, message: string) {
		super(message);
		this.name = 'AipptSseError';
		this.code = code;
	}
}

export class AipptSseCancelledError extends Error {
	constructor() {
		super(t('aippt.generationCanceled'));
		this.name = 'AipptSseCancelledError';
	}
}

export function useAipptSse() {
	const running = shallowRef(false);
	let controller: AbortController | null = null;
	let currentLifecycle: AipptSseLifecycleState | null = null;

	async function generateOutline(dto: AipptOutlineGenerateDTO, handlers: OutlineStreamHandlers): Promise<void> {
		if (isPreviewMode) return generatePreviewOutline(dto, handlers);
		return stream({
			path: '/knowledge/aippt/generate/outline/stream',
			body: dto,
			doneType: 'OUTLINE_DONE',
			allowedTypes: ['OUTLINE_CHUNK', 'OUTLINE_DONE', 'ERROR'],
			onEvent(type, data) {
				if (type === 'OUTLINE_CHUNK') handlers.onChunk(readChunk(data));
				if (type === 'OUTLINE_DONE') handlers.onDone(readOutlineDone(data));
			},
		});
	}

	async function generateSlides(dto: AipptSlidesGenerateDTO, handlers: SlidesStreamHandlers): Promise<void> {
		if (isPreviewMode) return generatePreviewSlides(dto, handlers);
		return stream({
			path: '/knowledge/aippt/generate/slides/stream',
			body: dto,
			doneType: 'GENERATION_DONE',
			allowedTypes: ['SLIDES_CHUNK', 'CONTENT_PAGE_READY', 'SLIDE_READY', 'GENERATION_DONE', 'ERROR'],
			onEvent(type, data) {
				if (type === 'SLIDES_CHUNK') handlers.onChunk(readChunk(data));
				if (type === 'CONTENT_PAGE_READY') handlers.onContentPage(readContentPageProgress(data));
				if (type === 'SLIDE_READY') handlers.onSlide(readSlide(data));
				if (type === 'GENERATION_DONE') handlers.onDone(readGenerationDone(data));
			},
		});
	}

	async function generatePreviewOutline(dto: AipptOutlineGenerateDTO, handlers: OutlineStreamHandlers): Promise<void> {
		const mockController = beginPreviewStream();
		try {
			const outline = createPreviewOutline(dto);
			const outlineText = outlineToMarkdown(outline);
			const lines = outlineText.split('\n');
			for (let index = 0; index < lines.length; index += 6) {
				await previewDelay(210, mockController.signal);
				const chunk = `${index ? '\n' : ''}${lines.slice(index, index + 6).join('\n')}`;
				handlers.onChunk(chunk);
			}
			handlers.onDone({ outlineText });
		} catch (error: unknown) {
			if (mockController.signal.aborted) throw new AipptSseCancelledError();
			throw error;
		} finally {
			endPreviewStream(mockController);
		}
	}

	async function generatePreviewSlides(dto: AipptSlidesGenerateDTO, handlers: SlidesStreamHandlers): Promise<void> {
		const mockController = beginPreviewStream();
		try {
			const slides = buildPreviewSlides(dto.outline);
			const contentSlides = slides.filter((slide) => slide.type === 'CONTENT');
			let completedContentPages = 0;
			for (const slide of slides) {
				await previewDelay(130, mockController.signal);
				handlers.onChunk(t('aippt.slide', { value0: slide.index > 1 ? '\n' : '', value1: slide.index, value2: slide.title }));
				if (slide.type === 'CONTENT') {
					completedContentPages += 1;
					handlers.onContentPage({ completed: completedContentPages, total: contentSlides.length, slide });
				}
				handlers.onSlide(slide);
			}
			handlers.onDone({
				projectId: dto.projectId,
				templateId: dto.templateId,
				templateVersion: dto.templateVersion,
				total: slides.length,
			});
		} catch (error: unknown) {
			if (mockController.signal.aborted) throw new AipptSseCancelledError();
			throw error;
		} finally {
			endPreviewStream(mockController);
		}
	}

	function beginPreviewStream(): AbortController {
		if (running.value || controller) throw new AipptSseError('GENERATION_IN_PROGRESS', t('aippt.aGenerationTaskIsAlreadyRunning'));
		const mockController = new AbortController();
		controller = mockController;
		running.value = true;
		return mockController;
	}

	function endPreviewStream(mockController: AbortController): void {
		if (controller === mockController) controller = null;
		running.value = false;
	}

	async function stream(definition: StreamDefinition): Promise<void> {
		if (running.value || controller) throw new AipptSseError('GENERATION_IN_PROGRESS', t('aippt.aGenerationTaskIsAlreadyRunning'));

		controller = new AbortController();
		const lifecycle = createAipptSseLifecycle();
		currentLifecycle = lifecycle;
		running.value = true;
		const currentController = controller;

		try {
			try {
				await fetchEventSource(buildUrl(definition.path), {
					method: 'POST',
					headers: buildHeaders(),
					body: JSON.stringify(definition.body),
					signal: currentController.signal,
					openWhenHidden: true,
					async onopen(response) {
						if (!response.ok) throw new AipptSseError(`HTTP_${response.status}`, t('aippt.generationRequestFailed', { value0: response.status }));
						const contentType = response.headers.get('content-type')?.toLowerCase() ?? '';
						if (!contentType.startsWith('text/event-stream'))
							throw new AipptSseError('INVALID_CONTENT_TYPE', t('aippt.theGenerationServiceDidNotReturnAnEventStream'));
					},
					onmessage(message) {
						if (lifecycle.terminalReceived) return;
						const envelope = parseAipptSseEnvelope(message);
						if (!definition.allowedTypes.includes(envelope.type)) {
							throw new AipptSseError('UNEXPECTED_EVENT', t('aippt.theGenerationServiceReturnedAnEventForADifferent'));
						}
						if (envelope.type === 'ERROR') {
							const error = readServerError(envelope.data);
							markAipptSseError(lifecycle, new AipptSseError(error.code, error.message));
							currentController.abort();
							return;
						}
						definition.onEvent(envelope.type, envelope.data);
						if (envelope.type === definition.doneType) {
							markAipptSseDone(lifecycle);
							currentController.abort();
						}
					},
					onclose() {
						if (!lifecycle.terminalReceived && !lifecycle.userCancelled) {
							throw new AipptSseError('STREAM_CLOSED', t('aippt.theGenerationConnectionClosedEarlyGenerateAgainManually'));
						}
					},
					onerror(error) {
						throw error;
					},
				});
			} catch (error: unknown) {
				if (!lifecycle.internalAbort && !lifecycle.userCancelled) throw error;
			}
			const outcome = resolveAipptSseLifecycle(lifecycle);
			if (outcome === 'cancelled') throw new AipptSseCancelledError();
		} finally {
			if (controller === currentController) controller = null;
			if (currentLifecycle === lifecycle) currentLifecycle = null;
			running.value = false;
		}
	}

	function cancel(): void {
		if (isPreviewMode) {
			controller?.abort();
			return;
		}
		if (!controller || !currentLifecycle) return;
		markAipptSseUserCancelled(currentLifecycle);
		controller.abort();
	}

	onUnmounted(cancel);

	return { running: readonly(running), generateOutline, generateSlides, cancel };
}

function previewDelay(duration: number, signal: AbortSignal): Promise<void> {
	return new Promise((resolve, reject) => {
		if (signal.aborted) {
			reject(new AipptSseCancelledError());
			return;
		}
		const handleAbort = () => {
			window.clearTimeout(timer);
			reject(new AipptSseCancelledError());
		};
		const timer = window.setTimeout(() => {
			signal.removeEventListener('abort', handleAbort);
			resolve();
		}, duration);
		signal.addEventListener('abort', handleAbort, { once: true });
	});
}

function buildUrl(path: string): string {
	return `${request.defaults.baseURL ?? ''}${other.adaptationUrl(path) ?? path}`;
}

function buildHeaders(): Record<string, string> {
	const headers: Record<string, string> = {
		Accept: 'text/event-stream',
		'Content-Type': 'application/json',
		[CommonHeaderEnum.ENC_FLAG]: 'true',
	};
	const token = Session.getToken();
	const tenant = Session.getTenant();
	if (token) headers[CommonHeaderEnum.AUTHORIZATION] = `Bearer ${token}`;
	if (tenant) headers[CommonHeaderEnum.TENANT_ID] = String(tenant);
	return headers;
}

function readChunk(value: unknown): string {
	if (!isRecord(value) || typeof value.chunk !== 'string') throw invalidData();
	return value.chunk;
}

function readOutlineDone(value: unknown): AipptOutlineDoneResult {
	if (!isRecord(value) || typeof value.outlineText !== 'string' || !value.outlineText.trim()) throw invalidData();
	return { outlineText: value.outlineText };
}

function readSlide(value: unknown): AipptSlide {
	try {
		return parseAipptSlide(value);
	} catch {
		throw invalidData();
	}
}

function readGenerationDone(value: unknown): AipptGenerationDoneResult {
	if (
		!isRecord(value) ||
		!isId(value.projectId) ||
		!isId(value.templateId) ||
		!isNonNegativeInteger(value.templateVersion) ||
		!isNonNegativeInteger(value.total)
	) {
		throw invalidData();
	}
	return {
		projectId: value.projectId,
		templateId: value.templateId,
		templateVersion: value.templateVersion,
		total: value.total,
	};
}

function readContentPageProgress(value: unknown): AipptContentPageProgress {
	if (
		!isRecord(value) ||
		!isNonNegativeInteger(value.completed) ||
		!isNonNegativeInteger(value.total) ||
		value.completed < 1 ||
		value.completed > value.total
	) {
		throw invalidData();
	}
	const slide = readSlide(value.slide);
	if (slide.type !== 'CONTENT') throw invalidData();
	return { completed: value.completed, total: value.total, slide };
}

function readServerError(value: unknown): AipptErrorResult {
	if (!isRecord(value) || typeof value.code !== 'string' || typeof value.message !== 'string')
		return {
			code: 'GENERATION_ERROR',
			get message() {
				return t('aippt.generationFailedGenerateAgainManually');
			},
		};
	return { code: value.code, message: value.message };
}

function isRecord(value: unknown): value is Record<string, unknown> {
	return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function isId(value: unknown): value is string | number {
	return (typeof value === 'string' && value.length > 0) || (typeof value === 'number' && Number.isFinite(value));
}

function isNonNegativeInteger(value: unknown): value is number {
	return typeof value === 'number' && Number.isInteger(value) && value >= 0;
}

function invalidData(): AipptSseError {
	return new AipptSseError('INVALID_EVENT_DATA', t('aippt.theGenerationServiceReturnedInvalidData'));
}
