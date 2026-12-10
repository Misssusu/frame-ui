import { i18n } from '/@/i18n';
import type { RagTraceError, RagTraceEvent, RagTraceStageStatus, RagTraceState } from '../../ts/ragTrace';

export type RagTraceStageViewStatus = 'executed' | 'running' | 'skipped' | 'degraded' | 'failed';
export type RagTraceStageFilter = 'all' | 'executed' | 'skipped' | 'anomaly';

export interface RagTraceSubstepView {
	stage: string;
	label: string;
	description: string;
	status: RagTraceStageViewStatus;
	durationMs?: number;
	data: Record<string, unknown>;
	error?: RagTraceError;
	skipReason?: string;
}

export interface RagTraceStageView {
	stage: string;
	index: number;
	label: string;
	description: string;
	status: RagTraceStageViewStatus;
	durationMs?: number;
	data: Record<string, unknown>;
	error?: RagTraceError;
	skipReason?: string;
	sequence?: number;
	steps?: RagTraceSubstepView[];
}

interface RagTraceStageDefinition {
	stage: string;
	label: string;
	description: string;
	sourceStages: string[];
}

interface RagTraceSubstepDefinition {
	stage: string;
	label: string;
	description: string;
}

interface GroupedStage {
	status: RagTraceStageStatus;
	durationMs?: number;
	data: Record<string, unknown>;
	error?: RagTraceError;
	sequence: number;
}

const STANDARD_RETRIEVAL = 'STANDARD_RETRIEVAL';
const STANDARD_ANSWER = 'STANDARD_ANSWER';
const SYNONYM_EXPANSION = 'SYNONYM_EXPANSION';
const SYNONYM_RETRIEVAL = 'SYNONYM_RETRIEVAL';

export const RAG_TRACE_STAGE_DEFINITIONS: RagTraceStageDefinition[] = [
	{
		stage: 'CONFIG',
		get label() {
			return i18n.global.t('aiChatUi.effectiveConfiguration');
		},
		get description() {
			return i18n.global.t('aiChatUi.loadAndValidateTheConfigurationForThisRequest');
		},
		sourceStages: ['CONFIG'],
	},
	{
		stage: 'QUERY_EMBEDDING',
		get label() {
			return i18n.global.t('aiChatUi.questionEmbedding');
		},
		get description() {
			return i18n.global.t('aiChatUi.convertTheUserQuestionIntoAVector');
		},
		sourceStages: ['QUERY_EMBEDDING'],
	},
	{
		stage: 'STANDARD_QA',
		get label() {
			return i18n.global.t('aiChatUi.standardQA');
		},
		get description() {
			return i18n.global.t('aiChatUi.matchCuratedQuestionsAndReturnTheStandardAnswerWhen');
		},
		sourceStages: [STANDARD_RETRIEVAL, STANDARD_ANSWER],
	},
	{
		stage: 'PRIMARY_RETRIEVAL',
		get label() {
			return i18n.global.t('aiChatUi.primaryVectorSearch');
		},
		get description() {
			return i18n.global.t('aiChatUi.retrieveKnowledgeBaseChunksWithTheOriginalQuestion');
		},
		sourceStages: ['PRIMARY_RETRIEVAL'],
	},
	{
		stage: 'SYNONYM_RECALL',
		get label() {
			return i18n.global.t('aiChatUi.synonymRetrieval');
		},
		get description() {
			return i18n.global.t('aiChatUi.generateSynonymousQueriesAndRetrieveAdditionalKnowledgeBaseChunks');
		},
		sourceStages: [SYNONYM_EXPANSION, SYNONYM_RETRIEVAL],
	},
	{
		stage: 'MERGE_DEDUP',
		get label() {
			return i18n.global.t('aiChatUi.mergeAndDeduplicate');
		},
		get description() {
			return i18n.global.t('aiChatUi.mergeCandidatesAndRemoveDuplicateChunks');
		},
		sourceStages: ['MERGE_DEDUP'],
	},
	{
		stage: 'RAG_DECISION',
		get label() {
			return i18n.global.t('aiChatUi.chunkDecisionFilter');
		},
		get description() {
			return i18n.global.t('aiChatUi.checkAnswerEvidenceConflictingInformationAndInjectionRisks');
		},
		sourceStages: ['RAG_DECISION'],
	},
	{
		stage: 'RERANK',
		get label() {
			return i18n.global.t('aiChatUi.candidateReranking');
		},
		get description() {
			return i18n.global.t('aiChatUi.useARerankingModelToReorderCandidates');
		},
		sourceStages: ['RERANK'],
	},
	{
		stage: 'WEB_SEARCH_FALLBACK',
		get label() {
			return i18n.global.t('aiChatUi.webSearchFallback');
		},
		get description() {
			return i18n.global.t('aiChatUi.useWebSearchWhenNoKnowledgeBaseResultMatches');
		},
		sourceStages: ['WEB_SEARCH_FALLBACK'],
	},
	{
		stage: 'LLM_GENERATION',
		get label() {
			return i18n.global.t('aiChatUi.modelSynthesis');
		},
		get description() {
			return i18n.global.t('aiChatUi.generateTheFinalAnswerFromSelectedChunks');
		},
		sourceStages: ['LLM_GENERATION'],
	},
];

const AGGREGATED_SUBSTEPS: Record<string, RagTraceSubstepDefinition[]> = {
	STANDARD_QA: [
		{
			stage: STANDARD_RETRIEVAL,
			get label() {
				return i18n.global.t('aiChatUi.questionMatching');
			},
			get description() {
				return i18n.global.t('aiChatUi.findSimilarQuestionsInCuratedQuestionAndAnswerPairs');
			},
		},
		{
			stage: STANDARD_ANSWER,
			get label() {
				return i18n.global.t('aiChatUi.directAnswer');
			},
			get description() {
				return i18n.global.t('aiChatUi.readTheStandardAnswerLinkedToTheMatchedQuestion');
			},
		},
	],
	SYNONYM_RECALL: [
		{
			stage: SYNONYM_EXPANSION,
			get label() {
				return i18n.global.t('aiChatUi.generateQueryVariants');
			},
			get description() {
				return i18n.global.t('aiChatUi.generateSynonymousExpressionsFromTheTermDictionary');
			},
		},
		{
			stage: SYNONYM_RETRIEVAL,
			get label() {
				return i18n.global.t('aiChatUi.additionalVectorSearch');
			},
			get description() {
				return i18n.global.t('aiChatUi.retrieveAdditionalDocumentChunksWithQueryVariants');
			},
		},
	],
};

const groupEvents = (events: RagTraceEvent[]) => {
	const grouped = new Map<string, GroupedStage>();
	for (const event of events) {
		const previous = grouped.get(event.stage);
		grouped.set(event.stage, {
			status: event.status,
			durationMs: event.durationMs ?? previous?.durationMs,
			data: { ...(previous?.data || {}), ...(event.data || {}) },
			error: event.error || previous?.error,
			sequence: previous?.sequence ?? event.sequence,
		});
	}
	return grouped;
};

const getSkipReason = (stage: string, groupedStage: GroupedStage | undefined, config: Record<string, unknown>, hasEventsAfterStage: boolean) => {
	if (stage === 'STANDARD_QA' && config.standardAnswerEnabled === false) return i18n.global.t('aiChatUi.annotatedDataIsDisabled');
	if (stage === 'SYNONYM_RECALL' && config.synonymExpansionEnabled === false) return i18n.global.t('aiChatUi.noSynonymTermsConfigured');
	if (stage === 'RERANK' && (config.rerankerEnabled === false || groupedStage?.data.enabled === false)) {
		return i18n.global.t('aiChatUi.noRerankingModelConfiguredOriginalCandidateOrderRetained');
	}
	if (stage === 'RAG_DECISION' && groupedStage?.data.enabled === false) return i18n.global.t('aiChatUi.ragDecisionFilteringIsDisabled');
	if (stage === 'WEB_SEARCH_FALLBACK') {
		if (config.webSearchFallbackEnabled === false) return i18n.global.t('aiChatUi.webSearchFallbackIsDisabled');
		if (!groupedStage && hasEventsAfterStage) return i18n.global.t('aiChatUi.knowledgeBaseMatchFoundWebSearchIsNotRequired');
	}
	if (!groupedStage && hasEventsAfterStage) return i18n.global.t('aiChatUi.thisTraceDidNotTriggerTheNode');
	return undefined;
};

const getSubstepSkipReason = (
	stage: string,
	groupedStage: GroupedStage | undefined,
	grouped: Map<string, GroupedStage>,
	config: Record<string, unknown>
) => {
	if (stage === STANDARD_RETRIEVAL && config.standardAnswerEnabled === false) return i18n.global.t('aiChatUi.annotatedDataIsDisabled');
	if (stage === STANDARD_ANSWER) {
		if (config.standardAnswerEnabled === false) return i18n.global.t('aiChatUi.annotatedDataIsDisabled');
		const retrieval = grouped.get(STANDARD_RETRIEVAL);
		if (!groupedStage && retrieval?.status === 'COMPLETED' && Number(retrieval.data.resultCount || 0) === 0) {
			return i18n.global.t('aiChatUi.noStandardQuestionMatchedNoStandardAnswerIsRequired');
		}
	}
	if (stage === SYNONYM_EXPANSION && config.synonymExpansionEnabled === false) return i18n.global.t('aiChatUi.noSynonymTermsConfigured');
	if (stage === SYNONYM_RETRIEVAL) {
		if (config.synonymExpansionEnabled === false) return i18n.global.t('aiChatUi.noSynonymTermsConfigured');
		const expansion = grouped.get(SYNONYM_EXPANSION);
		const expansionQueries = expansion?.data.queries;
		const queries = Array.isArray(expansionQueries) ? expansionQueries : [];
		if (!groupedStage && expansion?.status === 'COMPLETED' && queries.length <= 1) {
			return i18n.global.t('aiChatUi.noQueryVariantsGeneratedAdditionalRetrievalIsNotRequired');
		}
	}
	return undefined;
};

const getStatus = (groupedStages: Array<GroupedStage | undefined>, skipReason?: string): RagTraceStageViewStatus => {
	const availableStages = groupedStages.filter((stage): stage is GroupedStage => Boolean(stage));
	if (availableStages.some((stage) => stage.status === 'FAILED')) return 'failed';
	if (skipReason) return 'skipped';
	if (availableStages.some((stage) => stage.data.degraded === true)) return 'degraded';
	if (availableStages.some((stage) => stage.status === 'STARTED')) return 'running';
	if (availableStages.some((stage) => stage.status === 'COMPLETED')) return 'executed';
	return 'skipped';
};

const mergeStageData = (groupedStages: Array<GroupedStage | undefined>) => {
	const merged: Record<string, unknown> = {};
	const degradations: unknown[] = [];
	for (const groupedStage of groupedStages) {
		if (!groupedStage) continue;
		Object.assign(merged, groupedStage.data);
		if (Array.isArray(groupedStage.data.degradations)) {
			degradations.push(...groupedStage.data.degradations);
		}
	}
	if (degradations.length) {
		merged.degraded = true;
		merged.degradations = degradations;
	}
	return merged;
};

const resolveStageData = (definition: RagTraceStageDefinition, groupedStages: Array<GroupedStage | undefined>, config: Record<string, unknown>) => {
	const merged = mergeStageData(groupedStages);
	if (definition.stage !== 'SYNONYM_RECALL') return merged;
	if (config.synonymExpansionEnabled === false) return {};

	const queries = Array.isArray(merged.queries) ? merged.queries : [];
	const variantCount = Math.max(0, queries.length - 1);
	if (variantCount === 0) {
		return {
			enabled: true,
			variantCount,
			queries,
		};
	}
	return merged;
};

const sumDuration = (groupedStages: Array<GroupedStage | undefined>) => {
	const durations = groupedStages.map((stage) => Number(stage?.durationMs)).filter((duration) => Number.isFinite(duration));
	return durations.length ? durations.reduce((total, duration) => total + duration, 0) : undefined;
};

const resolveDescription = (definition: RagTraceStageDefinition, grouped: Map<string, GroupedStage>, config: Record<string, unknown>) => {
	if (definition.stage === 'STANDARD_QA') {
		if (config.standardAnswerEnabled === false) return i18n.global.t('aiChatUi.annotatedDataIsDisabled');
		const retrieval = grouped.get(STANDARD_RETRIEVAL);
		const answer = grouped.get(STANDARD_ANSWER);
		if (answer?.data.outcome === 'ANSWERED') return i18n.global.t('aiChatUi.standardQuestionMatchedTheCuratedAnswerWasReturnedDirectly');
		if (answer?.data.outcome === 'EMPTY_STANDARD_ANSWER') return i18n.global.t('aiChatUi.standardQuestionMatchedButItsAnswerIsEmpty');
		if (retrieval?.status === 'COMPLETED' && Number(retrieval.data.resultCount || 0) === 0) {
			return i18n.global.t('aiChatUi.noStandardQuestionMatchedContinuingVectorSearch');
		}
		if (retrieval?.status === 'COMPLETED') return i18n.global.t('aiChatUi.standardQuestionFoundCheckingTheAnswer');
	}

	if (definition.stage === 'SYNONYM_RECALL') {
		if (config.synonymExpansionEnabled === false) return i18n.global.t('aiChatUi.noSynonymTermsConfigured');
		const expansion = grouped.get(SYNONYM_EXPANSION);
		const retrieval = grouped.get(SYNONYM_RETRIEVAL);
		const expansionQueries = expansion?.data.queries;
		const queries = Array.isArray(expansionQueries) ? expansionQueries : [];
		const variantCount = Math.max(0, queries.length - 1);
		if (expansion?.status === 'COMPLETED' && variantCount === 0) return i18n.global.t('aiChatUi.theCurrentQuestionDidNotMatchSynonymTerms');
		if (retrieval?.status === 'COMPLETED') return i18n.global.t('aiChatUi.additionalRetrievalCompletedWithP0QueryVariants', { p0: variantCount });
		if (variantCount > 0) return i18n.global.t('aiChatUi.generatedP0QueryVariantsRetrievingAdditionalResults', { p0: variantCount });
	}

	return definition.description;
};

const buildSubsteps = (
	stage: string,
	grouped: Map<string, GroupedStage>,
	config: Record<string, unknown>,
	lastSequence: number
): RagTraceSubstepView[] | undefined => {
	const definitions = AGGREGATED_SUBSTEPS[stage];
	if (!definitions) return undefined;
	return definitions.map((definition) => {
		const groupedStage = grouped.get(definition.stage);
		const skipReason = getSubstepSkipReason(definition.stage, groupedStage, grouped, config);
		return {
			...definition,
			status: getStatus([groupedStage], skipReason),
			durationMs: groupedStage?.durationMs,
			data: groupedStage?.data || {},
			error: groupedStage?.error,
			skipReason: skipReason || (!groupedStage && lastSequence > 0 ? i18n.global.t('aiChatUi.notExecutedOrNotReported') : undefined),
		};
	});
};

export const buildRagTraceStages = (events: RagTraceEvent[], traceStatus?: RagTraceState['status']): RagTraceStageView[] => {
	const grouped = groupEvents(events);
	const config = grouped.get('CONFIG')?.data || {};
	const lastSequence = events.reduce((maximum, event) => Math.max(maximum, event.sequence), 0);

	const stages = RAG_TRACE_STAGE_DEFINITIONS.map((definition, index) => {
		const groupedStages = definition.sourceStages.map((stage) => grouped.get(stage));
		const groupedStage = groupedStages.find(Boolean);
		const hasEventsAfterStage = RAG_TRACE_STAGE_DEFINITIONS.slice(index + 1).some((stage) =>
			stage.sourceStages.some((sourceStage) => grouped.has(sourceStage))
		);
		const skipReason = getSkipReason(definition.stage, groupedStage, config, hasEventsAfterStage);

		return {
			...definition,
			index: index + 1,
			description: resolveDescription(definition, grouped, config),
			status: getStatus(groupedStages, skipReason),
			durationMs: sumDuration(groupedStages),
			data: resolveStageData(definition, groupedStages, config),
			error: groupedStages.find((stage) => stage?.error)?.error,
			skipReason: skipReason || (!groupedStage && lastSequence > 0 ? i18n.global.t('aiChatUi.notExecutedOrNotReported') : undefined),
			sequence: groupedStages
				.map((stage) => stage?.sequence)
				.filter((sequence): sequence is number => sequence !== undefined)
				.sort((a, b) => a - b)[0],
			steps: buildSubsteps(definition.stage, grouped, config, lastSequence),
		};
	});

	const terminalStageStatus: RagTraceStageViewStatus | undefined =
		traceStatus === 'failed' ? 'failed' : traceStatus === 'interrupted' ? 'skipped' : undefined;
	if (!terminalStageStatus) return stages;

	const terminalStageReason =
		traceStatus === 'interrupted'
			? i18n.global.t('aiChatUi.theUserStoppedGeneration')
			: i18n.global.t('aiChatUi.connectionInterruptedTheNodeDidNotFinish');
	return stages.map((stage) => {
		if (stage.status !== 'running') return stage;
		return {
			...stage,
			status: terminalStageStatus,
			skipReason: terminalStageReason,
			steps: stage.steps?.map((step) =>
				step.status === 'running'
					? {
							...step,
							status: terminalStageStatus,
							skipReason: terminalStageReason,
					  }
					: step
			),
		};
	});
};

export const formatTraceDuration = (durationMs?: number) => {
	if (durationMs === undefined) return '—';
	return durationMs < 1000 ? `${durationMs} ms` : `${(durationMs / 1000).toFixed(2)} s`;
};

export const ragTraceStatusLabel: Record<RagTraceStageViewStatus, string> = {
	get executed() {
		return i18n.global.t('aiChatUi.executed');
	},
	get running() {
		return i18n.global.t('aiChatUi.running');
	},
	get skipped() {
		return i18n.global.t('aiChatUi.notExecuted');
	},
	get degraded() {
		return i18n.global.t('aiChatUi.fallbackUsed');
	},
	get failed() {
		return i18n.global.t('aiChatUi.failed');
	},
};
