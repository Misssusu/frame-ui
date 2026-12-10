import { i18n } from '/@/i18n';
const t = (key: string, params?: Record<string, unknown>) => i18n.global.t(key, params ?? {});
import type { AiTenderItem, AiTenderProject, AiTenderProjectStatus, AiTenderRunType, AiTenderSection, AiTenderStage } from '/@/types/aiTender';

export interface AiTenderStageDefinition {
	key: AiTenderStage;
	label: string;
	description: string;
	index: number;
}

export const AI_TENDER_STAGES: readonly AiTenderStageDefinition[] = [
	{
		key: 'UPLOAD',
		get label() {
			return t('aiTender.tenderDocument');
		},
		get description() {
			return t('aiTender.sourceAndParsedSnapshot');
		},
		index: 1,
	},
	{
		key: 'INTERPRET',
		get label() {
			return t('aiTender.aiAnalysis');
		},
		get description() {
			return t('aiTender.projectScopeAndKeyConstraints');
		},
		index: 2,
	},
	{
		key: 'REQUIREMENTS',
		get label() {
			return t('aiTender.requirementsAndScoring');
		},
		get description() {
			return t('aiTender.itemResponseMatrix');
		},
		index: 3,
	},
	{
		key: 'OUTLINE',
		get label() {
			return t('aiTender.bidOutline');
		},
		get description() {
			return t('aiTender.contentsAlignedWithScoringItems');
		},
		index: 4,
	},
	{
		key: 'WRITING',
		get label() {
			return t('aiTender.writeChapters');
		},
		get description() {
			return t('aiTender.generateAndEditChapters');
		},
		index: 5,
	},
	{
		key: 'CHECK',
		get label() {
			return t('aiTender.disqualificationCheck');
		},
		get description() {
			return t('aiTender.riskEvidenceAndManualReview');
		},
		index: 6,
	},
];

const STATUS_STAGE: Record<AiTenderProjectStatus, AiTenderStage> = {
	UPLOADED: 'UPLOAD',
	INTERPRETING: 'INTERPRET',
	INTERPRETED: 'INTERPRET',
	EXTRACTING: 'REQUIREMENTS',
	REQUIREMENTS_READY: 'REQUIREMENTS',
	OUTLINING: 'OUTLINE',
	OUTLINE_READY: 'OUTLINE',
	WRITING: 'WRITING',
	DRAFT_READY: 'WRITING',
	CHECKING: 'CHECK',
	CHECKED: 'CHECK',
	FAILED: 'UPLOAD',
};

const RUN_STAGE: Record<AiTenderRunType, AiTenderStage> = {
	INTERPRET: 'INTERPRET',
	EXTRACT: 'REQUIREMENTS',
	OUTLINE: 'OUTLINE',
	WRITE_SECTION: 'WRITING',
	WRITE_ALL: 'WRITING',
	CHECK: 'CHECK',
};

export function stageForProject(project: AiTenderProject): AiTenderStage {
	return STATUS_STAGE[project.status] ?? 'UPLOAD';
}

export function stageForRun(runType: AiTenderRunType): AiTenderStage {
	return RUN_STAGE[runType];
}

export function isStageAvailable(stage: AiTenderStage, project: AiTenderProject): boolean {
	const requested = AI_TENDER_STAGES.find((item) => item.key === stage)?.index ?? 1;
	const current = AI_TENDER_STAGES.find((item) => item.key === stageForProject(project))?.index ?? 1;
	return requested <= current + 1;
}

export function completedStages(project: AiTenderProject, items: AiTenderItem[], sections: AiTenderSection[]): AiTenderStage[] {
	const completed: AiTenderStage[] = ['UPLOAD'];
	if (project.interpretationContent?.trim()) completed.push('INTERPRET');
	if (items.some((item) => item.itemType === 'REQUIREMENT' || item.itemType === 'SCORE')) completed.push('REQUIREMENTS');
	if (sections.length > 0) completed.push('OUTLINE');
	if (sections.some((section) => section.writeStatus === 'COMPLETED')) completed.push('WRITING');
	if (project.status === 'CHECKED' || items.some((item) => item.itemType === 'RISK')) completed.push('CHECK');
	return completed;
}

export function getStatusLabel(status: AiTenderProjectStatus): string {
	const labels: Record<AiTenderProjectStatus, string> = {
		UPLOADED: t('aiTender.awaitingAnalysis'),
		INTERPRETING: t('aiTender.analyzing'),
		INTERPRETED: t('aiTender.analyzed'),
		EXTRACTING: t('aiTender.extracting'),
		REQUIREMENTS_READY: t('aiTender.responseItemsNeedConfirmation'),
		OUTLINING: t('aiTender.generatingOutline'),
		OUTLINE_READY: t('aiTender.outlineNeedsConfirmation'),
		WRITING: t('aiTender.writing'),
		DRAFT_READY: t('aiTender.bidDraft'),
		CHECKING: t('aiTender.checking'),
		CHECKED: t('aiTender.checkComplete'),
		FAILED: t('aiTender.processingFailed'),
	};
	return labels[status];
}

export function runActionLabel(runType: AiTenderRunType): string {
	const labels: Record<AiTenderRunType, string> = {
		INTERPRET: t('aiTender.analyzeTenderDocument'),
		EXTRACT: t('aiTender.extractRequirementsAndScoringItems'),
		OUTLINE: t('aiTender.generateBidOutline'),
		WRITE_SECTION: t('aiTender.writeCurrentChapter'),
		WRITE_ALL: t('aiTender.writeAllChapters'),
		CHECK: t('aiTender.checkDisqualificationRisks'),
	};
	return labels[runType];
}
