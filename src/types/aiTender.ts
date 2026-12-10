export type AiTenderId = string;

export type AiTenderProjectType = 'ENGINEERING' | 'GOODS' | 'SERVICE' | 'OTHER';

export type AiTenderProjectStatus =
	| 'UPLOADED'
	| 'INTERPRETING'
	| 'INTERPRETED'
	| 'EXTRACTING'
	| 'REQUIREMENTS_READY'
	| 'OUTLINING'
	| 'OUTLINE_READY'
	| 'WRITING'
	| 'DRAFT_READY'
	| 'CHECKING'
	| 'CHECKED'
	| 'FAILED';

export type AiTenderStage = 'UPLOAD' | 'INTERPRET' | 'REQUIREMENTS' | 'OUTLINE' | 'WRITING' | 'CHECK';

export type AiTenderItemType = 'REQUIREMENT' | 'SCORE' | 'DISQUALIFICATION' | 'RISK';

export type AiTenderSeverity = 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL' | null;

export type AiTenderRunType = 'INTERPRET' | 'EXTRACT' | 'OUTLINE' | 'WRITE_SECTION' | 'WRITE_ALL' | 'CHECK';

export type AiTenderRunStatus = 'PENDING' | 'RUNNING' | 'SUCCEEDED' | 'FAILED';

export type AiTenderWriteStatus = 'PENDING' | 'COMPLETED';

export type AiTenderReferenceType = 'DATASET' | 'FILE';

export type AiTenderReferenceStatus = 'PARSING' | 'READY' | 'FAILED';

export type AiTenderVisualStatus = 'GENERATING' | 'WAIT_RENDER' | 'ENABLED' | 'DISABLED' | 'FAILED' | 'DELETED';

export interface AiTenderProject {
	id: AiTenderId;
	projectName: string;
	projectType: AiTenderProjectType;
	status: AiTenderProjectStatus;
	modelName?: string | null;
	autoIllustration: boolean;
	interpretationContent?: string | null;
	errorMessage?: string | null;
	ownerId?: AiTenderId | null;
	deptId?: AiTenderId | null;
	sourceVersion: number;
	requirementsVersion: number;
	outlineVersion: number;
	documentVersion: number;
	projectVersion: number;
	createTime?: string | null;
	updateTime?: string | null;
}

export interface AiTenderSource {
	id: AiTenderId;
	projectId: AiTenderId;
	sourceType?: string | null;
	fileName: string;
	fileUrl?: string | null;
	fileHash?: string | null;
	fileExtension?: string | null;
	contentType?: string | null;
	fileSize?: number | string | null;
	parsedContent?: string | null;
	contentLength?: number | null;
	createTime?: string | null;
}

export interface AiTenderItem {
	id: AiTenderId;
	projectId: AiTenderId;
	sourceId?: AiTenderId | null;
	itemType: AiTenderItemType;
	itemCode?: string | null;
	title: string;
	content: string;
	mandatory: boolean;
	maxScore?: number | null;
	severity?: AiTenderSeverity;
	sourceLocator?: string | null;
	evidenceText?: string | null;
	reason?: string | null;
	suggestion?: string | null;
	sortOrder: number;
}

export interface AiTenderSection {
	id: AiTenderId;
	projectId: AiTenderId;
	parentId?: AiTenderId | null;
	sourceItemId?: AiTenderId | null;
	sectionNo?: string | null;
	title: string;
	sectionType?: string | null;
	level: number;
	sortOrder: number;
	planJson?: string | null;
	contentMd?: string | null;
	writeStatus?: AiTenderWriteStatus | null;
	contentVersion: number;
	lastRunId?: AiTenderId | null;
	children?: AiTenderSection[];
}

export interface AiTenderRun {
	runId: AiTenderId;
	projectId: AiTenderId;
	sectionId?: AiTenderId | null;
	runType: AiTenderRunType;
	status: AiTenderRunStatus;
	progress: number;
	modelName?: string | null;
	errorMessage?: string | null;
	startTime?: string | null;
	endTime?: string | null;
	durationMs?: number | string | null;
	createTime?: string | null;
}

export interface AiTenderWorkspace {
	project: AiTenderProject;
	source: AiTenderSource | null;
	items: AiTenderItem[];
	sections: AiTenderSection[];
	latestRun?: AiTenderRun | null;
	references: AiTenderReference[];
	visuals: AiTenderVisual[];
	referenceWarning?: string | null;
}

export interface AiTenderReference {
	id: AiTenderId;
	projectId: AiTenderId;
	referenceType: AiTenderReferenceType;
	datasetId?: AiTenderId | null;
	datasetName?: string | null;
	fileName?: string | null;
	fileUrl?: string | null;
	fileExtension?: string | null;
	fileSize?: number | string | null;
	status: AiTenderReferenceStatus;
	createTime?: string | null;
}

export interface AiTenderVisual {
	id: AiTenderId;
	projectId: AiTenderId;
	sectionId: AiTenderId;
	sectionContentVersion: number;
	title?: string | null;
	reason?: string | null;
	anchorText?: string | null;
	syntax?: string | null;
	imageUrl?: string | null;
	imageHash?: string | null;
	status: AiTenderVisualStatus;
}

export interface AiTenderPage<T> {
	records: T[];
	total: number;
	current: number;
	size: number;
	pages?: number;
}

export interface AiTenderProjectPageQuery {
	current: number;
	size: number;
	projectName?: string;
	projectType?: AiTenderProjectType;
	status?: AiTenderProjectStatus;
}

export interface AiTenderProjectCreate {
	file: File;
	projectName: string;
	projectType: AiTenderProjectType;
	modelName?: string;
	autoIllustration?: boolean;
	datasetIds?: AiTenderId[];
	referenceFiles?: File[];
}

export interface AiTenderDatasetOption {
	id: AiTenderId;
	name: string;
	description?: string | null;
	units?: number | null;
}

export interface AiTenderModelOption {
	id: AiTenderId;
	name: string;
	status?: '0' | '1';
	enabled?: '0' | '1';
	defaultModel?: '0' | '1';
}

export interface AiTenderItemDraft {
	id?: AiTenderId;
	sourceId?: AiTenderId | null;
	itemType: Exclude<AiTenderItemType, 'RISK'>;
	title: string;
	content: string;
	mandatory: boolean;
	maxScore?: number | null;
	severity?: AiTenderSeverity;
	sourceLocator?: string | null;
	evidenceText?: string | null;
	sortOrder: number;
}

export interface AiTenderSectionDraft {
	id?: AiTenderId;
	parentId?: AiTenderId | null;
	sourceItemId?: AiTenderId | null;
	sectionNo?: string | null;
	title: string;
	sectionType?: string | null;
	level: number;
	sortOrder: number;
	planJson?: string | null;
	contentMd?: string | null;
	children?: AiTenderSectionDraft[];
}

export interface AiTenderRequirementsSaveDTO {
	projectVersion: number;
	items: AiTenderItemDraft[];
}

export interface AiTenderOutlineSaveDTO {
	projectVersion: number;
	sections: AiTenderOutlineNodeSaveDTO[];
}

export interface AiTenderOutlineNodeSaveDTO {
	id?: AiTenderId;
	sourceItemId?: AiTenderId | null;
	title: string;
	planJson?: string | null;
	children?: AiTenderOutlineNodeSaveDTO[];
}

export interface AiTenderSectionSaveDTO {
	projectVersion: number;
	contentMd: string;
}

export type AiTenderRunStartDTO =
	| {
			runType: 'WRITE_SECTION';
			sectionId: AiTenderId;
			modelName?: string;
			retry?: boolean;
	  }
	| {
			runType: 'WRITE_ALL';
			sectionId?: never;
			modelName?: string;
			retry?: boolean;
	  }
	| {
			runType: Exclude<AiTenderRunType, 'WRITE_SECTION' | 'WRITE_ALL'>;
			sectionId?: never;
			modelName?: string;
			retry?: never;
	  };
