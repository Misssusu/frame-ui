import { i18n } from '/@/i18n';
const t = (key: string, params?: Record<string, unknown>) => i18n.global.t(key, params ?? {});
import type { AipptSlide, AipptVisualData, AipptVisualKind, AipptVisualNode } from '/@/types/aippt';
import { renderInfographicSvg } from '/@/utils/infographic';
import { isAipptInfographic } from './visualKinds';

export { AIPPT_NON_TEXT_VISUAL_OPTIONS, AIPPT_VISUAL_KINDS, isAipptChart, isAipptFlow, isAipptInfographic } from './visualKinds';

export interface AipptVisualTheme {
	background: string;
	primary: string;
	accent: string;
	text: string;
	muted: string;
}

export function buildAipptInfographicSyntax(slide: AipptSlide, theme: AipptVisualTheme): string {
	const visual = slide.visual;
	if (!visual || !isAipptInfographic(visual.kind) || !visual.data)
		throw new Error(t('aippt.slideHasNoRenderableInfographicPlan', { value0: slide.index }));
	const lines = [
		`infographic ${templateFor(visual.kind)}`,
		'theme',
		`  colorBg ${color(theme.background)}`,
		`  colorPrimary ${color(theme.primary)}`,
		`  palette ${color(theme.primary)} ${color(theme.accent)} ${color(theme.muted)}`,
		'data',
	];
	appendData(lines, visual.kind, visual.data);
	return lines.join('\n');
}

export function withoutAipptInfographicTitle(syntax: string): string {
	return syntax
		.split(/\r?\n/gu)
		.filter((line) => !/^ {2}title(?:\s|$)/u.test(line))
		.join('\n');
}

export async function renderAipptInfographicSvg(syntax: string): Promise<string> {
	return renderInfographicSvg(withoutAipptInfographicTitle(syntax));
}

function appendData(lines: string[], kind: AipptVisualKind, data: AipptVisualData): void {
	const nodes = data.nodes ?? [];
	const edges = data.edges ?? [];
	if (kind === 'TIMELINE') {
		lines.push('  sequences');
		nodes.forEach((node) => appendItem(lines, node, 4));
		return;
	}
	if (kind === 'RELATION_NETWORK') {
		lines.push('  nodes');
		nodes.forEach((node) => appendItem(lines, node, 4, true));
		lines.push('  relations');
		edges.forEach((edge) => {
			lines.push(`    - from ${safe(edge.from)}`, `      to ${safe(edge.to)}`);
			if (edge.label) lines.push(`      label ${safe(edge.label)}`);
			lines.push('      direction forward');
		});
		return;
	}
	if (kind === 'MULTI_DIMENSION_COMPARISON') {
		lines.push('  compares');
		const groups = groupNodes(nodes);
		for (const [group, values] of groups) {
			lines.push(`    - label ${safe(group)}`, '      children');
			values.forEach((node) => appendItem(lines, node, 8));
		}
		return;
	}
	lines.push('  root');
	appendHierarchy(lines, nodes, edges);
}

function appendHierarchy(lines: string[], nodes: AipptVisualNode[], edges: NonNullable<AipptVisualData['edges']>): void {
	const childIds = new Set(edges.map((edge) => edge.to));
	const root = nodes.find((node) => !childIds.has(node.id)) ?? nodes[0];
	if (!root) throw new Error(t('aippt.theHierarchyHasNoRootNode'));
	lines.push(`    id ${safe(root.id)}`, `    label ${safe(root.label)}`);
	if (root.detail) lines.push(`    desc ${safe(root.detail)}`);
	appendChildren(lines, root.id, nodes, edges, 4, new Set([root.id]));
}

function appendChildren(
	lines: string[],
	parentId: string,
	nodes: AipptVisualNode[],
	edges: NonNullable<AipptVisualData['edges']>,
	indent: number,
	visited: Set<string>
): void {
	const children = edges
		.map((edge) => (edge.from === parentId ? nodes.find((node) => node.id === edge.to) : undefined))
		.filter(Boolean) as AipptVisualNode[];
	if (!children.length) return;
	lines.push(`${' '.repeat(indent)}children`);
	for (const child of children) {
		if (visited.has(child.id)) throw new Error(t('aippt.theHierarchyMustNotContainCycles'));
		const nextVisited = new Set(visited).add(child.id);
		lines.push(`${' '.repeat(indent + 2)}- id ${safe(child.id)}`, `${' '.repeat(indent + 4)}label ${safe(child.label)}`);
		if (child.detail) lines.push(`${' '.repeat(indent + 4)}desc ${safe(child.detail)}`);
		appendChildren(lines, child.id, nodes, edges, indent + 4, nextVisited);
	}
}

function appendItem(lines: string[], node: AipptVisualNode, indent: number, includeId = false): void {
	const spaces = ' '.repeat(indent);
	lines.push(`${spaces}- ${includeId ? `id ${safe(node.id)}` : `label ${safe(node.label)}`}`);
	if (includeId) lines.push(`${spaces}  label ${safe(node.label)}`);
	if (node.detail) lines.push(`${spaces}  desc ${safe(node.detail)}`);
}

function groupNodes(nodes: AipptVisualNode[]): Map<string, AipptVisualNode[]> {
	const result = new Map<string, AipptVisualNode[]>();
	nodes.forEach((node) => {
		const group = node.group?.trim() || '其他';
		result.set(group, [...(result.get(group) ?? []), node]);
	});
	return result;
}

function templateFor(kind: AipptVisualKind): string {
	if (kind === 'TIMELINE') return 'sequence-timeline-plain-text';
	if (kind === 'HIERARCHY') return 'hierarchy-tree-tech-style-capsule-item';
	if (kind === 'RELATION_NETWORK') return 'relation-dagre-flow-lr-compact-card';
	return 'compare-hierarchy-left-right-circle-node-plain-text';
}

function safe(value: string): string {
	return value
		.replace(/[\r\n]+/gu, ' ')
		.replace(/[<>]/gu, '')
		.trim();
}

function color(value: string): string {
	return value.startsWith('#') ? value : `#${value}`;
}
