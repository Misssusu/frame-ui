export type AipptId = string | number;

export type AipptProjectStatus = 'DRAFT' | 'EDITABLE';

export type AipptPageType = 'COVER' | 'CONTENTS' | 'TRANSITION' | 'CONTENT' | 'END';

export type AipptContentStyle = 'GENERAL' | 'ACADEMIC' | 'WORKPLACE' | 'EDUCATION' | 'MARKETING';

export type AipptLanguage = 'zh-CN' | 'en';

export type AipptPageCount = 8 | 12 | 16 | 20;

export type AipptSseEventType = 'OUTLINE_CHUNK' | 'OUTLINE_DONE' | 'SLIDES_CHUNK' | 'CONTENT_PAGE_READY' | 'SLIDE_READY' | 'GENERATION_DONE' | 'ERROR';

export interface AipptOutlinePage {
	id: string;
	title: string;
	points: string[];
}

export interface AipptOutlineSection {
	id: string;
	title: string;
	description?: string | null;
	pages: AipptOutlinePage[];
}

export interface AipptOutline {
	title: string;
	coverSubtitle?: string | null;
	endText: string;
	sections: AipptOutlineSection[];
}

export interface AipptContentItem {
	title: string;
	text: string;
}

export type AipptVisualKind =
	| 'TEXT'
	| 'CATEGORY_COMPARISON'
	| 'TREND'
	| 'PROPORTION'
	| 'SEQUENCE_FLOW'
	| 'BRANCH_FLOW'
	| 'CYCLE_FLOW'
	| 'TIMELINE'
	| 'HIERARCHY'
	| 'RELATION_NETWORK'
	| 'MULTI_DIMENSION_COMPARISON';

export type AipptVisualReviewStatus = 'NOT_REQUIRED' | 'PENDING' | 'APPROVED' | 'FAILED';

export interface AipptVisualCategory {
	label: string;
	sourceRef: string;
}

export interface AipptVisualSeries {
	name: string;
	values: number[];
	sourceRefs: string[];
}

export interface AipptVisualNode {
	id: string;
	label: string;
	detail?: string | null;
	group?: string | null;
	sourceRef: string;
}

export interface AipptVisualEdge {
	from: string;
	to: string;
	label?: string | null;
	sourceRef: string;
}

export interface AipptVisualData {
	categories?: AipptVisualCategory[] | null;
	series?: AipptVisualSeries[] | null;
	nodes?: AipptVisualNode[] | null;
	edges?: AipptVisualEdge[] | null;
}

export interface AipptVisualPlan {
	kind: AipptVisualKind;
	reason: string;
	data?: AipptVisualData | null;
	syntax?: string | null;
	reviewStatus: AipptVisualReviewStatus;
	errorMessage?: string | null;
	/** 仅用于本次浏览器编译，不提交后端。 */
	renderedSvg?: string;
}

export interface AipptSlide {
	index: number;
	type: AipptPageType;
	title: string;
	text?: string | null;
	items?: AipptContentItem[] | null;
	visual?: AipptVisualPlan | null;
}

export interface AipptContentPageProgress {
	completed: number;
	total: number;
	slide: AipptSlide;
}

export interface AipptProject {
	id: AipptId;
	ownerId: AipptId;
	deptId: AipptId;
	creatorName: string;
	deptName: string;
	title: string;
	coverUrl: string | null;
	status: AipptProjectStatus;
	topic: string;
	supplement: string | null;
	requirementFileName: string | null;
	requirementFileUrl: string | null;
	requirementFileContent: string | null;
	outline: AipptOutline;
	slidesContent: string | null;
	documentUrl: string | null;
	documentKey: string | null;
	language: AipptLanguage;
	contentStyle: AipptContentStyle;
	contentPageCount: number;
	modelName: string;
	templateId: AipptId | null;
	templateVersion: number | null;
	projectVersion: number;
	createBy: string;
	updateBy: string;
	createTime: string;
	updateTime: string;
}

export interface AipptTemplateLayout {
	slideId: string;
	type: AipptPageType;
	capacity: number;
	variant: 'STANDARD' | 'TEXT' | 'VISUAL';
}

export interface AipptTemplateManifest {
	schemaVersion: number;
	layouts: AipptTemplateLayout[];
}

export interface AipptOnlyOfficeEditorConfig {
	documentServerUrl: string;
	config: Record<string, unknown>;
}

export interface AipptTemplate {
	id: AipptId;
	name: string;
	code: string;
	coverUrl: string | null;
	fileUrl: string;
	templateVersion: number;
	layoutCount: number;
	checksum: string;
	manifest: AipptTemplateManifest;
	status: '0' | '1';
	sortOrder: number;
	description: string | null;
	builtIn: '0' | '1';
	createBy: string;
	updateBy: string;
	createTime: string;
	updateTime: string;
}

export interface AipptPage<T> {
	records: T[];
	total: number;
	size: number;
	current: number;
	pages: number;
}

export interface AipptProjectPageQuery {
	current: number;
	size: number;
	title?: string;
	status?: AipptProjectStatus;
}

interface AipptOutlineGenerateBaseDTO {
	title: string;
	coverSubtitle?: string;
	endText: string;
	supplement?: string;
	requirementFileContent?: string;
	language: AipptLanguage;
	contentStyle: AipptContentStyle;
	contentPageCount: 8 | 12 | 16 | 20;
	modelName: string;
}

type AipptNewProjectReference = {
	projectId?: never;
};

type AipptExistingProjectReference = {
	projectId: AipptId;
};

export type AipptOutlineGenerateDTO = AipptOutlineGenerateBaseDTO & (AipptNewProjectReference | AipptExistingProjectReference);

export interface AipptDraftSaveDTO {
	title: string;
	supplement?: string;
	requirementFileName?: string;
	requirementFileUrl?: string;
	requirementFileContent?: string;
	language: AipptLanguage;
	contentStyle: AipptContentStyle;
	contentPageCount: AipptPageCount;
	modelName: string;
	outline: AipptOutline;
}

export interface AipptSlidesGenerateDTO {
	projectId: AipptId;
	outline: AipptOutline;
	templateId: AipptId;
	templateVersion: number;
	modelName: string;
}

export interface AipptVisualReviewDTO {
	projectVersion: number;
	pageIndex: number;
	action: 'APPROVE' | 'FAIL' | 'CONVERT_TO_TEXT';
	syntax?: string;
	errorMessage?: string;
}

export interface AipptVisualRegenerateDTO {
	projectVersion: number;
	pageIndex: number;
	targetKind: Exclude<AipptVisualKind, 'TEXT'>;
	modelName: string;
}

export interface AipptVisualRegenerationDone {
	projectVersion: number;
	slide: AipptSlide;
}

export interface AipptOutlineChunkResult {
	chunk: string;
}

export interface AipptSlidesChunkResult {
	chunk: string;
}

export interface AipptOutlineDoneResult {
	outlineText: string;
}

export interface AipptOutlineTextApplyDTO extends AipptOutlineGenerateBaseDTO {
	requirementFileName?: string;
	requirementFileUrl?: string;
	requirementFileContent?: string;
	outlineText: string;
}

export interface AipptGenerationDoneResult {
	projectId: AipptId;
	templateId: AipptId;
	templateVersion: number;
	total: number;
}

export interface AipptErrorResult {
	code: string;
	message: string;
}

export interface AipptSseEvent<TType extends AipptSseEventType, TData> {
	type: TType;
	data: TData;
	timestamp: number;
}

export type AipptSseMessage =
	| AipptSseEvent<'OUTLINE_CHUNK', AipptOutlineChunkResult>
	| AipptSseEvent<'OUTLINE_DONE', AipptOutlineDoneResult>
	| AipptSseEvent<'SLIDES_CHUNK', AipptSlidesChunkResult>
	| AipptSseEvent<'SLIDE_READY', AipptSlide>
	| AipptSseEvent<'GENERATION_DONE', AipptGenerationDoneResult>
	| AipptSseEvent<'ERROR', AipptErrorResult>;

export interface AipptGenerateFormValue {
	title: string;
	coverSubtitle: string;
	endText: string;
	supplement: string;
	requirementFile: AipptRequirementFile | null;
	language: AipptLanguage;
	contentStyle: AipptContentStyle;
	contentPageCount: AipptPageCount;
	modelName: string;
}

export interface AipptRequirementFile {
	fileName: string;
	fileUrl: string;
	content: string;
	characterCount: number;
}

export interface AipptModelOption {
	id: AipptId;
	name: string;
	modelName?: string;
	provider?: string;
	modelType?: string;
	status?: '0' | '1';
	enabled?: '0' | '1';
	defaultModel?: '0' | '1';
}
