import { i18n } from '/@/i18n';
const t = (key: string, params?: Record<string, unknown>) => i18n.global.t(key, params ?? {});
import type { AipptOutline } from '/@/types/aippt';

export type OutlineTextPageType = 'TRANSITION' | 'CONTENT';

export interface OutlineTextPageSegment {
	pageNumber: number;
	type: OutlineTextPageType;
	startLine: number;
	endLine: number;
	title: string;
}

export interface OutlineTextIssue {
	line: number;
	pageNumber: number;
	message: string;
}

export interface OutlineTextRule {
	id: 'sections' | 'content-pages' | 'page-points' | 'hierarchy';
	label: string;
	passed: boolean;
	detail: string;
}

interface ParsedPage {
	title: string;
	points: string[];
}

interface ParsedSection {
	title: string;
	description: string;
	pages: ParsedPage[];
}

export interface OutlineTextAnalysis {
	source: string;
	valid: boolean;
	sectionCount: number;
	contentPageCount: number;
	totalPageCount: number;
	endPageNumber: number;
	segments: OutlineTextPageSegment[];
	issues: OutlineTextIssue[];
	rules: OutlineTextRule[];
	sections: ParsedSection[];
}

export function analyzeOutlineText(source: string): OutlineTextAnalysis {
	const lines = source.split(/\r?\n/u);
	const sections: ParsedSection[] = [];
	const segments: OutlineTextPageSegment[] = [];
	const issues: OutlineTextIssue[] = [];
	const issueKeys: string[] = [];
	let currentSection: ParsedSection | null = null;
	let currentPage: ParsedPage | null = null;
	let currentPageNumber = 2;

	function addIssue(line: number, key: string): void {
		issueKeys.push(key);
		issues.push({ line, pageNumber: Math.max(3, currentPageNumber), message: t(key) });
	}

	lines.forEach((rawLine, index) => {
		const lineNumber = index + 1;
		const line = rawLine.trim();
		if (!line) return;
		if (line.startsWith('## ')) {
			currentSection = { title: line.slice(3).trim(), description: '', pages: [] };
			sections.push(currentSection);
			currentPage = null;
			currentPageNumber += 1;
			segments.push({ pageNumber: currentPageNumber, type: 'TRANSITION', startLine: lineNumber, endLine: lineNumber, title: currentSection.title });
			if (!currentSection.title) addIssue(lineNumber, 'aippt.enterAChapterTitle');
			return;
		}
		if (line.startsWith('> ')) {
			if (!currentSection || currentPage) {
				addIssue(lineNumber, 'aippt.theChapterSummaryMustFollowTheChapterTitle');
				return;
			}
			currentSection.description = line.slice(2).trim();
			if (!currentSection.description) addIssue(lineNumber, 'aippt.enterAChapterSummary');
			return;
		}
		if (line.startsWith('### ')) {
			if (!currentSection) {
				addIssue(lineNumber, 'aippt.aChapterIsRequiredBeforeTheSlide');
				return;
			}
			currentPage = { title: line.slice(4).trim(), points: [] };
			currentSection.pages.push(currentPage);
			currentPageNumber += 1;
			segments.push({ pageNumber: currentPageNumber, type: 'CONTENT', startLine: lineNumber, endLine: lineNumber, title: currentPage.title });
			if (!currentPage.title) addIssue(lineNumber, 'aippt.enterASlideTitle');
			return;
		}
		if (line.startsWith('- ')) {
			if (!currentPage) {
				addIssue(lineNumber, 'aippt.aSlideTitleIsRequiredBeforeKeyPoints');
				return;
			}
			const point = line.slice(2).trim();
			currentPage.points.push(point);
			if (!point) addIssue(lineNumber, 'aippt.enterASlideKeyPoint');
			return;
		}
		addIssue(lineNumber, 'aippt.theOutlineContainsUnsupportedLevelsOrText');
	});

	segments.forEach((segment, index) => {
		segment.endLine = (segments[index + 1]?.startLine ?? lines.length + 1) - 1;
	});
	sections.forEach((section) => {
		if (!section.pages.length) {
			const segment = segments.find((candidate) => candidate.type === 'TRANSITION' && candidate.title === section.title);
			addIssue(segment?.startLine ?? 1, 'aippt.eachChapterRequiresAtLeastOneSlide');
		}
		section.pages.forEach((page) => {
			if (page.points.length) return;
			const segment = segments.find((candidate) => candidate.type === 'CONTENT' && candidate.title === page.title);
			addIssue(segment?.startLine ?? 1, 'aippt.eachSlideRequiresAtLeastOneKeyPoint');
		});
	});
	if (!sections.length && source.trim()) addIssue(1, 'aippt.atLeastOneChapterIsRequired2');

	const sectionCount = sections.length;
	const contentPageCount = sections.reduce((total, section) => total + section.pages.length, 0);
	const totalPageCount = 3 + sectionCount + contentPageCount;
	const hierarchyIssueCount = issueKeys.filter((key) =>
		[
			'aippt.aChapterIsRequiredBeforeTheSlide',
			'aippt.aSlideTitleIsRequiredBeforeKeyPoints',
			'aippt.theOutlineContainsUnsupportedLevelsOrText',
		].includes(key)
	).length;
	const pointIssueCount = issueKeys.filter((key) =>
		['aippt.aSlideTitleIsRequiredBeforeKeyPoints', 'aippt.enterASlideKeyPoint', 'aippt.eachSlideRequiresAtLeastOneKeyPoint'].includes(key)
	).length;
	const sectionIssueCount = issueKeys.filter((key) =>
		[
			'aippt.enterAChapterTitle',
			'aippt.theChapterSummaryMustFollowTheChapterTitle',
			'aippt.enterAChapterSummary',
			'aippt.aChapterIsRequiredBeforeTheSlide',
			'aippt.eachChapterRequiresAtLeastOneSlide',
			'aippt.atLeastOneChapterIsRequired2',
		].includes(key)
	).length;
	const pageIssueCount = issueKeys.filter((key) =>
		[
			'aippt.aChapterIsRequiredBeforeTheSlide',
			'aippt.enterASlideTitle',
			'aippt.aSlideTitleIsRequiredBeforeKeyPoints',
			'aippt.enterASlideKeyPoint',
			'aippt.eachChapterRequiresAtLeastOneSlide',
			'aippt.eachSlideRequiresAtLeastOneKeyPoint',
		].includes(key)
	).length;
	const rules: OutlineTextRule[] = [
		{
			id: 'sections',
			get label() {
				return t('aippt.useForChapterTitles');
			},
			passed: sectionCount > 0 && sectionIssueCount === 0,
			detail: sectionIssueCount ? t('aippt.issues', { value0: sectionIssueCount }) : t('aippt.validStructure'),
		},
		{
			id: 'content-pages',
			get label() {
				return t('aippt.useForContentSlideTitles');
			},
			passed: contentPageCount > 0 && pageIssueCount === 0,
			detail: pageIssueCount ? t('aippt.issues', { value0: pageIssueCount }) : t('aippt.validStructure'),
		},
		{
			id: 'page-points',
			get label() {
				return t('aippt.eachContentSlideRequiresAtLeastOneKeyPoint');
			},
			passed: pointIssueCount === 0,
			detail: pointIssueCount ? t('aippt.issues', { value0: pointIssueCount }) : t('aippt.allRequirementsMet'),
		},
		{
			id: 'hierarchy',
			get label() {
				return t('aippt.otherMarkdownHeadingLevelsAreNotSupported');
			},
			passed: hierarchyIssueCount === 0,
			detail: hierarchyIssueCount ? t('aippt.issues', { value0: hierarchyIssueCount }) : t('aippt.validHierarchy'),
		},
	];

	return {
		source,
		valid: source.trim().length > 0 && issues.length === 0 && rules.every((rule) => rule.passed),
		sectionCount,
		contentPageCount,
		totalPageCount,
		endPageNumber: totalPageCount,
		segments,
		issues,
		rules,
		sections,
	};
}

export function outlineFromTextAnalysis(analysis: OutlineTextAnalysis, title: string, coverSubtitle: string, endText: string): AipptOutline {
	if (!analysis.valid) throw new Error(analysis.issues[0]?.message ?? t('aippt.outlineTextValidationFailed'));
	let pageIndex = 0;
	return {
		title: title.trim(),
		coverSubtitle: coverSubtitle.trim(),
		endText: endText.trim(),
		sections: analysis.sections.map((section, sectionIndex) => ({
			id: `section-${sectionIndex + 1}`,
			title: section.title,
			description: section.description,
			pages: section.pages.map((page) => ({ id: `page-${++pageIndex}`, title: page.title, points: [...page.points] })),
		})),
	};
}

export function outlineToMarkdown(outline: AipptOutline): string {
	return outline.sections
		.flatMap((section) => [
			`## ${section.title}`,
			...(section.description ? [`> ${section.description}`] : []),
			...section.pages.flatMap((page) => [`### ${page.title}`, ...page.points.map((point) => `- ${point}`)]),
		])
		.join('\n');
}
