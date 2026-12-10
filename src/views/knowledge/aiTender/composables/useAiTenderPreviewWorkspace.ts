import { i18n } from '/@/i18n';
const t = (key: string, params?: Record<string, unknown>) => i18n.global.t(key, params ?? {});
import { computed, onScopeDispose, ref, shallowRef, toValue, type MaybeRefOrGetter } from 'vue';
import { watchImmediate } from '@vueuse/core';
import { useMessage } from '/@/hooks/message';
import { generateUUID } from '/@/utils/other';
import type {
	AiTenderId,
	AiTenderItemDraft,
	AiTenderReference,
	AiTenderRun,
	AiTenderRunType,
	AiTenderSection,
	AiTenderSectionDraft,
	AiTenderStage,
	AiTenderWorkspace,
} from '/@/types/aiTender';
import { applyPreviewTenderRun } from '../mock/previewTender';
import { completedStages, stageForProject, stageForRun } from '../core/workflowState';
import { useAiTenderPreviewStore } from './useAiTenderPreviewStore';

const MOCK_STEP_DELAY_MS = 360;

export function useAiTenderPreviewWorkspace(projectId: MaybeRefOrGetter<string | null>) {
	const previewStore = useAiTenderPreviewStore();
	const workspace = ref<AiTenderWorkspace | null>(null);
	const loading = shallowRef(false);
	const saving = shallowRef(false);
	const startingRun = shallowRef(false);
	const sourceContentLoading = shallowRef(false);
	const sectionContentLoading = shallowRef(false);
	const selectedStage = shallowRef<AiTenderStage>('UPLOAD');
	const activeSectionId = shallowRef<AiTenderId | null>(null);
	const activeRun = ref<AiTenderRun | null>(null);
	const canEdit = computed(() => true);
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
		return {
			mandatory: items.value.filter((item) => item.itemType !== 'RISK' && item.mandatory).length,
			scoring: scoringItems.value.length,
			scoreTotal: scoringItems.value.reduce((sum, item) => sum + Number(item.maxScore ?? 0), 0),
			sections: leafSections.length,
			written: leafSections.filter((section) => section.writeStatus === 'COMPLETED').length,
			highRisk: riskItems.value.filter((item) => item.severity === 'HIGH' || item.severity === 'CRITICAL').length,
		};
	});
	let operationSequence = 0;
	let disposed = false;

	async function loadWorkspace(options: { silent?: boolean; preserveStage?: boolean } = {}): Promise<boolean> {
		const id = toValue(projectId);
		if (!id || disposed) return false;
		const sequence = ++operationSequence;
		if (!options.silent) loading.value = true;
		await wait(options.silent ? 80 : 180);
		if (disposed || sequence !== operationSequence || toValue(projectId) !== id) return false;
		const next = previewStore.getWorkspace(id);
		workspace.value = next;
		activeRun.value = next?.latestRun ?? null;
		syncActiveSection();
		if (next && !options.preserveStage) selectedStage.value = stageForProject(next.project);
		if (!options.silent) loading.value = false;
		return Boolean(next);
	}

	async function startRun(runType: AiTenderRunType, options: { sectionId?: AiTenderId; retry?: boolean } = {}): Promise<void> {
		const current = workspace.value;
		if (!current || busy.value || saving.value || disposed) return;
		if (runType === 'WRITE_SECTION' && !options.sectionId) {
			useMessage().warning(t('aiTender.selectALeafChapterToGenerate'));
			return;
		}
		const sequence = ++operationSequence;
		const runId = `${current.project.id}-${runType.toLowerCase()}-${Date.now()}`;
		const startedAt = formatDateTime(new Date());
		startingRun.value = true;
		selectedStage.value = stageForRun(runType);
		activeRun.value = createRunningRun(current.project.id, runId, runType, options.sectionId, startedAt);
		setRunningProjectStatus(current, runType);
		current.latestRun = activeRun.value;
		previewStore.saveWorkspace(current);
		startingRun.value = false;

		await updateProgress(sequence, 38);
		await updateProgress(sequence, 76);
		if (disposed || sequence !== operationSequence || !workspace.value) return;

		applyPreviewTenderRun(workspace.value, runType, options.sectionId);
		const completedRun: AiTenderRun = {
			...activeRun.value!,
			status: 'SUCCEEDED',
			progress: 100,
			endTime: formatDateTime(new Date()),
			durationMs: MOCK_STEP_DELAY_MS * 2,
		};
		activeRun.value = completedRun;
		workspace.value.latestRun = completedRun;
		previewStore.saveWorkspace(workspace.value);
		syncActiveSection();
		useMessage().success(t('aiTender.demoTaskCompleteResultsAreSavedOnlyInThis'));
	}

	async function saveRequirements(itemsToSave: AiTenderItemDraft[]): Promise<void> {
		const current = workspace.value;
		if (!current || saving.value || busy.value || disposed) return;
		await withSaving(() => {
			const sourceId = current.source?.id ?? null;
			current.items = itemsToSave.map((item, index) => ({
				...item,
				id: item.id ?? `${current.project.id}-item-local-${Date.now()}-${index}`,
				projectId: current.project.id,
				sourceId: item.sourceId ?? sourceId,
				sortOrder: index,
			}));
			current.sections = [];
			current.visuals = [];
			current.project.status = 'REQUIREMENTS_READY';
			current.project.requirementsVersion += 1;
			current.project.outlineVersion = 0;
			current.project.documentVersion = 0;
			current.project.projectVersion += 1;
			current.project.updateTime = formatDateTime(new Date());
			persistCurrent();
			selectedStage.value = 'REQUIREMENTS';
			useMessage().success(t('aiTender.responseMatrixSavedToTheDemoSession'));
		});
	}

	async function saveOutline(sectionsToSave: AiTenderSectionDraft[]): Promise<void> {
		const current = workspace.value;
		if (!current || saving.value || busy.value || disposed) return;
		await withSaving(() => {
			current.sections = flattenDraftSections(current.project.id, sectionsToSave);
			current.items = current.items.filter((item) => item.itemType !== 'RISK');
			current.visuals = [];
			current.project.status = 'OUTLINE_READY';
			current.project.outlineVersion += 1;
			current.project.documentVersion = 0;
			current.project.projectVersion += 1;
			current.project.updateTime = formatDateTime(new Date());
			persistCurrent();
			syncActiveSection();
			selectedStage.value = 'OUTLINE';
			useMessage().success(t('aiTender.bidOutlineSavedToTheDemoSession'));
		});
	}

	async function saveSection(sectionId: AiTenderId, contentMd: string): Promise<void> {
		const current = workspace.value;
		if (!current || saving.value || busy.value || disposed) return;
		await withSaving(() => {
			current.sections = current.sections.map((section) =>
				section.id === sectionId
					? {
							...section,
							contentMd,
							writeStatus: 'COMPLETED',
							contentVersion: section.contentVersion + 1,
					  }
					: section
			);
			current.items = current.items.filter((item) => item.itemType !== 'RISK');
			current.project.status = 'DRAFT_READY';
			current.project.documentVersion += 1;
			current.project.projectVersion += 1;
			current.project.updateTime = formatDateTime(new Date());
			persistCurrent();
			useMessage().success(t('aiTender.chapterTextSavedToTheDemoSession'));
		});
	}

	async function saveReferenceDatasets(datasetIds: AiTenderId[]): Promise<void> {
		const current = workspace.value;
		if (!current || saving.value || disposed) return;
		await withSaving(() => {
			const files = current.references.filter((item) => item.referenceType === 'FILE');
			const datasets: AiTenderReference[] = datasetIds.map((datasetId, index) => ({
				id: `${current.project.id}-dataset-local-${index + 1}`,
				projectId: current.project.id,
				referenceType: 'DATASET',
				datasetId,
				datasetName: datasetName(datasetId),
				status: 'READY',
				createTime: formatDateTime(new Date()),
			}));
			current.references = [...datasets, ...files];
			persistCurrent();
			useMessage().success(t('aiTender.knowledgeBaseSelectionSavedToTheDemoSession'));
		});
	}

	async function uploadReferenceFiles(files: File[]): Promise<void> {
		const current = workspace.value;
		if (!current || !files.length || saving.value || disposed) return;
		await withSaving(() => {
			const now = formatDateTime(new Date());
			const added: AiTenderReference[] = files.map((file, index) => ({
				id: `${current.project.id}-file-local-${Date.now()}-${index}`,
				projectId: current.project.id,
				referenceType: 'FILE',
				fileName: file.name,
				fileExtension: file.name.split('.').pop()?.toLowerCase() ?? null,
				fileSize: file.size,
				status: 'READY',
				createTime: now,
			}));
			current.references = [...current.references, ...added];
			persistCurrent();
			useMessage().success(t('aiTender.referenceAddedToTheDemoSession'));
		});
	}

	async function removeReference(referenceId: AiTenderId): Promise<void> {
		if (!workspace.value || saving.value || disposed) return;
		await withSaving(() => {
			if (!workspace.value) return;
			workspace.value.references = workspace.value.references.filter((item) => item.id !== referenceId);
			persistCurrent();
		});
	}

	async function saveAutoIllustration(autoIllustration: boolean): Promise<void> {
		if (!workspace.value || saving.value || disposed) return;
		await withSaving(() => {
			if (!workspace.value) return;
			workspace.value.project.autoIllustration = autoIllustration;
			workspace.value.project.projectVersion += 1;
			workspace.value.project.updateTime = formatDateTime(new Date());
			persistCurrent();
		});
	}

	async function uploadVisualPng(visualId: AiTenderId, png: Blob): Promise<void> {
		if (!workspace.value || disposed) return;
		const imageUrl = URL.createObjectURL(png);
		workspace.value.visuals = workspace.value.visuals.map((visual) => (visual.id === visualId ? { ...visual, imageUrl, status: 'ENABLED' } : visual));
		persistCurrent();
	}

	async function failVisual(visualId: AiTenderId): Promise<void> {
		removeVisualLocally(visualId);
	}

	async function toggleVisual(visualId: AiTenderId, enabled: boolean): Promise<void> {
		if (!workspace.value || disposed) return;
		workspace.value.visuals = workspace.value.visuals.map((visual) =>
			visual.id === visualId ? { ...visual, status: enabled ? 'ENABLED' : 'DISABLED' } : visual
		);
		persistCurrent();
	}

	async function removeVisual(visualId: AiTenderId): Promise<void> {
		removeVisualLocally(visualId);
	}

	function removeVisualLocally(visualId: AiTenderId): void {
		if (!workspace.value || disposed) return;
		workspace.value.visuals = workspace.value.visuals.filter((visual) => visual.id !== visualId);
		persistCurrent();
	}

	function selectStage(stage: AiTenderStage): void {
		selectedStage.value = stage;
	}

	function selectSection(sectionId: AiTenderId): void {
		activeSectionId.value = sectionId;
	}

	async function updateProgress(sequence: number, progress: number): Promise<void> {
		await wait(MOCK_STEP_DELAY_MS);
		if (disposed || sequence !== operationSequence || !activeRun.value || !workspace.value) return;
		activeRun.value = { ...activeRun.value, status: 'RUNNING', progress };
		workspace.value.latestRun = activeRun.value;
	}

	async function withSaving(action: () => void): Promise<void> {
		const sequence = ++operationSequence;
		saving.value = true;
		await wait(180);
		if (!disposed && sequence === operationSequence) action();
		if (sequence === operationSequence) saving.value = false;
	}

	function persistCurrent(): void {
		if (!workspace.value) return;
		workspace.value = previewStore.saveWorkspace(workspace.value);
	}

	function syncActiveSection(): void {
		const currentSections = workspace.value?.sections ?? [];
		if (activeSectionId.value && currentSections.some((section) => section.id === activeSectionId.value)) return;
		activeSectionId.value =
			currentSections.find((section) => !currentSections.some((child) => child.parentId === section.id))?.id ?? currentSections[0]?.id ?? null;
	}

	watchImmediate(
		() => toValue(projectId),
		(id) => {
			operationSequence += 1;
			workspace.value = null;
			activeRun.value = null;
			activeSectionId.value = null;
			saving.value = false;
			startingRun.value = false;
			if (id) void loadWorkspace();
		}
	);

	onScopeDispose(() => {
		disposed = true;
		operationSequence += 1;
		loading.value = false;
		saving.value = false;
		startingRun.value = false;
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

function createRunningRun(
	projectId: string,
	runId: string,
	runType: AiTenderRunType,
	sectionId: AiTenderId | undefined,
	startTime: string
): AiTenderRun {
	return {
		runId,
		projectId,
		sectionId: sectionId ?? null,
		runType,
		status: 'PENDING',
		progress: 8,
		startTime,
	};
}

function setRunningProjectStatus(workspace: AiTenderWorkspace, runType: AiTenderRunType): void {
	const statuses = {
		INTERPRET: 'INTERPRETING',
		EXTRACT: 'EXTRACTING',
		OUTLINE: 'OUTLINING',
		WRITE_SECTION: 'WRITING',
		WRITE_ALL: 'WRITING',
		CHECK: 'CHECKING',
	} as const;
	workspace.project.status = statuses[runType];
}

function flattenDraftSections(
	projectId: string,
	sections: readonly AiTenderSectionDraft[],
	parentId: AiTenderId | null = null,
	level = 1,
	parentNo = ''
): AiTenderSection[] {
	return sections.flatMap((section, index) => {
		const id = section.id ?? `${projectId}-section-local-${generateUUID().slice(0, 8)}`;
		const sectionNo = parentNo ? `${parentNo}.${index + 1}` : String(index + 1);
		const children = flattenDraftSections(projectId, section.children ?? [], id, level + 1, sectionNo);
		const normalized: AiTenderSection = {
			id,
			projectId,
			parentId,
			sourceItemId: section.sourceItemId ?? null,
			sectionNo,
			title: section.title.trim(),
			sectionType: children.length ? 'GROUP' : 'CONTENT',
			level,
			sortOrder: index,
			planJson: section.planJson ?? null,
			contentMd: section.contentMd ?? null,
			writeStatus: section.contentMd?.trim() ? 'COMPLETED' : 'PENDING',
			contentVersion: section.contentMd?.trim() ? 1 : 0,
		};
		return [normalized, ...children];
	});
}

function datasetName(datasetId: string): string {
	const names: Record<string, string> = {
		'preview-dataset-product': '国产化终端产品资料库',
		'preview-dataset-service': '项目实施与售后服务案例库',
		'preview-dataset-company': '企业资质与业绩材料库',
	};
	return names[datasetId] ?? `演示知识库 ${datasetId}`;
}

function formatDateTime(value: Date): string {
	const pad = (number: number) => String(number).padStart(2, '0');
	return `${value.getFullYear()}-${pad(value.getMonth() + 1)}-${pad(value.getDate())} ${pad(value.getHours())}:${pad(value.getMinutes())}:${pad(
		value.getSeconds()
	)}`;
}

function wait(duration: number): Promise<void> {
	return new Promise((resolve) => window.setTimeout(resolve, duration));
}
