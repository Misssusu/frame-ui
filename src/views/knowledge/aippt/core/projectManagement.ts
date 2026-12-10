import type { AipptId, AipptProjectPageQuery, AipptProjectStatus } from '/@/types/aippt';

export type AipptProjectStatusFilter = 'ALL' | AipptProjectStatus;

interface ProjectRouteSource {
	id: AipptId;
	status: AipptProjectStatus;
}

interface ProjectFilterSource {
	current: number;
	size: number;
	title: string;
	status: AipptProjectStatusFilter;
}

interface ProjectPageAfterDelete {
	current: number;
	size: number;
	total: number;
}

export function getProjectRoute(project: ProjectRouteSource, canEdit: boolean) {
	return {
		path: project.status === 'DRAFT' ? '/knowledge/aippt/create' : '/knowledge/aippt/editor',
		query: {
			id: String(project.id),
			...(!canEdit ? { readonly: '1' } : {}),
		},
	};
}

export function toProjectPageQuery(filters: ProjectFilterSource): AipptProjectPageQuery {
	const title = filters.title.trim();
	return {
		current: filters.current,
		size: filters.size,
		...(title ? { title } : {}),
		...(filters.status === 'ALL' ? {} : { status: filters.status }),
	};
}

export function normalizeProjectPageAfterDelete(page: ProjectPageAfterDelete): number {
	const remainingTotal = Math.max(0, page.total - 1);
	const lastPage = Math.max(1, Math.ceil(remainingTotal / page.size));
	return Math.min(page.current, lastPage);
}

export function createLatestRequestGuard() {
	let sequence = 0;
	return {
		begin: () => ++sequence,
		isLatest: (request: number) => request === sequence,
	};
}
