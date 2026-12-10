import { computed } from 'vue';
import { i18n } from '/@/i18n';
const t = (key: string, params?: Record<string, unknown>) => i18n.global.t(key, params ?? {});
/**
 * AI校对相关常量和字典配置
 */

// ==================== 类型定义 ====================
export type SummaryTone = 'danger' | 'warning' | 'info' | 'success';

export type SummaryCard = {
	key: string;
	label: string;
	value: number;
	tone: SummaryTone;
	remark: string;
};

export type SummaryCardTemplate = Omit<SummaryCard, 'value'>;

export type SolutionOption = {
	label: string;
	value: string;
	desc: string;
};

// ==================== 摘要卡片配置 ====================
export const summaryCardTemplates: SummaryCardTemplate[] = [
	{
		key: 'policy',
		get label() {
			return t('aiProofreading.governmentTerminologyErrors');
		},
		tone: 'danger',
		remark: '',
	},
	{
		key: 'general',
		get label() {
			return t('aiProofreading.generalErrors');
		},
		tone: 'warning',
		remark: '',
	},
	{
		key: 'custom',
		get label() {
			return t('aiProofreading.customErrors');
		},
		tone: 'info',
		remark: '',
	},
	{
		key: 'suspicious',
		get label() {
			return t('aiProofreading.possibleErrors');
		},
		tone: 'success',
		remark: '',
	},
];

export const summaryLabelMap = summaryCardTemplates.reduce<Record<string, string>>((acc, card) => {
	Object.defineProperty(acc, card.key, { enumerable: true, get: () => card.label });
	return acc;
}, {});

// ==================== 任务状态映射 ====================
export const jobStatusLabelMap: Record<string, string> = {
	get '1'() {
		return t('aiProofreading.inProgress');
	},
	get '2'() {
		return t('aiProofreading.completed');
	},
	get '3'() {
		return t('aiProofreading.taskError');
	},
};

export const jobStatusClassMap: Record<string, 'processing' | 'success' | 'error'> = {
	'1': 'processing',
	'2': 'success',
	'3': 'error',
};

// ==================== 敏感词类型映射 ====================
export const sensitiveTypeLabelMap: Record<string, string> = {
	get '0'() {
		return t('aiProofreading.blocklist');
	},
	get '1'() {
		return t('aiProofreading.allowlist');
	},
};

// ==================== 校对方案选项 ====================
export const solutionOptions: SolutionOption[] = [
	{
		get label() {
			return t('aiProofreading.systemPlan');
		},
		value: 'system',
		get desc() {
			return t('aiProofreading.policyTermsGovernmentStandardsAndErrorTemplates');
		},
	},
	{
		get label() {
			return t('aiProofreading.sensitiveTermsFirst');
		},
		value: 'sensitive',
		get desc() {
			return t('aiProofreading.prioritizePoliticalTermsConfidentialInformationAndOtherSensitiveTerms');
		},
	},
	{
		get label() {
			return t('aiProofreading.knowledgeBaseComparison');
		},
		value: 'knowledge',
		get desc() {
			return t('aiProofreading.compareWithTheOrganizationKnowledgeBase');
		},
	},
	{
		get label() {
			return t('aiProofreading.customDictionary');
		},
		value: 'custom',
		get desc() {
			return t('aiProofreading.combineRulesFromMultipleDictionaries');
		},
	},
];

// ==================== 其他常量 ====================
export const DEFAULT_DOCUMENT_TITLE = '上传文件开始检查';
export const JOB_STATUS_POLL_INTERVAL = 5000;

export const tips = computed(() => [
	t('aiProofreading.proofreadingResultsAreGeneratedByAi'),
	t('aiProofreading.aiCanMakeMistakesReviewResultsManually'),
	t('aiProofreading.considerMultipleChecksToIdentifyMorePotentialErrors'),
]);
