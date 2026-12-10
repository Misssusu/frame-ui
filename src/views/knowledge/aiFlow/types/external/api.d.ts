import type { Node } from '../node';

export type ExternalRecord = Record<string, unknown>;

export interface ExternalCollection extends Array<ExternalRecord> {
	records?: ExternalRecord[];
}

export interface ApiResponse<T> {
	data: T;
	code?: number;
	msg?: string;
}

export enum EOrchestrationType {
	WORK_FLOW = 'WORK_FLOW',
	SIMPLE = 'SIMPLE',
}

export interface IOrchestrationItem {
	id?: string;
	name?: string;
	description?: string;
	type?: EOrchestrationType;
	enabled?: string;
	dsl?: string;
	data?: IOrchestrationItem;
	createBy?: string;
	createTime?: string;
	publicPassword?: string;
	visibleUsers?: ExternalRecord[];
	[key: string]: unknown;
}

export interface FlowExecutionRequest {
	id: string | number | null;
	conversationId?: string;
	params: Record<string, unknown>;
	envs: Record<string, unknown>;
	dsl?: string;
}

export interface FlowExecutionEvent {
	nodeId?: string;
	data?: Record<string, unknown>;
}

export interface FlowExecutionResult {
	nodes?: Node[];
	result?: unknown;
	duration?: number;
	totalTokens?: number;
}

export interface FlowExecutionCallbacks {
	onStart?: () => void;
	onProgress?: (event: FlowExecutionEvent) => void;
	onChatMessage?: (content: string, complete: boolean, tokens?: number, duration?: number, nodes?: Node[]) => void;
	onComplete?: (result: FlowExecutionResult) => void;
	onError?: (message: string, nodeId?: string) => void;
}

export interface FlowSseResult {
	chatMessage?: string;
	result?: unknown;
}

export interface FlowSseHandle extends Promise<FlowSseResult> {
	cleanup: () => void;
}

export function fetchList(query?: Record<string, unknown>): Promise<ApiResponse<ExternalCollection>>;
export function fetchDataList(query?: Record<string, unknown>): Promise<ApiResponse<ExternalCollection>>;
export function getDatasourceList(query?: Record<string, unknown>): Promise<ApiResponse<ExternalCollection>>;
export function list(query?: Record<string, unknown>): Promise<ApiResponse<ExternalCollection>>;
export function listEnabledFlows(): Promise<IOrchestrationItem[]>;
export function getObj(id?: string | number | null): Promise<ApiResponse<IOrchestrationItem>>;
export function addObj(item?: IOrchestrationItem): Promise<ApiResponse<unknown>>;
export function putObj(item?: IOrchestrationItem): Promise<ApiResponse<unknown>>;
export function delObjs(ids?: Array<string | number>): Promise<ApiResponse<unknown>>;
export function copyFlow(id: string): Promise<ApiResponse<unknown>>;
export function exportFlow(id: string, name: string): Promise<unknown>;
export function executeFlow(request: FlowExecutionRequest): Promise<ApiResponse<Record<string, unknown>>>;
export function executeFlowSSEWithChat(request: FlowExecutionRequest, callbacks: FlowExecutionCallbacks): FlowSseHandle;
