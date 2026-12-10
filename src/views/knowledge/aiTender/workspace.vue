<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { computed, shallowRef, watch } from 'vue';
import { useEventListener } from '@vueuse/core';
import { onBeforeRouteLeave, onBeforeRouteUpdate, useRouter } from 'vue-router';
import { saveAs } from 'file-saver';
import { ArrowLeft, Document, Download, Refresh, WarningFilled } from '@element-plus/icons-vue';
import { downloadAiTenderDocument } from '/@/api/knowledge/aiTender';
import { useMessage, useMessageBox } from '/@/hooks/message';
import type { AiTenderId, AiTenderItemDraft, AiTenderRunType, AiTenderSectionDraft, AiTenderStage } from '/@/types/aiTender';
import TenderDiscardCheckPanel from './components/TenderDiscardCheckPanel.vue';
import TenderInterpretationPanel from './components/TenderInterpretationPanel.vue';
import TenderOutlineEditor from './components/TenderOutlineEditor.vue';
import TenderReferencePanel from './components/TenderReferencePanel.vue';
import TenderRequirementMatrix from './components/TenderRequirementMatrix.vue';
import TenderWorkflowSteps from './components/TenderWorkflowSteps.vue';
import TenderWritingWorkspace from './components/TenderWritingWorkspace.vue';
import { errorMessage } from './composables/useAiTenderProjects';
import { useAiTenderWorkspace } from './composables/useAiTenderWorkspace';
import { getStatusLabel, runActionLabel } from './core/workflowState';
import { isPreviewMode } from '../utils/previewMock';

interface Props {
	projectId: AiTenderId;
}

const props = defineProps<Props>();
const router = useRouter();
const messageBox = useMessageBox();
const downloading = shallowRef(false);
const hasUnsavedChanges = shallowRef(false);
const uploadView = shallowRef<'SOURCE' | 'REFERENCES'>('SOURCE');
let discardConfirmation: Promise<boolean> | null = null;

const {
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
	sections,
	references,
	visuals,
	requirements,
	scoringItems,
	disqualificationItems,
	riskItems,
	completed,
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
} = useAiTenderWorkspace(() => props.projectId);

const currentProject = computed(() => workspace.value?.project ?? null);
const source = computed(() => workspace.value?.source ?? null);
const canExport = computed(() => sections.value.some((section) => section.writeStatus === 'COMPLETED'));
const responseItems = computed(() => [...requirements.value, ...scoringItems.value, ...disqualificationItems.value]);
const failedRun = computed(() => (activeRun.value?.status === 'FAILED' ? activeRun.value : null));
const discardCheckProgress = computed(() =>
	activeRun.value?.runType === 'CHECK' && (activeRun.value.status === 'PENDING' || activeRun.value.status === 'RUNNING')
		? activeRun.value.progress
		: 0
);
const canRetryWriting = computed(
	() =>
		(activeRun.value?.status === 'PENDING' || activeRun.value?.status === 'RUNNING') &&
		(activeRun.value.runType === 'WRITE_SECTION' || activeRun.value.runType === 'WRITE_ALL')
);
const failureMessage = computed(
	() =>
		failedRun.value?.errorMessage ||
		(currentProject.value?.status === 'FAILED' ? currentProject.value.errorMessage : null) ||
		t('aiTender.aiTaskFailedCheckTheInputAndTryAgain2')
);
async function backToProjects(): Promise<void> {
	await router.replace({ path: '/knowledge/aiTender/index' });
}

async function confirmDiscardChanges(message = t('aiTender.unsavedChangesWillBeLostWhenYouLeaveContinue')): Promise<boolean> {
	if (!hasUnsavedChanges.value) return true;
	if (discardConfirmation) return discardConfirmation;
	const confirmation = (async () => {
		try {
			await messageBox.confirm(message);
			return true;
		} catch {
			return false;
		}
	})();
	discardConfirmation = confirmation;
	try {
		return await confirmation;
	} finally {
		if (discardConfirmation === confirmation) discardConfirmation = null;
	}
}

async function handleSelectStage(stage: AiTenderStage): Promise<void> {
	if (stage === selectedStage.value || saving.value || busy.value) return;
	if (!(await confirmDiscardChanges())) return;
	selectStage(stage);
	hasUnsavedChanges.value = false;
}

async function refreshWorkspace(): Promise<void> {
	if (!(await confirmDiscardChanges(t('aiTender.refreshingDiscardsUnsavedChangesContinue')))) return;
	if (await loadWorkspace()) hasUnsavedChanges.value = false;
}

async function requestRun(runType: AiTenderRunType, options: { sectionId?: AiTenderId; retry?: boolean } = {}): Promise<void> {
	if (options.retry) {
		try {
			await messageBox.confirm(t('aiTender.thisStopsTheCurrentWritingTaskAndGeneratesOnly'));
		} catch {
			return;
		}
	}
	const impact = runImpact(runType, options.sectionId);
	if (!options.retry && (hasUnsavedChanges.value || impact)) {
		const unsaved = hasUnsavedChanges.value ? t('aiTender.unsavedChangesWillAlsoBeLost') : '';
		try {
			await messageBox.confirm(t('aiTender.continue', { value0: impact || t('aiTender.theCurrentStepWillRunAgain'), value1: unsaved }));
		} catch {
			return;
		}
	}
	await startRun(runType, options);
}

async function handleSaveRequirements(items: AiTenderItemDraft[]): Promise<void> {
	if (sections.value.length || riskItems.value.length) {
		try {
			await messageBox.confirm(t('aiTender.savingTheResponseMatrixClearsTheOutlineChapterText'));
		} catch {
			return;
		}
	}
	await saveRequirements(items);
}

async function handleSaveOutline(outline: AiTenderSectionDraft[]): Promise<void> {
	if (sections.value.some((section) => section.writeStatus === 'COMPLETED') || riskItems.value.length) {
		try {
			await messageBox.confirm(t('aiTender.savingThisOutlineClearsExistingChapterTextAndRisk'));
		} catch {
			return;
		}
	}
	await saveOutline(outline);
}

async function handleSaveSection(sectionId: AiTenderId, contentMd: string): Promise<void> {
	if (riskItems.value.length) {
		try {
			await messageBox.confirm(t('aiTender.savingChapterTextInvalidatesExistingDisqualificationRiskResultsRun'));
		} catch {
			return;
		}
	}
	await saveSection(sectionId, contentMd);
}

function runImpact(runType: AiTenderRunType, sectionId?: AiTenderId): string {
	if (
		runType === 'INTERPRET' &&
		(currentProject.value?.interpretationContent || responseItems.value.length || riskItems.value.length || sections.value.length)
	) {
		return t('aiTender.analysisReplacesExistingAnalysisResultsAndClearsTheResponse');
	}
	if (runType === 'EXTRACT' && (responseItems.value.length || riskItems.value.length || sections.value.length)) {
		return t('aiTender.extractionReplacesTheResponseMatrixAndClearsTheOutline');
	}
	if (runType === 'OUTLINE' && (sections.value.length || riskItems.value.length)) {
		return t('aiTender.outlineGenerationReplacesTheOutlineAndClearsExistingText');
	}
	if (
		runType === 'WRITE_SECTION' &&
		(riskItems.value.length || sections.value.some((section) => section.id === sectionId && section.writeStatus === 'COMPLETED'))
	) {
		return t('aiTender.generationReplacesThisChapterTextAndInvalidatesRiskResults');
	}
	if (runType === 'WRITE_ALL' && (riskItems.value.length || sections.value.some((section) => section.writeStatus === 'COMPLETED'))) {
		return riskItems.value.length ? t('aiTender.generatingUnfinishedChaptersPreservesExistingTextAndInvalidatesRisk') : '';
	}
	if (runType === 'CHECK' && riskItems.value.length) {
		return t('aiTender.theNewCheckReplacesExistingDisqualificationRiskResults');
	}
	return '';
}

async function downloadDocument(): Promise<void> {
	const project = currentProject.value;
	if (!project || downloading.value || hasUnsavedChanges.value) return;
	if (isPreviewMode) {
		useMessage().warning(t('aiTender.thisActionIsUnavailableInTheDemo'));
		return;
	}
	downloading.value = true;
	try {
		const document = await downloadAiTenderDocument(project.id);
		saveAs(document, `${safeFilename(project.projectName)}.docx`);
	} catch (error: unknown) {
		useMessage().error(errorMessage(error, t('aiTender.failedToDownloadWordBidDocument')));
	} finally {
		downloading.value = false;
	}
}

function safeFilename(value: string): string {
	return value.replace(/[\\/:*?"<>|]/g, '-').trim() || t('aiTender.aiBidDocument');
}

useEventListener(window, 'beforeunload', (event: BeforeUnloadEvent) => {
	if (!hasUnsavedChanges.value) return;
	event.preventDefault();
	event.returnValue = '';
});

watch(
	() => props.projectId,
	() => {
		hasUnsavedChanges.value = false;
	}
);

onBeforeRouteLeave(async () => confirmDiscardChanges());
onBeforeRouteUpdate(async (to, from) => {
	if (String(to.query.id ?? '') === String(from.query.id ?? '')) return true;
	return confirmDiscardChanges();
});
</script>

<template>
	<div class="layout-padding">
		<div
			v-loading="loading"
			class="layout-padding-auto layout-padding-view box-border h-full min-h-0 !overflow-x-hidden !overflow-y-auto !p-0 min-[1281px]:!overflow-y-hidden"
		>
			<template v-if="workspace && currentProject">
				<header
					class="flex min-h-[60px] items-center justify-between gap-4 border-b border-[var(--el-border-color-lighter)] bg-[var(--el-bg-color)] px-4 py-2 max-[720px]:flex-col max-[720px]:items-stretch"
				>
					<div class="flex min-w-0 items-center gap-2.5">
						<el-button :icon="ArrowLeft" size="small" circle :aria-label="t('aiTender.backToProjects')" @click="backToProjects" />
						<div class="min-w-0">
							<div class="flex min-w-0 items-center gap-2">
								<h1
									class="m-0 overflow-hidden text-ellipsis whitespace-nowrap text-[17px] font-semibold text-[var(--el-text-color-primary)]"
									:title="currentProject.projectName"
								>
									{{ currentProject.projectName }}
								</h1>
								<el-tag size="small" effect="light">{{ getStatusLabel(currentProject.status) }}</el-tag>
							</div>
							<p class="mb-0 mt-0.5 text-[11px] text-[var(--el-text-color-secondary)]">
								{{ t('aiTender.projectVersion', { version: currentProject.projectVersion }) }}
								<span v-if="source">· {{ source.fileName }}</span>
							</p>
						</div>
					</div>
					<div class="flex min-w-0 items-center gap-2 max-[720px]:justify-end">
						<el-button size="small" :icon="Refresh" :loading="loading" :disabled="saving || busy" @click="refreshWorkspace">{{
							t('aiTender.refresh')
						}}</el-button>
						<el-button
							:icon="Download"
							type="primary"
							size="small"
							:loading="downloading"
							:disabled="!canExport || hasUnsavedChanges"
							:title="hasUnsavedChanges ? t('aiTender.saveYourChangesBeforeExport') : t('aiTender.exportSavedBidText')"
							@click="downloadDocument"
							>{{ t('aiTender.exportWord') }}</el-button
						>
					</div>
				</header>

				<div
					v-if="
						selectedStage !== 'WRITING' &&
						selectedStage !== 'CHECK' &&
						activeRun &&
						(activeRun.status === 'PENDING' || activeRun.status === 'RUNNING')
					"
					class="grid grid-cols-[minmax(0,1fr)_minmax(210px,0.35fr)] items-center gap-5 border-b border-[var(--el-color-primary-light-7)] bg-[var(--el-color-primary-light-9)] px-6 py-2.5 max-[720px]:grid-cols-1 max-[720px]:items-stretch"
					aria-live="polite"
				>
					<div>
						<strong class="block text-[13px] text-[var(--el-color-primary)]">{{ runActionLabel(activeRun.runType) }}</strong>
						<span class="mt-0.5 block text-[11px] text-[var(--el-text-color-secondary)]">{{
							t('aiTender.taskInProgressResultsSaveToTheCurrentProject')
						}}</span>
					</div>
					<div>
						<span class="mb-1 block text-right font-mono font-bold text-[var(--el-color-primary)]">{{ activeRun.progress }}%</span>
						<el-progress :percentage="activeRun.progress" :show-text="false" :stroke-width="6" />
					</div>
				</div>

				<div
					v-else-if="failedRun || currentProject.status === 'FAILED'"
					class="flex items-start gap-3 border-b border-[var(--el-color-danger-light-7)] bg-[var(--el-color-danger-light-9)] px-6 py-3 text-[var(--el-color-danger)]"
					role="alert"
				>
					<el-icon class="mt-0.5 shrink-0"><WarningFilled /></el-icon>
					<div class="min-w-0">
						<strong class="block text-[13px]">{{
							t('aiTender.taskFailed', { task: failedRun ? runActionLabel(failedRun.runType) : t('aiTender.aiProcessing') })
						}}</strong>
						<span class="mt-1 block break-words text-xs leading-5 text-[var(--el-text-color-secondary)]">{{ failureMessage }}</span>
					</div>
				</div>

				<div class="grid min-h-0 flex-1 grid-cols-[220px_minmax(0,1fr)] bg-[var(--el-bg-color)] max-[1100px]:grid-cols-1">
					<aside
						class="border-r border-[var(--el-border-color-lighter)] bg-[var(--el-bg-color)] px-3 py-5 max-[1100px]:border-b max-[1100px]:border-r-0"
					>
						<h2 class="mb-4 mt-0 px-2 text-sm font-semibold text-[var(--el-text-color-primary)]">{{ t('aiTender.preparationWorkflow') }}</h2>
						<TenderWorkflowSteps
							:project="currentProject"
							:current="selectedStage"
							:completed="completed"
							:disabled="saving || busy"
							@select="handleSelectStage"
						/>
					</aside>

					<main
						class="min-w-0 max-[720px]:p-3 min-[1101px]:min-h-0"
						:class="selectedStage === 'WRITING' ? 'h-full min-h-0 overflow-hidden px-4 py-3' : 'overflow-y-auto px-6 py-5'"
					>
						<section v-if="selectedStage === 'UPLOAD'" class="flex h-full min-h-0 flex-col bg-[var(--el-bg-color)]">
							<header
								class="flex min-h-10 items-center justify-between gap-3 border-b border-[var(--el-border-color-lighter)] pb-2 max-[720px]:flex-wrap"
							>
								<div v-if="source" class="flex min-w-0 items-center gap-2.5">
									<span
										class="grid size-8 shrink-0 place-items-center rounded-md bg-[var(--el-fill-color-extra-light)] text-[var(--el-color-primary)]"
									>
										<el-icon><Document /></el-icon>
									</span>
									<div class="min-w-0">
										<strong class="block truncate text-sm text-[var(--el-text-color-primary)]" :title="source.fileName">{{ source.fileName }}</strong>
										<span class="block text-[11px] text-[var(--el-text-color-secondary)]"
											>{{ t('aiTender.parsed')
											}}<template v-if="source.contentLength"
												>· {{ t('aiTender.characterCount', { count: source.contentLength.toLocaleString() }) }}</template
											>
										</span>
									</div>
									<el-tag class="shrink-0" type="success" size="small" effect="light">{{ t('aiTender.mainTenderDocument') }}</el-tag>
								</div>
								<span v-else class="text-xs text-[var(--el-text-color-secondary)]">{{ t('aiTender.noTenderDocumentUploaded') }}</span>
								<div class="flex items-center gap-2">
									<el-radio-group v-model="uploadView" size="small">
										<el-radio-button value="SOURCE">{{ t('aiTender.tenderDocument') }}</el-radio-button>
										<el-radio-button value="REFERENCES">{{ t('aiTender.relatedReferences') }}</el-radio-button>
									</el-radio-group>
									<el-button
										v-if="canEdit"
										type="primary"
										size="small"
										:disabled="!source || busy || saving"
										:loading="busy || saving"
										@click="requestRun('INTERPRET')"
										>{{ t('aiTender.startAiAnalysis') }}</el-button
									>
								</div>
							</header>
							<section
								v-if="uploadView === 'SOURCE' && source?.parsedContent"
								v-loading="sourceContentLoading"
								class="mt-3 flex min-h-[420px] flex-1 flex-col overflow-hidden rounded-[10px] border border-[var(--el-border-color-lighter)] min-[1281px]:min-h-0"
								aria-labelledby="parsed-source-title"
							>
								<h3
									id="parsed-source-title"
									class="m-0 border-b border-[var(--el-border-color-lighter)] px-4 py-3 text-sm font-medium text-[var(--el-text-color-regular)]"
								>
									{{ t('aiTender.parsedText') }}
								</h3>
								<pre
									class="m-0 min-h-0 flex-1 overflow-y-auto whitespace-pre-wrap break-words px-5 py-4 font-sans text-[15px] leading-[1.75] text-[var(--el-text-color-regular)]"
									>{{ source.parsedContent }}</pre
								>
							</section>
							<el-empty
								v-else-if="uploadView === 'SOURCE'"
								v-loading="sourceContentLoading"
								:description="sourceContentLoading ? t('aiTender.loadingParsedText') : t('aiTender.noParsedTextToDisplay')"
							/>
							<TenderReferencePanel
								v-else
								:references="references"
								:auto-illustration="currentProject.autoIllustration"
								:saving="saving"
								:disabled="!canEdit || busy"
								@save-datasets="saveReferenceDatasets"
								@upload-files="uploadReferenceFiles"
								@remove="removeReference"
								@toggle-auto="saveAutoIllustration"
							/>
						</section>

						<TenderInterpretationPanel
							v-else-if="selectedStage === 'INTERPRET'"
							:content="currentProject.interpretationContent"
							:source="source"
							:run="activeRun"
							:busy="busy || saving"
							:readonly="!canEdit"
							@generate="requestRun('INTERPRET')"
						/>

						<TenderRequirementMatrix
							v-else-if="selectedStage === 'REQUIREMENTS'"
							:items="responseItems"
							:saving="saving"
							:busy="busy"
							:disabled="!canEdit"
							@dirty-change="hasUnsavedChanges = $event"
							@save="handleSaveRequirements"
							@generate="requestRun('EXTRACT')"
						/>

						<TenderOutlineEditor
							v-else-if="selectedStage === 'OUTLINE'"
							:sections="sections"
							:items="responseItems"
							:saving="saving"
							:busy="busy"
							:disabled="!canEdit"
							@dirty-change="hasUnsavedChanges = $event"
							@save="handleSaveOutline"
							@generate="requestRun('OUTLINE')"
						/>

						<TenderWritingWorkspace
							v-else-if="selectedStage === 'WRITING'"
							:sections="sections"
							:visuals="visuals"
							:active-section-id="activeSectionId"
							:run="activeRun"
							:saving="saving"
							:busy="busy"
							:retrying="startingRun"
							:content-loading="sectionContentLoading"
							:allow-retry="canRetryWriting"
							:disabled="!canEdit"
							@dirty-change="hasUnsavedChanges = $event"
							@select="selectSection"
							@save="handleSaveSection"
							@generate-section="(sectionId) => requestRun('WRITE_SECTION', { sectionId })"
							@generate-all="requestRun('WRITE_ALL')"
							@retry-all="requestRun('WRITE_ALL', { retry: true })"
							@visual-rendered="uploadVisualPng"
							@visual-failed="failVisual"
							@visual-toggle="toggleVisual"
							@visual-delete="removeVisual"
						/>

						<TenderDiscardCheckPanel
							v-else
							:items="riskItems"
							:busy="busy || saving"
							:disabled="!canEdit"
							:checked="currentProject.status === 'CHECKED'"
							:progress="discardCheckProgress"
							@check="requestRun('CHECK')"
						/>
					</main>
				</div>
			</template>
			<el-empty v-else-if="!loading" :description="t('aiTender.projectDoesNotExistOrAccessIsDenied')">
				<el-button type="primary" @click="backToProjects">{{ t('aiTender.backToProjects') }}</el-button>
			</el-empty>
		</div>
	</div>
</template>
