import { i18n } from '/@/i18n';
const t = (key: string, params?: Record<string, unknown>) => i18n.global.t(key, params ?? {});
import type { AipptPageType, AipptSlide, AipptVisualReviewStatus } from '/@/types/aippt';
import { isAipptVisualKind } from './visualKinds';

const PAGE_TYPES: readonly AipptPageType[] = ['COVER', 'CONTENTS', 'TRANSITION', 'CONTENT', 'END'];
const REVIEW_STATUSES: readonly AipptVisualReviewStatus[] = ['NOT_REQUIRED', 'PENDING', 'APPROVED', 'FAILED'];

export function parseSavedAipptSlides(content: string | null): AipptSlide[] {
	if (!content) return [];
	let value: unknown;
	try {
		value = JSON.parse(content);
	} catch {
		throw new Error(t('aippt.savedSlideDataIsNotValidJsonGenerateThe'));
	}
	if (!Array.isArray(value)) throw new Error(t('aippt.savedSlideDataHasAnInvalidStructureGenerateThe'));
	const slides = value.map(parseAipptSlide);
	const indexes = slides.map((slide) => slide.index).sort((left, right) => left - right);
	if (indexes.some((index, position) => index !== position + 1))
		throw new Error(t('aippt.savedSlideNumbersAreNotConsecutiveGenerateThePresentation'));
	return slides;
}

export function parseAipptSlide(value: unknown): AipptSlide {
	if (!isRecord(value) || !Number.isInteger(value.index) || Number(value.index) <= 0 || !isPageType(value.type) || typeof value.title !== 'string') {
		throw invalidSlide();
	}
	if (value.text != null && typeof value.text !== 'string') throw invalidSlide();
	if (value.items != null && (!Array.isArray(value.items) || !value.items.every(isContentItem))) throw invalidSlide();
	const visual = value.visual == null ? undefined : parseVisual(value.visual);
	if (value.type === 'CONTENT' && (!visual || !Array.isArray(value.items) || !value.items.length)) throw invalidSlide();
	if (value.type !== 'CONTENT' && visual) throw invalidSlide();
	return {
		index: Number(value.index),
		type: value.type,
		title: value.title,
		text: value.text as string | null | undefined,
		items: value.items as AipptSlide['items'],
		visual,
	};
}

export function cloneAipptSlide(slide: AipptSlide): AipptSlide {
	return {
		index: slide.index,
		type: slide.type,
		title: slide.title,
		text: slide.text,
		items: slide.items?.map((item) => ({ title: item.title, text: item.text })) ?? slide.items,
		visual: slide.visual
			? {
					kind: slide.visual.kind,
					reason: slide.visual.reason,
					data: slide.visual.data
						? {
								categories: slide.visual.data.categories?.map((item) => ({ ...item })) ?? slide.visual.data.categories,
								series:
									slide.visual.data.series?.map((item) => ({ ...item, values: [...item.values], sourceRefs: [...item.sourceRefs] })) ??
									slide.visual.data.series,
								nodes: slide.visual.data.nodes?.map((item) => ({ ...item })) ?? slide.visual.data.nodes,
								edges: slide.visual.data.edges?.map((item) => ({ ...item })) ?? slide.visual.data.edges,
						  }
						: slide.visual.data,
					syntax: slide.visual.syntax,
					reviewStatus: slide.visual.reviewStatus,
					errorMessage: slide.visual.errorMessage,
					renderedSvg: slide.visual.renderedSvg,
			  }
			: slide.visual,
	};
}

function parseVisual(value: unknown): NonNullable<AipptSlide['visual']> {
	if (!isRecord(value) || !isAipptVisualKind(value.kind) || typeof value.reason !== 'string' || !isReviewStatus(value.reviewStatus)) {
		throw invalidSlide();
	}
	if (value.data != null && !isVisualData(value.data)) throw invalidSlide();
	if (value.syntax != null && typeof value.syntax !== 'string') throw invalidSlide();
	if (value.errorMessage != null && typeof value.errorMessage !== 'string') throw invalidSlide();
	return {
		kind: value.kind,
		reason: value.reason,
		data: value.data as NonNullable<AipptSlide['visual']>['data'],
		syntax: value.syntax as string | null | undefined,
		reviewStatus: value.reviewStatus,
		errorMessage: value.errorMessage as string | null | undefined,
	};
}

function isVisualData(value: unknown): boolean {
	if (!isRecord(value)) return false;
	if (value.categories != null && (!Array.isArray(value.categories) || !value.categories.every(isCategory))) return false;
	if (value.series != null && (!Array.isArray(value.series) || !value.series.every(isSeries))) return false;
	if (value.nodes != null && (!Array.isArray(value.nodes) || !value.nodes.every(isNode))) return false;
	if (value.edges != null && (!Array.isArray(value.edges) || !value.edges.every(isEdge))) return false;
	return true;
}

function isCategory(value: unknown): boolean {
	return isRecord(value) && typeof value.label === 'string' && typeof value.sourceRef === 'string';
}

function isSeries(value: unknown): boolean {
	return (
		isRecord(value) &&
		typeof value.name === 'string' &&
		Array.isArray(value.values) &&
		value.values.every((number) => typeof number === 'number' && Number.isFinite(number)) &&
		Array.isArray(value.sourceRefs) &&
		value.sourceRefs.every((reference) => typeof reference === 'string')
	);
}

function isNode(value: unknown): boolean {
	return (
		isRecord(value) &&
		typeof value.id === 'string' &&
		typeof value.label === 'string' &&
		typeof value.sourceRef === 'string' &&
		(value.detail == null || typeof value.detail === 'string') &&
		(value.group == null || typeof value.group === 'string')
	);
}

function isEdge(value: unknown): boolean {
	return (
		isRecord(value) &&
		typeof value.from === 'string' &&
		typeof value.to === 'string' &&
		typeof value.sourceRef === 'string' &&
		(value.label == null || typeof value.label === 'string')
	);
}

function isContentItem(value: unknown): boolean {
	return isRecord(value) && typeof value.title === 'string' && typeof value.text === 'string';
}

function isPageType(value: unknown): value is AipptPageType {
	return typeof value === 'string' && PAGE_TYPES.includes(value as AipptPageType);
}

function isReviewStatus(value: unknown): value is AipptVisualReviewStatus {
	return typeof value === 'string' && REVIEW_STATUSES.includes(value as AipptVisualReviewStatus);
}

function isRecord(value: unknown): value is Record<string, unknown> {
	return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function invalidSlide(): Error {
	return new Error(t('aippt.invalidSlideDataStructure'));
}
