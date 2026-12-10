import { computed, ref, toRaw, watch } from 'vue';
import { createGlobalState, useSessionStorage } from '@vueuse/core';
import type { AiTenderProjectCreate, AiTenderWorkspace } from '/@/types/aiTender';
import { createPreviewSeedWorkspaces, createPreviewTenderWorkspace } from '../mock/previewTender';

interface PreviewTenderSessionState {
	version: 1;
	initialized: boolean;
	workspaces: AiTenderWorkspace[];
}

const PREVIEW_STORAGE_KEY = 'frame:ai-tender:preview-session:v2';

export const useAiTenderPreviewStore = createGlobalState(() => {
	const session = useSessionStorage<PreviewTenderSessionState>(
		PREVIEW_STORAGE_KEY,
		{
			version: 1,
			initialized: false,
			workspaces: [],
		},
		{
			deep: true,
			listenToStorageChanges: true,
			writeDefaults: true,
		}
	);
	const workspaces = ref<AiTenderWorkspace[]>(
		session.value.initialized ? cloneWorkspaces(session.value.workspaces) : createPreviewSeedWorkspaces()
	);

	if (!session.value.initialized) {
		session.value = { version: 1, initialized: true, workspaces: cloneWorkspaces(workspaces.value) };
	}

	watch(
		workspaces,
		(value) => {
			session.value = { version: 1, initialized: true, workspaces: cloneWorkspaces(value) };
		},
		{ deep: true, flush: 'sync' }
	);

	const workspaceList = computed(() => cloneWorkspaces(workspaces.value));

	function getWorkspace(projectId: string): AiTenderWorkspace | null {
		const workspace = workspaces.value.find((item) => item.project.id === projectId);
		return workspace ? cloneWorkspace(workspace) : null;
	}

	function saveWorkspace(workspace: AiTenderWorkspace): AiTenderWorkspace {
		const snapshot = cloneWorkspace(workspace);
		const index = workspaces.value.findIndex((item) => item.project.id === workspace.project.id);
		if (index >= 0) workspaces.value.splice(index, 1, snapshot);
		else workspaces.value.unshift(snapshot);
		return cloneWorkspace(snapshot);
	}

	function createWorkspace(input: AiTenderProjectCreate): AiTenderWorkspace {
		const workspace = createPreviewTenderWorkspace(input);
		workspaces.value.unshift(cloneWorkspace(workspace));
		return cloneWorkspace(workspace);
	}

	function removeWorkspace(projectId: string): void {
		workspaces.value = workspaces.value.filter((item) => item.project.id !== projectId);
	}

	return {
		workspaces: workspaceList,
		getWorkspace,
		saveWorkspace,
		createWorkspace,
		removeWorkspace,
	};
});

function cloneWorkspace(workspace: AiTenderWorkspace): AiTenderWorkspace {
	return JSON.parse(JSON.stringify(toRaw(workspace))) as AiTenderWorkspace;
}

function cloneWorkspaces(workspaces: readonly AiTenderWorkspace[]): AiTenderWorkspace[] {
	return workspaces.map(cloneWorkspace);
}
