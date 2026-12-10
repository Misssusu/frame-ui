import type {
	AiTenderId,
	AiTenderItem,
	AiTenderProject,
	AiTenderReference,
	AiTenderRun,
	AiTenderSection,
	AiTenderSource,
	AiTenderVisual,
	AiTenderWorkspace,
} from '/@/types/aiTender';

export function normalizeProject(project: AiTenderProject): AiTenderProject {
	return {
		...project,
		id: String(project.id),
		autoIllustration: Boolean(project.autoIllustration),
		ownerId: project.ownerId == null ? null : String(project.ownerId),
		deptId: project.deptId == null ? null : String(project.deptId),
		sourceVersion: Number(project.sourceVersion ?? 0),
		requirementsVersion: Number(project.requirementsVersion ?? 0),
		outlineVersion: Number(project.outlineVersion ?? 0),
		documentVersion: Number(project.documentVersion ?? 0),
		projectVersion: Number(project.projectVersion ?? 0),
	};
}

export function normalizeWorkspace(value: AiTenderWorkspace): AiTenderWorkspace {
	return {
		...value,
		project: normalizeProject(value.project),
		source: value.source ? normalizeSource(value.source) : null,
		items: (value.items ?? []).map(normalizeItem),
		sections: flattenSections(value.sections ?? []),
		latestRun: value.latestRun ? normalizeRun(value.latestRun) : null,
		references: (value.references ?? []).map(normalizeReference),
		visuals: (value.visuals ?? []).map(normalizeVisual).filter((visual) => visual.status !== 'FAILED' && visual.status !== 'DELETED'),
	};
}

export function hasPendingAssets(workspace: AiTenderWorkspace | null): boolean {
	return Boolean(
		workspace?.references.some((reference) => reference.status === 'PARSING') || workspace?.visuals.some((visual) => visual.status === 'GENERATING')
	);
}

export function normalizeSource(source: AiTenderSource): AiTenderSource {
	return {
		...source,
		id: String(source.id),
		projectId: String(source.projectId),
		fileSize: source.fileSize == null ? null : Number(source.fileSize),
		contentLength: source.contentLength == null ? null : Number(source.contentLength),
	};
}

export function mergeWorkspaceDetails(current: AiTenderWorkspace | null, incoming: AiTenderWorkspace): AiTenderWorkspace {
	if (!current || current.project.id !== incoming.project.id) return incoming;
	const currentSections = new Map(current.sections.map((section) => [section.id, section]));
	return {
		...incoming,
		source:
			incoming.source && current.source?.id === incoming.source.id && current.source.parsedContent
				? { ...incoming.source, parsedContent: current.source.parsedContent }
				: incoming.source,
		sections: incoming.sections.map((section) => {
			const previous = currentSections.get(section.id);
			return previous?.contentVersion === section.contentVersion && previous.contentMd ? { ...section, contentMd: previous.contentMd } : section;
		}),
	};
}

export function normalizeSection(section: AiTenderSection): AiTenderSection {
	return {
		...section,
		id: String(section.id),
		projectId: String(section.projectId),
		parentId: section.parentId == null ? null : String(section.parentId),
		sourceItemId: section.sourceItemId == null ? null : String(section.sourceItemId),
		lastRunId: section.lastRunId == null ? null : String(section.lastRunId),
		level: Number(section.level ?? 1),
		sortOrder: Number(section.sortOrder ?? 0),
		contentVersion: Number(section.contentVersion ?? 0),
		children: undefined,
	};
}

export function normalizeRun(run: AiTenderRun): AiTenderRun {
	return {
		...run,
		runId: String(run.runId),
		projectId: String(run.projectId),
		sectionId: run.sectionId == null ? null : String(run.sectionId),
		progress: Math.min(100, Math.max(0, Number(run.progress ?? 0))),
		durationMs: run.durationMs == null ? null : Number(run.durationMs),
	};
}

export function mergeRunObservation(current: AiTenderRun | null, incoming: AiTenderRun): AiTenderRun {
	if (!current || current.runId !== incoming.runId) return incoming;
	const currentRank = runStatusRank(current.status);
	const incomingRank = runStatusRank(incoming.status);
	if (incomingRank < currentRank || (currentRank === 2 && incomingRank === 2 && current.status !== incoming.status)) return current;
	return {
		...current,
		...incoming,
		progress: Math.max(current.progress, incoming.progress),
	};
}

function normalizeReference(reference: AiTenderReference): AiTenderReference {
	return {
		...reference,
		id: String(reference.id),
		projectId: String(reference.projectId),
		datasetId: reference.datasetId == null ? null : String(reference.datasetId),
		fileSize: reference.fileSize == null ? null : Number(reference.fileSize),
	};
}

function normalizeVisual(visual: AiTenderVisual): AiTenderVisual {
	return {
		...visual,
		id: String(visual.id),
		projectId: String(visual.projectId),
		sectionId: String(visual.sectionId),
		sectionContentVersion: Number(visual.sectionContentVersion ?? 0),
	};
}

function normalizeItem(item: AiTenderItem): AiTenderItem {
	return {
		...item,
		id: String(item.id),
		projectId: String(item.projectId),
		sourceId: item.sourceId == null ? null : String(item.sourceId),
		mandatory: Boolean(item.mandatory),
		maxScore: item.maxScore == null ? null : Number(item.maxScore),
		sortOrder: Number(item.sortOrder ?? 0),
	};
}

function flattenSections(sections: AiTenderSection[], parentId: AiTenderId | null = null, level = 1): AiTenderSection[] {
	return sections.flatMap((section) => {
		const normalized = normalizeSection({
			...section,
			parentId: section.parentId ?? parentId,
			level: section.level ?? level,
		});
		return [normalized, ...flattenSections(section.children ?? [], normalized.id, normalized.level + 1)];
	});
}

function runStatusRank(status: AiTenderRun['status']): number {
	if (status === 'SUCCEEDED' || status === 'FAILED') return 2;
	return status === 'RUNNING' ? 1 : 0;
}
