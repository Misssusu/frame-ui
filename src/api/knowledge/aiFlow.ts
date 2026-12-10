import other from '/@/utils/other';
import request from '/@/utils/request';
import { fetchEventSource } from '@microsoft/fetch-event-source';
import { Session } from '/@/utils/storage';

export interface IOrchestrationScope {
	id?: string;
	username: string;
}

export enum EOrchestrationType {
	WORK_FLOW = 'WORK_FLOW',
	SIMPLE = 'SIMPLE',
}

export interface IOrchestrationItem {
	id?: string;
	name?: string;
	type?: EOrchestrationType;
	description?: string;
	enabled?: string;
	isPublic?: boolean;
	publicPassword?: string;
	visibleUsers?: Array<any>;
	publicAddress?: string;
	apiAddress?: string;
	apiBaseUrl?: string;

	fullScreenUrl?: string;
	fixedUrl?: string;

	questionLimit?: number;
	whiteListEnable?: boolean;
	whiteList?: string;
	showSource?: boolean;

	modelId?: string;

	createBy?: string;
	createTime?: string;
	updateTime?: string;

	modelSetting?: {
		prompt?: string;
		system?: string;
		noReferencesPrompt?: string;
	};
	dialogueNumber?: number;
	datasetIdList?: any[];
	datasetSetting?: {
		searchMode?: string;
		similarity?: number;
		topN?: number;
		maxParagraphCharNumber?: number;
		noReferencesSetting?: {
			status?: string;
			designatedAnswer?: string;
		};
	};
	problemOptimizationPrompt?: string;
	problemOptimization?: boolean;
	prologue?: string;
	sttModelEnable?: boolean;
	sttModelId?: string;
	ttsModelEnable?: boolean;
	ttsType?: string;
	ttsModelId?: string;
	ttsModelParamsSetting?: {};
	fileUploadSetting?: {
		audio?: boolean;
		image?: boolean;
		video?: boolean;
		document?: boolean;
		maxFiles?: number;
		fileLimit?: number;
	};
	disclaimerValue?: string;
}

export interface IOrchestrationAPIKey {
	id?: string;
	allowCrossDomain?: boolean;
	application?: string;
	createTime?: string;
	crossDomainList?: string;
	isActive?: boolean;
	secretKey?: string;
	updateTime?: string;
}

export function fetchList(query?: Object) {
	return request({
		url: '/knowledge/aiFlow/page',
		method: 'get',
		params: query,
	});
}

export async function listEnabledFlows() {
	const { data } = await fetchList({ current: 1, size: 200, enabled: '1' });
	return data?.records || [];
}

export function addObj(obj?: Object) {
	return request({
		url: '/knowledge/aiFlow',
		method: 'post',
		data: obj,
	});
}

export function getObj(id?: string) {
	return request({
		url: '/knowledge/aiFlow/details',
		method: 'get',
		params: { id },
	});
}

export function delObjs(ids?: Object) {
	return request({
		url: '/knowledge/aiFlow',
		method: 'delete',
		data: ids,
	});
}

export function putObj(obj?: Object) {
	return request({
		url: '/knowledge/aiFlow',
		method: 'put',
		data: obj,
	});
}

export function exportFlow(id: string, name: string) {
	return other.downBlobFile(`/knowledge/aiFlow/export/${id}`, {}, `${name}.dsl`);
}

export function copyFlow(id: string) {
	return request.post(`/knowledge/aiFlow/copy/${id}`);
}

export interface IOrchestrationAPIKey {
	id?: string;
	allowCrossDomain?: boolean;
	application?: string;
	createTime?: string;
	crossDomainList?: string;
	isActive?: boolean;
	secretKey?: string;
	updateTime?: string;
}

export interface FlowExecutionResult {
	nodes: any[];
	executed: boolean;
	result: any;
	duration: number;
	error?: string;
	totalTokens?: number;
}

export interface FlowExecutionEvent {
	type: 'start' | 'progress' | 'complete' | 'error' | 'chat_message';
	nodeId?: string;
	nodeName?: string;
	data?: any;
	progress?: number;
	error?: string;
	result?: FlowExecutionResult;
	content?: string;
	tokens?: number; // 添加 tokens 字段
	duration?: number; // 添加 duration 字段
	nodes?: Array<any>; // 添加 nodes 字段
	isStreaming?: boolean;
}

export interface FlowExecutionCallbacks {
	onStart?: () => void;
	onProgress?: (event: FlowExecutionEvent) => void;
	onComplete?: (result: FlowExecutionResult) => void;
	onError?: (error: string, nodeId?: string) => void;
	onChatMessage?: (content: string, isComplete: boolean, tokens?: number, duration?: number, nodes?: Array<any>) => void;
}

export interface ExecuteFlowPayload {
	id: string;
	conversationId?: string;
	accessKey?: string;
	params: any;
	envs: any;
	/** 设计器试运行携带的当前画布 DSL，后端不写库；仅编辑权限用户可用 */
	dsl?: string;
}

export interface StreamExecuteFlowPayload extends ExecuteFlowPayload {
	conversationId?: string;
}

type AiFlowStreamEventType = 'CONTENT' | 'THINKING' | 'NODE_DONE' | 'FLOW_DONE' | 'ERROR' | 'HEARTBEAT';

interface AiFlowStreamEvent {
	type?: AiFlowStreamEventType | string;
	data?: any;
	flowId?: string;
	nodeId?: string;
	nodeType?: string;
	content?: string;
	thinking?: boolean;
	nodes?: Array<any>;
	result?: any;
	tokens?: any;
	duration?: number;
	error?: string;
	timestamp?: number;
}

function toNumber(value: any, fallback = 0) {
	const numberValue = Number(value);
	return Number.isFinite(numberValue) ? numberValue : fallback;
}

function normalizeFlowStreamEvent(parsed: AiFlowStreamEvent): FlowExecutionEvent | null {
	if (!parsed) {
		return null;
	}

	if (parsed.data && parsed.data.content !== undefined) {
		return {
			type: 'chat_message',
			content: parsed.data.content,
			tokens: parsed.data.tokens,
			duration: parsed.data.duration,
			nodes: parsed.data.nodes,
			isStreaming: !parsed.data.isEnd,
		};
	}

	const eventType = String(parsed.type || '').toUpperCase();
	switch (eventType) {
		case 'CONTENT':
		case 'THINKING':
			return {
				type: 'chat_message',
				content: parsed.content || '',
				tokens: parsed.tokens,
				duration: parsed.duration,
				nodes: parsed.nodes,
				isStreaming: true,
			};
		case 'NODE_DONE':
			return {
				type: 'progress',
				nodeId: parsed.nodeId,
				data: parsed,
				tokens: parsed.tokens,
				duration: parsed.duration,
				nodes: parsed.nodes,
			};
		case 'FLOW_DONE':
			return {
				type: 'complete',
				result: {
					nodes: parsed.nodes || [],
					executed: true,
					result: parsed.result || {},
					duration: toNumber(parsed.duration),
					totalTokens: toNumber(parsed.tokens),
				},
				tokens: parsed.tokens,
				duration: parsed.duration,
				nodes: parsed.nodes,
			};
		case 'ERROR':
			return {
				type: 'error',
				error: parsed.error || parsed.content || '流程执行失败',
				nodeId: parsed.nodeId,
			};
		case 'HEARTBEAT':
			return {
				type: 'progress',
				data: parsed,
			};
		default:
			return parsed as FlowExecutionEvent;
	}
}

export function executeFlowBlocking(data: ExecuteFlowPayload) {
	return request.post(`/knowledge/aiFlow/execute`, data, {
		timeout: 300000 // 设置超时时间为300秒 (300000毫秒)
	});
}

export function executeFlow(data: ExecuteFlowPayload) {
	return executeFlowBlocking(data);
}

/**
 * 专为聊天格式设计的SSE工作流执行函数
 * 处理 {"data":{"content":"..."}} 格式的流式响应
 * @param data 执行参数
 * @param callbacks 回调函数
 * @returns {Promise<{chatMessage: string, result: any}> & {cleanup: () => void}} 包含cleanup函数的Promise
 */
export function executeFlowSSEWithChat(
	data: StreamExecuteFlowPayload,
	callbacks?: FlowExecutionCallbacks
): Promise<{chatMessage: string, result: any}> & {cleanup: () => void} {
	const token = Session.getToken();
	const tenant = Session.getTenant();
	
	let controller: AbortController | null = new AbortController();
	let isManuallyAborted = false; // 添加手动取消标记
	
	const cleanup = () => {
		if (controller && !isManuallyAborted) {
			isManuallyAborted = true; // 标记为手动取消
			controller.abort();
			controller = null;
		}
	};
	
	const promise = new Promise<{chatMessage: string, result: any}>((resolve, reject) => {
		let chatMessageContent = '';
		let hasReceivedData = false;
		let isCompleted = false;

		const fetchOptions = {
			method: 'POST',
			headers: {
				'Content-Type': 'application/json',
				Authorization: `Bearer ${token}`,
				'TENANT-ID': tenant,
			},
			body: JSON.stringify(data),
			signal: controller?.signal,
			async onopen(response: Response) {
				if (response.ok && response.headers.get('content-type')?.includes('text/event-stream')) {
					callbacks?.onStart?.();
					return;
				}
				throw new Error(`Failed to connect: ${response.status} ${response.statusText}`);
			},
			onmessage(event: { data: string }) {
				try {
					const parsed = normalizeFlowStreamEvent(JSON.parse(event.data));
					if (!parsed) {
						return;
					}

					if (parsed.type === 'chat_message') {
						hasReceivedData = true;
						
						// 检查是否收到完成标记
						if (parsed.content === '[DONE]') {
							isCompleted = true;
							const result = {
								chatMessage: chatMessageContent,
								result: {
									nodes: parsed.nodes || [],
									executed: true,
									result: {},
									duration: parsed.duration || 0,
									totalTokens: toNumber(parsed.tokens)
								}
							};
							callbacks?.onChatMessage?.('', true, parsed.tokens, parsed.duration, parsed.nodes); // 标记聊天消息完成，传递 tokens、duration 和 nodes
							callbacks?.onComplete?.(result.result);
							cleanup();
							resolve(result);
							return;
						}

						chatMessageContent += parsed.content || '';
						callbacks?.onChatMessage?.(parsed.content || '', false, parsed.tokens, parsed.duration, parsed.nodes);
						return;
					}
					
					// 处理其他类型的事件
					if (parsed.type) {
						switch (parsed.type) {
							case 'start':
								callbacks?.onStart?.();
								break;
							case 'progress':
								callbacks?.onProgress?.(parsed);
								break;
							case 'complete':
								isCompleted = true;
								const result = {
									chatMessage: chatMessageContent,
									result: parsed.result || {}
								};
								callbacks?.onChatMessage?.('', true, parsed.tokens, parsed.duration, parsed.nodes); // 标记聊天消息完成
								callbacks?.onComplete?.(parsed.result);
								resolve(result);
								break;
							case 'error':
								isCompleted = true;
								const errorMsg = parsed.error || 'Unknown error occurred';
								callbacks?.onError?.(errorMsg, parsed.nodeId);
								reject(new Error(errorMsg));
								break;
						}
					}
				} catch (e) {
					// 忽略无法解析的数据
				}
			},
			onclose() {
				// 连接关闭时，如果有数据但没有收到完成事件，自动完成
				if (hasReceivedData && !isCompleted) {
					const result = {
						chatMessage: chatMessageContent,
						result: {}
					};
					callbacks?.onChatMessage?.('', true);
					resolve(result);
				}
				cleanup();
			},
			onerror(error: Error) {
				cleanup();
				const errorMsg = error.message || 'Connection error';
				callbacks?.onError?.(errorMsg);
				// 如果不是手动取消，则报告错误；否则阻止自动重试
				if (!isManuallyAborted) {
					reject(new Error(errorMsg));
				}
				// 抛出错误以停止自动重试
				throw error;
			},
		};

		// 启动SSE连接，添加重试控制
		fetchEventSource(`${request.defaults.baseURL}${other.adaptationUrl('/knowledge/aiFlow/execute/stream')}`, {
			...fetchOptions,
			// 禁用自动重试以避免重复发起请求
			openWhenHidden: true, // 页面隐藏时保持连接，避免切换tab时重连
		})
			.catch((error) => {
				cleanup();
				if (error.name === 'AbortError') {
					// 如果是手动取消，不报告错误
					if (!isManuallyAborted) {
						reject(new Error('Request was cancelled'));
					}
				} else {
					reject(error);
				}
			});
	});
	
	// 返回带有cleanup方法的Promise
	return Object.assign(promise, { cleanup });
}
