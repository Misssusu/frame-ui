import { i18n } from '/@/i18n';
const t = (key: string, params?: Record<string, unknown>) => i18n.global.t(key, params ?? {});
import { computed, reactive, ref, shallowRef } from 'vue';
import { useRouter } from 'vue-router';
import { createAiTenderProject, deleteAiTenderProject, fetchAiTenderProjectPage } from '/@/api/knowledge/aiTender';
import { useMessage, useMessageBox } from '/@/hooks/message';
import type { AiTenderProject, AiTenderProjectCreate, AiTenderProjectStatus, AiTenderWorkspace } from '/@/types/aiTender';
import { auth } from '/@/utils/authFunction';
import { isPreviewMode } from '../../utils/previewMock';
import { normalizeProject } from '../core/workspaceNormalizers';
import { useAiTenderPreviewStore } from './useAiTenderPreviewStore';

export function useAiTenderProjects() {
	const router = useRouter();
	const previewStore = useAiTenderPreviewStore();
	const projects = ref<AiTenderProject[]>([]);
	const loading = shallowRef(false);
	const creating = shallowRef(false);
	const deletingIds = reactive(new Set<string>());
	const filters = reactive<{ projectName: string; status: '' | AiTenderProjectStatus }>({ projectName: '', status: '' });
	const pagination = reactive({ current: 1, size: 12, total: 0, pageSizes: [12, 24, 48] });
	const canAdd = computed(() => isPreviewMode || auth('knowledge_aiTender_add'));
	const canEdit = computed(() => isPreviewMode || auth('knowledge_aiTender_edit'));
	const canDelete = computed(() => isPreviewMode || auth('knowledge_aiTender_del'));
	let requestSequence = 0;

	async function loadProjects(): Promise<void> {
		const sequence = ++requestSequence;
		loading.value = true;
		try {
			if (isPreviewMode) {
				await previewDelay();
				if (sequence !== requestSequence) return;
				const keyword = filters.projectName.trim().toLowerCase();
				const filtered = previewStore.workspaces.value
					.map((item) => item.project)
					.filter(
						(project) => (!keyword || project.projectName.toLowerCase().includes(keyword)) && (!filters.status || project.status === filters.status)
					)
					.sort((left, right) => String(right.updateTime ?? '').localeCompare(String(left.updateTime ?? '')));
				pagination.total = filtered.length;
				const maxPage = Math.max(1, Math.ceil(pagination.total / pagination.size));
				if (pagination.current > maxPage) pagination.current = maxPage;
				const start = (pagination.current - 1) * pagination.size;
				projects.value = filtered.slice(start, start + pagination.size).map(normalizeProject);
				return;
			}
			const response = await fetchAiTenderProjectPage({
				current: pagination.current,
				size: pagination.size,
				projectName: filters.projectName.trim() || undefined,
				status: filters.status || undefined,
			});
			if (sequence !== requestSequence) return;
			const page = response.data;
			projects.value = (page?.records ?? []).map(normalizeProject);
			pagination.total = Number(page?.total ?? 0);
			const maxPage = Math.max(1, Math.ceil(pagination.total / pagination.size));
			if (pagination.current > maxPage) {
				pagination.current = maxPage;
				await loadProjects();
			}
		} catch (error: unknown) {
			if (sequence === requestSequence) useMessage().error(errorMessage(error, t('aiTender.failedToLoadBidProjectsTryAgainLater')));
		} finally {
			if (sequence === requestSequence) loading.value = false;
		}
	}

	async function createProject(input: AiTenderProjectCreate): Promise<AiTenderWorkspace | null> {
		if (!canAdd.value || creating.value) return null;
		creating.value = true;
		try {
			if (isPreviewMode) {
				await previewDelay(320);
				const created = previewStore.createWorkspace(input);
				useMessage().success(t('aiTender.demoProjectCreatedDataIsSavedOnlyInThis'));
				await router.replace({ path: '/knowledge/aiTender/index', query: { id: created.project.id } });
				return created;
			}
			const response = await createAiTenderProject(input);
			const created = response.data;
			useMessage().success(t('aiTender.tenderDocumentUploadedParsedSnapshotSaved'));
			if (created.referenceWarning) {
				useMessage().warning(t('aiTender.openTheWorkspaceToUpdateIt', { value0: created.referenceWarning }));
			}
			await router.replace({ path: '/knowledge/aiTender/index', query: { id: String(created.project.id) } });
			return created;
		} catch (error: unknown) {
			useMessage().error(errorMessage(error, t('aiTender.tenderDocumentUploadFailedCheckTheFileAndTry')));
			return null;
		} finally {
			creating.value = false;
		}
	}

	function openProject(project: AiTenderProject): void {
		void router.replace({ path: '/knowledge/aiTender/index', query: { id: String(project.id) } });
	}

	async function removeProject(project: AiTenderProject): Promise<void> {
		if (!canDelete.value || deletingIds.has(project.id)) return;
		try {
			await useMessageBox().confirm(t('aiTender.deleteThisAlsoDeletesTheProjectAnalysisOutlineAnd', { value0: project.projectName }));
		} catch {
			return;
		}
		deletingIds.add(project.id);
		try {
			if (isPreviewMode) {
				await previewDelay(160);
				previewStore.removeWorkspace(project.id);
				useMessage().success(t('aiTender.demoProjectDeleted'));
				const remaining = Math.max(0, pagination.total - 1);
				const maxPage = Math.max(1, Math.ceil(remaining / pagination.size));
				pagination.current = Math.min(pagination.current, maxPage);
				await loadProjects();
				return;
			}
			await deleteAiTenderProject(project.id);
			useMessage().success(t('aiTender.projectDeleted'));
			const remaining = Math.max(0, pagination.total - 1);
			const maxPage = Math.max(1, Math.ceil(remaining / pagination.size));
			pagination.current = Math.min(pagination.current, maxPage);
			await loadProjects();
		} catch (error: unknown) {
			useMessage().error(errorMessage(error, t('aiTender.failedToDeleteProject')));
		} finally {
			deletingIds.delete(project.id);
		}
	}

	function search(): void {
		pagination.current = 1;
		void loadProjects();
	}

	function reset(): void {
		filters.projectName = '';
		filters.status = '';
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

	return {
		projects,
		loading,
		creating,
		deletingIds,
		filters,
		pagination,
		canAdd,
		canEdit,
		canDelete,
		loadProjects,
		createProject,
		openProject,
		removeProject,
		search,
		reset,
		changeSize,
		changePage,
	};
}

function previewDelay(duration = 180): Promise<void> {
	return new Promise((resolve) => window.setTimeout(resolve, duration));
}

export function errorMessage(error: unknown, fallback: string): string {
	if (!error || typeof error !== 'object') return fallback;
	const data = error as Record<string, unknown>;
	if (typeof data.msg === 'string' && data.msg) return data.msg;
	if (typeof data.message === 'string' && data.message) return data.message;
	if (typeof data.data === 'string' && data.data) return data.data;
	return fallback;
}
