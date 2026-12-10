import { computed, ref, toRaw, watch } from 'vue';
import { createGlobalState, useSessionStorage } from '@vueuse/core';
import type { AipptProject } from '/@/types/aippt';
import { createPreviewProjectId, createPreviewSeedProjects } from '../mock/previewData';

interface PreviewSessionState {
	version: 1;
	initialized: boolean;
	projects: AipptProject[];
}

const PREVIEW_STORAGE_KEY = 'frame:aippt:preview-session:v2';

export const useAipptPreviewStore = createGlobalState(() => {
	const session = useSessionStorage<PreviewSessionState>(
		PREVIEW_STORAGE_KEY,
		{
			version: 1,
			initialized: false,
			projects: [],
		},
		{
			deep: true,
			listenToStorageChanges: true,
			writeDefaults: true,
		}
	);
	const projects = ref<AipptProject[]>(session.value.initialized ? cloneProjects(session.value.projects) : createPreviewSeedProjects());
	if (!session.value.initialized) {
		session.value = { version: 1, initialized: true, projects: cloneProjects(projects.value) };
	}
	watch(
		projects,
		(value) => {
			session.value = { version: 1, initialized: true, projects: cloneProjects(value) };
		},
		{ deep: true, flush: 'sync' }
	);
	const projectList = computed<AipptProject[]>(() => cloneProjects(projects.value));

	function getProject(id: string | number): AipptProject | null {
		const project = projects.value.find((item) => String(item.id) === String(id));
		return project ? cloneProject(project) : null;
	}

	function saveProject(project: AipptProject): AipptProject {
		const snapshot = cloneProject(project);
		const index = projects.value.findIndex((item) => String(item.id) === String(project.id));
		if (index >= 0) {
			projects.value.splice(index, 1, snapshot);
		} else {
			projects.value.unshift(snapshot);
		}
		return cloneProject(snapshot);
	}

	function copyProject(project: AipptProject): AipptProject {
		const now = formatDateTime(new Date());
		const copied: AipptProject = {
			...cloneProject(project),
			id: createPreviewProjectId(),
			title: `${project.title} 副本`,
			topic: `${project.topic || project.title} 副本`,
			projectVersion: 1,
			createTime: now,
			updateTime: now,
			documentKey: project.status === 'EDITABLE' ? `preview-${crypto.randomUUID()}` : null,
		};
		projects.value.unshift(copied);
		return cloneProject(copied);
	}

	function removeProject(id: string | number): void {
		projects.value = projects.value.filter((project) => String(project.id) !== String(id));
	}

	return {
		projects: projectList,
		getProject,
		saveProject,
		copyProject,
		removeProject,
	};
});

function cloneProject(project: AipptProject): AipptProject {
	return structuredClone(toRaw(project));
}

function cloneProjects(projects: readonly AipptProject[]): AipptProject[] {
	return projects.map(cloneProject);
}

function formatDateTime(value: Date): string {
	const pad = (number: number) => String(number).padStart(2, '0');
	return `${value.getFullYear()}-${pad(value.getMonth() + 1)}-${pad(value.getDate())} ${pad(value.getHours())}:${pad(value.getMinutes())}:${pad(
		value.getSeconds()
	)}`;
}
