import { i18n } from '/@/i18n';
const t = (key: string, params?: Record<string, unknown>) => i18n.global.t(key, params ?? {});
import type { AipptVisualKind } from '/@/types/aippt';

type AipptVisualFamily = 'text' | 'chart' | 'flow' | 'infographic';

export interface AipptVisualKindMeta {
	kind: AipptVisualKind;
	label: string;
	family: AipptVisualFamily;
}

export const AIPPT_VISUAL_KINDS = [
	{
		kind: 'TEXT',
		get label() {
			return t('aippt.textOnly');
		},
		family: 'text',
	},
	{
		kind: 'CATEGORY_COMPARISON',
		get label() {
			return t('aippt.categoryComparison');
		},
		family: 'chart',
	},
	{
		kind: 'TREND',
		get label() {
			return t('aippt.trend');
		},
		family: 'chart',
	},
	{
		kind: 'PROPORTION',
		get label() {
			return t('aippt.composition');
		},
		family: 'chart',
	},
	{
		kind: 'SEQUENCE_FLOW',
		get label() {
			return t('aippt.sequentialProcess');
		},
		family: 'flow',
	},
	{
		kind: 'BRANCH_FLOW',
		get label() {
			return t('aippt.branchingProcess');
		},
		family: 'flow',
	},
	{
		kind: 'CYCLE_FLOW',
		get label() {
			return t('aippt.cycle');
		},
		family: 'flow',
	},
	{
		kind: 'TIMELINE',
		get label() {
			return t('aippt.timeline');
		},
		family: 'infographic',
	},
	{
		kind: 'HIERARCHY',
		get label() {
			return t('aippt.hierarchy');
		},
		family: 'infographic',
	},
	{
		kind: 'RELATION_NETWORK',
		get label() {
			return t('aippt.relationshipNetwork');
		},
		family: 'infographic',
	},
	{
		kind: 'MULTI_DIMENSION_COMPARISON',
		get label() {
			return t('aippt.multidimensionalComparison');
		},
		family: 'infographic',
	},
] as const satisfies readonly AipptVisualKindMeta[];

export const AIPPT_NON_TEXT_VISUAL_OPTIONS = AIPPT_VISUAL_KINDS.filter(
	(item): item is (typeof AIPPT_VISUAL_KINDS)[number] & { kind: Exclude<AipptVisualKind, 'TEXT'> } => item.kind !== 'TEXT'
);

const VISUAL_KIND_META = new Map<AipptVisualKind, AipptVisualKindMeta>(AIPPT_VISUAL_KINDS.map((item) => [item.kind, item]));

export function isAipptVisualKind(value: unknown): value is AipptVisualKind {
	return typeof value === 'string' && VISUAL_KIND_META.has(value as AipptVisualKind);
}

export function isAipptInfographic(kind: AipptVisualKind): boolean {
	return visualFamily(kind) === 'infographic';
}

export function isAipptChart(kind: AipptVisualKind): boolean {
	return visualFamily(kind) === 'chart';
}

export function isAipptFlow(kind: AipptVisualKind): boolean {
	return visualFamily(kind) === 'flow';
}

function visualFamily(kind: AipptVisualKind): AipptVisualFamily {
	const meta = VISUAL_KIND_META.get(kind);
	if (!meta) throw new Error(t('aippt.unsupportedVisualizationType', { value0: kind }));
	return meta.family;
}
