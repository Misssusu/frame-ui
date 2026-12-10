import { i18n } from '/@/i18n';
const t = (key: string, params?: Record<string, unknown>) => i18n.global.t(key, params ?? {});
import { computed, onScopeDispose, ref, shallowRef, toValue, type MaybeRefOrGetter } from 'vue';
import { useTimeoutPoll, watchImmediate } from '@vueuse/core';
import {
	deleteAiTenderReference,
	getAiTenderRun,
	getAiTenderSection,
	getAiTenderSource,
	getAiTenderWorkspace,
	saveAiTenderOutline,
	saveAiTenderReferenceDatasets,
	saveAiTenderRequirements,
	saveAiTenderSection,
	saveAiTenderSettings,
	startAiTenderRun,
	uploadAiTenderReferenceFiles,
} from '/@/api/knowledge/aiTender';
import { useMessage } from '/@/hooks/message';
import type {
	AiTenderId,
	AiTenderItemDraft,
	AiTenderOutlineNodeSaveDTO,
	AiTenderOutlineSaveDTO,
	AiTenderRun,
	AiTenderRunStartDTO,
	AiTenderRunType,
	AiTenderSection,
	AiTenderSectionDraft,
	AiTenderStage,
	AiTenderWorkspace,
} from '/@/types/aiTender';
import { auth } from '/@/utils/authFunction';
import { isPreviewMode } from '../../utils/previewMock';
import { errorMessage } from './useAiTenderProjects';
import { useAiTenderPreviewWorkspace } from './useAiTenderPreviewWorkspace';
import { completedStages, stageForProject, stageForRun } from '../core/workflowState';
import {
	hasPendingAssets,
	mergeRunObservation,
	mergeWorkspaceDetails,
	normalizeRun,
	normalizeSection,
	normalizeSource,
	normalizeWorkspace,
} from '../core/workspaceNormalizers';
import { useAiTenderVisuals } from './useAiTenderVisuals';

const POLL_DELAY_MS = 1_500;
const ASSET_POLL_DELAY_MS = 2_000;

export function useAiTenderWorkspace(projectId: MaybeRefOrGetter<string | null>) {
	if (isPreviewMode) return useAiTenderPreviewWorkspace(projectId);
	return useAiTenderRemoteWorkspace(projectId);
}

function useAiTenderRemoteWorkspace(projectId: MaybeRefOrGetter<string | null>) {
	const workspace = ref<AiTenderWorkspace | null>(null);
	const loading = shallowRef(false);
	const saving = shallowRef(false);
	const startingRun = shallowRef(false);
	const sourceContentLoading = shallowRef(false);
	const sectionContentLoading = shallowRef(false);
	const selectedStage = shallowRef<AiTenderStage>('UPLOAD');
	const activeSectionId = shallowRef<AiTenderId | null>(null);
	const activeRun = ref<AiTenderRun | null>(null);
	const canEdit = computed(() => auth('knowledge_aiTender_edit'));
	const items = computed(() => workspace.value?.items ?? []);
	const sections = computed(() => workspace.value?.sections ?? []);
	const references = computed(() => workspace.value?.references ?? []);
	const visuals = computed(() => workspace.value?.visuals ?? []);
	const requirements = computed(() => items.value.filter((item) => item.itemType === 'REQUIREMENT'));
	const scoringItems = computed(() => items.value.filter((item) => item.itemType === 'SCORE'));
	const disqualificationItems = computed(() => items.value.filter((item) => item.itemType === 'DISQUALIFICATION'));
	const riskItems = computed(() => items.value.filter((item) => item.itemType === 'RISK'));
	const completed = computed(() =>
		workspace.value ? completedStages(workspace.value.project, workspace.value.items, workspace.value.sections) : []
	);
	const busy = computed(() => startingRun.value || activeRun.value?.status === 'PENDING' || activeRun.value?.status === 'RUNNING');
	const coverage = computed(() => {
		const leafSections = sections.value.filter((section) => !sections.value.some((child) => child.parentId === section.id));
		const written = leafSections.filter((section) => section.writeStatus === 'COMPLETED').length;
		return {
			mandatory: items.value.filter((item) => item.itemType !== 'RISK' && item.mandatory).length,
			scoring: scoringItems.value.length,
			scoreTotal: scoringItems.value.reduce((sum, item) => sum + Number(item.maxScore ?? 0), 0),
			sections: leafSections.length,
			written,
			highRisk: riskItems.value.filter((item) => item.severity === 'HIGH' || item.severity === 'CRITICAL').length,
		};
	});
	const pollingRunId = shallowRef<AiTenderId | null>(null);
	let loadSequence = 0;
	let pollGeneration = 0;
	let mutationSequence = 0;
	let runStartSequence = 0;
	let sourceLoadSequence = 0;
	let sectionLoadSequence = 0;
	let disposed = false;
	const loadedSectionVersions = new Map<AiTenderId, number>();
	const pollInFlightGenerations = new Set<number>();
	const { uploadVisualPng, failVisual, toggleVisual, removeVisual } = useAiTenderVisuals({
		workspace,
		projectId,
		canEdit,
		isDisposed: () => disposed,
	});
	const { pause: pausePoll, resume: resumePoll } = useTimeoutPoll(pollRun, POLL_DELAY_MS, { immediate: false });
	const { pause: pauseAssetPoll, resume: resumeAssetPoll } = useTimeoutPoll(pollAssets, ASSET_POLL_DELAY_MS, { immediate: false });

	async function loadWorkspace(options: { silent?: boolean; preserveStage?: boolean } = {}): Promise<boolean> {
		const id = toValue(projectId);
		if (!id || disposed) return false;
		const sequence = ++loadSequence;
		if (!options.silent) loading.value = true;
		try {
			const response = await getAiTenderWorkspace(id);
			if (disposed || sequence !== loadSequence) return false;
			const normalized = mergeWorkspaceDetails(workspace.value, normalizeWorkspace(response.data));
			pruneLoadedSectionVersions(normalized.sections);
			const latest = normalized.latestRun
				? mergeRunObservation(activeRun.value, normalized.latestRun)
				: activeRun.value && pollingRunId.value === activeRun.value.runId
				? activeRun.value
				: null;
			workspace.value = { ...normalized, latestRun: latest };
			if (!activeSectionId.value || !normalized.sections.some((section) => section.id === activeSectionId.value)) {
				activeSectionId.value =
					normalized.sections.find((section) => !normalized.sections.some((child) => child.parentId === section.id))?.id ??
					normalized.sections[0]?.id ??
					null;
			}
			activeRun.value = latest;
			if (latest && (latest.status === 'PENDING' || latest.status === 'RUNNING')) {
				if (pollingRunId.value !== latest.runId) schedulePoll(latest.runId);
			} else if (pollingRunId.value) {
				clearPoll();
			}
			if (!options.preserveStage) {
				selectedStage.value =
					latest &&
					(latest.status === 'PENDING' || latest.status === 'RUNNING' || (normalized.project.status === 'FAILED' && latest.status === 'FAILED'))
						? stageForRun(latest.runType)
						: stageForProject(normalized.project);
			}
			loadDetailsForCurrentStage();
			return true;
		} catch (error: unknown) {
			if (sequence === loadSequence && !options.silent) useMessage().error(errorMessage(error, t('aiTender.failedToLoadBidWorkspace')));
			return false;
		} finally {
			if (sequence === loadSequence && !options.silent) loading.value = false;
		}
	}

	async function startRun(runType: AiTenderRunType, options: { sectionId?: AiTenderId; retry?: boolean } = {}): Promise<void> {
		const current = workspace.value;
		if (!current || startingRun.value || saving.value || (!options.retry && busy.value) || !canEdit.value || disposed) return;
		const currentProjectId = current.project.id;
		const sequence = ++runStartSequence;
		const sectionId = options.sectionId;
		startingRun.value = true;
		if (options.retry) clearPoll();
		try {
			const modelName = current.project.modelName ?? undefined;
			let input: AiTenderRunStartDTO;
			if (runType === 'WRITE_SECTION') {
				if (!sectionId) {
					useMessage().warning(t('aiTender.selectALeafChapterToGenerate'));
					return;
				}
				input = { runType, sectionId, modelName, retry: options.retry };
			} else if (runType === 'WRITE_ALL') {
				input = { runType, modelName, retry: options.retry };
			} else {
				input = { runType, modelName };
			}
			invalidateWorkspaceLoads();
			const response = await startAiTenderRun(current.project.id, input);
			if (disposed || sequence !== runStartSequence || toValue(projectId) !== currentProjectId) return;
			invalidateWorkspaceLoads();
			activeRun.value = normalizeRun(response.data);
			selectedStage.value = stageForRun(runType);
			schedulePoll(activeRun.value.runId);
		} catch (error: unknown) {
			if (sequence === runStartSequence && toValue(projectId) === currentProjectId) {
				useMessage().error(errorMessage(error, t('aiTender.failedToStartTask')));
				if (options.retry && activeRun.value && (activeRun.value.status === 'PENDING' || activeRun.value.status === 'RUNNING')) {
					schedulePoll(activeRun.value.runId);
				}
			}
		} finally {
			if (sequence === runStartSequence) startingRun.value = false;
		}
	}

	async function saveRequirements(itemsToSave: AiTenderItemDraft[]): Promise<void> {
		const current = workspace.value;
		if (!current || saving.value || busy.value || !canEdit.value || disposed) return;
		const currentProjectId = current.project.id;
		const sequence = ++mutationSequence;
		invalidateWorkspaceLoads();
		saving.value = true;
		try {
			const response = await saveAiTenderRequirements(current.project.id, {
				projectVersion: current.project.projectVersion,
				items: itemsToSave,
			});
			if (disposed || sequence !== mutationSequence || toValue(projectId) !== currentProjectId) return;
			invalidateWorkspaceLoads();
			loadedSectionVersions.clear();
			workspace.value = normalizeWorkspace(response.data);
			selectedStage.value = 'REQUIREMENTS';
			useMessage().success(t('aiTender.responseMatrixSavedTheSystemRegeneratesTheOutlineText'));
		} catch (error: unknown) {
			if (sequence === mutationSequence && toValue(projectId) === currentProjectId) {
				useMessage().error(errorMessage(error, t('aiTender.failedToSaveResponseMatrix')));
			}
		} finally {
			if (sequence === mutationSequence) saving.value = false;
		}
	}

	async function saveOutline(sectionsToSave: AiTenderSectionDraft[]): Promise<void> {
		const current = workspace.value;
		if (!current || saving.value || busy.value || !canEdit.value || disposed) return;
		const currentProjectId = current.project.id;
		const sequence = ++mutationSequence;
		invalidateWorkspaceLoads();
		saving.value = true;
		const payload: AiTenderOutlineSaveDTO = {
			projectVersion: current.project.projectVersion,
			sections: sectionsToSave.map(toOutlineNode),
		};
		try {
			const response = await saveAiTenderOutline(current.project.id, payload);
			if (disposed || sequence !== mutationSequence || toValue(projectId) !== currentProjectId) return;
			invalidateWorkspaceLoads();
			loadedSectionVersions.clear();
			workspace.value = normalizeWorkspace(response.data);
			selectedStage.value = 'OUTLINE';
			useMessage().success(t('aiTender.outlineSavedWritingAndRiskChecksUseThisVersion'));
		} catch (error: unknown) {
			if (sequence === mutationSequence && toValue(projectId) === currentProjectId) {
				useMessage().error(errorMessage(error, t('aiTender.failedToSaveBidOutline')));
			}
		} finally {
			if (sequence === mutationSequence) saving.value = false;
		}
	}

	async function saveSection(sectionId: AiTenderId, contentMd: string): Promise<void> {
		const current = workspace.value;
		if (!current || saving.value || busy.value || !canEdit.value || disposed) return;
		const currentProjectId = current.project.id;
		const sequence = ++mutationSequence;
		invalidateWorkspaceLoads();
		saving.value = true;
		try {
			const response = await saveAiTenderSection(current.project.id, sectionId, {
				projectVersion: current.project.projectVersion,
				contentMd,
			});
			if (disposed || sequence !== mutationSequence || toValue(projectId) !== currentProjectId) return;
			invalidateWorkspaceLoads();
			const normalized = mergeWorkspaceDetails(current, normalizeWorkspace(response.data));
			const savedSection = normalized.sections.find((section) => section.id === sectionId);
			if (savedSection) {
				savedSection.contentMd = contentMd;
				loadedSectionVersions.set(sectionId, savedSection.contentVersion);
			}
			workspace.value = normalized;
			useMessage().success(t('aiTender.chapterTextSaved'));
		} catch (error: unknown) {
			if (sequence === mutationSequence && toValue(projectId) === currentProjectId) {
				useMessage().error(errorMessage(error, t('aiTender.failedToSaveChapter')));
			}
		} finally {
			if (sequence === mutationSequence) saving.value = false;
		}
	}

	async function saveReferenceDatasets(datasetIds: AiTenderId[]): Promise<void> {
		const current = workspace.value;
		if (!current || saving.value || !canEdit.value || disposed) return;
		const currentProjectId = current.project.id;
		const sequence = ++mutationSequence;
		saving.value = true;
		try {
			const response = await saveAiTenderReferenceDatasets(currentProjectId, datasetIds);
			if (disposed || sequence !== mutationSequence || toValue(projectId) !== currentProjectId) return;
			workspace.value = mergeWorkspaceDetails(current, normalizeWorkspace(response.data));
			useMessage().success(t('aiTender.knowledgeBaseSelectionSaved'));
		} catch (error: unknown) {
			if (sequence === mutationSequence) useMessage().error(errorMessage(error, t('aiTender.failedToSaveKnowledgeBaseSelection')));
		} finally {
			if (sequence === mutationSequence) saving.value = false;
		}
	}

	async function uploadReferenceFiles(files: File[]): Promise<void> {
		const current = workspace.value;
		if (!current || !files.length || saving.value || !canEdit.value || disposed) return;
		const currentProjectId = current.project.id;
		const sequence = ++mutationSequence;
		saving.value = true;
		try {
			const response = await uploadAiTenderReferenceFiles(currentProjectId, files);
			if (disposed || sequence !== mutationSequence || toValue(projectId) !== currentProjectId) return;
			workspace.value = mergeWorkspaceDetails(current, normalizeWorkspace(response.data));
			useMessage().success(t('aiTender.referenceUploadedParsingInProgress'));
		} catch (error: unknown) {
			if (sequence === mutationSequence) useMessage().error(errorMessage(error, t('aiTender.failedToUploadReference')));
		} finally {
			if (sequence === mutationSequence) saving.value = false;
		}
	}

	async function removeReference(referenceId: AiTenderId): Promise<void> {
		const current = workspace.value;
		if (!current || saving.value || !canEdit.value || disposed) return;
		const currentProjectId = current.project.id;
		const sequence = ++mutationSequence;
		saving.value = true;
		try {
			await deleteAiTenderReference(currentProjectId, referenceId);
			if (disposed || sequence !== mutationSequence || toValue(projectId) !== currentProjectId || !workspace.value) return;
			workspace.value = {
				...workspace.value,
				references: workspace.value.references.filter((reference) => reference.id !== referenceId),
			};
		} catch (error: unknown) {
			if (sequence === mutationSequence) useMessage().error(errorMessage(error, t('aiTender.failedToDeleteReference')));
		} finally {
			if (sequence === mutationSequence) saving.value = false;
		}
	}

	async function saveAutoIllustration(autoIllustration: boolean): Promise<void> {
		const current = workspace.value;
		if (!current || saving.value || !canEdit.value || disposed) return;
		const currentProjectId = current.project.id;
		const sequence = ++mutationSequence;
		saving.value = true;
		try {
			const response = await saveAiTenderSettings(currentProjectId, autoIllustration);
			if (disposed || sequence !== mutationSequence || toValue(projectId) !== currentProjectId) return;
			workspace.value = mergeWorkspaceDetails(current, normalizeWorkspace(response.data));
		} catch (error: unknown) {
			if (sequence === mutationSequence) useMessage().error(errorMessage(error, t('aiTender.failedToSaveAutomaticIllustrationSettings')));
		} finally {
			if (sequence === mutationSequence) saving.value = false;
		}
	}

	function selectStage(stage: AiTenderStage): void {
		selectedStage.value = stage;
		loadDetailsForCurrentStage();
	}

	function selectSection(sectionId: AiTenderId): void {
		activeSectionId.value = sectionId;
		void loadSectionContent(sectionId);
	}

	async function loadSourceContent(): Promise<void> {
		const current = workspace.value;
		const source = current?.source;
		if (!current || !source || source.parsedContent || sourceContentLoading.value || disposed) return;
		const currentProjectId = current.project.id;
		const currentSourceId = source.id;
		const sequence = ++sourceLoadSequence;
		sourceContentLoading.value = true;
		try {
			const response = await getAiTenderSource(currentProjectId);
			if (disposed || sequence !== sourceLoadSequence || toValue(projectId) !== currentProjectId || !workspace.value) return;
			const normalized = normalizeSource(response.data);
			if (normalized.id !== currentSourceId || workspace.value.source?.id !== currentSourceId) return;
			workspace.value = { ...workspace.value, source: normalized };
		} catch (error: unknown) {
			if (sequence === sourceLoadSequence && toValue(projectId) === currentProjectId) {
				useMessage().error(errorMessage(error, t('aiTender.failedToLoadTenderSource')));
			}
		} finally {
			if (sequence === sourceLoadSequence) sourceContentLoading.value = false;
		}
	}

	async function loadSectionContent(sectionId: AiTenderId): Promise<void> {
		const current = workspace.value;
		const section = current?.sections.find((item) => item.id === sectionId);
		if (!current || !section || disposed || loadedSectionVersions.get(sectionId) === section.contentVersion) return;
		const currentProjectId = current.project.id;
		const requestedVersion = section.contentVersion;
		const sequence = ++sectionLoadSequence;
		sectionContentLoading.value = true;
		try {
			const response = await getAiTenderSection(currentProjectId, sectionId);
			if (disposed || sequence !== sectionLoadSequence || toValue(projectId) !== currentProjectId || !workspace.value) return;
			const normalized = normalizeSection(response.data);
			const target = workspace.value.sections.find((item) => item.id === sectionId);
			if (!target || target.contentVersion !== requestedVersion || normalized.contentVersion !== requestedVersion) return;
			workspace.value = {
				...workspace.value,
				sections: workspace.value.sections.map((item) => (item.id === sectionId ? { ...item, contentMd: normalized.contentMd ?? null } : item)),
			};
			loadedSectionVersions.set(sectionId, requestedVersion);
		} catch (error: unknown) {
			if (sequence === sectionLoadSequence && toValue(projectId) === currentProjectId) {
				useMessage().error(errorMessage(error, t('aiTender.failedToLoadChapterText')));
			}
		} finally {
			if (sequence === sectionLoadSequence) sectionContentLoading.value = false;
		}
	}

	function loadDetailsForCurrentStage(): void {
		if (selectedStage.value === 'UPLOAD' || selectedStage.value === 'INTERPRET') {
			void loadSourceContent();
		}
		if (selectedStage.value === 'WRITING' && activeSectionId.value) {
			void loadSectionContent(activeSectionId.value);
		}
	}

	function pruneLoadedSectionVersions(nextSections: AiTenderSection[]): void {
		const versions = new Map(nextSections.map((section) => [section.id, section.contentVersion]));
		for (const [sectionId, version] of loadedSectionVersions) {
			if (versions.get(sectionId) !== version) loadedSectionVersions.delete(sectionId);
		}
	}

	function invalidateWorkspaceLoads(): void {
		loadSequence += 1;
		loading.value = false;
	}

	function clearPoll(): void {
		pausePoll();
		pollGeneration += 1;
		pollingRunId.value = null;
	}

	function schedulePoll(runId: AiTenderId): void {
		if (disposed || pollingRunId.value === runId) return;
		pausePoll();
		pollGeneration += 1;
		pollingRunId.value = runId;
		resumePoll();
	}

	async function pollRun(): Promise<void> {
		const runId = pollingRunId.value;
		const projectIdAtStart = toValue(projectId);
		const generation = pollGeneration;
		if (!runId || disposed) {
			pausePoll();
			return;
		}
		if (pollInFlightGenerations.has(generation)) return;
		pollInFlightGenerations.add(generation);
		let response: Awaited<ReturnType<typeof getAiTenderRun>> | null = null;
		try {
			response = await getAiTenderRun(runId);
		} catch (error: unknown) {
			if (disposed || generation !== pollGeneration || pollingRunId.value !== runId || toValue(projectId) !== projectIdAtStart) return;
			clearPoll();
			useMessage().error(errorMessage(error, t('aiTender.failedToReadTaskStatusRefreshTheWorkspace')));
		} finally {
			pollInFlightGenerations.delete(generation);
		}
		if (!response || disposed || generation !== pollGeneration || pollingRunId.value !== runId || toValue(projectId) !== projectIdAtStart) return;
		const previousProgress = activeRun.value?.runId === runId ? activeRun.value.progress : 0;
		const run = mergeRunObservation(activeRun.value, normalizeRun(response.data));
		activeRun.value = run;
		if (run.status === 'PENDING' || run.status === 'RUNNING') {
			if (run.runType === 'WRITE_ALL' && run.progress > previousProgress) {
				await loadWorkspace({ silent: true, preserveStage: true });
			}
			return;
		}
		clearPoll();
		const terminalPollGeneration = pollGeneration;
		const terminalMutationSequence = mutationSequence;
		const terminalRunStartSequence = runStartSequence;
		await loadWorkspace({ silent: true, preserveStage: true });
		if (
			disposed ||
			toValue(projectId) !== projectIdAtStart ||
			pollGeneration !== terminalPollGeneration ||
			mutationSequence !== terminalMutationSequence ||
			runStartSequence !== terminalRunStartSequence
		)
			return;
		if (run.status === 'SUCCEEDED') {
			useMessage().success(t('aiTender.aiTaskCompletedResultsSaved'));
		} else {
			useMessage().error(run.errorMessage || t('aiTender.aiTaskFailedCheckTheInputAndTryAgain'));
		}
	}

	async function pollAssets(): Promise<void> {
		if (disposed || !hasPendingAssets(workspace.value)) {
			pauseAssetPoll();
			return;
		}
		await loadWorkspace({ silent: true, preserveStage: true });
		if (!hasPendingAssets(workspace.value)) pauseAssetPoll();
	}

	watchImmediate(
		() => hasPendingAssets(workspace.value),
		(pending) => {
			if (pending && !disposed) resumeAssetPoll();
			else pauseAssetPoll();
		}
	);

	watchImmediate(
		() => toValue(projectId),
		(id) => {
			clearPoll();
			mutationSequence += 1;
			runStartSequence += 1;
			saving.value = false;
			startingRun.value = false;
			workspace.value = null;
			activeRun.value = null;
			activeSectionId.value = null;
			loadedSectionVersions.clear();
			sourceLoadSequence += 1;
			sectionLoadSequence += 1;
			sourceContentLoading.value = false;
			sectionContentLoading.value = false;
			if (id) void loadWorkspace();
		}
	);

	onScopeDispose(() => {
		disposed = true;
		loadSequence += 1;
		mutationSequence += 1;
		runStartSequence += 1;
		sourceLoadSequence += 1;
		sectionLoadSequence += 1;
		clearPoll();
		pauseAssetPoll();
		loading.value = false;
		saving.value = false;
		startingRun.value = false;
		sourceContentLoading.value = false;
		sectionContentLoading.value = false;
	});

	return {
		workspace,
		loading,
		saving,
		selectedStage,
		activeSectionId,
		activeRun,
		startingRun,
		sourceContentLoading,
		sectionContentLoading,
		canEdit,
		busy,
		items,
		sections,
		references,
		visuals,
		requirements,
		scoringItems,
		disqualificationItems,
		riskItems,
		completed,
		coverage,
		loadWorkspace,
		startRun,
		saveRequirements,
		saveOutline,
		saveSection,
		saveReferenceDatasets,
		uploadReferenceFiles,
		removeReference,
		saveAutoIllustration,
		uploadVisualPng,
		failVisual,
		toggleVisual,
		removeVisual,
		selectStage,
		selectSection,
	};
}

function toOutlineNode(section: AiTenderSectionDraft): AiTenderOutlineNodeSaveDTO {
	return {
		id: section.id,
		sourceItemId: section.sourceItemId ?? null,
		title: section.title.trim(),
		planJson: section.planJson ?? null,
		children: section.children?.map(toOutlineNode) ?? [],
	};
}
