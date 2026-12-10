import type { Connection, Node } from '../types/node';

/**
 * 按连接声明顺序、由近及远收集指定节点的全部上游节点。
 */
export function getUpstreamNodes(nodes: readonly Node[], connections: readonly Connection[], nodeId: string): Node[] {
	const nodeById = new Map<string, Node>();
	const incomingSourceIds = new Map<string, string[]>();

	nodes.forEach((node) => {
		if (!nodeById.has(node.id)) {
			nodeById.set(node.id, node);
		}
	});

	connections.forEach((connection) => {
		const sourceIds = incomingSourceIds.get(connection.targetId) || [];
		sourceIds.push(connection.sourceId);
		incomingSourceIds.set(connection.targetId, sourceIds);
	});

	const upstreamNodes: Node[] = [];
	const visited = new Set<string>([nodeId]);
	const queue = [...(incomingSourceIds.get(nodeId) || [])];

	for (let index = 0; index < queue.length; index += 1) {
		const upstreamNodeId = queue[index];
		if (visited.has(upstreamNodeId)) continue;

		visited.add(upstreamNodeId);
		const upstreamNode = nodeById.get(upstreamNodeId);
		if (upstreamNode) {
			upstreamNodes.push(upstreamNode);
		}
		if (upstreamNode?.type === 'variableAggregator' && upstreamNode.variableAggregatorParams?.sourceNodeId) {
			// 聚合节点封闭分支内部变量；下游仅继续看到来源节点及其公共上游。
			queue.push(upstreamNode.variableAggregatorParams.sourceNodeId);
		} else {
			queue.push(...(incomingSourceIds.get(upstreamNodeId) || []));
		}
	}

	return upstreamNodes;
}
