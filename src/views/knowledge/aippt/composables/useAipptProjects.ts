import { i18n } from '/@/i18n';
const t = (key: string, params?: Record<string, unknown>) => i18n.global.t(key, params ?? {});
import { computed, reactive, ref, shallowRef } from 'vue';
import { useRouter } from 'vue-router';
import { copyAipptProject, deleteAipptProject, downloadAipptDocument, fetchAipptProjectPage } from '/@/api/knowledge/aippt';
import { saveAs } from 'file-saver';
import { useMessage, useMessageBox } from '/@/hooks/message';
import type { AipptProject } from '/@/types/aippt';
import { auth } from '/@/utils/authFunction';
import { isPreviewMode } from '../../utils/previewMock';
import { getPreviewTemplate } from '../mock/previewData';
import { compilePreviewAipptPptx, safePreviewPptxFilename } from '../mock/previewPptx';
import { parseSavedAipptSlides } from '../core/slideModel';
import { useAipptPreviewStore } from './useAipptPreviewStore';
import {
	createLatestRequestGuard,
	getProjectRoute,
	normalizeProjectPageAfterDelete,
	toProjectPageQuery,
	type AipptProjectStatusFilter,
} from '../core/projectManagement';

export function useAipptProjects() {
	const router = useRouter();
	const projects = ref<AipptProject[]>([]);
	const loading = shallowRef(false);
	const copyingIds = reactive(new Set<string>());
	const deletingIds = reactive(new Set<string>());
	const requestGuard = createLatestRequestGuard();
	const previewStore = useAipptPreviewStore();
	const filters = reactive<{ title: string; status: AipptProjectStatusFilter }>({ title: '', status: 'ALL' });
	const pagination = reactive({ current: 1, size: 12, total: 0, pageSizes: [12, 24, 48] });
	const canAdd = computed(() => isPreviewMode || auth('knowledge_aippt_add'));
	const canEdit = computed(() => isPreviewMode || auth('knowledge_aippt_edit'));
	const canDelete = computed(() => isPreviewMode || auth('knowledge_aippt_del'));

	async function loadProjects(): Promise<void> {
		if (isPreviewMode) {
			loadPreviewProjects();
			return;
		}
		const request = requestGuard.begin();
		loading.value = true;
		try {
			const response = await fetchAipptProjectPage(toProjectPageQuery({ current: pagination.current, size: pagination.size, ...filters }));
			if (!requestGuard.isLatest(request)) return;
			const page = response.data;
			const total = Number(page?.total ?? 0);
			const maxPage = Math.max(1, Math.ceil(total / pagination.size));
			if (pagination.current > maxPage) {
				pagination.current = maxPage;
				await loadProjects();
				return;
			}
			projects.value = page?.records ?? [];
			pagination.total = total;
		} catch (error: unknown) {
			if (requestGuard.isLatest(request)) useMessage().error(getErrorMessage(error, t('aippt.failedToLoadProjectsTryAgainLater')));
		} finally {
			if (requestGuard.isLatest(request)) loading.value = false;
		}
	}

	function search(): void {
		pagination.current = 1;
		void loadProjects();
	}

	function reset(): void {
		filters.title = '';
		filters.status = 'ALL';
		pagination.current = 1;
		void loadProjects();
	}

	function changeSize(size: number): void {
		pagination.size = size;
		pagination.current = 1;
		void loadProjects();
	}

	function changePage(current: number): void {
		pagination.current = current;
		void loadProjects();
	}

	function createProject(): void {
		if (canAdd.value) void router.push('/knowledge/aippt/create');
	}

	function openProject(project: AipptProject): void {
		if (isPreviewMode) {
			void router.push({ path: '/knowledge/aippt/create', query: { id: String(project.id) } });
			return;
		}
		void router.push(getProjectRoute(project, canEdit.value));
	}

	async function copyProject(project: AipptProject): Promise<void> {
		if (!canAdd.value) return;
		const key = String(project.id);
		if (copyingIds.has(key) || deletingIds.has(key)) return;
		copyingIds.add(key);
		try {
			if (isPreviewMode) {
				const copied = previewStore.copyProject(project);
				useMessage().success(t('aippt.demoProjectCopied'));
				await router.push({ path: '/knowledge/aippt/create', query: { id: String(copied.id) } });
				return;
			}
			const response = await copyAipptProject(project.id);
			useMessage().success(t('aippt.projectCopied'));
			await router.push({ path: '/knowledge/aippt/create', query: { id: String(response.data.id) } });
		} catch (error: unknown) {
			useMessage().error(getErrorMessage(error, t('aippt.failedToCopyProjectTryAgainLater')));
		} finally {
			copyingIds.delete(key);
		}
	}

	async function deleteProject(project: AipptProject): Promise<void> {
		if (!canDelete.value) return;
		const key = String(project.id);
		if (deletingIds.has(key) || copyingIds.has(key)) return;
		try {
			await useMessageBox().confirm(t('aippt.deleteDeletionCannotBeReversed', { value0: project.title }));
		} catch {
			return;
		}
		deletingIds.add(key);
		try {
			if (isPreviewMode) {
				previewStore.removeProject(project.id);
				pagination.current = normalizeProjectPageAfterDelete(pagination);
				loadPreviewProjects();
				useMessage().success(t('aippt.demoProjectDeleted'));
				return;
			}
			await deleteAipptProject(project.id);
			pagination.current = normalizeProjectPageAfterDelete(pagination);
			await loadProjects();
			useMessage().success(t('aippt.deleted'));
		} catch (error: unknown) {
			useMessage().error(getErrorMessage(error, t('aippt.deleteFailedTryAgainLater')));
		} finally {
			deletingIds.delete(key);
		}
	}

	async function downloadProject(project: AipptProject): Promise<void> {
		try {
			if (isPreviewMode) {
				const template = getPreviewTemplate(project.templateId);
				if (!template) throw new Error(t('aippt.demoTemplateDoesNotExist'));
				const slides = parseSavedAipptSlides(project.slidesContent);
				const document = await compilePreviewAipptPptx(slides, template);
				saveAs(document, safePreviewPptxFilename(project.title));
				useMessage().success(t('aippt.pptxGeneratedAndDownloadedTheDemoDoesNotConnect'));
				return;
			}
			const document = await downloadAipptDocument(project.id);
			saveAs(document, `${project.title}.pptx`);
		} catch (error: unknown) {
			useMessage().error(getErrorMessage(error, t('aippt.pptxDownloadFailed')));
		}
	}

	function loadPreviewProjects(): void {
		const title = filters.title.trim().toLocaleLowerCase();
		const filtered = previewStore.projects.value
			.filter((project) => !title || project.title.toLocaleLowerCase().includes(title))
			.filter((project) => filters.status === 'ALL' || project.status === filters.status)
			.sort((left, right) => right.updateTime.localeCompare(left.updateTime));
		pagination.total = filtered.length;
		const maxPage = Math.max(1, Math.ceil(filtered.length / pagination.size));
		pagination.current = Math.min(pagination.current, maxPage);
		const start = (pagination.current - 1) * pagination.size;
		projects.value = filtered.slice(start, start + pagination.size).map((project) => structuredClone(project));
		loading.value = false;
	}

	return {
		projects,
		loading,
		filters,
		pagination,
		copyingIds,
		deletingIds,
		canAdd,
		canEdit,
		canDelete,
		loadProjects,
		search,
		reset,
		changeSize,
		changePage,
		createProject,
		openProject,
		copyProject,
		deleteProject,
		downloadProject,
	};
}

function getErrorMessage(error: unknown, fallback: string): string {
	if (!error || typeof error !== 'object') return fallback;
	const data = error as Record<string, unknown>;
	if (typeof data.msg === 'string' && data.msg) return data.msg;
	if (typeof data.message === 'string' && data.message) return data.message;
	if (typeof data.data === 'string' && data.data) return data.data;
	return fallback;
}
