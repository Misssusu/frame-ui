// AI Flow 节点的持久化 DSL 契约。

export const NODE_TYPE_NAMES = [
	'start',
	'end',
	'switch',
	'variableAggregator',
	'loop',
	'llm',
	'question',
	'structured',
	'rag',
	'mcp',
	'aiData',
	'report',
	'skills',
	'subFlow',
	'ocr',
	'documentParser',
	'imageGen',
	'voiceGen',
	'code',
	'text',
	'db',
	'http',
	'notice',
	'dify',
	'coze',
] as const;

export type NodeTypeName = (typeof NODE_TYPE_NAMES)[number];

export interface ParamItem {
	name?: string;
	type?: string;
	value?: any;
	key?: string;
	[key: string]: any;
}

export interface MediaRef {
	fileName: string;
	originalName: string;
	contentType: string;
	size: number;
	url?: string;
}

export interface ModelMessage {
	role?: string;
	content?: string;
}

export interface ModelConfig {
	model?: string;
	isVision?: string | boolean;
	max_tokens?: number;
	temperature?: number;
	top_p?: number;
	frequency_penalty?: number;
	presence_penalty?: number;
	stream?: boolean;
	mediaInput?: string;
	webSearch?: boolean;
}

export interface AiEndNode {
	template?: string;
}

export interface SwitchParams {
	code?: string;
	cases?: Array<{
		name?: string;
		value?: string | number;
	}>;
}

export interface QuestionParams {
	modelConfig?: ModelConfig;
	categories?: Array<{
		name?: string;
		value?: string;
	}>;
}

export interface VariableAggregatorSource {
	branchIndex?: number;
	source?: string;
}

export interface VariableAggregatorMapping {
	name?: string;
	sources?: VariableAggregatorSource[];
	/** 旧版单来源字段，仅读取兼容 */
	branchIndex?: number;
	/** 旧版单来源字段，仅读取兼容 */
	source?: string;
}

export interface VariableAggregatorParams {
	sourceNodeId?: string;
	mappings?: VariableAggregatorMapping[];
}

export interface CodeParams {
	code?: string;
}

export interface NoticeParams {
	message?: string;
	channelId?: string;
	templateId?: string;
	templateCode?: string;
}

export interface HttpParams {
	url?: string;
	method?: string;
	contentType?: string;
	bodyParams?: ParamItem[];
	paramsParams?: ParamItem[];
	headerParams?: ParamItem[];
	jsonBody?: string;
}

export interface DbParams {
	sql?: string;
	dbId?: string | number;
	dbName?: string;
}

export interface LlmParams {
	messages?: ModelMessage[];
	modelConfig?: ModelConfig;
}

export interface RagParams {
	datasetId?: string | number;
	datasetIds?: (string | number)[];
	datasetName?: string;
	prompt?: string;
	onlyRecall?: string;
}

export interface McpParams {
	mcpId?: string | number;
	mcpName?: string;
	prompt?: string;
}

export interface AiDataParams {
	dataId?: string | number;
	datasetName?: string;
	model?: string;
	prompt?: string;
}

export interface ReportParams {
	reportId?: string | number;
	reportTitle?: string;
	model?: string;
	prompt?: string;
	polish?: string;
}

export interface OcrField {
	name?: string;
	type?: string;
	description?: string;
}

export interface OcrParams {
	ocrId?: string | number;
	ocrTitle?: string;
	higherAnalyze?: string;
	chatModelName?: string;
	visionModelName?: string;
	ocrFields?: OcrField[];
}

export interface DocumentParserParams {
	parseStrategy?: string;
}

export interface TextParams {
	content?: string;
}

export interface StructuredField {
	name?: string;
	type?: string;
	description?: string;
}

export interface StructuredParams {
	messages?: ModelMessage[];
	modelConfig?: ModelConfig;
	jsonFields?: StructuredField[];
}

export interface DifyInputMapping {
	key?: string;
	value?: string;
}

export interface DifyFileMapping extends DifyInputMapping {
	type?: string;
}

export interface DifyParams {
	baseUrl?: string;
	apiKey?: string;
	inputs?: DifyInputMapping[];
	userId?: string;
	timeoutSeconds?: number;
	outputKey?: string;
	fileMappings?: DifyFileMapping[];
}

export interface SkillsParams {
	skillId?: string | number;
	skillName?: string;
	prompt?: string;
}

export interface SubFlowParamMapping {
	name?: string;
	label?: string;
	type?: string;
}

export interface SubFlowParams {
	flowId?: string | number;
	flowName?: string;
	stream?: boolean;
	paramMappings?: SubFlowParamMapping[];
}

export interface CozeParams {
	baseUrl?: string;
	apiKey?: string;
	botId?: string;
	userId?: string;
	conversationId?: string;
	timeoutSeconds?: number;
	inputs?: DifyInputMapping[];
	outputKey?: string;
}

export interface ImageGenParams {
	prompt?: string;
	negativePrompt?: string;
	model?: string;
}

export interface VoiceGenParams {
	model?: string;
	voice?: string;
	speed?: number;
	gain?: number;
}

export interface Connection {
	id?: string;
	sourceId: string;
	targetId: string;
	portIndex?: number;
	[key: string]: any;
}

export interface LoopParams {
	maxIterations?: number;
	// 历史 DSL 可能缺少子流程字段；当前业务仅允许 1 个循环体业务节点。
	childNodes?: Node[];
	childConnections?: Connection[];
	iterationVarName?: string;
}

/** AI Flow 节点与各自参数块的数据结构映射。 */
export interface NodeParamsByType {
	start: never;
	end: AiEndNode;
	switch: SwitchParams;
	variableAggregator: VariableAggregatorParams;
	loop: LoopParams;
	llm: LlmParams;
	question: QuestionParams;
	structured: StructuredParams;
	rag: RagParams;
	mcp: McpParams;
	aiData: AiDataParams;
	report: ReportParams;
	skills: SkillsParams;
	subFlow: SubFlowParams;
	ocr: OcrParams;
	documentParser: DocumentParserParams;
	imageGen: ImageGenParams;
	voiceGen: VoiceGenParams;
	code: CodeParams;
	text: TextParams;
	db: DbParams;
	http: HttpParams;
	notice: NoticeParams;
	dify: DifyParams;
	coze: CozeParams;
}

interface NodeParamKeyByType {
	end: 'endParams';
	switch: 'switchParams';
	variableAggregator: 'variableAggregatorParams';
	loop: 'loopParams';
	llm: 'llmParams';
	question: 'questionParams';
	structured: 'structuredParams';
	rag: 'ragParams';
	mcp: 'mcpParams';
	aiData: 'aiDataParams';
	report: 'reportParams';
	skills: 'skillsParams';
	subFlow: 'subFlowParams';
	ocr: 'ocrParams';
	documentParser: 'documentParserParams';
	imageGen: 'imageGenParams';
	voiceGen: 'voiceGenParams';
	code: 'codeParams';
	text: 'textParams';
	db: 'dbParams';
	http: 'httpParams';
	notice: 'noticeParams';
	dify: 'difyParams';
	coze: 'cozeParams';
}

export interface Node {
	id: string;
	type: string;
	name?: string;
	title?: string;
	x?: number;
	y?: number;
	category?: string;
	icon?: string;
	description?: string;
	panel?: string;
	canBeSource?: boolean;
	canBeTarget?: boolean;
	enablePrologue?: boolean;
	prologue?: string;
	inputParams?: ParamItem[];
	outputParams?: ParamItem[];
	bodyParams?: ParamItem[];
	headerParams?: ParamItem[];
	endParams?: AiEndNode;
	switchParams?: SwitchParams;
	variableAggregatorParams?: VariableAggregatorParams;
	loopParams?: LoopParams;
	llmParams?: LlmParams;
	questionParams?: QuestionParams;
	structuredParams?: StructuredParams;
	ragParams?: RagParams;
	mcpParams?: McpParams;
	aiDataParams?: AiDataParams;
	reportParams?: ReportParams;
	skillsParams?: SkillsParams;
	subFlowParams?: SubFlowParams;
	ocrParams?: OcrParams;
	documentParserParams?: DocumentParserParams;
	imageGenParams?: ImageGenParams;
	voiceGenParams?: VoiceGenParams;
	codeParams?: CodeParams;
	textParams?: TextParams;
	dbParams?: DbParams;
	httpParams?: HttpParams;
	noticeParams?: NoticeParams;
	difyParams?: DifyParams;
	cozeParams?: CozeParams;
	// 兼容历史 DSL 中位于节点根级的 method 字段。
	method?: string;
	expanded?: boolean;
	status?: 'pending' | 'running' | 'success' | 'error' | 'skipped' | string;
	duration?: number;
	tokens?: number;
	input?: unknown;
	output?: unknown;
	error?: string;
	hasValidationError?: boolean;
	validationErrors?: Array<{ field: string; message: string; nodeId?: string }>;
	_branchIndex?: number;
}

type NodeParameterFieldName = NodeParamKeyByType[keyof NodeParamKeyByType];

type NodeSpecificParams<T extends NodeTypeName> = T extends keyof NodeParamKeyByType
	? { [K in NodeParamKeyByType[T]]?: NodeParamsByType[T] }
	: Record<never, never>;

/** 精确到节点类型的只读/展示组件输入契约，同时允许旧 DSL 缺少参数块。 */
export type NodeOfType<T extends NodeTypeName> = Omit<Node, 'type' | NodeParameterFieldName> & { type: T } & NodeSpecificParams<T>;

// Context for node execution
export interface ExecutionContext {
	variables: Record<string, any>;
	params: Record<string, any>;
	envs: Record<string, any>;
}
