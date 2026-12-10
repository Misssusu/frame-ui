import { i18n } from '/@/i18n';
import type { Node, Connection } from '../types/node';
import { getUpstreamNodes } from './workflowGraph';
import { expandNodeOutputParams } from './variableAggregator';

/**
 * 判断是否为空
 * @param val - 待验证的值
 * @returns 是否为空
 */
export function validatenull(val: any): boolean {
	if (typeof val === 'boolean') {
		return false;
	}
	if (typeof val === 'number') {
		return false;
	}
	if (val instanceof Array) {
		if (val.length === 0) return true;
	} else if (val instanceof Object) {
		if (JSON.stringify(val) === '{}') return true;
	} else {
		if (val === 'null' || val == null || val === 'undefined' || val === undefined || val === '') return true;
		return false;
	}
	return false;
}

/**
 * 判断输入是否为有效的 JSON 或者 JSON 字符串
 * @param val - 待判断的值
 * @returns 如果是对象或可解析的 JSON 字符串，返回 true；否则返回 false
 */
export function validatejson(val: any): boolean {
	// 直接判断是否为对象（排除 null 和数组）
	if (val !== null && typeof val === 'object') {
		return true;
	}

	// 尝试解析字符串为 JSON
	if (typeof val === 'string') {
		try {
			const obj = JSON.parse(val);
			// 解析后还需判断是否为对象或数组
			return obj !== null && typeof obj === 'object';
		} catch (e) {
			return false;
		}
	}

	// 非对象、非数组、非字符串，或者字符串不是 JSON
	return false;
}

const REF_PATTERN = /\$\{\s*(\w+)((?:\.\w+|\[\d+\])*)\s*\}/g;
const STREAM_CANDIDATE_TYPES = new Set(['llm', 'rag', 'dify', 'coze', 'subFlow']);
const STREAMABLE_FIELDS = new Set(['content', 'result']);

type TemplateValidationError = { field: string; message: string };
type FieldSpec = { path: string; label: string; semantic: boolean } | { messages: string; label: string; semantic: boolean };

export interface TemplateRef {
	variableName: string;
	propertyPath?: string;
	nodeId?: string;
	field?: string;
}

export interface InterpolationToken {
	expr: string;
	error?: string;
}

export const FREEMARKER_FIELDS: Record<string, FieldSpec[]> = {
	llm: [
		{
			messages: 'llmParams.messages',
			get label() {
				return i18n.global.t('aiFlowMessages.chatMessages');
			},
			semantic: true,
		},
	],
	structured: [
		{
			messages: 'structuredParams.messages',
			get label() {
				return i18n.global.t('aiFlowMessages.chatMessages');
			},
			semantic: true,
		},
	],
	rag: [
		{
			path: 'ragParams.prompt',
			get label() {
				return i18n.global.t('aiFlowMessages.prompt');
			},
			semantic: true,
		},
	],
	report: [
		{
			path: 'reportParams.prompt',
			get label() {
				return i18n.global.t('aiFlowMessages.prompt');
			},
			semantic: true,
		},
	],
	mcp: [
		{
			path: 'mcpParams.prompt',
			get label() {
				return i18n.global.t('aiFlowMessages.prompt');
			},
			semantic: true,
		},
	],
	aiData: [
		{
			path: 'aiDataParams.prompt',
			get label() {
				return i18n.global.t('aiFlowMessages.questionTemplate');
			},
			semantic: true,
		},
	],
	skills: [
		{
			path: 'skillsParams.prompt',
			get label() {
				return i18n.global.t('aiFlowMessages.prompt');
			},
			semantic: true,
		},
	],
	imageGen: [
		{
			path: 'imageGenParams.prompt',
			get label() {
				return i18n.global.t('aiFlowMessages.positivePromptDescription');
			},
			semantic: true,
		},
		{
			path: 'imageGenParams.negativePrompt',
			get label() {
				return i18n.global.t('aiFlowMessages.negativePromptDescription');
			},
			semantic: true,
		},
	],
	text: [
		{
			path: 'textParams.content',
			get label() {
				return i18n.global.t('aiFlowMessages.textContent');
			},
			semantic: true,
		},
	],
	notice: [
		{
			path: 'noticeParams.templateCode',
			get label() {
				return i18n.global.t('aiFlowMessages.notificationTemplate');
			},
			semantic: true,
		},
	],
	http: [
		{
			path: 'httpParams.url',
			get label() {
				return i18n.global.t('aiFlowMessages.requestUrl');
			},
			semantic: true,
		},
		{ path: 'httpParams.jsonBody', label: 'JSON Body', semantic: false },
	],
	end: [
		{
			path: 'endParams.template',
			get label() {
				return i18n.global.t('aiFlowMessages.outputTemplate');
			},
			semantic: true,
		},
	],
	code: [
		{
			path: 'codeParams.code',
			get label() {
				return i18n.global.t('aiFlowMessages.executionCode');
			},
			semantic: false,
		},
	],
	switch: [
		{
			path: 'switchParams.code',
			get label() {
				return i18n.global.t('aiFlowMessages.branchConditionCode');
			},
			semantic: false,
		},
	],
	db: [{ path: 'dbParams.sql', label: 'SQL', semantic: false }],
};

export function parseTemplateRefs(template: string): TemplateRef[] {
	const refs: TemplateRef[] = [];
	if (!template) return refs;
	let match: RegExpExecArray | null;
	REF_PATTERN.lastIndex = 0;
	while ((match = REF_PATTERN.exec(template))) {
		refs.push({ variableName: match[1], propertyPath: match[2] ? match[2].replace(/^\./, '') : undefined });
	}
	return refs;
}

export function scanInterpolations(text: string): InterpolationToken[] {
	const tokens: InterpolationToken[] = [];
	if (!text) return tokens;

	let index = 0;
	while (index < text.length) {
		const start = text.indexOf('${', index);
		if (start < 0) break;

		let cursor = start + 2;
		let depth = 1;
		let quote: string | null = null;
		let escaped = false;

		while (cursor < text.length && depth > 0) {
			const char = text[cursor];

			if (quote) {
				if (escaped) {
					escaped = false;
				} else if (char === '\\') {
					escaped = true;
				} else if (char === quote) {
					quote = null;
				}
				cursor += 1;
				continue;
			}

			if (char === '"' || char === "'") {
				quote = char;
			} else if (char === '{') {
				depth += 1;
			} else if (char === '}') {
				depth -= 1;
			}
			cursor += 1;
		}

		if (depth > 0) {
			tokens.push({ expr: '', error: i18n.global.t('aiFlowMessages.unclosedVariableExpression') });
			break;
		}

		const expr = text.slice(start + 2, cursor - 1).trim();
		tokens.push(expr ? { expr } : { expr, error: i18n.global.t('aiFlowMessages.emptyVariableExpression') });
		index = cursor;
	}

	return tokens;
}

export interface TemplateValidationContext {
	connections?: Connection[];
	env?: { name: string }[];
	loopNode?: Node;
}

/** Use the same scope and output fields as the input source picker. */
export function getInputSourceError(node: Node, name: string, allNodes: Node[], context: TemplateValidationContext = {}): string | undefined {
	const value = node.inputParams?.find((param) => param.name === name)?.type;
	const source = typeof value === 'string' ? value : '';
	const separator = source.indexOf('.');
	if (separator <= 0 || separator === source.length - 1) return i18n.global.t('aiFlowMessages.inputSourceRequired', [name]);
	const nodeId = source.slice(0, separator);
	const field = source.slice(separator + 1);
	let available: boolean;
	if (nodeId === 'global') {
		available = context.env === undefined || context.env.some((item) => item.name === field);
	} else if (nodeId === 'loop') {
		available = !!context.loopNode && ['index', 'total', context.loopNode.loopParams?.iterationVarName || 'index'].includes(field);
	} else {
		const sourceNode = allNodes.find((item) => item.id === nodeId);
		const upstream =
			context.connections === undefined ||
			getUpstreamNodes(allNodes, context.connections, context.loopNode?.id || node.id).some((item) => item.id === nodeId);
		available = !!sourceNode && upstream && expandNodeOutputParams(sourceNode).some((param) => param.name === field);
	}
	if (!available) return i18n.global.t('aiFlowMessages.inputSourceUnavailable', [name, source]);
}

function resolveTemplateRef(node: any, ref: TemplateRef): TemplateRef {
	const outputParam = (node?.inputParams || []).find((param: any) => param?.name === ref.variableName);
	const source = outputParam?.type;
	if (typeof source !== 'string' || !source.includes('.')) {
		return ref;
	}
	const dotIndex = source.indexOf('.');
	return {
		...ref,
		nodeId: source.slice(0, dotIndex),
		field: source.slice(dotIndex + 1),
	};
}

function getByPath(source: any, path: string): any {
	return path.split('.').reduce((value, key) => value?.[key], source);
}

function validateTemplateText(
	text: string,
	field: string,
	label: string,
	semantic: boolean,
	node: any,
	allNodes: any[],
	context: TemplateValidationContext = {}
): TemplateValidationError[] {
	const errors: TemplateValidationError[] = [];

	for (const token of scanInterpolations(text)) {
		if (token.error) {
			errors.push({ field, message: `${label}：${token.error}` });
			continue;
		}
		if (!semantic) continue;

		const variableName = token.expr.match(/^\s*([\p{L}_][\p{L}\p{N}_]*)/u)?.[1];
		if (!variableName) continue;

		if (!(node?.inputParams || []).some((param: any) => param?.name === variableName)) {
			errors.push({ field, message: i18n.global.t('aiFlowMessages.valueTemplateVariableValueDoesNotExist', [label, variableName]) });
			continue;
		}

		const sourceError = getInputSourceError(node, variableName, allNodes, context);
		if (sourceError) errors.push({ field, message: `${label}：${sourceError}` });
	}

	return errors;
}

export function validateNodeTemplates(node: any, allNodes: any[], context: TemplateValidationContext = {}): TemplateValidationError[] {
	const errors: TemplateValidationError[] = [];
	const fields = FREEMARKER_FIELDS[node?.type] || [];

	for (const spec of fields) {
		if ('messages' in spec) {
			const messages = getByPath(node, spec.messages);
			if (!Array.isArray(messages)) continue;
			messages.forEach((message, index) => {
				if (typeof message?.content !== 'string' || !message.content.trim()) return;
				errors.push(
					...validateTemplateText(
						message.content,
						`${spec.messages}[${index}].content`,
						`${spec.label}${index + 1}`,
						spec.semantic,
						node,
						allNodes || [],
						context
					)
				);
			});
			continue;
		}

		const value = getByPath(node, spec.path);
		if (typeof value !== 'string' || !value.trim()) continue;
		errors.push(...validateTemplateText(value, spec.path, spec.label, spec.semantic, node, allNodes || [], context));
	}

	if (['dify', 'coze'].includes(node.type)) {
		const params = node[`${node.type}Params`] || {};
		const values = [
			{ value: params.userId, path: `${node.type}Params.userId` },
			...(params.inputs || []).map((input: any, index: number) => ({ value: input.value, path: `${node.type}Params.inputs[${index}].value` })),
			...(params.fileMappings || []).map((input: any, index: number) => ({
				value: input.value,
				path: `${node.type}Params.fileMappings[${index}].value`,
			})),
		];
		for (const item of values)
			if (typeof item.value === 'string') errors.push(...validateTemplateText(item.value, item.path, item.path, true, node, allNodes, context));
	}

	return errors;
}

export function validateEndTemplate(node: any, allNodes: any[], context: TemplateValidationContext = {}): TemplateValidationError[] {
	const errors: TemplateValidationError[] = [];
	const template = node?.endParams?.template;
	if (typeof template !== 'string' || !template.trim()) {
		errors.push({
			field: 'template',
			get message() {
				return i18n.global.t('aiFlowMessages.enterTheOutputTemplate');
			},
		});
		return errors;
	}
	const inputParams = node?.inputParams || [];
	if (inputParams.some((param: any) => param?.name === 'content')) {
		errors.push({
			field: 'content',
			get message() {
				return i18n.global.t('aiFlowMessages.theOutputVariableNameContentIsReservedUseAnotherName');
			},
		});
	}
	errors.push(...validateNodeTemplates(node, allNodes, context));
	return errors;
}

export function resolveEndTemplateRef(node: any, ref: TemplateRef): TemplateRef {
	return resolveTemplateRef(node, ref);
}

export function isStreamingRef(ref: TemplateRef, node: any, allNodes: any[]): boolean {
	// ${变量.属性} 按完成值属性读取，不参与流式直出
	if (ref.propertyPath) return false;
	const resolved = resolveTemplateRef(node, ref);
	if (!resolved.nodeId || !resolved.field) return false;
	const target = allNodes.find((node) => node.id === resolved.nodeId);
	if (!target) return false;
	if (!STREAM_CANDIDATE_TYPES.has(target.type)) return false;
	if (target.type === 'rag' && target.ragParams?.onlyRecall === '1') return false;
	if (!STREAMABLE_FIELDS.has(resolved.field)) return false;
	const midReferenced = allNodes
		.filter((node) => node.type !== 'end')
		.flatMap((node) => node.inputParams || [])
		.some((param: any) => typeof param?.type === 'string' && param.type.startsWith(`${resolved.nodeId}.`));
	return !midReferenced;
}
