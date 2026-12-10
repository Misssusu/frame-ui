import type { Node, ParamItem } from '../types/node';

/**
 * API 面板参数构造工具
 *
 * 背景：
 * - 运行时（Run/执行）里，开始节点参数会被组织成 `params` 传给后端执行接口。
 * - API 信息面板需要展示同样的请求体/curl，但旧版本只能依赖外部传入的 `startParams`，经常为空。
 *
 * 目标：
 * - 优先使用显式传入的 `startParams`（如果调用方提供）。
 * - 否则从流程图 `nodes` 中自动找到 `start` 节点，基于其参数配置生成 `params` 对象。
 * - 最终输出的 `params` key 只保留变量名（例如 `query1111`），不携带 `nodeId` 前缀。
 *   但 `global.*` / `loop.*` 这类保留命名空间。
 */

// 一些节点配置里 `type` 可能是数据类型（String/Number...），不是变量 key
const KNOWN_DATA_TYPES = new Set(['String', 'Number', 'Boolean', 'Object', 'Array']);

function normalizeKey(value: unknown): string {
	if (value == null) return '';
	return String(value).trim();
}

function getParamKey(param: ParamItem | null | undefined): string {
	/**
	 * 从一个 ParamItem-ish 对象中提取“参数 key”
	 *
	 * 兼容多种数据结构来源：
	 * - { key: 'query' }              // 执行面板/运行时常用
	 * - { type: 'query' }             // 一些配置可能直接用 type 存 key
	 * - { type: 'nodeId.query' }      // 已经带作用域的 key（通常来自连线引用）
	 * - { name: 'query', type: 'String' } // StartPanel outputParams 结构：type 是数据类型，name 才是变量名
	 */
	if (!param || typeof param !== 'object') return '';

	if (param.key != null) return normalizeKey(param.key);

	const type = normalizeKey(param.type);
	const name = normalizeKey(param.name);

	if (type && type.includes('.')) return type;
	if (type && KNOWN_DATA_TYPES.has(type) && name) return name;

	return type || name;
}

function findStartNode(nodes: Node[] | null | undefined): Node | null {
	// 在 nodes 中定位开始节点（type === 'start'）
	if (!Array.isArray(nodes)) return null;
	return nodes.find((n) => n && typeof n === 'object' && n.type === 'start') || null;
}

function normalizeApiParamKey(baseKey: string, startNodeId: string): string {
	/**
	 * 将内部 key 规范化为 API 侧展示/调用的 key
	 *
	 * 规则：
	 * 1) `global.xxx` / `loop.xxx`：保留完整命名空间（避免丢语义）
	 * 2) `startNodeId.xxx`：去掉 startNodeId 前缀，只保留 `xxx`
	 * 3) 其他带 `.` 的：取最后一段（例如 `any.prefix.query` -> `query`）
	 * 4) 否则：原样返回
	 */
	if (!baseKey) return '';

	if (baseKey.startsWith('global.') || baseKey.startsWith('loop.')) {
		return baseKey;
	}

	if (startNodeId && baseKey.startsWith(`${startNodeId}.`)) {
		return baseKey.slice(startNodeId.length + 1);
	}

	if (baseKey.includes('.')) {
		return baseKey.split('.').pop() || '';
	}

	return baseKey;
}

export function buildApiParamsObject(nodes: Node[] | null | undefined, startParams: ParamItem[] = []): Record<string, unknown> {
	/**
	 * 构造 API 请求体中的 `params` 对象（用于 ApiPanel 展示/复制）
	 *
	 * 优先级：
	 * - 有传入 startParams 且非空：使用 startParams
	 * - 否则：使用 start 节点的 inputParams（更贴近“需要用户输入的变量”）
	 * - 再否则：回退到 start 节点的 outputParams（某些实现可能把变量配置放在 outputParams）
	 *
	 * 输出：
	 * - 普通参数值为 ''；`inputType === 'image'` 时为 `MediaRef` 占位数组，供调用方填写附件
	 */
	const startNode = findStartNode(nodes);
	const startNodeId = startNode?.id != null ? normalizeKey(startNode.id) : '';
	const inputParams = startNode?.inputParams;
	const outputParams = startNode?.outputParams;

	const effectiveParams =
		Array.isArray(startParams) && startParams.length
			? startParams
			: Array.isArray(inputParams) && inputParams.length
			? inputParams
			: Array.isArray(outputParams)
			? outputParams
			: [];

	const params: Record<string, unknown> = {};
	effectiveParams.forEach((param) => {
		const baseKey = getParamKey(param);
		if (!baseKey) return;

		const apiKey = normalizeApiParamKey(baseKey, startNodeId);
		if (!apiKey) return;
		params[apiKey] = param.inputType === 'image' ? [{ fileName: '', originalName: '', contentType: '', size: 0 }] : '';
	});

	return params;
}
