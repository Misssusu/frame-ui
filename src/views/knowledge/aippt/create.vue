<script setup lang="ts" name="AipptCreate">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { computed, onBeforeUnmount, onMounted, reactive, ref, shallowRef, watch } from 'vue';
import { useClipboard } from '@vueuse/core';
import { Back, EditPen } from '@element-plus/icons-vue';
import { saveAs } from 'file-saver';
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router';
import {
	applyAipptOutlineText,
	getAipptProject,
	getAipptTemplate,
	regenerateAipptVisual,
	registerAipptDocument,
	reviewAipptVisual,
	saveAipptPlanningDraft,
} from '/@/api/knowledge/aippt';
import { useMessage, useMessageBox } from '/@/hooks/message';
import { useUserInfo } from '/@/stores/userInfo';
import { auth } from '/@/utils/authFunction';
import { isPreviewMode } from '../utils/previewMock';
import type {
	AipptGenerateFormValue,
	AipptGenerationDoneResult,
	AipptId,
	AipptOutline,
	AipptOutlineDoneResult,
	AipptProject,
	AipptSlide,
	AipptTemplate,
	AipptVisualKind,
} from '/@/types/aippt';
import GenerateForm from './components/GenerateForm.vue';
import GenerateSettings from './components/GenerateSettings.vue';
import GenerationProgress from './components/GenerationProgress.vue';
import OutlineEditor from './components/OutlineEditor.vue';
import OutlineTextReview from './components/OutlineTextReview.vue';
import TemplateSelector from './components/TemplateSelector.vue';
import VisualReview from './components/VisualReview.vue';
import { useAipptDraftRecovery } from './composables/useAipptDraftRecovery';
import { AipptSseCancelledError, useAipptSse } from './composables/useAipptSse';
import {
	createGenerationState,
	normalizeOutline,
	reduceGenerationState,
	validateGenerationDoneSnapshot,
	type AipptGenerationAction,
} from './core/generationState';
import { compileAipptPptx, loadAipptTemplateTheme } from './core/pptxCompiler';
import { cloneAipptSlide as cloneSlide, parseSavedAipptSlides as parseSavedSlides } from './core/slideModel';
import { isAipptInfographic, renderAipptInfographicSvg, type AipptVisualTheme } from './core/visualPlan';
import { analyzeOutlineText, outlineFromTextAnalysis } from './core/outlineTextAnalysis';
import { createBlankOutline, DEFAULT_END_TEXT, validatePlanning } from './core/planning';
import { useAipptPreviewStore } from './composables/useAipptPreviewStore';
import {
	createPreviewAipptFormDefaults,
	createPreviewProject,
	createPreviewProjectId,
	getPreviewTemplate,
	getPreviewTemplatePalette,
} from './mock/previewData';
import { compilePreviewAipptPptx, safePreviewPptxFilename } from './mock/previewPptx';

const route = useRoute();
const router = useRouter();
const userStore = useUserInfo();
const message = useMessage();
const messageBox = useMessageBox();
const sse = useAipptSse();
const previewStore = useAipptPreviewStore();
const { copy: copyToClipboard } = useClipboard({ legacy: true });

const createRoutePath = route.path;
const initialProjectId = readQueryValue(route.query.id);
const projectId = shallowRef<AipptId | null>(initialProjectId || null);
const loadingProject = shallowRef(Boolean(initialProjectId));
const loadError = shallowRef('');
const initialized = shallowRef(false);
const savingDraft = shallowRef(false);
const applyingOutlineText = shallowRef(false);
const outlineRequestSignature = shallowRef('');
const readonlyMode = computed(
	() =>
		!isPreviewMode &&
		(readQueryValue(route.query.readonly) === '1' || (projectId.value ? !auth('knowledge_aippt_edit') : !auth('knowledge_aippt_add')))
);
const currentUserId = computed(() => String(userStore.userInfos?.user?.userId ?? ''));
const state = ref(createGenerationState());
const DEFAULT_COVER_SUBTITLE = '本演示文稿由 PIG AI 生成';
const LEGACY_COVER_SUBTITLES = ['本内容由 PIG AI 生成', '来至于 PIG AI自动生成'];
const form = reactive<AipptGenerateFormValue>(
	isPreviewMode
		? createPreviewAipptFormDefaults()
		: {
				title: '',
				coverSubtitle: DEFAULT_COVER_SUBTITLE,
				endText: DEFAULT_END_TEXT,
				supplement: '',
				requirementFile: null,
				language: 'zh-CN',
				contentStyle: 'GENERAL',
				contentPageCount: 12,
				modelName: '',
		  }
);
const selectedTemplateId = shallowRef<AipptId | null>(null);
const selectedTemplate = shallowRef<AipptTemplate | null>(null);
const requirementsCollapsed = shallowRef(false);
const modelAvailable = shallowRef(false);
const savedSlides = shallowRef<AipptSlide[]>([]);
const savedProjectVersion = shallowRef<number | null>(null);
const registeringDocument = shallowRef(false);
const visualReviewBusy = shallowRef(false);
const visualTheme = shallowRef<AipptVisualTheme | null>(null);
const CONTENTS_ITEMS_PER_SLIDE = 6;

const activeVisualReviewSlide = computed(() =>
	state.value.slides.find(
		(slide) => slide.type === 'CONTENT' && slide.visual && isAipptInfographic(slide.visual.kind) && slide.visual.reviewStatus !== 'APPROVED'
	)
);
const unresolvedVisualCount = computed(
	() =>
		state.value.slides.filter(
			(slide) => slide.type === 'CONTENT' && slide.visual && isAipptInfographic(slide.visual.kind) && slide.visual.reviewStatus !== 'APPROVED'
		).length
);

const recovery = useAipptDraftRecovery({
	userId: currentUserId.value,
	projectId: () => (projectId.value == null ? undefined : String(projectId.value)),
});

const editableOutline = computed<AipptOutline>({
	get: () => state.value.outline ?? createBlankOutline(form.title),
	set: (value) => {
		state.value.outline = value;
	},
});
const outlineValidation = computed(() => validatePlanning(state.value.outline));
const requestChangedAfterOutline = computed(() =>
	Boolean(state.value.outline && outlineRequestSignature.value && outlineRequestSignature.value !== currentRequestSignature())
);
const showOutlineWorkspace = computed(() => !loadError.value && ['FORM', 'OUTLINE_EDITING'].includes(state.value.stage));
const outlineTextAnalysis = computed(() => analyzeOutlineText(state.value.outlineText));
const hasUnappliedOutlineText = computed(() => state.value.stage === 'OUTLINE_REVIEW' && Boolean(state.value.outlineText.trim()));

function dispatch(action: AipptGenerationAction): void {
	state.value = reduceGenerationState(state.value, action);
}

async function initialize(): Promise<void> {
	try {
		if (initialProjectId) {
			const result = await loadProject(initialProjectId);
			if (result !== 'ready') return;
		}
		restoreLocalRecovery();
	} finally {
		initialized.value = true;
		loadingProject.value = false;
	}
}

async function loadProject(id: string): Promise<'ready' | 'redirected' | 'failed'> {
	try {
		if (isPreviewMode) {
			const project = previewStore.getProject(id);
			if (!project) throw new Error(t('aippt.theDemoProjectDoesNotExistOrThisSession'));
			applyProject(project);
			await loadSelectedTemplate(project);
			return 'ready';
		}
		const response = await getAipptProject(id);
		const project = response.data;
		if (project.status === 'EDITABLE') {
			await router.replace({ path: '/knowledge/aippt/editor', query: { id: String(project.id), ...(readonlyMode.value ? { readonly: '1' } : {}) } });
			return 'redirected';
		}
		applyProject(project);
		await loadSelectedTemplate(project);
		return 'ready';
	} catch (error: unknown) {
		loadError.value = getErrorMessage(error, t('aippt.failedToLoadProjectReturnToTheListAnd'));
		message.error(loadError.value);
		return 'failed';
	}
}

function applyProject(project: AipptProject): void {
	if (selectedTemplate.value && String(selectedTemplate.value.id) !== String(project.templateId)) {
		selectedTemplate.value = null;
	}
	projectId.value = project.id;
	form.title = project.outline.title || project.title;
	form.coverSubtitle = project.outline.coverSubtitle ?? '';
	form.endText = project.outline.endText || DEFAULT_END_TEXT;
	form.supplement = project.supplement ?? '';
	form.requirementFile =
		project.requirementFileName && project.requirementFileUrl && project.requirementFileContent != null
			? {
					fileName: project.requirementFileName,
					fileUrl: project.requirementFileUrl,
					content: project.requirementFileContent,
					characterCount: project.requirementFileContent.length,
			  }
			: null;
	form.language = project.language;
	form.contentStyle = project.contentStyle;
	form.contentPageCount = project.contentPageCount as AipptGenerateFormValue['contentPageCount'];
	form.modelName = project.modelName;
	selectedTemplateId.value = project.templateId;
	savedProjectVersion.value = project.projectVersion;
	savedSlides.value = parseSavedSlides(project.slidesContent);
	requirementsCollapsed.value = false;
	if (isUsableOutline(project.outline)) {
		state.value = {
			...createGenerationState(savedSlides.value.length ? 'VISUAL_REVIEW' : 'OUTLINE_EDITING'),
			outline: structuredClone(project.outline),
			slides: savedSlides.value.map(cloneSlide),
		};
		outlineRequestSignature.value = currentRequestSignature();
		requirementsCollapsed.value = true;
	}
}

async function loadSelectedTemplate(project: AipptProject): Promise<void> {
	if (project.templateId == null) return;
	if (isPreviewMode) {
		const template = getPreviewTemplate(project.templateId);
		if (!template) throw new Error(t('aippt.demoTemplateDoesNotExist'));
		selectedTemplate.value = template;
		selectedTemplateId.value = template.id;
		const palette = getPreviewTemplatePalette(template);
		visualTheme.value = {
			background: palette.background,
			primary: palette.primary,
			accent: palette.accent,
			text: '#26344E',
			muted: '#8793A6',
		};
		return;
	}
	const response = await getAipptTemplate(project.templateId);
	selectedTemplate.value = response.data;
	selectedTemplateId.value = response.data.id;
	visualTheme.value = await loadAipptTemplateTheme(response.data);
}

function restoreLocalRecovery(): void {
	if (readonlyMode.value || isPreviewMode) return;
	const candidate = recovery.read();
	if (!candidate) return;
	Object.assign(form, candidate.form);
	if (!form.coverSubtitle.trim() || LEGACY_COVER_SUBTITLES.includes(form.coverSubtitle)) form.coverSubtitle = DEFAULT_COVER_SUBTITLE;
	if (candidate.outline) {
		state.value = { ...createGenerationState('OUTLINE_EDITING'), outline: structuredClone(candidate.outline) };
		outlineRequestSignature.value = currentRequestSignature();
	}
}

async function generateOutline(): Promise<void> {
	if (readonlyMode.value || sse.running.value) return;
	if (state.value.outline || hasUnappliedOutlineText.value) {
		try {
			await messageBox.confirm(
				hasUnappliedOutlineText.value
					? t('aippt.regenerationReplacesTheCurrentUnappliedOutlineTextContinue')
					: t('aippt.regenerationReplacesTheEntireDraftOutlineManualChangesAre')
			);
		} catch {
			return;
		}
	}
	dispatch({ type: 'START_OUTLINE' });
	let doneResult: AipptOutlineDoneResult | null = null;
	try {
		await sse.generateOutline(
			{
				title: form.title.trim(),
				coverSubtitle: form.coverSubtitle.trim() || undefined,
				endText: form.endText.trim() || DEFAULT_END_TEXT,
				supplement: form.supplement.trim() || undefined,
				requirementFileContent: form.requirementFile?.content || undefined,
				language: form.language,
				contentStyle: form.contentStyle,
				contentPageCount: form.contentPageCount,
				modelName: form.modelName,
				...(projectId.value != null ? { projectId: projectId.value } : {}),
			},
			{
				onChunk: (chunk) => dispatch({ type: 'OUTLINE_CHUNK', chunk }),
				onDone: (result) => {
					doneResult = result;
					dispatch({ type: 'OUTLINE_DONE', outlineText: result.outlineText });
				},
			}
		);
		if (!doneResult) throw new Error(t('aippt.outlineCompletionDataIsMissing'));
	} catch (error: unknown) {
		handleGenerationError(error);
	}
}

async function applyOutlineText(): Promise<void> {
	if (readonlyMode.value || applyingOutlineText.value || state.value.stage !== 'OUTLINE_REVIEW') return;
	if (!outlineTextAnalysis.value.valid) {
		message.warning(outlineTextAnalysis.value.issues[0]?.message ?? t('aippt.incompleteOutlineStructure'));
		return;
	}
	applyingOutlineText.value = true;
	try {
		if (isPreviewMode) {
			const outline = outlineFromTextAnalysis(outlineTextAnalysis.value, form.title, form.coverSubtitle, form.endText || DEFAULT_END_TEXT);
			const project = savePreviewSnapshot(outline, [], 'DRAFT');
			dispatch({ type: 'APPLY_OUTLINE', outline: structuredClone(outline) });
			requirementsCollapsed.value = true;
			outlineRequestSignature.value = currentRequestSignature();
			await router.replace({ path: route.path, query: { id: String(project.id) } });
			message.success(t('aippt.demoOutlineAppliedAndSavedToThisSession'));
			return;
		}
		const response = await applyAipptOutlineText(projectId.value, {
			title: form.title.trim(),
			coverSubtitle: form.coverSubtitle.trim() || undefined,
			endText: form.endText.trim() || DEFAULT_END_TEXT,
			supplement: form.supplement.trim() || undefined,
			requirementFileName: form.requirementFile?.fileName,
			requirementFileUrl: form.requirementFile?.fileUrl,
			requirementFileContent: form.requirementFile?.content,
			language: form.language,
			contentStyle: form.contentStyle,
			contentPageCount: form.contentPageCount,
			modelName: form.modelName,
			outlineText: state.value.outlineText,
		});
		projectId.value = response.data.id;
		dispatch({ type: 'APPLY_OUTLINE', outline: structuredClone(response.data.outline) });
		requirementsCollapsed.value = true;
		outlineRequestSignature.value = currentRequestSignature();
		recovery.saveNow(form, response.data.outline);
		await router.replace({ path: route.path, query: { id: String(response.data.id) } });
		message.success(t('aippt.outlineTextAppliedAndSavedAsADraft'));
	} catch (error: unknown) {
		message.error(getErrorMessage(error, t('aippt.failedToApplyOutlineText')));
	} finally {
		applyingOutlineText.value = false;
	}
}

async function copyOutlineText(): Promise<void> {
	try {
		await copyToClipboard(state.value.outlineText);
		message.success(t('aippt.outlineTextCopied'));
	} catch {
		message.error(t('aippt.copyFailedSelectAndCopyTheTextManually'));
	}
}

async function modifyRequirements(): Promise<void> {
	if (!hasUnappliedOutlineText.value) return;
	try {
		await messageBox.confirm(t('aippt.returningToRequirementsDiscardsUnappliedOutlineTextContinue'));
	} catch {
		return;
	}
	dispatch({ type: 'DISCARD_OUTLINE_TEXT' });
	requirementsCollapsed.value = false;
}

async function generateSlides(): Promise<void> {
	if (readonlyMode.value || sse.running.value) return;
	if (!outlineValidation.value.valid) {
		message.warning(outlineValidation.value.errors[0]);
		return;
	}
	if (!selectedTemplate.value || String(selectedTemplate.value.id) !== String(selectedTemplateId.value)) {
		message.warning(t('aippt.selectAnAvailableSystemTemplate'));
		return;
	}
	const templateSnapshot = selectedTemplate.value;
	const creatingProject = projectId.value == null;
	if (creatingProject) {
		const saved = await saveDraft(false);
		if (!saved || !projectId.value) return;
	}
	const projectIdSnapshot = projectId.value;
	if (projectIdSnapshot == null) {
		throw new Error(t('aippt.noDemoProjectIdReceived'));
	}

	const expected = {
		projectId: projectIdSnapshot,
		templateId: templateSnapshot.id,
		templateVersion: templateSnapshot.templateVersion,
		slideCount: expectedSlideCount(state.value.outline!),
	};
	const outlineSnapshot = normalizeOutline(cloneOutline(state.value.outline!));
	const modelNameSnapshot = form.modelName;
	state.value.outline = cloneOutline(outlineSnapshot);
	dispatch({ type: 'START_SLIDES' });
	let doneResult: AipptGenerationDoneResult | null = null;
	try {
		await sse.generateSlides(
			{
				projectId: expected.projectId,
				outline: outlineSnapshot,
				templateId: expected.templateId,
				templateVersion: expected.templateVersion,
				modelName: modelNameSnapshot,
			},
			{
				onChunk: (chunk) => dispatch({ type: 'SLIDES_CHUNK', chunk }),
				onContentPage: (progress) => dispatch({ type: 'CONTENT_PAGE_READY', slide: progress.slide }),
				onSlide: (slide) => dispatch({ type: 'SLIDE_READY', slide }),
				onDone: (result) => {
					validateGenerationDoneSnapshot(result, expected, state.value.slides);
					doneResult = result;
				},
			}
		);
		if (!doneResult) throw new Error(t('aippt.slideCompletionDataIsMissing'));
		const result = doneResult as AipptGenerationDoneResult;
		if (isPreviewMode) {
			savedSlides.value = state.value.slides.map(cloneSlide);
			const project = savePreviewSnapshot(outlineSnapshot, savedSlides.value, 'DRAFT');
			savedProjectVersion.value = project.projectVersion;
			const palette = getPreviewTemplatePalette(templateSnapshot);
			visualTheme.value = {
				background: palette.background,
				primary: palette.primary,
				accent: palette.accent,
				text: '#26344E',
				muted: '#8793A6',
			};
			dispatch({ type: 'SLIDES_DONE' });
			if (activeVisualReviewSlide.value) {
				if (creatingProject) await syncProjectRoute(project.id);
				return;
			}
			await finishVisualReview();
			return;
		}
		const snapshotResponse = await getAipptProject(result.projectId);
		savedSlides.value = state.value.slides.map(cloneSlide);
		savedProjectVersion.value = snapshotResponse.data.projectVersion;
		visualTheme.value = await loadAipptTemplateTheme(templateSnapshot);
		dispatch({ type: 'SLIDES_DONE' });
		recovery.clear();
		if (activeVisualReviewSlide.value) {
			if (creatingProject) await syncProjectRoute(projectIdSnapshot);
			return;
		}
		await finishVisualReview();
		if (creatingProject && router.currentRoute.value.path === createRoutePath) await syncProjectRoute(projectIdSnapshot);
	} catch (error: unknown) {
		handleGenerationError(error);
		if (creatingProject && projectId.value && router.currentRoute.value.path === createRoutePath) await syncProjectRoute(projectId.value);
	}
}

async function retryPptxRegistration(): Promise<void> {
	if (state.value.stage !== 'VISUAL_REVIEW' && savedSlides.value.length) {
		state.value = { ...state.value, stage: 'VISUAL_REVIEW', slides: savedSlides.value.map(cloneSlide) };
	}
	await finishVisualReview();
}

function handleVisualRendered(payload: { syntax: string; svg: string }): void {
	const visual = activeVisualReviewSlide.value?.visual;
	if (!visual) return;
	visual.syntax = payload.syntax;
	visual.renderedSvg = payload.svg;
	visual.errorMessage = null;
}

async function handleVisualFailed(payload: { syntax: string; error: string }): Promise<void> {
	const slide = activeVisualReviewSlide.value;
	if (!slide?.visual) return;
	const errorMessage = payload.error.slice(0, 500);
	const syntax = payload.syntax || null;
	const failureAlreadySaved = slide.visual.reviewStatus === 'FAILED' && slide.visual.errorMessage === errorMessage && slide.visual.syntax === syntax;
	slide.visual.errorMessage = payload.error;
	slide.visual.syntax = syntax;
	slide.visual.renderedSvg = undefined;
	if (failureAlreadySaved || !projectId.value || savedProjectVersion.value == null || visualReviewBusy.value) return;
	visualReviewBusy.value = true;
	try {
		const response = await reviewAipptVisual(projectId.value, {
			projectVersion: savedProjectVersion.value,
			pageIndex: slide.index,
			action: 'FAIL',
			syntax: syntax ?? undefined,
			errorMessage,
		});
		savedProjectVersion.value = response.data.projectVersion;
		const currentSlide = state.value.slides.find((item) => item.index === slide.index);
		if (currentSlide?.visual) {
			currentSlide.visual.reviewStatus = 'FAILED';
			currentSlide.visual.syntax = syntax;
			currentSlide.visual.renderedSvg = undefined;
			currentSlide.visual.errorMessage = errorMessage;
		}
		syncSavedSlides();
	} catch (error: unknown) {
		message.error(getErrorMessage(error, t('aippt.failedToSaveInfographicFailureStatus')));
	} finally {
		visualReviewBusy.value = false;
	}
}

async function approveVisual(): Promise<void> {
	const slide = activeVisualReviewSlide.value;
	if (!slide?.visual?.syntax || !slide.visual.renderedSvg || !projectId.value || savedProjectVersion.value == null || visualReviewBusy.value) return;
	visualReviewBusy.value = true;
	try {
		const response = await reviewAipptVisual(projectId.value, {
			projectVersion: savedProjectVersion.value,
			pageIndex: slide.index,
			action: 'APPROVE',
			syntax: slide.visual.syntax,
		});
		savedProjectVersion.value = response.data.projectVersion;
		slide.visual.reviewStatus = 'APPROVED';
		slide.visual.errorMessage = null;
		syncSavedSlides();
		if (!activeVisualReviewSlide.value) await finishVisualReview();
	} catch (error: unknown) {
		message.error(getErrorMessage(error, t('aippt.failedToConfirmInfographic')));
	} finally {
		visualReviewBusy.value = false;
	}
}

async function convertVisualToText(): Promise<void> {
	const slide = activeVisualReviewSlide.value;
	if (!slide?.visual || !projectId.value || savedProjectVersion.value == null || visualReviewBusy.value) return;
	visualReviewBusy.value = true;
	try {
		await persistVisualAsText(slide);
		if (!activeVisualReviewSlide.value) await finishVisualReview();
	} catch (error: unknown) {
		message.error(getErrorMessage(error, t('aippt.failedToConvertToTextOnly')));
	} finally {
		visualReviewBusy.value = false;
	}
}

async function persistVisualAsText(slide: AipptSlide, renderError?: string): Promise<void> {
	if (!slide.visual || !projectId.value || savedProjectVersion.value == null)
		throw new Error(t('aippt.projectInformationIsIncompleteCannotConvertTheInfographic'));
	const response = await reviewAipptVisual(projectId.value, {
		projectVersion: savedProjectVersion.value,
		pageIndex: slide.index,
		action: 'CONVERT_TO_TEXT',
		errorMessage: renderError?.slice(0, 500),
	});
	savedProjectVersion.value = response.data.projectVersion;
	slide.visual = {
		kind: 'TEXT',
		reason: renderError ? t('aippt.infographicRenderingFailedTheSlideWasConvertedToText') : t('aippt.theUserSelectedTextOnlyContent'),
		data: null,
		syntax: null,
		reviewStatus: 'NOT_REQUIRED',
		errorMessage: null,
	};
	syncSavedSlides();
}

async function regenerateVisual(targetKind: Exclude<AipptVisualKind, 'TEXT'>): Promise<void> {
	const slide = activeVisualReviewSlide.value;
	if (!slide || !projectId.value || savedProjectVersion.value == null || visualReviewBusy.value) return;
	visualReviewBusy.value = true;
	try {
		const response = await regenerateAipptVisual(projectId.value, {
			projectVersion: savedProjectVersion.value,
			pageIndex: slide.index,
			targetKind,
			modelName: form.modelName,
		});
		savedProjectVersion.value = response.data.projectVersion;
		const regenerated = cloneSlide(response.data.slide);
		const slideIndex = state.value.slides.findIndex((item) => item.index === regenerated.index);
		if (slideIndex < 0) throw new Error(t('aippt.theRegeneratedSlideDoesNotMatchTheCurrentProject'));
		state.value.slides.splice(slideIndex, 1, regenerated);
		syncSavedSlides();
		if (!activeVisualReviewSlide.value) await finishVisualReview();
	} catch (error: unknown) {
		message.error(getErrorMessage(error, t('aippt.failedToRegenerateTheSlideVisual')));
	} finally {
		visualReviewBusy.value = false;
	}
}

async function finishVisualReview(): Promise<void> {
	if (!projectId.value || savedProjectVersion.value == null || !selectedTemplate.value || registeringDocument.value) return;
	if (unresolvedVisualCount.value > 0) {
		message.warning(t('aippt.resolveAllInfographicSlidesThatNeedReviewOrFailed'));
		return;
	}
	registeringDocument.value = true;
	try {
		if (isPreviewMode) {
			const pptx = await compilePreviewAipptPptx(state.value.slides.map(cloneSlide), selectedTemplate.value);
			saveAs(pptx, safePreviewPptxFilename(form.title));
			const project = savePreviewSnapshot(state.value.outline!, state.value.slides, 'EDITABLE');
			savedProjectVersion.value = project.projectVersion;
			message.success(t('aippt.pptxGeneratedAndDownloadedTheDemoDoesNotConnect'));
			await router.push('/knowledge/aippt/index');
			return;
		}
		const theme = visualTheme.value ?? (await loadAipptTemplateTheme(selectedTemplate.value));
		visualTheme.value = theme;
		const downgradedPages: number[] = [];
		for (const slide of state.value.slides) {
			if (!slide.visual || !isAipptInfographic(slide.visual.kind)) continue;
			if (!slide.visual.syntax || slide.visual.reviewStatus !== 'APPROVED')
				throw new Error(t('aippt.theInfographicOnSlideIsNotConfirmed', { value0: slide.index }));
			try {
				slide.visual.renderedSvg = await renderAipptInfographicSvg(slide.visual.syntax);
			} catch (error: unknown) {
				await persistVisualAsText(slide, getErrorMessage(error, t('aippt.infographicRenderingFailed')));
				downgradedPages.push(slide.index);
			}
		}
		let pptx: Blob;
		try {
			pptx = await compileAipptPptx(state.value.slides.map(cloneSlide), selectedTemplate.value);
		} catch (error: unknown) {
			const remainingInfographics = state.value.slides.filter((slide) => slide.visual && isAipptInfographic(slide.visual.kind));
			if (!remainingInfographics.length || !isSvgCompilationError(error)) throw error;
			for (const slide of remainingInfographics) {
				await persistVisualAsText(slide, getErrorMessage(error, t('aippt.failedToInsertInfographicIntoPptx')));
				downgradedPages.push(slide.index);
			}
			pptx = await compileAipptPptx(state.value.slides.map(cloneSlide), selectedTemplate.value);
		}
		if (downgradedPages.length)
			message.warning(t('aippt.infographicRenderingFailedOnSlidesTheseSlidesWereRetained', { value0: [...new Set(downgradedPages)].join('、') }));
		await registerAipptDocument(projectId.value, savedProjectVersion.value, pptx);
		dispatch({ type: 'DOCUMENT_READY' });
		await router.push({ path: '/knowledge/aippt/editor', query: { id: String(projectId.value) } });
	} catch (error: unknown) {
		message.error(getErrorMessage(error, t('aippt.pptxGenerationOrRegistrationFailedTryAgainLater')));
	} finally {
		registeringDocument.value = false;
	}
}

function isSvgCompilationError(error: unknown): boolean {
	return /(?:svg|image\.onerror|unable to load image|canvas)/iu.test(getErrorMessage(error, ''));
}

function startBlankOutline(): void {
	const outline = createBlankOutline(form.title);
	outline.coverSubtitle = form.coverSubtitle;
	outline.endText = form.endText || DEFAULT_END_TEXT;
	state.value = { ...createGenerationState('OUTLINE_EDITING'), outline };
	requirementsCollapsed.value = true;
	outlineRequestSignature.value = currentRequestSignature();
}

async function saveDraft(syncRoute = true): Promise<boolean> {
	if (readonlyMode.value || !state.value.outline || savingDraft.value) return false;
	if (!outlineValidation.value.valid) {
		message.warning(outlineValidation.value.errors[0]);
		return false;
	}
	savingDraft.value = true;
	try {
		const creatingProject = projectId.value == null;
		const outline = cloneOutline(state.value.outline);
		outline.title = form.title.trim();
		outline.coverSubtitle = form.coverSubtitle.trim();
		outline.endText = form.endText.trim() || DEFAULT_END_TEXT;
		if (isPreviewMode) {
			const project = savePreviewSnapshot(outline, state.value.slides, 'DRAFT');
			state.value.outline = structuredClone(project.outline);
			if (syncRoute) await syncProjectRoute(project.id);
			message.success(t('aippt.demoDraftSavedToThisSession'));
			return true;
		}
		const response = await saveAipptPlanningDraft(projectId.value, {
			title: form.title.trim(),
			supplement: form.supplement.trim() || undefined,
			requirementFileName: form.requirementFile?.fileName,
			requirementFileUrl: form.requirementFile?.fileUrl,
			requirementFileContent: form.requirementFile?.content,
			language: form.language,
			contentStyle: form.contentStyle,
			contentPageCount: form.contentPageCount,
			modelName: form.modelName,
			outline,
		});
		// 新建项目的恢复数据仍以“无项目 ID”保存，先清掉该槽位，避免下次新建时恢复上一份大纲。
		if (creatingProject) recovery.clear();
		projectId.value = response.data.id;
		state.value.outline = structuredClone(response.data.outline);
		recovery.saveNow(form, response.data.outline);
		if (syncRoute) await syncProjectRoute(response.data.id);
		message.success(t('aippt.draftSaved'));
		return true;
	} catch (error: unknown) {
		message.error(getErrorMessage(error, t('aippt.failedToSaveDraft')));
		return false;
	} finally {
		savingDraft.value = false;
	}
}

async function syncProjectRoute(id: AipptId): Promise<void> {
	await router.replace({ path: createRoutePath, query: { ...route.query, id: String(id) } });
}

function cancelGeneration(): void {
	if (!state.value.activeOperation) return;
	sse.cancel();
	dispatch({ type: 'CANCEL' });
	message.info(t('aippt.generationCanceled2'));
}

function handleGenerationError(error: unknown): void {
	if (error instanceof AipptSseCancelledError || !state.value.activeOperation) return;
	const errorMessage = getErrorMessage(error, t('aippt.generationFailedGenerateAgainManually'));
	dispatch({ type: 'FAIL', message: errorMessage });
	state.value.error = errorMessage;
	message.error(errorMessage);
}

function handleTemplateSelected(template: AipptTemplate | null): void {
	selectedTemplate.value = template;
	if (!isPreviewMode || !template) return;
	const palette = getPreviewTemplatePalette(template);
	visualTheme.value = {
		background: palette.background,
		primary: palette.primary,
		accent: palette.accent,
		text: '#26344E',
		muted: '#8793A6',
	};
}

function goBack(): void {
	void router.push('/knowledge/aippt/index');
}

function handleBeforeUnload(event: BeforeUnloadEvent): void {
	if (!hasUnappliedOutlineText.value) return;
	event.preventDefault();
	event.returnValue = '';
}

function readQueryValue(value: unknown): string {
	return typeof value === 'string' ? value : Array.isArray(value) && typeof value[0] === 'string' ? value[0] : '';
}

function isUsableOutline(value: AipptOutline | null | undefined): value is AipptOutline {
	return Boolean(value && typeof value.title === 'string' && Array.isArray(value.sections) && value.sections.length);
}

function getErrorMessage(error: unknown, fallback: string): string {
	if (error instanceof Error && error.message) return error.message;
	if (!error || typeof error !== 'object') return fallback;
	const record = error as Record<string, unknown>;
	if (typeof record.msg === 'string' && record.msg) return record.msg;
	if (typeof record.message === 'string' && record.message) return record.message;
	return fallback;
}

function currentRequestSignature(): string {
	return JSON.stringify({
		title: form.title.trim(),
		supplement: form.supplement.trim(),
		requirementFileUrl: form.requirementFile?.fileUrl ?? '',
		language: form.language,
		contentStyle: form.contentStyle,
		contentPageCount: form.contentPageCount,
		modelName: form.modelName,
	});
}

watch([() => form.title, () => form.coverSubtitle, () => form.endText], ([title, coverSubtitle, endText]) => {
	if (!state.value.outline) return;
	state.value.outline.title = title;
	state.value.outline.coverSubtitle = coverSubtitle;
	state.value.outline.endText = endText || DEFAULT_END_TEXT;
});

watch(
	[
		() => ({
			title: form.title,
			coverSubtitle: form.coverSubtitle,
			endText: form.endText,
			supplement: form.supplement,
			requirementFile: form.requirementFile,
			language: form.language,
			contentStyle: form.contentStyle,
			contentPageCount: form.contentPageCount,
			modelName: form.modelName,
		}),
		() => state.value.outline,
	],
	() => {
		if (isPreviewMode || !initialized.value || readonlyMode.value || state.value.activeOperation) return;
		recovery.save(form, state.value.outline);
	},
	{ deep: true, flush: 'sync' }
);

onBeforeRouteLeave(async () => {
	if (!hasUnappliedOutlineText.value) return true;
	try {
		await messageBox.confirm(t('aippt.thisOutlineTextIsNotAppliedItWillNot'));
		return true;
	} catch {
		return false;
	}
});

onMounted(() => {
	window.addEventListener('beforeunload', handleBeforeUnload);
	void initialize();
});
onBeforeUnmount(() => window.removeEventListener('beforeunload', handleBeforeUnload));

function savePreviewSnapshot(outline: AipptOutline, slides: readonly AipptSlide[], status: AipptProject['status']): AipptProject {
	const id = projectId.value == null ? createPreviewProjectId() : String(projectId.value);
	const existing = previewStore.getProject(id);
	const project = createPreviewProject(form, outline, {
		id,
		template: selectedTemplate.value,
		slides: slides.map(cloneSlide),
		status,
		existing,
	});
	previewStore.saveProject(project);
	projectId.value = project.id;
	savedProjectVersion.value = project.projectVersion;
	savedSlides.value = slides.map(cloneSlide);
	return project;
}

function cloneOutline(outline: AipptOutline): AipptOutline {
	return {
		title: outline.title,
		coverSubtitle: outline.coverSubtitle,
		endText: outline.endText,
		sections: outline.sections.map((section) => ({
			id: section.id,
			title: section.title,
			description: section.description,
			pages: section.pages.map((page) => ({ id: page.id, title: page.title, points: [...page.points] })),
		})),
	};
}

function syncSavedSlides(): void {
	savedSlides.value = state.value.slides.map(cloneSlide);
}

function expectedSlideCount(outline: AipptOutline): number {
	const contentsSlideCount = Math.max(1, Math.ceil(outline.sections.length / CONTENTS_ITEMS_PER_SLIDE));
	return 2 + contentsSlideCount + outline.sections.length + outline.sections.reduce((total, section) => total + section.pages.length, 0);
}
</script>

<template>
	<div class="layout-padding">
		<div class="layout-padding-auto layout-padding-view flex min-h-0 flex-col overflow-hidden">
			<header class="flex shrink-0 items-center gap-5 border-b border-[var(--el-border-color-lighter)] pb-3 max-xl:flex-wrap max-md:items-stretch">
				<div class="flex min-w-[260px] shrink-0 items-center gap-3">
					<el-button :icon="Back" circle :aria-label="t('aippt.backToProjects')" @click="goBack" />
					<div class="min-w-0">
						<h1 class="m-0 truncate text-xl font-semibold text-[var(--el-text-color-primary)]">
							{{ readonlyMode ? t('aippt.viewAiPresentationDraft') : projectId ? t('aippt.continuePresentation') : t('aippt.createAiPresentation') }}
						</h1>
						<p v-if="projectId" class="mb-0 mt-1 text-sm text-[var(--el-text-color-secondary)]">{{ t('aippt.projectNumber', { id: projectId }) }}</p>
					</div>
				</div>
				<div class="flex min-w-0 flex-1 items-center justify-end gap-2 max-xl:basis-full max-xl:justify-start">
					<GenerateSettings v-if="showOutlineWorkspace" v-model="form" :disabled="readonlyMode" @model-availability="modelAvailable = $event" />
					<el-tag v-if="isPreviewMode" type="warning" effect="plain">{{ t('aippt.demoMode') }}</el-tag>
					<el-tag v-if="readonlyMode" type="info" effect="plain">{{ t('aippt.readOnly') }}</el-tag>
					<el-button v-if="state.outline" :icon="EditPen" text type="primary" @click="requirementsCollapsed = !requirementsCollapsed">
						{{ requirementsCollapsed ? t('aippt.editRequirements2') : t('aippt.backToOutline') }}
					</el-button>
				</div>
			</header>
			<p v-if="isPreviewMode" class="mb-0 mt-2 text-xs text-[var(--el-text-color-secondary)]">
				{{ t('aippt.sampleContentIsSavedOnlyInThisSessionCompletion') }}
			</p>

			<main v-loading="loadingProject" class="mt-3 flex min-h-0 flex-1 flex-col overflow-hidden">
				<el-result v-if="loadError" icon="error" :title="t('aippt.failedToLoadProject')" :sub-title="loadError">
					<template #extra
						><el-button type="primary" @click="goBack">{{ t('aippt.backToProjects') }}</el-button></template
					>
				</el-result>
				<el-alert v-if="state.error" class="mb-4" type="error" show-icon :closable="false" :title="state.error">
					<template #default>{{ t('aippt.thisPageDoesNotRetryAutomaticallyCheckTheParameters') }}</template>
				</el-alert>
				<GenerationProgress
					v-if="state.stage === 'OUTLINE_GENERATING'"
					class="min-h-0 flex-1"
					kind="outline"
					:outline-text="state.outlineText"
					@cancel="cancelGeneration"
				/>

				<OutlineTextReview
					v-else-if="state.stage === 'OUTLINE_REVIEW'"
					v-model="state.outlineText"
					:form="form"
					:applying="applyingOutlineText"
					@apply="applyOutlineText"
					@regenerate="generateOutline"
					@copy="copyOutlineText"
					@modify-requirements="modifyRequirements"
				/>

				<VisualReview
					v-else-if="state.stage === 'VISUAL_REVIEW' && activeVisualReviewSlide && visualTheme"
					:slide="activeVisualReviewSlide"
					:theme="visualTheme"
					:busy="visualReviewBusy || registeringDocument"
					@rendered="handleVisualRendered"
					@failed="handleVisualFailed"
					@approve="approveVisual"
					@convert="convertVisualToText"
					@regenerate="regenerateVisual"
				/>

				<el-result
					v-else-if="state.stage === 'VISUAL_REVIEW'"
					icon="success"
					:title="t('aippt.visualSlidesAreReady')"
					:sub-title="t('aippt.nativeChartsAndFlowchartsNeedNoAdditionalReviewConfirmed')"
				>
					<template #extra>
						<el-button type="primary" size="large" :loading="registeringDocument" @click="finishVisualReview">
							{{ isPreviewMode ? t('aippt.generateAndDownloadPptx') : t('aippt.generatePptxAndOpenOnlyoffice') }}
						</el-button>
					</template>
				</el-result>

				<div v-else-if="!loadError && state.stage !== 'SLIDES_GENERATING'" class="flex h-full min-h-0 flex-col">
					<GenerateForm
						v-if="!state.outline || !requirementsCollapsed"
						v-model="form"
						class="min-h-0 flex-1"
						:disabled="readonlyMode"
						:model-available="modelAvailable"
						:has-outline="Boolean(state.outline)"
						@submit="generateOutline"
						@blank="startBlankOutline"
					/>

					<template v-else>
						<section class="mb-3 shrink-0 border border-[var(--el-border-color-lighter)] bg-[var(--el-bg-color)] px-4 py-3">
							<TemplateSelector v-model="selectedTemplateId" compact :disabled="readonlyMode" @selected="handleTemplateSelected" />
						</section>
						<OutlineEditor v-model="editableOutline" class="min-h-0 flex-1 overflow-hidden" :readonly="readonlyMode" />
					</template>
					<div
						v-if="!readonlyMode && state.outline && requirementsCollapsed"
						class="mt-2 flex shrink-0 items-center justify-between gap-5 border border-[var(--el-border-color-lighter)] px-4 py-3 max-md:flex-col max-md:items-stretch"
					>
						<div class="grid gap-1">
							<div class="flex items-center gap-2">
								<strong class="text-[var(--el-text-color-primary)]">{{
									outlineValidation.valid ? t('aippt.theOutlineMeetsGenerationRequirements') : outlineValidation.errors[0]
								}}</strong>
								<el-tag v-if="requestChangedAfterOutline" type="warning" effect="plain">{{ t('aippt.requirementsChanged') }}</el-tag>
							</div>
							<span class="text-xs text-[var(--el-text-color-secondary)]">{{ t('aippt.failedOrCanceledSlideGenerationDoesNotWriteTo') }}</span>
						</div>
						<div class="flex gap-2 max-md:flex-col">
							<el-button v-if="savedSlides.length" :loading="registeringDocument" :disabled="!selectedTemplate" @click="retryPptxRegistration">{{
								t('aippt.retryPptxGeneration')
							}}</el-button>
							<el-button :loading="savingDraft" :disabled="!outlineValidation.valid" @click="saveDraft()">{{ t('aippt.saveDraft') }}</el-button>
							<el-button type="primary" size="large" :disabled="!outlineValidation.valid || !selectedTemplate" @click="generateSlides">{{
								t('aippt.generatePresentation')
							}}</el-button>
						</div>
					</div>
				</div>

				<GenerationProgress
					v-else-if="state.stage === 'SLIDES_GENERATING'"
					class="min-h-0 flex-1"
					kind="slides"
					:content-pages="state.contentPages"
					:total="outlineValidation.contentPageCount || form.contentPageCount"
					@cancel="cancelGeneration"
				/>
				<el-result v-else-if="!loadingProject && readonlyMode" icon="info" :title="t('aippt.thisDraftHasNoOutlineToDisplay')" />
			</main>
		</div>
	</div>
</template>
