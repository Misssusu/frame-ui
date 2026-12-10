import type { Node, ParamItem } from '../types/node';
import { FREEMARKER_FIELDS, scanInterpolations } from './validate';

const SIMPLE_REFERENCE = /^[\p{L}_][\p{L}\p{N}_]*(?:\.[\p{L}_][\p{L}\p{N}_]*)*$/u;

function atPath(value: unknown, path: string): unknown {
	return path
		.split('.')
		.reduce<unknown>((current, key) => (current && typeof current === 'object' ? (current as Record<string, unknown>)[key] : undefined), value);
}

/** Discover template inputs only; never infer code parameters or change bindings. */
export function getTemplateInputState(node: Node) {
	const fields = ['code', 'switch'].includes(node.type) ? [] : FREEMARKER_FIELDS[node.type] || [];
	const texts: unknown[] = [];
	for (const field of fields) {
		if ('path' in field) texts.push(atPath(node, field.path));
		else {
			const messages = atPath(node, field.messages);
			if (Array.isArray(messages)) texts.push(...messages.map((message) => atPath(message, 'content')));
		}
	}
	const platform = ['dify', 'coze'].includes(node.type);
	if (platform) {
		texts.push(atPath(node, `${node.type}Params.userId`));
		const inputs = atPath(node, `${node.type}Params.inputs`);
		if (Array.isArray(inputs)) texts.push(...inputs.map((input) => atPath(input, 'value')));
	}
	const names = new Set<string>();
	let uncertain = false;
	for (const text of texts) {
		if (typeof text !== 'string') continue;
		// Directives introduce local variables. Leave those templates to explicit configuration.
		if (/<\/?[#@]/.test(text)) {
			uncertain = true;
			continue;
		}
		for (const token of scanInterpolations(text)) {
			if (!token.error && SIMPLE_REFERENCE.test(token.expr)) names.add(token.expr.split('.')[0]);
			else uncertain = true;
		}
	}
	const retained = new Set<string>();
	if (node.type === 'aiData') retained.add('question');
	if (node.type === 'imageGen') {
		retained.add('prompt');
		retained.add('image');
	}
	const media = atPath(node, `${node.type}Params.modelConfig.mediaInput`);
	if (typeof media === 'string') retained.add(media);
	if (node.type === 'http') {
		for (const key of ['paramsParams', 'headerParams', 'bodyParams']) {
			const rows = atPath(node, `httpParams.${key}`);
			if (Array.isArray(rows))
				for (const row of rows) {
					const name = atPath(row, 'type');
					if (typeof name === 'string') retained.add(name);
				}
		}
	}
	const files = atPath(node, 'difyParams.fileMappings');
	if (Array.isArray(files))
		for (const file of files) {
			const value = atPath(file, 'value');
			if (typeof value === 'string')
				for (const token of scanInterpolations(value)) {
					if (SIMPLE_REFERENCE.test(token.expr)) retained.add(token.expr.split('.')[0]);
				}
		}
	const supported = fields.length > 0 || platform;
	return {
		supported,
		names: [...names],
		unusedNames:
			supported && !uncertain
				? (node.inputParams || []).flatMap((param) => (param.name && !names.has(param.name) && !retained.has(param.name) ? [param.name] : []))
				: [],
	};
}

export function appendTemplateInputs(node: Node): ParamItem[] {
	const inputs = node.inputParams || [];
	const missing = getTemplateInputState(node).names.filter((name) => !inputs.some((input) => input.name === name));
	return missing.length ? [...inputs, ...missing.map((name) => ({ name, type: '' }))] : inputs;
}

const TEMPLATE_INPUT_NAME = /^[\p{L}_][\p{L}\p{N}_]*$/u;

/**
 * "插入变量"写回原有映射协议：复用已映射到同一来源的输入参数，否则按输出名新建（重名加 _2、_3 后缀）。
 * @param inputs 节点当前输入参数
 * @param source 上游来源，格式与变量下拉一致：`${nodeId}.${outputName}`
 * @param outputName 上游输出名，用作新参数名的基础
 */
export function bindTemplateSource(inputs: ParamItem[], source: string, outputName: string): { name: string; inputParams: ParamItem[] } {
	const existing = inputs.find((input) => input.type === source && input.name && TEMPLATE_INPUT_NAME.test(input.name));
	if (existing?.name) return { name: existing.name, inputParams: inputs };

	let base = outputName.replace(/[^\p{L}\p{N}_]/gu, '_');
	if (!TEMPLATE_INPUT_NAME.test(base)) base = `v_${base}`;
	// 同名参数尚未选择来源时直接补上来源，避免生成多余的 _2
	const unbound = inputs.findIndex((input) => input.name === base && !input.type);
	if (unbound >= 0) return { name: base, inputParams: inputs.map((input, index) => (index === unbound ? { ...input, type: source } : input)) };
	let name = base;
	for (let suffix = 2; inputs.some((input) => input.name === name); suffix++) name = `${base}_${suffix}`;
	return { name, inputParams: [...inputs, { name, type: source }] };
}
