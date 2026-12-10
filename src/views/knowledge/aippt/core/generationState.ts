import { i18n } from '/@/i18n';
const t = (key: string, params?: Record<string, unknown>) => i18n.global.t(key, params ?? {});
import type { AipptGenerationDoneResult, AipptId, AipptOutline, AipptSlide } from '/@/types/aippt';

export type AipptWizardStage =
	| 'FORM'
	| 'OUTLINE_GENERATING'
	| 'OUTLINE_REVIEW'
	| 'OUTLINE_EDITING'
	| 'SLIDES_GENERATING'
	| 'VISUAL_REVIEW'
	| 'EDITOR';
export type AipptOperation = 'outline' | 'slides';

export interface AipptGenerationState {
	stage: AipptWizardStage;
	activeOperation: AipptOperation | null;
	outlineText: string;
	slidesText: string;
	outline: AipptOutline | null;
	contentPages: AipptSlide[];
	slides: AipptSlide[];
	error: string;
}

export type AipptGenerationAction =
	| { type: 'START_OUTLINE' }
	| { type: 'OUTLINE_CHUNK'; chunk: string }
	| { type: 'OUTLINE_DONE'; outlineText: string }
	| { type: 'APPLY_OUTLINE'; outline: AipptOutline }
	| { type: 'DISCARD_OUTLINE_TEXT' }
	| { type: 'START_SLIDES' }
	| { type: 'SLIDES_CHUNK'; chunk: string }
	| { type: 'CONTENT_PAGE_READY'; slide: AipptSlide }
	| { type: 'SLIDE_READY'; slide: AipptSlide }
	| { type: 'SLIDES_DONE' }
	| { type: 'DOCUMENT_READY' }
	| { type: 'FAIL'; message: string }
	| { type: 'CANCEL' };

export function createGenerationState(stage: AipptWizardStage = 'FORM'): AipptGenerationState {
	return { stage, activeOperation: null, outlineText: '', slidesText: '', outline: null, contentPages: [], slides: [], error: '' };
}

export interface AipptOutlineValidation {
	valid: boolean;
	contentPageCount: number;
	errors: string[];
}

export function validateOutline(outline: AipptOutline | null): AipptOutlineValidation {
	const errors: string[] = [];
	if (!outline) return { valid: false, contentPageCount: 0, errors: [t('aippt.noOutlineGenerated')] };
	if (!outline.title.trim()) errors.push(t('aippt.enterAPresentationTitle2'));
	if (outline.title.trim().length > 255) errors.push(t('aippt.thePresentationTitleMustNotExceed255Characters'));
	if (hasLineBreak(outline.title)) errors.push(t('aippt.thePresentationTitleMustNotContainLineBreaks'));
	if (!outline.sections.length) errors.push(t('aippt.atLeastOneChapterIsRequired'));
	let contentPageCount = 0;
	outline.sections.forEach((section, sectionIndex) => {
		if (!section.title.trim()) errors.push(t('aippt.enterATitleForChapter', { value0: sectionIndex + 1 }));
		if (section.title.trim().length > 255) errors.push(t('aippt.theTitleForChapterMustNotExceed255Characters', { value0: sectionIndex + 1 }));
		if (hasLineBreak(section.title)) errors.push(t('aippt.theTitleForChapterMustNotContainLineBreaks', { value0: sectionIndex + 1 }));
		if (!section.pages.length) errors.push(t('aippt.chapterRequiresAtLeastOneSlide', { value0: sectionIndex + 1 }));
		contentPageCount += section.pages.length;
		section.pages.forEach((page, pageIndex) => {
			if (!page.title.trim()) errors.push(t('aippt.enterATitleForChapterSlide', { value0: sectionIndex + 1, value1: pageIndex + 1 }));
			if (page.title.trim().length > 255)
				errors.push(t('aippt.theTitleForChapterSlideMustNotExceed255', { value0: sectionIndex + 1, value1: pageIndex + 1 }));
			if (hasLineBreak(page.title))
				errors.push(t('aippt.theTitleForChapterSlideMustNotContainLine', { value0: sectionIndex + 1, value1: pageIndex + 1 }));
			if (!page.points.length) errors.push(t('aippt.chapterSlideRequiresAtLeastOneKeyPoint', { value0: sectionIndex + 1, value1: pageIndex + 1 }));
			page.points.forEach((point, pointIndex) => {
				if (!point.trim())
					errors.push(t('aippt.enterKeyPointForChapterSlide', { value0: sectionIndex + 1, value1: pageIndex + 1, value2: pointIndex + 1 }));
				if (point.trim().length > 1000)
					errors.push(
						t('aippt.keyPointForChapterSlideMustNotExceed1000', { value0: sectionIndex + 1, value1: pageIndex + 1, value2: pointIndex + 1 })
					);
				if (hasLineBreak(point))
					errors.push(
						t('aippt.keyPointForChapterSlideMustNotContainLine', { value0: sectionIndex + 1, value1: pageIndex + 1, value2: pointIndex + 1 })
					);
			});
		});
	});
	return { valid: errors.length === 0, contentPageCount, errors };
}

export function normalizeOutline(outline: AipptOutline): AipptOutline {
	return {
		title: outline.title.trim(),
		coverSubtitle: outline.coverSubtitle?.trim() ?? '',
		endText: outline.endText.trim(),
		sections: outline.sections.map((section) => ({
			...section,
			title: section.title.trim(),
			description: section.description?.trim() ?? '',
			pages: section.pages.map((page) => ({
				...page,
				title: page.title.trim(),
				points: page.points.map((point) => point.trim()),
			})),
		})),
	};
}

export function createAipptHandoffKey(userId: string, tenantId: string, projectId: string | number): string {
	return `aippt:handoff:${tenantId}:${userId}:${projectId}`;
}

export interface AipptGenerationDoneExpectation {
	projectId: AipptId;
	templateId: AipptId;
	templateVersion: number;
	slideCount: number;
}

export function validateGenerationDoneSnapshot(
	result: AipptGenerationDoneResult,
	expected: AipptGenerationDoneExpectation,
	slides: readonly AipptSlide[]
): void {
	if (String(result.projectId) !== String(expected.projectId)) throw new Error(t('aippt.theCompletionEventHasADifferentProject'));
	if (String(result.templateId) !== String(expected.templateId) || result.templateVersion !== expected.templateVersion) {
		throw new Error(t('aippt.theCompletionEventHasADifferentTemplate'));
	}
	if (result.total !== expected.slideCount || slides.length !== result.total)
		throw new Error(t('aippt.generationResultsDoNotMatchTheCurrentOutline'));
	const indexes = slides.map((slide) => slide.index).sort((a, b) => a - b);
	if (indexes.some((value, index) => value !== index + 1)) throw new Error(t('aippt.generatedSlideNumbersAreNotConsecutive'));
}

function hasLineBreak(value: string): boolean {
	return /[\r\n\u2028\u2029]/u.test(value);
}

export function reduceGenerationState(state: AipptGenerationState, action: AipptGenerationAction): AipptGenerationState {
	switch (action.type) {
		case 'START_OUTLINE':
			if (state.stage !== 'FORM' && state.stage !== 'OUTLINE_REVIEW' && state.stage !== 'OUTLINE_EDITING') {
				throw new Error(t('aippt.cannotGenerateAnOutlineFromStage', { value0: state.stage }));
			}
			assertIdle(state);
			return { ...state, stage: 'OUTLINE_GENERATING', activeOperation: 'outline', outlineText: '', error: '' };
		case 'OUTLINE_CHUNK':
			assertOperation(state, 'outline');
			return { ...state, outlineText: state.outlineText + action.chunk };
		case 'OUTLINE_DONE':
			assertOperation(state, 'outline');
			return { ...state, stage: 'OUTLINE_REVIEW', activeOperation: null, outlineText: action.outlineText, outline: null, error: '' };
		case 'APPLY_OUTLINE':
			assertStage(state, 'OUTLINE_REVIEW');
			assertIdle(state);
			return { ...state, stage: 'OUTLINE_EDITING', outlineText: '', outline: action.outline, error: '' };
		case 'DISCARD_OUTLINE_TEXT':
			assertStage(state, 'OUTLINE_REVIEW');
			assertIdle(state);
			return { ...createGenerationState('FORM') };
		case 'START_SLIDES':
			assertStage(state, 'OUTLINE_EDITING');
			assertIdle(state);
			return { ...state, stage: 'SLIDES_GENERATING', activeOperation: 'slides', slidesText: '', contentPages: [], slides: [], error: '' };
		case 'SLIDES_CHUNK':
			assertOperation(state, 'slides');
			return { ...state, slidesText: state.slidesText + action.chunk };
		case 'CONTENT_PAGE_READY':
			assertOperation(state, 'slides');
			return { ...state, contentPages: [...state.contentPages, action.slide] };
		case 'SLIDE_READY':
			assertOperation(state, 'slides');
			return { ...state, slides: [...state.slides, action.slide] };
		case 'SLIDES_DONE':
			assertOperation(state, 'slides');
			return { ...state, stage: 'VISUAL_REVIEW', activeOperation: null, error: '' };
		case 'DOCUMENT_READY':
			assertStage(state, 'VISUAL_REVIEW');
			assertIdle(state);
			return { ...state, stage: 'EDITOR', error: '' };
		case 'FAIL':
			if (!state.activeOperation) throw new Error(t('aippt.noGenerationTaskIsRunning'));
			return {
				...state,
				stage: state.activeOperation === 'outline' && !state.outline ? 'FORM' : 'OUTLINE_EDITING',
				activeOperation: null,
				slides: state.activeOperation === 'slides' ? [] : state.slides,
				contentPages: state.activeOperation === 'slides' ? [] : state.contentPages,
				error: action.message,
			};
		case 'CANCEL':
			if (!state.activeOperation) throw new Error(t('aippt.noGenerationTaskCanBeCanceled'));
			return {
				...state,
				stage: state.activeOperation === 'outline' && !state.outline ? 'FORM' : 'OUTLINE_EDITING',
				activeOperation: null,
				outlineText: state.activeOperation === 'outline' ? '' : state.outlineText,
				slides: state.activeOperation === 'slides' ? [] : state.slides,
				contentPages: state.activeOperation === 'slides' ? [] : state.contentPages,
				error: '',
			};
	}
}

function assertIdle(state: AipptGenerationState): void {
	if (state.activeOperation) throw new Error(t('aippt.aGenerationTaskIsAlreadyRunning'));
}

function assertStage(state: AipptGenerationState, expected: AipptWizardStage): void {
	if (state.stage !== expected) throw new Error(t('aippt.cannotPerformThisActionFromStage', { value0: state.stage }));
}

function assertOperation(state: AipptGenerationState, expected: AipptOperation): void {
	if (state.activeOperation !== expected) throw new Error(t('aippt.theCurrentGenerationTaskIsNot', { value0: expected }));
}
