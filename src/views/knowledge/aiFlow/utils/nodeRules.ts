import { nodeTypes } from '../nodes/nodeTypes';
import type { Connection, Node } from '../types/node';

/**
 * 节点新增入口：底部菜单（free）、输出端口（right）、输入端口（left）、连线中点（middle）、更换类型（replace）。
 */
export type NodeAddMode = 'free' | 'right' | 'left' | 'middle' | 'replace';

export interface AllowedNodeTypesInput {
	mode: NodeAddMode;
	node?: Pick<Node, 'id' | 'type'> | null;
	nodes: Pick<Node, 'id' | 'type'>[];
	connections: Connection[];
}

const findMeta = (type?: string) => nodeTypes.find((item) => item.type === type);

/** 未注册的历史类型不做限制，避免误伤旧 DSL。 */
export const canNodeBeSource = (type?: string): boolean => findMeta(type)?.canBeSource !== false;
export const canNodeBeTarget = (type?: string): boolean => findMeta(type)?.canBeTarget !== false;

function defaultPortCount(type: string): number {
	const meta = findMeta(type);
	if (type === 'switch') return meta?.switchParams?.cases?.length || 1;
	if (type === 'question') return meta?.questionParams?.categories?.length || 1;
	return 1;
}

/**
 * 根据入口和当前图结构返回可以新增或替换的节点类型。
 * 规则只来自注册表元数据：canBeSource、canBeTarget、开始节点唯一、换类型后已有连线仍然合法。
 */
export function getAllowedNodeTypes({ mode, node, nodes, connections }: AllowedNodeTypesInput): string[] {
	const hasStart = nodes.some((item) => item.type === 'start');
	// 内部方法层的边界：开始节点不可换类型；向右/向左新增要求当前节点本身能作为源/目标
	if (mode === 'replace' && (!node || node.type === 'start')) return [];
	if (mode === 'right' && (!node || !canNodeBeSource(node.type))) return [];
	if (mode === 'left' && (!node || !canNodeBeTarget(node.type))) return [];
	return nodeTypes
		.map((item) => item.type as string)
		.filter((type) => {
			if (type === 'start') return mode === 'free' && !hasStart;
			switch (mode) {
				case 'right':
					return canNodeBeTarget(type);
				case 'left':
					return canNodeBeSource(type);
				case 'middle':
					return canNodeBeSource(type) && canNodeBeTarget(type);
				case 'replace': {
					if (!node || type === node.type) return false;
					const outgoing = connections.filter((conn) => conn.sourceId === node.id);
					const hasIncoming = connections.some((conn) => conn.targetId === node.id);
					if (hasIncoming && !canNodeBeTarget(type)) return false;
					if (outgoing.length > 0 && !canNodeBeSource(type)) return false;
					const requiredPorts = outgoing.reduce((max, conn) => Math.max(max, (conn.portIndex || 0) + 1), 0);
					return requiredPorts <= defaultPortCount(type);
				}
				default:
					return true;
			}
		});
}
