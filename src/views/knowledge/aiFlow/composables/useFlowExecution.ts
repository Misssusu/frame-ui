import { i18n } from '/@/i18n';
import { nextTick } from 'vue';
import { useTimeoutFn } from '@vueuse/core';
import type { ExecutionContext, Node, ParamItem } from '../types/node';
import {
	assertCanStartExecution,
	buildExecutionEnvironmentSnapshot,
	getElapsedDurationMs,
	requireStartNode,
	type ExecutionConnectionState,
	type ExecutionEnvironmentItem,
} from '../utils/executionParams';

export interface FlowExecutionRequest {
	id: string | number | null;
	conversationId?: string;
	params: Record<string, unknown>;
	envs: Record<string, unknown>;
	/** 设计器试运行时提交当前画布，后端不写库 */
	dsl?: string;
}

interface FlowExecutionEventLike {
	nodeId?: string;
	data?: Record<string, unknown>;
}

interface FlowExecutionResultLike {
	nodes?: Node[];
	result?: unknown;
	duration?: number;
	totalTokens?: number;
}

interface FlowSseCallbacks {
	onStart?: () => void;
	onProgress?: (event: FlowExecutionEventLike) => void;
	onChatMessage?: (content: string, isComplete: boolean, tokens?: number, duration?: number, nodes?: Node[]) => void;
	onComplete?: (result: FlowExecutionResultLike) => void;
	onError?: (error: string, nodeId?: string) => void;
}

export interface FlowSseResult {
	chatMessage?: string;
	result?: unknown;
}

interface FlowSseHandle extends Promise<FlowSseResult> {
	cleanup: () => void;
}

export interface FlowExecutionDependencies {
	executeHttp: (request: FlowExecutionRequest) => Promise<{ data?: unknown }>;
	executeSse: (request: FlowExecutionRequest, callbacks: FlowSseCallbacks) => FlowSseHandle;
	createConversationId: () => string;
}

export interface FlowExecutionHost {
	id: string | number | null;
	conversationId: string;
	isStream: boolean;
	env: ExecutionEnvironmentItem[];
	workflowExecutionOrder: Node[];
	showExecutionPanel: boolean;
	executionRunId: number;
	executionResult: unknown;
	executionNodes: Node[];
	executionTime: number;
	totalTokens: number;
	isRunning: boolean;
	connectionState: ExecutionConnectionState;
	sseCleanupFn: (() => void) | null;
	/** 最近一次试运行失败的节点 ID，仅用于画布定位 */
	runtimeErrorNodeId?: string;
	getCanvasDsl?: () => string;
	$message: {
		error: (message: string) => void;
		warning: (message: string) => void;
	};
}

export interface FlowExecutionController {
	safeCleanupSSE: () => void;
	resetConnection: () => void;
	resetConversation: () => void;
	executeWithTimeout: (
		params: Omit<FlowExecutionRequest, 'conversationId'>,
		timeoutMs?: number,
		executionRunId?: number
	) => Promise<FlowSseResult | null>;
	executeWithHTTP: (context: ExecutionContext, executionRunId?: number, dsl?: string) => Promise<void>;
	runWorkflowSSE: (params?: ParamItem[] | null) => Promise<ExecutionContext>;
	runWorkflow: (params?: ParamItem[] | null) => Promise<ExecutionContext>;
}

function deepClone<T>(value: T): T {
	return JSON.parse(JSON.stringify(value));
}

function toRecord(value: unknown): Record<string, unknown> {
	return value && typeof value === 'object' ? (value as Record<string, unknown>) : {};
}

function isNode(value: unknown): value is Node {
	if (!value || typeof value !== 'object') return false;
	const candidate = value as { id?: unknown; type?: unknown };
	return typeof candidate.id === 'string' && typeof candidate.type === 'string';
}

function toNodes(value: unknown): Node[] {
	return Array.isArray(value) ? value.filter(isNode) : [];
}

/**
 * 集中管理一次流程执行的连接、超时和结果生命周期。
 * 依赖由调用方注入，便于在 Options API 迁移期间复用并进行隔离测试。
 */
export function useFlowExecution(host: FlowExecutionHost, dependencies: FlowExecutionDependencies): FlowExecutionController {
	function safeCleanupSSE(): void {
		try {
			host.sseCleanupFn?.();
		} catch {
			// 清理失败不应阻断页面卸载或下一次运行。
		} finally {
			host.sseCleanupFn = null;
			host.connectionState = 'closed';
		}
	}

	function resetConnection(): void {
		host.executionRunId += 1;
		safeCleanupSSE();
		host.isRunning = false;
		host.connectionState = 'idle';
		host.executionResult = null;
		host.executionNodes = [];
		host.executionTime = 0;
		host.totalTokens = 0;
	}

	function resetConversation(): void {
		resetConnection();
		host.conversationId = dependencies.createConversationId();
	}

	async function executeWithTimeout(
		params: Omit<FlowExecutionRequest, 'conversationId'>,
		timeoutMs = 300000,
		executionRunId = host.executionRunId
	): Promise<FlowSseResult | null> {
		const isCurrentExecution = () => host.executionRunId === executionRunId;
		assertCanStartExecution(host.connectionState);
		safeCleanupSSE();
		host.connectionState = 'connecting';
		host.isRunning = true;

		let chatMessageContent = '';
		let isChatStreaming = false;
		const startTime = performance.now();
		const { start: startTimeout, stop: stopTimeout } = useTimeoutFn(() => {
			if (!isCurrentExecution()) return;
			safeCleanupSSE();
			host.connectionState = 'error';
			host.isRunning = false;
			host.executionResult = { error: i18n.global.t('aiFlowMessages.executionTimedOut') };
		}, timeoutMs);

		try {
			startTimeout();
			const callbacks: FlowSseCallbacks = {
				onStart: () => {
					if (!isCurrentExecution()) return;
					host.connectionState = 'connected';
					chatMessageContent = '';
					isChatStreaming = false;
				},
				onProgress: (event) => {
					if (!isCurrentExecution() || !event.nodeId) return;
					const nodeIndex = host.executionNodes.findIndex((node) => node.id === event.nodeId);
					if (nodeIndex < 0) return;
					nextTick(() => {
						if (!isCurrentExecution()) return;
						host.executionNodes[nodeIndex] = {
							...host.executionNodes[nodeIndex],
							status: 'running',
							...event.data,
						};
					});
				},
				onChatMessage: (content, isComplete, tokens, duration, nodes) => {
					if (!isCurrentExecution()) return;
					chatMessageContent += content;
					isChatStreaming = true;
					if (isComplete) {
						if (tokens !== undefined) host.totalTokens = Number(tokens || 0);
						if (duration !== undefined) host.executionTime = Number(duration || 0);
						if (nodes) host.executionNodes = nodes;
					}
					nextTick(() => {
						if (!isCurrentExecution()) return;
						host.executionResult = {
							...toRecord(host.executionResult),
							chatMessage: chatMessageContent,
							isStreaming: !isComplete,
						};
					});
				},
				onComplete: (result) => {
					if (!isCurrentExecution()) return;
					nextTick(() => {
						if (!isCurrentExecution()) return;
						host.executionNodes = result.nodes || [];
						host.executionResult = isChatStreaming && chatMessageContent ? { ...toRecord(result.result), isStreaming: false } : result.result;
						host.executionTime = Number(result.duration || 0);
						host.totalTokens = Number(result.totalTokens || 0);
						host.isRunning = false;
						safeCleanupSSE();
					});
				},
				onError: (error, nodeId) => {
					if (!isCurrentExecution()) return;
					host.runtimeErrorNodeId = nodeId || '';
					nextTick(() => {
						if (!isCurrentExecution()) return;
						const errorResult: Record<string, unknown> = { error };
						if (isChatStreaming && chatMessageContent) {
							errorResult.chatMessage = chatMessageContent;
							errorResult.isStreaming = false;
						}
						host.executionResult = errorResult;
						host.isRunning = false;
						safeCleanupSSE();
						host.connectionState = 'error';
					});
				},
			};

			const request = dependencies.executeSse(
				{
					...params,
					conversationId: host.conversationId,
				},
				callbacks
			);
			host.sseCleanupFn = request.cleanup;
			const result = await request;

			nextTick(() => {
				if (!isCurrentExecution()) return;
				host.executionResult = {
					chatMessage: result.chatMessage,
					result: result.result,
					isStreaming: false,
				};
				host.isRunning = false;
				safeCleanupSSE();
			});
			host.executionTime = getElapsedDurationMs(startTime, performance.now());
			return result;
		} catch (error) {
			if (!isCurrentExecution()) return null;
			safeCleanupSSE();
			host.connectionState = 'error';
			host.isRunning = false;
			throw error;
		} finally {
			stopTimeout();
		}
	}

	async function executeWithHTTP(context: ExecutionContext, executionRunId = host.executionRunId, dsl?: string): Promise<void> {
		const response = await dependencies.executeHttp({
			id: host.id,
			conversationId: host.conversationId,
			params: context.params,
			envs: context.envs,
			dsl,
		});
		const data = toRecord(response.data);

		await nextTick();
		if (host.executionRunId !== executionRunId) return;

		let responseData = data;
		let resultValue: unknown = response.data;
		if (Array.isArray(data.nodes) && Object.prototype.hasOwnProperty.call(data, 'result')) {
			host.executionNodes = toNodes(data.nodes);
			resultValue = data.result;
			host.executionTime = Number(data.duration || 0);
			host.totalTokens = Number(data.totalTokens || 0);
		} else if (data.data && typeof data.data === 'object') {
			responseData = toRecord(data.data);
			host.executionNodes = toNodes(responseData.nodes);
			resultValue = Object.prototype.hasOwnProperty.call(responseData, 'result') ? responseData.result : responseData;
			host.executionTime = Number(responseData.duration || 0);
			host.totalTokens = Number(responseData.totalTokens || 0);
		} else {
			host.executionNodes = toNodes(data.nodes);
			resultValue = Object.prototype.hasOwnProperty.call(data, 'result') ? data.result : response.data;
			host.executionTime = Number(data.duration || 0);
			host.totalTokens = Number(data.totalTokens || 0);
		}

		host.runtimeErrorNodeId = host.executionNodes.find((node) => node.status === 'error')?.id || '';
		const executionResult: Record<string, unknown> = { result: resultValue, isStreaming: false };
		const resultRecord = toRecord(resultValue);
		const chatMessage = resultRecord.chatMessage || resultRecord.content;
		if (typeof chatMessage === 'string') {
			executionResult.chatMessage = chatMessage;
		}
		host.executionResult = executionResult;
		host.isRunning = false;
	}

	async function runWorkflowSSE(params: ParamItem[] | null = null): Promise<ExecutionContext> {
		const emptyContext: ExecutionContext = { variables: {}, params: {}, envs: {} };
		try {
			assertCanStartExecution(host.connectionState);
		} catch (error) {
			host.$message.warning(error instanceof Error ? error.message : i18n.global.t('aiFlowMessages.theWorkflowIsRunningPleaseWait'));
			return emptyContext;
		}

		host.showExecutionPanel = true;
		host.executionRunId += 1;
		const executionRunId = host.executionRunId;
		host.executionResult = null;
		host.executionNodes = [];
		host.executionTime = 0;
		host.totalTokens = 0;
		host.runtimeErrorNodeId = '';
		let context: ExecutionContext = emptyContext;
		const dsl = host.getCanvasDsl?.();

		try {
			const executionOrder = deepClone(host.workflowExecutionOrder);
			const firstNode = requireStartNode(executionOrder);
			firstNode.inputParams = [];
			const envSnapshot = buildExecutionEnvironmentSnapshot(Array.isArray(host.env) ? host.env : []);
			context = { variables: {}, params: {}, envs: envSnapshot };
			Object.keys(envSnapshot).forEach((envKey) => firstNode.inputParams!.push({ type: envKey }));

			params?.forEach((param) => {
				const key = `${firstNode.id}.${param.key || param.type}`;
				context.params[key] = param.value;
				firstNode.inputParams!.push({ type: key });
			});

			if (host.isStream) {
				await executeWithTimeout({ id: host.id, params: context.params, envs: context.envs, dsl }, 300000, executionRunId);
			} else {
				host.connectionState = 'connecting';
				host.isRunning = true;
				try {
					await executeWithHTTP(context, executionRunId, dsl);
					host.connectionState = 'closed';
					host.isRunning = false;
				} catch (error) {
					host.connectionState = 'error';
					host.isRunning = false;
					throw error;
				}
			}
			return context;
		} catch (error) {
			if (host.executionRunId !== executionRunId) return context;
			const message = error instanceof Error ? error.message : i18n.global.t('aiFlowMessages.failedToRunTheWorkflow');
			host.executionResult = { error: message, isStreaming: false };
			host.isRunning = false;
			host.connectionState = 'error';
			host.$message.error(message);
			return context;
		}
	}

	return {
		safeCleanupSSE,
		resetConnection,
		resetConversation,
		executeWithTimeout,
		executeWithHTTP,
		runWorkflowSSE,
		runWorkflow: runWorkflowSSE,
	};
}
