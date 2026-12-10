import { i18n } from '/@/i18n';
export interface ChatStartParam {
	name?: string;
	type?: string;
	// 动态表单同时承载原生输入框和上传组件的不同 v-model 类型。
	value?: any;
	required?: boolean;
	inputType?: string;
	options?: Array<{ label?: string; value: string | number }>;
	[key: string]: unknown;
}

export interface ChatExecutionNode {
	[key: string]: unknown;
}

export interface ChatCompletionMessage {
	role: 'assistant';
	nodes: ChatExecutionNode[];
	result: unknown;
	time: string;
}

export interface ChatCompletionGate {
	start: () => void;
	consume: (finalResult: unknown, executionNodes: readonly ChatExecutionNode[] | null | undefined) => ChatCompletionMessage | null;
}

function cloneValue<T>(value: T): T {
	if (Array.isArray(value)) {
		return value.map((item) => cloneValue(item)) as T;
	}

	if (value instanceof Date) {
		return new Date(value.getTime()) as T;
	}

	if (value && typeof value === 'object') {
		const prototype = Object.getPrototypeOf(value);
		if (prototype !== Object.prototype && prototype !== null) return value;
		return Object.fromEntries(Object.entries(value).map(([key, item]) => [key, cloneValue(item)])) as T;
	}

	return value;
}

export function cloneChatParams(params: readonly ChatStartParam[] | null | undefined): ChatStartParam[] {
	return cloneValue(Array.isArray(params) ? params : []);
}

export function buildChatRunPayload(params: readonly ChatStartParam[] | null | undefined, message: string): ChatStartParam[] {
	const payload = cloneChatParams(params);
	const messageParam = payload.find((param) => param.type === 'message');

	if (messageParam) {
		messageParam.value = message;
	} else {
		payload.push({
			name: i18n.global.t('aiFlowMessages.userMessage'),
			type: 'message',
			value: message,
			required: true,
			inputType: 'input',
			options: [],
		});
	}

	return payload;
}

export function isEmptyChatParamValue(value: unknown): boolean {
	if (value === null || value === undefined) return true;
	if (typeof value === 'string') return value.trim().length === 0;
	if (Array.isArray(value)) return value.length === 0;
	return false;
}

export function hasMissingRequiredChatParam(params: readonly ChatStartParam[] | null | undefined): boolean {
	return (params ?? []).some((param) => Boolean(param.required) && isEmptyChatParamValue(param.value));
}

export function createChatCompletionMessage(
	finalResult: unknown,
	executionNodes: readonly ChatExecutionNode[] | null | undefined
): ChatCompletionMessage | null {
	if (!finalResult || typeof finalResult !== 'object') return null;

	const resultRecord = finalResult as Record<string, unknown>;
	if (resultRecord.isStreaming === true) return null;

	const result = Object.prototype.hasOwnProperty.call(resultRecord, 'result') ? resultRecord.result : resultRecord.chatMessage ?? finalResult;

	return {
		role: 'assistant',
		nodes: cloneValue(Array.isArray(executionNodes) ? executionNodes : []),
		result,
		time: new Date().toISOString(),
	};
}

export function createChatCompletionGate(): ChatCompletionGate {
	let awaitingCompletion = false;

	return {
		start() {
			awaitingCompletion = true;
		},
		consume(finalResult, executionNodes) {
			if (!awaitingCompletion) return null;

			const completionMessage = createChatCompletionMessage(finalResult, executionNodes);
			if (completionMessage) awaitingCompletion = false;
			return completionMessage;
		},
	};
}
