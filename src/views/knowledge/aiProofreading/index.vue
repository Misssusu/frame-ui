<template>
	<div class="layout-padding">
		<div class="layout-padding-auto layout-padding-view">
			<div class="h-full w-full overflow-hidden">
				<div
					class="flex h-full min-h-0 overflow-hidden border border-gray-200 bg-white dark:border-[var(--next-border-color)] dark:bg-[var(--next-bg-topBar)] max-[1180px]:flex-col"
				>
					<section
						class="flex min-w-0 flex-1 flex-col border-r border-gray-200 dark:border-[var(--next-border-color)] max-[1180px]:border-b max-[1180px]:border-r-0"
					>
						<header class="flex min-h-12 items-center justify-between gap-4 border-b border-gray-200 px-4 dark:border-[var(--next-border-color)]">
							<div class="flex min-w-0 items-center gap-3">
								<span class="truncate text-sm font-semibold text-gray-800 dark:text-gray-100">{{
									documentName === DEFAULT_DOCUMENT_TITLE ? t('aiProofreading.uploadAFileToStartChecking') : documentName
								}}</span>
								<span
									class="shrink-0 text-xs"
									:class="
										jobStatusStatusTone === 'success'
											? 'text-emerald-600 dark:text-emerald-400'
											: jobStatusStatusTone === 'error'
											? 'text-red-500'
											: 'text-gray-500 dark:text-gray-400'
									"
								>
									{{ documentStatusText }}
								</span>
							</div>
							<el-button link type="primary" :disabled="isUploadingDocument || isJobRunning" @click.stop="openDocumentPicker">
								{{
									isUploadingDocument
										? t('aiProofreading.uploading2')
										: documentWordCount
										? t('aiProofreading.replaceDocument')
										: t('aiProofreading.uploadDocument')
								}}
							</el-button>
							<input
								ref="fileInput"
								type="file"
								accept=".doc,.docx,application/msword,application/vnd.openxmlformats-officedocument.wordprocessingml.document"
								class="hidden"
								@change="onDocumentFileChange"
							/>
						</header>

						<div class="flex min-h-0 flex-1 flex-col overflow-hidden">
							<AiDocumentEditor
								ref="editorRef"
								v-model:html="documentHtml"
								fluid-page
								:model-name="activeSolution.label"
								:readonly="isJobRunning"
								@init="handleEditorInit"
							/>
						</div>

						<footer class="flex min-h-14 flex-wrap items-center gap-2 border-t border-gray-200 px-4 dark:border-[var(--next-border-color)]">
							<span class="shrink-0 text-sm font-semibold text-gray-800 dark:text-gray-100">{{
								t('aiProofreading.characterCount', { count: documentWordCount.toLocaleString() })
							}}</span>
							<span class="h-4 w-px bg-gray-200 dark:bg-gray-700" />
							<el-button link type="primary" size="small" :disabled="isJobRunning" @click="handleProofreadStart">{{
								t('aiProofreading.checkRules')
							}}</el-button>
							<el-button link type="primary" size="small" :disabled="!canViewJobStatus" @click="handleViewJobStatus">{{
								t('aiProofreading.checkProgress')
							}}</el-button>
							<div class="footer-actions ml-auto flex flex-wrap items-center gap-2">
								<el-button size="small" :disabled="!originalFileAvailable || isDownloadingOriginal" @click.stop="handleDownloadOriginal">
									{{ isDownloadingOriginal ? t('aiProofreading.downloading') : t('aiProofreading.downloadSource') }}
								</el-button>
								<el-button size="small" :disabled="isExportingDocx || !documentWordCount" @click.stop="handleExportDocx">
									{{ isExportingDocx ? t('aiProofreading.exporting') : t('aiProofreading.exportRevisedDocument') }}
								</el-button>
								<el-button type="primary" size="small" :disabled="!canStartProofread || !documentWordCount" @click="handleProofreadStart">
									{{ proofreadButtonText }}
								</el-button>
							</div>
						</footer>
					</section>

					<ProofreadSidebar
						:categories="categoryTabs"
						:active-category="activeCategory"
						:pending-groups="pendingGroups"
						:unlocated-groups="unlocatedGroups"
						:processed-groups="processedGroups"
						:active-hit-id="activeHitId"
						:status-label="documentStatusText"
						:status-time="jobStatusDisplayTime"
						:save-label="workingStateSaveLabel"
						:disabled="isJobRunning"
						:expand-processed="isHistoryReplay"
						@category-change="handleCategoryChange"
						@hit-activate="handleHitActivate"
						@hit-navigate="handleHitNavigate"
						@apply-current="handleApplyCurrent"
						@apply-all="handleApplyAll"
						@ignore="handleIgnoreHit"
						@mark-manual="handleMarkManual"
						@copy-suggestion="handleCopySuggestion"
					/>
				</div>
			</div>
		</div>

		<DimensionDialog v-model="showDimensionModal" :confirm-loading="isStartingProofread" @apply="handleDimensionApply" />
		<JobStatusDialog
			v-model="jobStatusDialogVisible"
			:job-id="jobStatusTaskIdDisplay"
			:status-label="jobStatusStatusLabel"
			:status-tone="jobStatusStatusTone"
			:progress-text="jobStatusProgressText"
			:start-time="jobStatusStartTime"
			:finish-time="jobStatusFinishTime"
			:error-message="jobStatusError"
			:task-error="jobStatusTaskError"
			:is-terminal="jobStatusIsTerminal"
			:steps="proofreadSteps"
			:current-step="jobStatusCurrentStep"
			@close="closeJobStatusDialog"
		/>
	</div>
</template>

<script setup lang="ts" name="AiProofread">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { computed, nextTick, onBeforeUnmount, onMounted, ref, useTemplateRef, watch } from 'vue';
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router';
import { useDateFormat, useIntervalFn, useTimeoutFn } from '@vueuse/core';
import { useMessage } from '/@/hooks/message';
import AiDocumentEditor from '/@/components/AiDocumentEditor/index.vue';
import {
	downloadProofreadOriginal,
	createProofreadDocument,
	fetchProofreadDimensionTree,
	fetchProofreadHistoryDetail,
	fetchProofreadJobResults,
	fetchProofreadJobStatus,
	fetchProofreadWorkspace,
	importProofreadDocument,
	saveProofreadWorkingState,
	startProofreadRound,
} from '/@/api/knowledge/aiProofreading';
import { exportDocxFromHtml } from '/@/api/knowledge/documentConvert';
import type { AiProofreadingApi as AiProofreadingNs } from '/@/api/knowledge/aiProofreading';
import DimensionDialog from './components/DimensionDialog.vue';
import JobStatusDialog from './components/JobStatusDialog.vue';
import ProofreadSidebar from './components/ProofreadSidebar.vue';
import {
	recoverUnresolvedExactAnchors,
	useProofreadAnnotations,
	type AnnotationAnchorUpdate,
	type AnnotationApplyResult,
} from './composables/useProofreadAnnotations';
import { historyStatesFor, persistOrRollback, resolveApplyHandleStatus } from './composables/workingStateTransaction';
import {
	DEFAULT_DOCUMENT_TITLE,
	JOB_STATUS_POLL_INTERVAL,
	jobStatusClassMap,
	jobStatusLabelMap,
	solutionOptions,
	summaryCardTemplates,
	type SolutionOption,
	type SummaryCardTemplate,
} from './constants';
import type {
	ProofreadHandleStatus,
	ProofreadJobStatusSnapshot,
	ProofreadingHit,
	ProofreadingIssueGroup,
	SelectedDimensionPayload,
	WorkingStateSaveStatus,
} from './types';

type AiDocumentEditorExpose = {
	waitForReady?: () => Promise<unknown>;
	getHtml?: () => string;
	getEditor?: () => any;
	setHtml?: (value: string) => void;
	resetHtml?: (value: string) => void;
};

type ProofreadStep = { name: string; code: string; childNames: string[] };
type DisplaySnapshot = {
	hits: ProofreadingHit[];
	activeHitId: string;
	displayJobId: string;
};
type HitStateSnapshot = {
	handleStatus: ProofreadHandleStatus;
	startOffset?: number;
	endOffset?: number;
};
type ApplyOperation = {
	beforeHtml: string;
	afterHtml: string;
	beforeStates: Record<string, HitStateSnapshot>;
	afterStates: Record<string, HitStateSnapshot>;
};

const message = useMessage();
const route = useRoute();
const router = useRouter();
const isHistoryReplay = computed(() => route.query.fromHistory === '1');
const activeSolution = ref<SolutionOption>(solutionOptions[0]);
const editorRef = ref<AiDocumentEditorExpose | null>(null);
const fileInputRef = useTemplateRef<HTMLInputElement>('fileInput');

const documentId = ref('');
const documentName = ref(DEFAULT_DOCUMENT_TITLE);
const documentHtml = ref('');
const originalFileAvailable = ref(false);
const visibleHits = ref<ProofreadingHit[]>([]);
const displayJobId = ref('');
const activeHitId = ref('');
const activeCategory = ref(summaryCardTemplates[0]?.key ?? 'custom');
const isHydrating = ref(false);
const isUploadingDocument = ref(false);
const isDownloadingOriginal = ref(false);
const isExportingDocx = ref(false);
const isStartingProofread = ref(false);
const showDimensionModal = ref(false);

const jobStatusDialogVisible = ref(false);
const jobStatusCurrentId = ref('');
const jobStatusSnapshot = ref<ProofreadJobStatusSnapshot | null>(null);
const jobStatusStartTime = ref('');
const jobStatusLastUpdated = ref('');
const jobStatusError = ref('');
const jobStatusPolling = ref(false);
const handledTerminalJobId = ref('');
const proofreadSteps = ref<ProofreadStep[]>([]);
let displaySnapshot: DisplaySnapshot | null = null;

const workingStateSaveStatus = ref<WorkingStateSaveStatus>('idle');
const workingStateSavedAt = ref('');
let saveQueue: Promise<boolean> = Promise.resolve(true);

const undoableApplyOperations = ref<ApplyOperation[]>([]);
const redoableApplyOperations = ref<ApplyOperation[]>([]);
let editorInstance: any = null;
let applyingSuggestion = false;
let suppressHistoryHandling = false;

const categoryTabs = computed(() => {
	const shortLabels: Record<string, string> = {
		policy: t('aiProofreading.government'),
		general: t('aiProofreading.general'),
		custom: t('aiProofreading.custom'),
		suspicious: t('aiProofreading.possible'),
	};
	return summaryCardTemplates.map((item) => ({ key: item.key, label: shortLabels[item.key] ?? item.label }));
});

const documentWordCount = computed(() => documentHtml.value.replace(/<[^>]*>/g, ' ').replace(/\s+/g, '').length);
const isJobRunning = computed(() => jobStatusSnapshot.value?.jobStatus === '1');
const canViewJobStatus = computed(() => Boolean(jobStatusCurrentId.value));
const canStartProofread = computed(() => !isJobRunning.value && !isStartingProofread.value && !isUploadingDocument.value);
const proofreadButtonText = computed(() => (jobStatusSnapshot.value ? t('aiProofreading.checkAgain') : t('aiProofreading.startCheck')));

const jobStatusStatusLabel = computed(() => {
	const status = jobStatusSnapshot.value?.jobStatus;
	return status ? jobStatusLabelMap[status] ?? t('aiProofreading.processing') : t('aiProofreading.preparing');
});
const jobStatusStatusTone = computed<'success' | 'error' | 'processing'>(() => {
	const status = jobStatusSnapshot.value?.jobStatus;
	return status ? jobStatusClassMap[status] ?? 'processing' : 'processing';
});
const jobStatusIsTerminal = computed(() => ['2', '3'].includes(jobStatusSnapshot.value?.jobStatus ?? ''));
const jobStatusTaskIdDisplay = computed(() => jobStatusSnapshot.value?.jobId || jobStatusCurrentId.value || '--');
const jobStatusFinishTime = computed(() => jobStatusSnapshot.value?.finishTime ?? '');
const jobStatusTaskError = computed(() => jobStatusSnapshot.value?.error ?? '');
const jobStatusProgressText = computed(() => jobStatusSnapshot.value?.processInfo || '--');
const jobStatusDisplayTime = computed(() => (jobStatusFinishTime.value || jobStatusLastUpdated.value).replace(/:\d{2}$/, ''));

const documentStatusText = computed(() => {
	if (isUploadingDocument.value) return t('aiProofreading.uploading');
	if (!documentHtml.value.trim()) return t('aiProofreading.awaitingUpload');
	if (isJobRunning.value) return t('aiProofreading.checking2');
	if (jobStatusSnapshot.value?.jobStatus === '2') return t('aiProofreading.checked');
	if (jobStatusSnapshot.value?.jobStatus === '3') return t('aiProofreading.checkFailed');
	return t('aiProofreading.awaitingCheck');
});

const workingStateSaveLabel = computed(() => {
	if (!documentId.value) return '';
	if (workingStateSaveStatus.value === 'saving') return t('aiProofreading.saving');
	if (workingStateSaveStatus.value === 'error') return t('aiProofreading.saveFailed');
	if (workingStateSaveStatus.value === 'saved') {
		const time = workingStateSavedAt.value.split(' ').pop()?.slice(0, 5);
		return time ? t('aiProofreading.saved', { value0: time }) : t('aiProofreading.saved2');
	}
	return '';
});

const normalizeHandleStatus = (value?: string): ProofreadHandleStatus => {
	const normalized = String(value ?? '').toUpperCase();
	return ['PENDING', 'APPLIED', 'IGNORED', 'MANUAL', 'AFFECTED'].includes(normalized) ? (normalized as ProofreadHandleStatus) : 'PENDING';
};

const resolveResultCategoryKey = (item: AiProofreadingNs.JobResultItem): SummaryCardTemplate['key'] => {
	const raw = item.category?.trim();
	const exact = summaryCardTemplates.find((card) => card.key === raw || card.label === raw)?.key;
	if (exact) return exact;
	if (raw && /政务|政治|政策/.test(raw)) return 'policy';
	if (raw && /一般|通用|基础|格式|语言/.test(raw)) return 'general';
	if (raw && /疑似|存疑/.test(raw)) return 'suspicious';
	return 'custom';
};

const convertJobResultsToHits = (records: AiProofreadingNs.JobResultItem[]): ProofreadingHit[] =>
	records
		.map((record, index) => {
			const id = String(record.id ?? `${record.jobId ?? 'job'}-${index}`);
			const text = record.issueText?.trim() || '';
			const hasResolvedAnchor =
				String(record.anchorStatus ?? '').toUpperCase() === 'LOCATED' &&
				Boolean(record.blockId) &&
				Number.isFinite(record.startOffset) &&
				Number.isFinite(record.endOffset);
			return {
				id,
				jobId: record.jobId == null ? undefined : String(record.jobId),
				category: resolveResultCategoryKey(record),
				title: record.issueType?.trim() || record.category?.trim() || t('aiProofreading.proofreadingSuggestion'),
				description: record.description?.trim() || record.suggestion?.trim() || t('aiProofreading.aPotentialIssueWasFoundCheckAgainstTheSource'),
				changeTo: record.changeTo?.trim() || undefined,
				suggestion: record.suggestion?.trim() || undefined,
				text,
				blockId: record.blockId?.trim() || undefined,
				blockOrder: Number.isFinite(record.blockOrder) ? record.blockOrder : undefined,
				startOffset: Number.isFinite(record.startOffset) ? record.startOffset : undefined,
				endOffset: Number.isFinite(record.endOffset) ? record.endOffset : undefined,
				contextBefore: record.contextBefore,
				contextAfter: record.contextAfter,
				anchorStatus: hasResolvedAnchor ? 'LOCATED' : 'UNRESOLVED',
				handleStatus: normalizeHandleStatus(record.handleStatus),
				handledTime: record.handledTime,
			} satisfies ProofreadingHit;
		})
		.sort(compareHits);

function compareHits(left: ProofreadingHit, right: ProofreadingHit) {
	return (
		(left.blockOrder ?? Number.MAX_SAFE_INTEGER) - (right.blockOrder ?? Number.MAX_SAFE_INTEGER) ||
		(left.startOffset ?? Number.MAX_SAFE_INTEGER) - (right.startOffset ?? Number.MAX_SAFE_INTEGER) ||
		left.id.localeCompare(right.id)
	);
}

const issueGroups = computed<ProofreadingIssueGroup[]>(() => {
	const groups = new Map<string, ProofreadingIssueGroup>();
	visibleHits.value.forEach((hit) => {
		const key = JSON.stringify([hit.category, hit.title, hit.text, hit.changeTo ?? '', hit.suggestion ?? '']);
		const existing = groups.get(key);
		if (existing) {
			existing.hits.push(hit);
			return;
		}
		groups.set(key, {
			id: `group-${hit.id}`,
			category: hit.category,
			title: hit.title,
			description: hit.description,
			changeTo: hit.changeTo,
			suggestion: hit.suggestion,
			text: hit.text,
			hits: [hit],
			firstBlockOrder: hit.blockOrder ?? Number.MAX_SAFE_INTEGER,
			firstOffset: hit.startOffset ?? Number.MAX_SAFE_INTEGER,
		});
	});
	return Array.from(groups.values())
		.map((group) => ({ ...group, hits: group.hits.sort(compareHits) }))
		.sort((left, right) => left.firstBlockOrder - right.firstBlockOrder || left.firstOffset - right.firstOffset);
});

const groupsForActiveCategory = computed(() => issueGroups.value.filter((group) => group.category === activeCategory.value));
const selectGroupHits = (predicate: (hit: ProofreadingHit) => boolean) =>
	groupsForActiveCategory.value.map((group) => ({ ...group, hits: group.hits.filter(predicate) })).filter((group) => group.hits.length > 0);
const pendingGroups = computed(() => selectGroupHits((hit) => hit.handleStatus === 'PENDING' && hit.anchorStatus === 'LOCATED'));
const unlocatedGroups = computed(() => selectGroupHits((hit) => hit.handleStatus === 'PENDING' && hit.anchorStatus === 'UNRESOLVED'));
const processedGroups = computed(() => selectGroupHits((hit) => hit.handleStatus !== 'PENDING'));
const pendingLocatedHits = computed(() =>
	visibleHits.value.filter((hit) => hit.handleStatus === 'PENDING' && hit.anchorStatus === 'LOCATED').sort(compareHits)
);

const annotations = useProofreadAnnotations();

const collectAllChildNames = (nodes: AiProofreadingNs.DimensionNode[]): string[] =>
	nodes.flatMap((node) => [node.name, ...(node.children?.length ? collectAllChildNames(node.children) : [])]);

const loadProofreadSteps = async () => {
	try {
		const response = await fetchProofreadDimensionTree();
		const nodes = response.data ?? [];
		proofreadSteps.value = nodes
			.filter((node) => node.parentId === 'ROOT')
			.map((node) => ({ name: node.name, code: node.code, childNames: [node.name, ...collectAllChildNames(node.children ?? [])] }));
	} catch {
		proofreadSteps.value = [];
	}
};

const jobStatusCurrentStep = computed(() => {
	if (jobStatusIsTerminal.value && jobStatusStatusTone.value === 'success') return proofreadSteps.value.length;
	const progress = jobStatusProgressText.value;
	if (!progress || progress === '--') return 0;
	const index = proofreadSteps.value.findIndex((step) =>
		step.childNames.some((name) => name === progress || progress.includes(name) || name.includes(progress))
	);
	return index < 0 ? 0 : index;
});

const formatDateTime = (input?: string | number | Date | null) => {
	if (input == null) return '';
	const date = input instanceof Date ? input : new Date(input);
	return Number.isNaN(date.getTime()) ? String(input) : useDateFormat(date, 'YYYY-MM-DD HH:mm:ss').value;
};

const getDocumentHtml = () => {
	const cleanHtml = annotations.getCleanHtml();
	return (editorInstance ? cleanHtml : editorRef.value?.getHtml?.() ?? documentHtml.value ?? '').trim();
};
const getDocumentPlainText = () => {
	const html = getDocumentHtml();
	if (!html) return '';
	try {
		return new DOMParser().parseFromString(`<body>${html}</body>`, 'text/html').body.textContent ?? '';
	} catch {
		return html.replace(/<[^>]+>/g, ' ');
	}
};

const getResultStates = () =>
	visibleHits.value.map((hit) => ({
		resultId: hit.id,
		handleStatus: hit.handleStatus,
		startOffset: hit.startOffset,
		endOffset: hit.endOffset,
	}));

const adoptServerWorkingHtml = async (workingHtml: string, expectedHtml: string) => {
	const normalizedHtml = workingHtml.trim();
	if (!normalizedHtml || getDocumentHtml() !== expectedHtml || normalizedHtml === expectedHtml) return normalizedHtml || expectedHtml;
	let persistedHtml = normalizedHtml;
	isHydrating.value = true;
	try {
		annotations.clear();
		documentHtml.value = normalizedHtml;
		await nextTick();
		const updateEditor = () => editorRef.value?.setHtml?.(normalizedHtml);
		if (editorInstance?.undoManager?.ignore) editorInstance.undoManager.ignore(updateEditor);
		else updateEditor();
		await nextTick();
		// 使用编辑器序列化后的快照，避免等价 HTML 实体被误判为未保存修改。
		persistedHtml = getDocumentHtml();
	} finally {
		isHydrating.value = false;
	}
	await renderPendingAnnotations();
	return persistedHtml;
};

const persistWorkingState = (): Promise<boolean> => {
	if (!documentId.value || isHydrating.value || isJobRunning.value) return Promise.resolve(true);
	const queuedSave = saveQueue.then(async () => {
		workingStateSaveStatus.value = 'saving';
		const htmlContent = getDocumentHtml();
		const resultStates = getResultStates();
		try {
			const response = await saveProofreadWorkingState(documentId.value, {
				htmlContent,
				currentJobId: displayJobId.value || jobStatusCurrentId.value || undefined,
				resultStates,
			});
			const persistedHtml = await adoptServerWorkingHtml(response.data?.workingHtml || '', htmlContent);
			if (getDocumentHtml() !== persistedHtml) {
				workingStateSaveStatus.value = 'idle';
				scheduleWorkingStateSave();
				return true;
			}
			workingStateSavedAt.value = response.data?.savedAt || formatDateTime(new Date());
			workingStateSaveStatus.value = 'saved';
			return true;
		} catch (error) {
			workingStateSaveStatus.value = 'error';
			return false;
		}
	});
	saveQueue = queuedSave;
	return queuedSave;
};

const { start: scheduleWorkingStateSave, stop: cancelWorkingStateSave } = useTimeoutFn(() => void persistWorkingState(), 1500, { immediate: false });
const saveWorkingStateNow = async () => {
	cancelWorkingStateSave();
	return persistWorkingState();
};

watch(documentHtml, (current, previous) => {
	if (current === previous || isHydrating.value || !documentId.value || isJobRunning.value) return;
	workingStateSaveStatus.value = 'idle';
	scheduleWorkingStateSave();
});

const snapshotHitStates = () =>
	Object.fromEntries(
		visibleHits.value.map((hit) => [hit.id, { handleStatus: hit.handleStatus, startOffset: hit.startOffset, endOffset: hit.endOffset }])
	) as Record<string, HitStateSnapshot>;
const restoreHitStates = (states: Record<string, HitStateSnapshot>) => {
	visibleHits.value.forEach((hit) => {
		const state = states[hit.id];
		if (!state) return;
		hit.handleStatus = state.handleStatus;
		hit.startOffset = state.startOffset;
		hit.endOffset = state.endOffset;
	});
};

const recoverUnresolvedAnchorsFromEditor = () => {
	const root = editorInstance?.getBody?.() as HTMLElement | null | undefined;
	const recoveries = recoverUnresolvedExactAnchors(root ?? null, visibleHits.value);
	if (!recoveries.length) return 0;
	const recoveryById = new Map(recoveries.map((recovery) => [recovery.id, recovery]));
	visibleHits.value.forEach((hit) => {
		const recovery = recoveryById.get(hit.id);
		if (!recovery) return;
		hit.blockId = recovery.blockId;
		hit.blockOrder = recovery.blockOrder;
		hit.startOffset = recovery.startOffset;
		hit.endOffset = recovery.endOffset;
		hit.anchorStatus = 'LOCATED';
	});
	visibleHits.value.sort(compareHits);
	return recoveries.length;
};

const renderPendingAnnotations = async () => {
	if (!editorInstance || isJobRunning.value) return [];
	return annotations.render(pendingLocatedHits.value);
};

const reconcileAnnotationsAfterHistoryChange = async (shouldMarkInvalidManual: boolean) => {
	annotations.restoreAfterHistory();
	await renderPendingAnnotations();
	if (!shouldMarkInvalidManual) return [];
	const invalidHits = pendingLocatedHits.value.filter((hit) => !annotations.validate(hit).valid);
	if (!invalidHits.length) return [];
	const invalidIds = new Set(invalidHits.map((hit) => hit.id));
	invalidHits.forEach((hit) => {
		hit.handleStatus = 'MANUAL';
	});
	await renderPendingAnnotations();
	return Array.from(invalidIds);
};

const selectNextPendingHit = async (previousHitId?: string) => {
	const hits = pendingLocatedHits.value;
	if (!hits.length) {
		activeHitId.value = '';
		return;
	}
	const previous = visibleHits.value.find((hit) => hit.id === previousHitId);
	const next = previous ? hits.find((hit) => compareHits(hit, previous) > 0) : undefined;
	const target = next ?? hits[0];
	activeCategory.value = target.category;
	activeHitId.value = target.id;
	await nextTick();
	annotations.activate(target.id);
};

const updateStatesFromApply = (result: AnnotationApplyResult) => {
	const anchorUpdates = new Map(result.anchorUpdates.map((update) => [update.id, update]));
	visibleHits.value.forEach((hit) => {
		hit.handleStatus = resolveApplyHandleStatus(hit.handleStatus, hit.id, result);
		const update = anchorUpdates.get(hit.id);
		if (update) {
			hit.startOffset = update.startOffset;
			hit.endOffset = update.endOffset;
		}
	});
};

const recordApplyOperation = (beforeHtml: string, beforeStates: Record<string, HitStateSnapshot>) => {
	const operation: ApplyOperation = {
		beforeHtml,
		afterHtml: getDocumentHtml(),
		beforeStates,
		afterStates: snapshotHitStates(),
	};
	undoableApplyOperations.value.push(operation);
	redoableApplyOperations.value = [];
};

const rollbackWorkingMutation = async (beforeHtml: string, beforeStates: Record<string, HitStateSnapshot>) => {
	restoreHitStates(beforeStates);
	await applyEditorHtml(beforeHtml);
	await renderPendingAnnotations();
	message.error(t('aiProofreading.saveFailedThisOperationWasReversed'));
};

const saveHitStateOrRollback = async (beforeStates: Record<string, HitStateSnapshot>) => {
	return persistOrRollback(saveWorkingStateNow, async () => {
		restoreHitStates(beforeStates);
		await renderPendingAnnotations();
		message.error(t('aiProofreading.saveFailedMatchStatusDidNotChange'));
	});
};

const handleApplyCurrent = async (hit: ProofreadingHit) => {
	const replacement = hit.changeTo?.trim();
	if (!replacement || hit.handleStatus !== 'PENDING') return;
	const beforeHtml = getDocumentHtml();
	const beforeStates = snapshotHitStates();
	applyingSuggestion = true;
	try {
		const result = annotations.applyOne(hit, replacement, pendingLocatedHits.value);
		updateStatesFromApply(result);
		documentHtml.value = getDocumentHtml();
		await renderPendingAnnotations();
		if (!(await persistOrRollback(saveWorkingStateNow, () => rollbackWorkingMutation(beforeHtml, beforeStates)))) {
			return;
		}
		if (result.appliedIds.length) recordApplyOperation(beforeHtml, beforeStates);
		if (result.invalidIds.length) message.warning(t('aiProofreading.textChangedRelatedMatchesAreMarkedAsAffected'));
		await selectNextPendingHit(hit.id);
	} finally {
		applyingSuggestion = false;
	}
};

const handleApplyAll = async (group: ProofreadingIssueGroup) => {
	const replacement = group.changeTo?.trim();
	const targets = group.hits.filter((hit) => hit.handleStatus === 'PENDING' && hit.anchorStatus === 'LOCATED');
	if (!replacement || !targets.length) return;
	const beforeHtml = getDocumentHtml();
	const beforeStates = snapshotHitStates();
	applyingSuggestion = true;
	try {
		const result = annotations.applyMany(targets, replacement, pendingLocatedHits.value);
		updateStatesFromApply(result);
		documentHtml.value = getDocumentHtml();
		await renderPendingAnnotations();
		if (!(await persistOrRollback(saveWorkingStateNow, () => rollbackWorkingMutation(beforeHtml, beforeStates)))) {
			return;
		}
		if (result.appliedIds.length) recordApplyOperation(beforeHtml, beforeStates);
		if (result.invalidIds.length) message.warning(t('aiProofreading.someTextChangedRelatedMatchesAreMarkedAsAffected'));
		await selectNextPendingHit(targets.at(-1)?.id);
	} finally {
		applyingSuggestion = false;
	}
};

const handleIgnoreHit = async (hit: ProofreadingHit) => {
	if (hit.handleStatus !== 'PENDING') return;
	const beforeStates = snapshotHitStates();
	hit.handleStatus = 'IGNORED';
	await renderPendingAnnotations();
	if (!(await saveHitStateOrRollback(beforeStates))) return;
	await selectNextPendingHit(hit.id);
};

const handleMarkManual = async (hit: ProofreadingHit) => {
	if (hit.handleStatus !== 'PENDING') return;
	const beforeStates = snapshotHitStates();
	hit.handleStatus = 'MANUAL';
	await renderPendingAnnotations();
	if (!(await saveHitStateOrRollback(beforeStates))) return;
	await selectNextPendingHit(hit.id);
};

const handleManualHitFromEditor = (hitId: string) => {
	const hit = visibleHits.value.find((item) => item.id === hitId);
	if (!hit || hit.handleStatus !== 'PENDING') return;
	const beforeStates = snapshotHitStates();
	hit.handleStatus = 'MANUAL';
	void (async () => {
		await renderPendingAnnotations();
		if (!(await saveHitStateOrRollback(beforeStates))) return;
		await selectNextPendingHit(hitId);
	})();
};

const handleManualAnchorUpdates = (updates: readonly AnnotationAnchorUpdate[]) => {
	const updatesById = new Map(updates.map((update) => [update.id, update]));
	visibleHits.value.forEach((hit) => {
		const update = updatesById.get(hit.id);
		if (!update || hit.handleStatus !== 'PENDING') return;
		hit.startOffset = update.startOffset;
		hit.endOffset = update.endOffset;
	});
	workingStateSaveStatus.value = 'idle';
	scheduleWorkingStateSave();
};

const handleHitActivate = (hit: ProofreadingHit) => {
	if (hit.handleStatus !== 'PENDING' || hit.anchorStatus !== 'LOCATED') return;
	activeCategory.value = hit.category;
	activeHitId.value = hit.id;
	annotations.activate(hit.id);
};

const handleHitNavigate = ({ hit, step }: { hit: ProofreadingHit; step: number }) => {
	const group = issueGroups.value.find((item) => item.hits.some((candidate) => candidate.id === hit.id));
	if (!group) return;
	const candidates = group.hits.filter((candidate) => candidate.handleStatus === 'PENDING' && candidate.anchorStatus === 'LOCATED');
	const currentIndex = Math.max(
		0,
		candidates.findIndex((candidate) => candidate.id === hit.id)
	);
	const nextIndex = (currentIndex + step + candidates.length) % candidates.length;
	const target = candidates[nextIndex];
	if (target) handleHitActivate(target);
};

const handleCategoryChange = (category: string) => {
	activeCategory.value = category;
	const target = visibleHits.value.find((hit) => hit.category === category && hit.handleStatus === 'PENDING' && hit.anchorStatus === 'LOCATED');
	if (target) handleHitActivate(target);
};

const handleCopySuggestion = async (group: ProofreadingIssueGroup) => {
	const text = group.changeTo?.trim() || group.suggestion?.trim() || group.description.trim();
	try {
		await navigator.clipboard.writeText(text);
		message.success(t('aiProofreading.suggestionCopied'));
	} catch {
		message.error(t('aiProofreading.copyFailedSelectTheSuggestionTextManually'));
	}
};

const handleEditorUndo = () => {
	queueMicrotask(
		() =>
			void (async () => {
				if (suppressHistoryHandling) return;
				const operation = undoableApplyOperations.value.at(-1);
				const statesBeforeHistory = snapshotHitStates();
				let restoredApplyOperation = false;
				if (operation && getDocumentHtml() === operation.beforeHtml) {
					restoreHitStates(historyStatesFor(operation, 'undo'));
					restoredApplyOperation = true;
				}
				const invalidIds = await reconcileAnnotationsAfterHistoryChange(!restoredApplyOperation);
				if (!(await saveWorkingStateNow())) {
					suppressHistoryHandling = true;
					try {
						editorInstance?.undoManager?.redo?.();
						restoreHitStates(operation && restoredApplyOperation ? operation.afterStates : statesBeforeHistory);
						await reconcileAnnotationsAfterHistoryChange(false);
					} finally {
						suppressHistoryHandling = false;
					}
					message.error(t('aiProofreading.saveFailedUndoDidNotTakeEffect'));
					return;
				}
				if (operation && restoredApplyOperation) {
					undoableApplyOperations.value.pop();
					redoableApplyOperations.value.push(operation);
				}
				if (activeHitId.value && invalidIds.includes(activeHitId.value)) await selectNextPendingHit(activeHitId.value);
			})()
	);
};

const handleEditorRedo = () => {
	queueMicrotask(
		() =>
			void (async () => {
				if (suppressHistoryHandling) return;
				const operation = redoableApplyOperations.value.at(-1);
				const statesBeforeHistory = snapshotHitStates();
				let restoredApplyOperation = false;
				if (operation && getDocumentHtml() === operation.afterHtml) {
					restoreHitStates(historyStatesFor(operation, 'redo'));
					restoredApplyOperation = true;
				}
				const invalidIds = await reconcileAnnotationsAfterHistoryChange(!restoredApplyOperation);
				if (!(await saveWorkingStateNow())) {
					suppressHistoryHandling = true;
					try {
						editorInstance?.undoManager?.undo?.();
						restoreHitStates(operation && restoredApplyOperation ? operation.beforeStates : statesBeforeHistory);
						await reconcileAnnotationsAfterHistoryChange(false);
					} finally {
						suppressHistoryHandling = false;
					}
					message.error(t('aiProofreading.saveFailedRedoDidNotTakeEffect'));
					return;
				}
				if (operation && restoredApplyOperation) {
					redoableApplyOperations.value.pop();
					undoableApplyOperations.value.push(operation);
				}
				if (activeHitId.value && invalidIds.includes(activeHitId.value)) await selectNextPendingHit(activeHitId.value);
			})()
	);
};

const handleEditorAddUndo = () => {
	if (!applyingSuggestion) redoableApplyOperations.value = [];
};

const applyEditorHtml = async (html: string) => {
	isHydrating.value = true;
	annotations.clear();
	activeHitId.value = '';
	documentHtml.value = html;
	await nextTick();
	try {
		await editorRef.value?.waitForReady?.();
	} catch {
		// 编辑器仍会通过 v-model 接收正文。
	}
	editorRef.value?.resetHtml?.(html);
	undoableApplyOperations.value = [];
	redoableApplyOperations.value = [];
	await nextTick();
	isHydrating.value = false;
};

const ensureActiveCategory = () => {
	if (visibleHits.value.some((hit) => hit.category === activeCategory.value)) return;
	activeCategory.value = visibleHits.value[0]?.category ?? summaryCardTemplates[0]?.key ?? 'custom';
};

const applyJobResults = async (records: AiProofreadingNs.JobResultItem[], jobId: string) => {
	visibleHits.value = convertJobResultsToHits(records);
	displayJobId.value = jobId;
	ensureActiveCategory();
	await nextTick();
	const recoveredCount = recoverUnresolvedAnchorsFromEditor();
	await renderPendingAnnotations();
	if (recoveredCount) await saveWorkingStateNow();
	const firstPending = pendingLocatedHits.value[0];
	if (firstPending) handleHitActivate(firstPending);
};

const loadJobResults = async (jobId: string, silent = false) => {
	try {
		const response = await fetchProofreadJobResults(jobId);
		await applyJobResults(response.data ?? [], jobId);
	} catch (error) {
		if (!silent) message.error((error as { msg?: string })?.msg || t('aiProofreading.failedToLoadCheckResults'));
		throw error;
	}
};

const restoreDisplayAfterFailure = async () => {
	if (displaySnapshot) {
		visibleHits.value = displaySnapshot.hits;
		displayJobId.value = displaySnapshot.displayJobId;
		activeHitId.value = displaySnapshot.activeHitId;
		displaySnapshot = null;
		ensureActiveCategory();
		await nextTick();
		await renderPendingAnnotations();
		if (activeHitId.value) annotations.activate(activeHitId.value);
		return;
	}
	if (!documentId.value) return;
	try {
		const response = await fetchProofreadWorkspace(documentId.value);
		const fallbackJobId = String(response.data?.displayJobId ?? '');
		if (fallbackJobId && fallbackJobId !== jobStatusCurrentId.value) await loadJobResults(fallbackJobId, true);
	} catch {
		// 任务错误已展示，保留当前工作副本。
	}
};

const handleTerminalJob = async () => {
	const jobId = jobStatusCurrentId.value;
	if (!jobId || handledTerminalJobId.value === jobId) return;
	handledTerminalJobId.value = jobId;
	pauseJobStatusPoll();
	if (jobStatusSnapshot.value?.jobStatus === '2') {
		try {
			await loadJobResults(jobId, true);
			displaySnapshot = null;
			message.success(t('aiProofreading.checkComplete'));
		} catch {
			message.error(t('aiProofreading.checkCompleteButResultsFailedToLoad'));
		}
		return;
	}
	await restoreDisplayAfterFailure();
};

const pollJobStatus = async () => {
	if (!jobStatusCurrentId.value || jobStatusPolling.value || jobStatusIsTerminal.value) return;
	jobStatusPolling.value = true;
	jobStatusError.value = '';
	try {
		const response = await fetchProofreadJobStatus(jobStatusCurrentId.value);
		const data = response.data;
		if (!data) return;
		jobStatusSnapshot.value = {
			jobId: String(data.jobId ?? jobStatusCurrentId.value),
			jobStatus: String(data.jobStatus ?? '1'),
			finishTime: data.finishTime,
			error: data.error,
			processInfo: data.processInfo,
		};
		jobStatusLastUpdated.value = formatDateTime(new Date());
		if (jobStatusIsTerminal.value) await handleTerminalJob();
	} catch (error) {
		jobStatusError.value = (error as { msg?: string })?.msg || t('aiProofreading.failedToQueryTaskStatus');
	} finally {
		jobStatusPolling.value = false;
	}
};

const { pause: pauseJobStatusPoll, resume: resumeJobStatusPoll } = useIntervalFn(() => void pollJobStatus(), JOB_STATUS_POLL_INTERVAL, {
	immediate: false,
});

const startJobStatusTracking = (jobId: string | number, roundNo?: number) => {
	const normalizedId = String(jobId ?? '').trim();
	if (!normalizedId) return;
	jobStatusCurrentId.value = normalizedId;
	jobStatusSnapshot.value = { jobId: normalizedId, jobStatus: '1', roundNo, processInfo: '' };
	jobStatusStartTime.value = formatDateTime(new Date());
	jobStatusLastUpdated.value = jobStatusStartTime.value;
	jobStatusError.value = '';
	handledTerminalJobId.value = '';
	jobStatusDialogVisible.value = true;
	resumeJobStatusPoll();
	void pollJobStatus();
};

const ensureDocumentWorkspace = async () => {
	if (documentId.value) return saveWorkingStateNow();
	const response = await createProofreadDocument({
		fileName: documentName.value.trim() || DEFAULT_DOCUMENT_TITLE,
		htmlContent: getDocumentHtml(),
	});
	const created = response.data;
	if (!created?.documentId) throw new Error(t('aiProofreading.workspaceCreatedButNoDocumentIdWasReturned'));
	documentId.value = String(created.documentId);
	documentName.value = created.fileName?.trim() || documentName.value;
	originalFileAvailable.value = false;
	await applyEditorHtml(created.workingHtml || '');
	workingStateSaveStatus.value = 'saved';
	workingStateSavedAt.value = formatDateTime(new Date());
	await router.replace({ query: { documentId: documentId.value } });
	return true;
};

const handleDimensionApply = async (dimensions: SelectedDimensionPayload[]) => {
	if (isStartingProofread.value) return;
	if (!dimensions.length) {
		message.error(t('aiProofreading.selectAtLeastOneCheckRule'));
		return;
	}
	if (!getDocumentPlainText().trim()) {
		message.error(t('aiProofreading.enterOrUploadContentToCheckFirst'));
		return;
	}
	isStartingProofread.value = true;
	try {
		if (!(await ensureDocumentWorkspace())) {
			message.error(t('aiProofreading.failedToSaveTheWorkingCopyANewCheck'));
			return;
		}
		displaySnapshot = {
			hits: visibleHits.value.map((hit) => ({ ...hit })),
			activeHitId: activeHitId.value,
			displayJobId: displayJobId.value,
		};
		visibleHits.value = [];
		activeHitId.value = '';
		annotations.clear();
		const response = await startProofreadRound(documentId.value, { dimensions });
		const jobId = response.data?.jobId;
		if (jobId == null) throw new Error(t('aiProofreading.taskStartedButNoTaskIdWasReturned'));
		showDimensionModal.value = false;
		startJobStatusTracking(jobId, response.data?.roundNo);
		message.success(t('aiProofreading.checkTaskStarted'));
	} catch (error) {
		await restoreDisplayAfterFailure();
		message.error((error as { msg?: string; message?: string })?.msg || (error as Error)?.message || t('aiProofreading.failedToStartCheck'));
	} finally {
		isStartingProofread.value = false;
	}
};

const handleProofreadStart = () => {
	if (!canStartProofread.value) return;
	showDimensionModal.value = true;
};
const handleViewJobStatus = () => {
	if (!jobStatusCurrentId.value) return message.warning(t('aiProofreading.noCurrentCheckTask'));
	jobStatusDialogVisible.value = true;
	if (isJobRunning.value) void pollJobStatus();
};
const closeJobStatusDialog = () => {
	jobStatusDialogVisible.value = false;
};

const hydrateWorkspace = async (workspaceDocumentId: string, preferredJobId = '') => {
	const response = await fetchProofreadWorkspace(workspaceDocumentId);
	const workspace = response.data;
	if (!workspace) throw new Error(t('aiProofreading.noDocumentWorkspaceReceived'));
	documentId.value = String(workspace.documentId);
	documentName.value = workspace.fileName?.trim() || DEFAULT_DOCUMENT_TITLE;
	originalFileAvailable.value = workspace.originalFileAvailable;
	await applyEditorHtml(workspace.workingHtml || '');
	workingStateSaveStatus.value = 'saved';
	workingStateSavedAt.value = formatDateTime(new Date());
	const latest = workspace.latestJob;
	if (latest) {
		jobStatusCurrentId.value = String(latest.jobId);
		jobStatusSnapshot.value = {
			jobId: String(latest.jobId),
			jobStatus: String(latest.jobStatus),
			roundNo: latest.roundNo,
			finishTime: latest.finishTime,
			error: latest.error,
			processInfo: latest.processInfo,
		};
	}
	if (latest?.jobStatus === '1') {
		visibleHits.value = [];
		resumeJobStatusPoll();
		void pollJobStatus();
		return;
	}
	const resultJobId = String(workspace.displayJobId ?? preferredJobId ?? '');
	if (resultJobId) await loadJobResults(resultJobId, true);
};

const resetProofreadingState = () => {
	annotations.clear();
	visibleHits.value = [];
	displayJobId.value = '';
	activeHitId.value = '';
	activeCategory.value = summaryCardTemplates[0]?.key ?? 'custom';
	jobStatusCurrentId.value = '';
	jobStatusSnapshot.value = null;
	jobStatusStartTime.value = '';
	jobStatusLastUpdated.value = '';
	jobStatusError.value = '';
	handledTerminalJobId.value = '';
	displaySnapshot = null;
	undoableApplyOperations.value = [];
	redoableApplyOperations.value = [];
	originalFileAvailable.value = false;
	pauseJobStatusPoll();
};

const openDocumentPicker = () => fileInputRef.value?.click();
const onDocumentFileChange = (event: Event) => {
	const input = event.target as HTMLInputElement;
	const file = input.files?.[0] ?? null;
	input.value = '';
	if (file) void handleFileChange(file);
};

const handleFileChange = async (file: File) => {
	if (!/\.docx?$/i.test(file.name)) return message.error(t('aiProofreading.onlyDocAndDocxDocumentsAreSupported'));
	isUploadingDocument.value = true;
	try {
		const response = await importProofreadDocument(file);
		const imported = response.data;
		if (!imported) throw new Error(t('aiProofreading.noDocumentContentReceived'));
		resetProofreadingState();
		documentId.value = String(imported.documentId);
		documentName.value = imported.fileName?.trim() || file.name;
		originalFileAvailable.value = true;
		await applyEditorHtml(imported.workingHtml || '');
		workingStateSaveStatus.value = 'saved';
		workingStateSavedAt.value = formatDateTime(new Date());
		await router.replace({ query: { documentId: documentId.value } });
		message.success(t('aiProofreading.documentLoaded'));
	} catch (error) {
		message.error((error as { msg?: string; message?: string })?.msg || (error as Error)?.message || t('aiProofreading.uploadFailed'));
	} finally {
		isUploadingDocument.value = false;
	}
};

const downloadBlob = (blob: Blob, fileName: string) => {
	const url = URL.createObjectURL(blob);
	const link = document.createElement('a');
	link.href = url;
	link.download = fileName;
	document.body.appendChild(link);
	link.click();
	link.remove();
	URL.revokeObjectURL(url);
};

const handleDownloadOriginal = async () => {
	if (!documentId.value || !originalFileAvailable.value || isDownloadingOriginal.value) return;
	isDownloadingOriginal.value = true;
	try {
		const response = await downloadProofreadOriginal(documentId.value);
		const blob = response instanceof Blob ? response : (response as { data?: Blob }).data;
		if (!(blob instanceof Blob)) throw new Error(t('aiProofreading.invalidSourceDownloadResponse'));
		downloadBlob(blob, documentName.value || t('aiProofreading.sourceDocx'));
	} catch (error) {
		message.error((error as { msg?: string; message?: string })?.msg || (error as Error)?.message || t('aiProofreading.failedToDownloadSource'));
	} finally {
		isDownloadingOriginal.value = false;
	}
};

const handleExportDocx = async () => {
	if (isExportingDocx.value || !getDocumentHtml()) return;
	isExportingDocx.value = true;
	try {
		const response = await exportDocxFromHtml({ html: getDocumentHtml(), baseUrl: baseURL || undefined });
		const blob = response instanceof Blob ? response : (response as { data?: Blob }).data;
		if (!(blob instanceof Blob)) throw new Error(t('aiProofreading.invalidRevisedDocumentExportResponse'));
		const baseName = (documentName.value || t('aiProofreading.document')).replace(/\.docx?$/i, '');
		downloadBlob(blob, t('aiProofreading.revisedDocx', { value0: baseName }));
		message.success(t('aiProofreading.revisedDocumentExported'));
	} catch (error) {
		message.error(
			(error as { msg?: string; message?: string })?.msg || (error as Error)?.message || t('aiProofreading.failedToExportRevisedDocument')
		);
	} finally {
		isExportingDocx.value = false;
	}
};

const handleEditorInit = (editor: any) => {
	editorInstance = editor;
	annotations.attach(
		editor,
		(hitId: string | null) => {
			if (!hitId) return;
			const hit = visibleHits.value.find((item) => item.id === hitId);
			if (hit) {
				activeHitId.value = hit.id;
				activeCategory.value = hit.category;
			}
		},
		handleManualHitFromEditor,
		handleManualAnchorUpdates
	);
	editor.on('Undo', handleEditorUndo);
	editor.on('Redo', handleEditorRedo);
	editor.on('AddUndo', handleEditorAddUndo);
	editorRef.value?.resetHtml?.(documentHtml.value);
	void (async () => {
		const recoveredCount = recoverUnresolvedAnchorsFromEditor();
		await renderPendingAnnotations();
		if (recoveredCount) await saveWorkingStateNow();
	})();
};

const hasUnsavedWorkingState = () => Boolean(documentId.value) && !isJobRunning.value && workingStateSaveStatus.value !== 'saved';
const handleBeforeUnload = (event: BeforeUnloadEvent) => {
	if (!hasUnsavedWorkingState()) return;
	event.preventDefault();
	event.returnValue = '';
};

onBeforeRouteLeave(async () => {
	if (!hasUnsavedWorkingState()) return true;
	if (await saveWorkingStateNow()) return true;
	message.error(t('aiProofreading.failedToSaveTheWorkingCopyNavigationWasCanceled'));
	return false;
});

onMounted(async () => {
	window.addEventListener('beforeunload', handleBeforeUnload);
	void loadProofreadSteps();
	const routeDocumentId = String(route.query.documentId ?? '').trim();
	const routeJobId = String(route.query.jobId ?? '').trim();
	try {
		if (routeDocumentId) {
			await hydrateWorkspace(routeDocumentId);
			return;
		}
		if (!routeJobId) return;
		const response = await fetchProofreadHistoryDetail(routeJobId);
		const detail = response.data;
		if (!detail) throw new Error(t('aiProofreading.noHistoryRecordReceived'));
		if (detail.documentId) {
			await hydrateWorkspace(String(detail.documentId), routeJobId);
			await router.replace({ query: { documentId: String(detail.documentId), fromHistory: '1' } });
			return;
		}
		documentName.value = detail.fileName?.trim() || DEFAULT_DOCUMENT_TITLE;
		await applyEditorHtml(detail.fileContent || '');
		jobStatusCurrentId.value = routeJobId;
		jobStatusSnapshot.value = {
			jobId: routeJobId,
			jobStatus: String(detail.jobStatus ?? '2'),
			finishTime: detail.finishTime ?? undefined,
			error: detail.error ?? undefined,
		};
		await loadJobResults(routeJobId, true);
	} catch (error) {
		message.error((error as { msg?: string; message?: string })?.msg || (error as Error)?.message || t('aiProofreading.failedToLoadDocument'));
	}
});

onBeforeUnmount(() => {
	cancelWorkingStateSave();
	pauseJobStatusPoll();
	window.removeEventListener('beforeunload', handleBeforeUnload);
	if (editorInstance) {
		editorInstance.off('Undo', handleEditorUndo);
		editorInstance.off('Redo', handleEditorRedo);
		editorInstance.off('AddUndo', handleEditorAddUndo);
	}
	annotations.detach();
});
</script>

<style scoped lang="scss">
@use './index.scss' as *;
</style>
