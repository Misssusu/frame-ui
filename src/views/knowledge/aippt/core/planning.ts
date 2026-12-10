import { i18n } from '/@/i18n';
const t = (key: string, params?: Record<string, unknown>) => i18n.global.t(key, params ?? {});
import type { AipptOutline } from '/@/types/aippt';

export const DEFAULT_END_TEXT = '感谢观看';

export interface AipptPlanningValidation {
	valid: boolean;
	actualPageCount: number;
	contentPageCount: number;
	errors: string[];
}

export function createBlankOutline(title = ''): AipptOutline {
	return {
		title,
		coverSubtitle: '',
		endText: DEFAULT_END_TEXT,
		sections: [{ id: createId('section'), title: '新章节', description: '', pages: [createPage()] }],
	};
}

export function validatePlanning(outline: AipptOutline | null | undefined): AipptPlanningValidation {
	const errors: string[] = [];
	if (!outline?.title.trim()) errors.push(t('aippt.enterAPresentationTitle2'));
	if (!outline?.endText?.trim()) errors.push(t('aippt.enterClosingText2'));
	if (!outline?.sections.length) errors.push(t('aippt.atLeastOneChapterIsRequired'));
	let contentPageCount = 0;
	for (const section of outline?.sections ?? []) {
		if (!section.title.trim()) errors.push(t('aippt.enterAChapterTitle'));
		if (!section.pages.length) errors.push(t('aippt.chapterRequiresAtLeastOneContentSlide', { value0: section.title || '未命名' }));
		contentPageCount += section.pages.length;
		for (const page of section.pages) {
			if (!page.title.trim()) errors.push(t('aippt.enterAContentSlideTitle'));
			if (!page.points.length || page.points.some((point) => !point.trim()))
				errors.push(t('aippt.contentSlideRequiresAtLeastOneCompleteKeyPoint', { value0: page.title || '未命名' }));
		}
	}
	const actualPageCount = 3 + (outline?.sections.length ?? 0) + contentPageCount;
	return { valid: errors.length === 0, actualPageCount, contentPageCount, errors: [...new Set(errors)] };
}

function page(id: string, title: string, points: string[]) {
	return { id, title, points };
}

function createPage() {
	return page(createId('page'), '新内容页', ['新要点']);
}

function createId(prefix: string): string {
	return `${prefix}-${crypto.randomUUID()}`;
}
