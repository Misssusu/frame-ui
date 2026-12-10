import { i18n } from '/@/i18n';
const t = (key: string, params?: Record<string, unknown>) => i18n.global.t(key, params ?? {});
import { toValue, type ComputedRef, type MaybeRefOrGetter, type Ref } from 'vue';
import { deleteAiTenderVisual, failAiTenderVisualRender, setAiTenderVisualEnabled, uploadAiTenderVisualPng } from '/@/api/knowledge/aiTender';
import { useMessage } from '/@/hooks/message';
import type { AiTenderId, AiTenderWorkspace } from '/@/types/aiTender';
import { mergeWorkspaceDetails, normalizeWorkspace } from '../core/workspaceNormalizers';
import { errorMessage } from './useAiTenderProjects';

interface AiTenderVisualOptions {
	workspace: Ref<AiTenderWorkspace | null>;
	projectId: MaybeRefOrGetter<string | null>;
	canEdit: ComputedRef<boolean>;
	isDisposed: () => boolean;
}

export function useAiTenderVisuals(options: AiTenderVisualOptions) {
	async function uploadVisualPng(visualId: AiTenderId, png: Blob): Promise<void> {
		const current = options.workspace.value;
		if (!current || options.isDisposed()) return;
		const currentProjectId = current.project.id;
		try {
			const response = await uploadAiTenderVisualPng(currentProjectId, visualId, png);
			if (options.isDisposed() || toValue(options.projectId) !== currentProjectId) return;
			options.workspace.value = mergeWorkspaceDetails(options.workspace.value, normalizeWorkspace(response.data));
		} catch {
			await failVisual(visualId);
		}
	}

	async function failVisual(visualId: AiTenderId): Promise<void> {
		const current = options.workspace.value;
		if (!current || options.isDisposed()) return;
		const currentProjectId = current.project.id;
		options.workspace.value = {
			...current,
			visuals: current.visuals.filter((visual) => visual.id !== visualId),
		};
		try {
			await failAiTenderVisualRender(currentProjectId, visualId);
		} catch {
			// 信息图失败不阻塞正文，也不向用户追加失败提示。
		}
	}

	async function toggleVisual(visualId: AiTenderId, enabled: boolean): Promise<void> {
		const current = options.workspace.value;
		if (!current || !options.canEdit.value || options.isDisposed()) return;
		const currentProjectId = current.project.id;
		try {
			const response = await setAiTenderVisualEnabled(currentProjectId, visualId, enabled);
			if (options.isDisposed() || toValue(options.projectId) !== currentProjectId) return;
			options.workspace.value = mergeWorkspaceDetails(options.workspace.value, normalizeWorkspace(response.data));
		} catch (error: unknown) {
			useMessage().error(errorMessage(error, t('aiTender.failedToUpdateInfographicStatus')));
		}
	}

	async function removeVisual(visualId: AiTenderId): Promise<void> {
		const current = options.workspace.value;
		if (!current || !options.canEdit.value || options.isDisposed()) return;
		const currentProjectId = current.project.id;
		try {
			await deleteAiTenderVisual(currentProjectId, visualId);
			if (options.isDisposed() || toValue(options.projectId) !== currentProjectId || !options.workspace.value) return;
			options.workspace.value = {
				...options.workspace.value,
				visuals: options.workspace.value.visuals.filter((visual) => visual.id !== visualId),
			};
		} catch (error: unknown) {
			useMessage().error(errorMessage(error, t('aiTender.failedToDeleteInfographic')));
		}
	}

	return {
		uploadVisualPng,
		failVisual,
		toggleVisual,
		removeVisual,
	};
}
