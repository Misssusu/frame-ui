import { i18n } from '/@/i18n';
import type { Connection, Node, ParamItem, VariableAggregatorMapping, VariableAggregatorSource } from '../types/node';

const FIELD_NAME_PATTERN = /^[A-Za-z_][A-Za-z0-9_]*$/;
const BRANCH_TYPES = new Set(['switch', 'question']);

export interface AggregatorBranchOption {
	index: number;
	label: string;
}

export interface AggregatorVariableOption {
	value: string;
	label: string;
	type: string;
	nodeId: string;
	nodeName: string;
}

export interface AggregatorBranchVariables extends AggregatorBranchOption {
	variables: AggregatorVariableOption[];
}

export interface AggregatorValidationError {
	field: string;
	message: string;
}

export interface BranchConvergenceError {
	nodeId: string;
	message: string;
}

export function getAggregatorSourceNodes(nodes: readonly Node[], aggregatorId: string): Node[] {
	return nodes.filter((node) => node.id !== aggregatorId && BRANCH_TYPES.has(node.type));
}

export function getSourceBranchOptions(sourceNode?: Node): AggregatorBranchOption[] {
	if (sourceNode?.type === 'switch') {
		return (sourceNode.switchParams?.cases || []).map((item, index) => ({
			index,
			label: item.name || i18n.global.t('aiFlowMessages.branchValueMessage', [index + 1]),
		}));
	}
	if (sourceNode?.type === 'question') {
		return (sourceNode.questionParams?.categories || []).map((item, index) => ({
			index,
			label: item.name || i18n.global.t('aiFlowMessages.categoryValue', [index + 1]),
		}));
	}
	return [];
}

/** 读取字段的来源列表，兼容旧版单来源格式。 */
export function getMappingSources(mapping: VariableAggregatorMapping): VariableAggregatorSource[] {
	if (mapping.sources?.length) return mapping.sources;
	if (mapping.branchIndex == null && !mapping.source) return [];
	return [{ branchIndex: mapping.branchIndex, source: mapping.source }];
}

/** 统一为新版格式，丢弃旧版单来源字段。 */
export function normalizeMappings(mappings: readonly VariableAggregatorMapping[]): VariableAggregatorMapping[] {
	return mappings.map((mapping) => ({ name: mapping.name, sources: getMappingSources(mapping) }));
}

export function expandNodeOutputParams(node: Node): ParamItem[] {
	const base = node.outputParams || [];
	if (node.type === 'variableAggregator') {
		const fields = node.variableAggregatorParams?.mappings || [];
		return [
			...base,
			// 聚合字段始终返回按端口顺序排列的激活来源数组
			...fields.filter((field) => field.name).map((field) => ({ name: `result.${field.name}`, type: 'Array' })),
		];
	}
	if (node.type === 'structured') {
		const fields = node.structuredParams?.jsonFields || [];
		return [...base, ...fields.filter((field) => field.name).map((field) => ({ name: `result.${field.name}`, type: field.type || 'String' }))];
	}
	if (node.type === 'ocr') {
		const fields = node.ocrParams?.ocrFields || [];
		return [...base, ...fields.filter((field) => field.name).map((field) => ({ name: `result.${field.name}`, type: field.type || 'String' }))];
	}
	return base;
}

export function getAggregatorBranchVariables(
	nodes: readonly Node[],
	connections: readonly Connection[],
	aggregator: Node,
	sourceNode?: Node
): AggregatorBranchVariables[] {
	const branches = getSourceBranchOptions(sourceNode);
	if (!sourceNode) return branches.map((branch) => ({ ...branch, variables: [] }));

	const nodeById = new Map(nodes.map((node) => [node.id, node]));
	const outgoing = buildOutgoingMap(connections);
	const upstreamOfAggregator = collectUpstreamIds(connections, aggregator.id);
	const aggregatorBySourceId = buildAggregatorBySourceId(nodes);

	return branches.map((branch) => {
		const branchConnection = (outgoing.get(sourceNode.id) || []).find((connection) => (connection.portIndex ?? 0) === branch.index);
		const reachable = branchConnection
			? collectVisibleReachableOrder(branchConnection.targetId, aggregator.id, nodeById, outgoing, aggregatorBySourceId, upstreamOfAggregator)
			: [];
		const variables = reachable
			.filter((nodeId) => nodeId !== aggregator.id && upstreamOfAggregator.has(nodeId))
			.flatMap((nodeId) => {
				const node = nodeById.get(nodeId);
				if (!node) return [];
				return expandNodeOutputParams(node)
					.filter((param) => param.name)
					.map((param) => ({
						value: `${node.id}.${param.name}`,
						label: `${node.name || node.id} · ${param.name}`,
						type: String(param.type || 'Object'),
						nodeId: node.id,
						nodeName: node.name || node.id,
					}));
			});
		return { ...branch, variables };
	});
}

export function validateVariableAggregatorTopology(
	aggregator: Node,
	nodes: readonly Node[],
	connections: readonly Connection[]
): AggregatorValidationError[] {
	const errors: AggregatorValidationError[] = [];
	const config = aggregator.variableAggregatorParams;
	const nodeById = new Map(nodes.map((node) => [node.id, node]));
	const outgoing = buildOutgoingMap(connections);
	const sourceNode = config?.sourceNodeId ? nodeById.get(config.sourceNodeId) : undefined;

	if (!config?.sourceNodeId) {
		return [
			{
				field: 'sourceNodeId',
				get message() {
					return i18n.global.t('aiFlowMessages.selectASourceBranchNode');
				},
			},
		];
	}
	if (!sourceNode || !BRANCH_TYPES.has(sourceNode.type)) {
		return [
			{
				field: 'sourceNodeId',
				get message() {
					return i18n.global.t('aiFlowMessages.theSourceMustBeABranchOrQuestionClassificationNode');
				},
			},
		];
	}
	const duplicateAggregator = nodes.find(
		(node) => node.id !== aggregator.id && node.type === 'variableAggregator' && node.variableAggregatorParams?.sourceNodeId === sourceNode.id
	);
	if (duplicateAggregator) {
		errors.push({
			field: 'sourceNodeId',
			message: i18n.global.t('aiFlowMessages.theSourceNodeAlreadyUsesAggregationNodeValueOnlyOneAggregationNodeIsAllowed', [
				duplicateAggregator.name || duplicateAggregator.id,
			]),
		});
	}

	const branches = getSourceBranchOptions(sourceNode);
	if (!branches.length) {
		errors.push({
			field: 'sourceNodeId',
			get message() {
				return i18n.global.t('aiFlowMessages.theSourceNodeHasNoConfiguredBranches');
			},
		});
	}
	const invalidPort = (outgoing.get(sourceNode.id) || []).find(
		(connection) => (connection.portIndex ?? 0) < 0 || (connection.portIndex ?? 0) >= branches.length
	);
	if (invalidPort) {
		errors.push({
			field: 'topology',
			message: i18n.global.t('aiFlowMessages.theSourceNodeHasAConnectionOutsideItsBranchPortsValue', [invalidPort.portIndex ?? 0]),
		});
	}

	const aggregatorBySourceId = buildAggregatorBySourceId(nodes);
	const upstreamOfAggregator = collectUpstreamIds(connections, aggregator.id);

	const branchRegions: Set<string>[] = [];
	const mappingRegions: Set<string>[] = [];
	for (const branch of branches) {
		const branchConnections = (outgoing.get(sourceNode.id) || []).filter((connection) => (connection.portIndex ?? 0) === branch.index);
		if (branchConnections.length !== 1) {
			errors.push({
				field: `branches.${branch.index}`,
				message: i18n.global.t('aiFlowMessages.valueMustHaveExactlyOneDownstreamConnection', [branch.label]),
			});
			branchRegions.push(new Set());
			mappingRegions.push(new Set());
			continue;
		}
		const region = new Set<string>();
		const branchError = collectClosedRegion(
			branchConnections[0].targetId,
			aggregator.id,
			nodeById,
			outgoing,
			aggregatorBySourceId,
			new Set(),
			new Set(),
			region
		);
		if (branchError) errors.push({ field: `branches.${branch.index}`, message: branchError });
		branchRegions.push(region);
		mappingRegions.push(
			new Set(
				collectVisibleReachableOrder(branchConnections[0].targetId, aggregator.id, nodeById, outgoing, aggregatorBySourceId, upstreamOfAggregator)
			)
		);
	}

	for (let left = 0; left < branchRegions.length; left += 1) {
		for (let right = left + 1; right < branchRegions.length; right += 1) {
			const shared = [...branchRegions[left]].filter((nodeId) => nodeId !== aggregator.id && branchRegions[right].has(nodeId));
			if (shared.length) {
				const sharedNode = nodeById.get(shared[0]);
				errors.push({
					field: 'topology',
					message: i18n.global.t('aiFlowMessages.branchesMustFirstConvergeAtTheAggregationNodeTheyAlreadyConvergeAtValue', [
						sharedNode?.name || shared[0],
					]),
				});
			}
		}
	}

	const allowedIncoming = new Set(branchRegions.flatMap((region) => [...region]));
	allowedIncoming.add(sourceNode.id);
	const invalidIncoming = connections.find((connection) => connection.targetId === aggregator.id && !allowedIncoming.has(connection.sourceId));
	if (invalidIncoming)
		errors.push({
			field: 'topology',
			get message() {
				return i18n.global.t('aiFlowMessages.theAggregationNodeHasIncomingConnectionsOutsideTheSourceBranches');
			},
		});

	const mappings = config.mappings || [];
	if (!mappings.length)
		errors.push({
			field: 'mappings',
			get message() {
				return i18n.global.t('aiFlowMessages.addAtLeastOneAggregateField');
			},
		});
	validateMappings(aggregator.id, mappings, branches, mappingRegions, nodeById, errors);

	if ((outgoing.get(aggregator.id) || []).length !== 1) {
		errors.push({
			field: 'outgoing',
			get message() {
				return i18n.global.t('aiFlowMessages.theAggregationNodeMustHaveExactlyOneDownstreamConnection');
			},
		});
	}
	const endNodeIds = new Set<string>();
	const completionError = collectTerminalEndIds(aggregator.id, nodeById, outgoing, new Set(), new Set(), endNodeIds);
	if (completionError) {
		errors.push({ field: 'outgoing', message: completionError });
	} else if (endNodeIds.size !== 1) {
		errors.push({
			field: 'outgoing',
			get message() {
				return i18n.global.t('aiFlowMessages.theAggregationNodeMustReachExactlyOneEndNode');
			},
		});
	}

	return deduplicateErrors(errors);
}

export function validateBranchConvergences(nodes: readonly Node[], connections: readonly Connection[]): BranchConvergenceError[] {
	const outgoing = buildOutgoingMap(connections);
	const aggregatorSources = new Set(
		nodes
			.filter((node) => node.type === 'variableAggregator')
			.map((node) => node.variableAggregatorParams?.sourceNodeId)
			.filter(Boolean)
	);
	const result: BranchConvergenceError[] = [];

	// 问题分类节点始终单选，保留既有共享后缀语义；只有多选 Switch 的并行汇合必须显式聚合。
	for (const sourceNode of nodes.filter((node) => node.type === 'switch' && !aggregatorSources.has(node.id))) {
		const branches = getSourceBranchOptions(sourceNode);
		const reachableSets = branches.map((branch) => {
			const connection = (outgoing.get(sourceNode.id) || []).find((item) => (item.portIndex ?? 0) === branch.index);
			return new Set(connection ? collectReachableOrder(connection.targetId, '', outgoing) : []);
		});
		for (let left = 0; left < reachableSets.length; left += 1) {
			for (let right = left + 1; right < reachableSets.length; right += 1) {
				const shared = [...reachableSets[left]].find((nodeId) => reachableSets[right].has(nodeId));
				if (shared) {
					const sharedNode = nodes.find((node) => node.id === shared);
					result.push({
						nodeId: sourceNode.id,
						message: i18n.global.t('aiFlowMessages.branchesMustConvergeAtAnAggregationNodeConflictingNodeValue', [sharedNode?.name || shared]),
					});
					left = reachableSets.length;
					break;
				}
			}
		}
	}
	return result;
}

function validateMappings(
	aggregatorId: string,
	mappings: readonly VariableAggregatorMapping[],
	branches: readonly AggregatorBranchOption[],
	branchRegions: readonly Set<string>[],
	nodeById: ReadonlyMap<string, Node>,
	errors: AggregatorValidationError[]
) {
	const names = new Set<string>();
	mappings.forEach((mapping, index) => {
		const name = mapping.name?.trim() || '';
		if (!FIELD_NAME_PATTERN.test(name))
			errors.push({
				field: `mappings.${index}.name`,
				message: i18n.global.t('aiFlowMessages.fieldValueMustUseAValidEnglishIdentifier', [index + 1]),
			});
		else if (names.has(name))
			errors.push({ field: `mappings.${index}.name`, message: i18n.global.t('aiFlowMessages.fieldNameValueMustBeUnique', [name]) });
		names.add(name);

		// 来源下拉未选的分支不会写入 sources，留空即表示该分支激活时字段为 null
		const sources = getMappingSources(mapping).filter((item) => item.source);
		if (!sources.length) {
			errors.push({
				field: `mappings.${index}.sources`,
				message: i18n.global.t('aiFlowMessages.selectABranchVariableForFieldValue', [name || index + 1]),
			});
			return;
		}
		const usedBranches = new Set<number>();
		for (const item of sources) {
			const field = `mappings.${index}.sources.${item.branchIndex}`;
			if (item.branchIndex == null || !branches.some((branch) => branch.index === item.branchIndex) || usedBranches.has(item.branchIndex)) {
				errors.push({ field, message: i18n.global.t('aiFlowMessages.selectAValidBranchForFieldValue', [name || index + 1]) });
				continue;
			}
			usedBranches.add(item.branchIndex);
			const source = item.source || '';
			const separator = source.indexOf('.');
			if (separator <= 0 || separator === source.length - 1) {
				errors.push({ field, message: i18n.global.t('aiFlowMessages.selectABranchVariableForFieldValue', [name || index + 1]) });
				continue;
			}
			const sourceNodeId = source.slice(0, separator);
			if (sourceNodeId === aggregatorId) {
				errors.push({
					field,
					message: i18n.global.t('aiFlowMessages.fieldValueCannotReferenceTheCurrentAggregationResult', [name || index + 1]),
				});
				continue;
			}
			if (!branchRegions[item.branchIndex]?.has(sourceNodeId)) {
				errors.push({
					field,
					message: i18n.global.t('aiFlowMessages.fieldValueCanReferenceOnlyVariablesFromItsSourceBranch', [name || index + 1]),
				});
				continue;
			}
			const rootField = source.slice(separator + 1).split('.')[0];
			const sourceNode = nodeById.get(sourceNodeId);
			if (!sourceNode?.outputParams?.some((param) => param.name === rootField)) {
				errors.push({
					field,
					message: i18n.global.t('aiFlowMessages.theOutputVariableReferencedByFieldValueDoesNotExist', [name || index + 1]),
				});
			}
		}
	});
}

function collectClosedRegion(
	nodeId: string,
	aggregatorId: string,
	nodeById: ReadonlyMap<string, Node>,
	outgoing: ReadonlyMap<string, Connection[]>,
	aggregatorBySourceId: ReadonlyMap<string, Node>,
	visiting: Set<string>,
	completed: Set<string>,
	region: Set<string>
): string | null {
	if (nodeId === aggregatorId) {
		region.add(aggregatorId);
		return null;
	}
	if (completed.has(nodeId)) return null;
	if (visiting.has(nodeId)) return i18n.global.t('aiFlowMessages.theConvergingBranchesHaveACircularDependency');
	const node = nodeById.get(nodeId);
	if (!node) return i18n.global.t('aiFlowMessages.branchTargetNodeDoesNotExistValue', [nodeId]);
	if (node.type === 'end') return i18n.global.t('aiFlowMessages.aBranchCannotEndBeforeItReachesTheAggregationNode');
	if (BRANCH_TYPES.has(node.type) && !aggregatorBySourceId.has(node.id))
		return i18n.global.t('aiFlowMessages.assignAnAggregationNodeToNestedNodeValueFirst', [node.name || node.id]);

	visiting.add(nodeId);
	region.add(nodeId);
	const nextConnections = outgoing.get(nodeId) || [];
	if (!nextConnections.length) return i18n.global.t('aiFlowMessages.nodeValueDoesNotReachTheAggregationNode', [node.name || node.id]);
	for (const connection of nextConnections) {
		const error = collectClosedRegion(connection.targetId, aggregatorId, nodeById, outgoing, aggregatorBySourceId, visiting, completed, region);
		if (error) return error;
	}
	visiting.delete(nodeId);
	completed.add(nodeId);
	return null;
}

function buildOutgoingMap(connections: readonly Connection[]): Map<string, Connection[]> {
	const result = new Map<string, Connection[]>();
	connections.forEach((connection) => {
		const list = result.get(connection.sourceId) || [];
		list.push(connection);
		result.set(connection.sourceId, list);
	});
	return result;
}

function buildAggregatorBySourceId(nodes: readonly Node[]): Map<string, Node> {
	const result = new Map<string, Node>();
	nodes
		.filter((node) => node.type === 'variableAggregator' && node.variableAggregatorParams?.sourceNodeId)
		.forEach((node) => result.set(node.variableAggregatorParams!.sourceNodeId!, node));
	return result;
}

function collectUpstreamIds(connections: readonly Connection[], nodeId: string): Set<string> {
	const incoming = new Map<string, string[]>();
	connections.forEach((connection) => {
		const list = incoming.get(connection.targetId) || [];
		list.push(connection.sourceId);
		incoming.set(connection.targetId, list);
	});
	const result = new Set<string>();
	const queue = [...(incoming.get(nodeId) || [])];
	for (let index = 0; index < queue.length; index += 1) {
		const current = queue[index];
		if (result.has(current)) continue;
		result.add(current);
		queue.push(...(incoming.get(current) || []));
	}
	return result;
}

function collectReachableOrder(nodeId: string, stopNodeId: string, outgoing: ReadonlyMap<string, Connection[]>): string[] {
	const result: string[] = [];
	const visited = new Set<string>();
	const queue = [nodeId];
	for (let index = 0; index < queue.length; index += 1) {
		const current = queue[index];
		if (!current || visited.has(current)) continue;
		visited.add(current);
		result.push(current);
		if (current !== stopNodeId) queue.push(...(outgoing.get(current) || []).map((connection) => connection.targetId));
	}
	return result;
}

/**
 * 收集映射可见节点。遇到已绑定聚合节点的内层分支时，跳过内部支路，仅暴露内层来源、聚合结果和公共后缀。
 */
function collectVisibleReachableOrder(
	nodeId: string,
	stopNodeId: string,
	nodeById: ReadonlyMap<string, Node>,
	outgoing: ReadonlyMap<string, Connection[]>,
	aggregatorBySourceId: ReadonlyMap<string, Node>,
	upstreamOfStop: ReadonlySet<string>
): string[] {
	const result: string[] = [];
	const visited = new Set<string>();
	const queue = [nodeId];
	for (let index = 0; index < queue.length; index += 1) {
		const current = queue[index];
		if (!current || visited.has(current)) continue;
		visited.add(current);
		result.push(current);
		if (current === stopNodeId) continue;

		const node = nodeById.get(current);
		const nestedAggregator = node && BRANCH_TYPES.has(node.type) ? aggregatorBySourceId.get(current) : undefined;
		if (nestedAggregator && upstreamOfStop.has(nestedAggregator.id)) {
			queue.push(nestedAggregator.id);
			continue;
		}
		queue.push(...(outgoing.get(current) || []).map((connection) => connection.targetId));
	}
	return result;
}

function collectTerminalEndIds(
	nodeId: string,
	nodeById: ReadonlyMap<string, Node>,
	outgoing: ReadonlyMap<string, Connection[]>,
	visiting: Set<string>,
	completed: Set<string>,
	endNodeIds: Set<string>
): string | null {
	if (!nodeId || completed.has(nodeId)) return null;
	if (visiting.has(nodeId)) return i18n.global.t('aiFlowMessages.theExecutionPathAfterAggregationHasACircularDependency');
	const node = nodeById.get(nodeId);
	if (!node) return i18n.global.t('aiFlowMessages.theExecutionPathAfterAggregationHasAnInvalidNodeValue', [nodeId]);

	visiting.add(nodeId);
	const nextConnections = outgoing.get(nodeId) || [];
	if (node.type === 'end') {
		if (nextConnections.length) return i18n.global.t('aiFlowMessages.endNodeValueCannotHaveDownstreamConnections', [node.name || node.id]);
		endNodeIds.add(nodeId);
	} else {
		if (!nextConnections.length) return i18n.global.t('aiFlowMessages.nodeValueDoesNotReachAnEndNode', [node.name || node.id]);
		for (const connection of nextConnections) {
			const error = collectTerminalEndIds(connection.targetId, nodeById, outgoing, visiting, completed, endNodeIds);
			if (error) return error;
		}
	}
	visiting.delete(nodeId);
	completed.add(nodeId);
	return null;
}

function deduplicateErrors(errors: readonly AggregatorValidationError[]): AggregatorValidationError[] {
	const seen = new Set<string>();
	return errors.filter((error) => {
		const key = `${error.field}:${error.message}`;
		if (seen.has(key)) return false;
		seen.add(key);
		return true;
	});
}
