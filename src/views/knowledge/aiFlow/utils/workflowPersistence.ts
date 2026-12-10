import { i18n } from '/@/i18n';
import type { Connection, Node } from '../types/node';
import type { FlowEnvironmentVariable } from '../types/designer';

export interface WorkflowQuestion {
	text: string;
}

export interface WorkflowState extends Record<string, unknown> {
	nodes: Node[];
	connections: Connection[];
	env: FlowEnvironmentVariable[];
	greeting: string;
	questions: WorkflowQuestion[];
}

export interface WorkflowSaveSource {
	id: string | number;
	nodes: Node[];
	connections: Connection[];
	env?: FlowEnvironmentVariable[];
	dsl?: Record<string, unknown>;
}

export interface WorkflowSavePayload {
	id: string | number;
	dsl: string;
	enabled?: '1';
}

function parseDsl(rawDsl: string | null | undefined): Record<string, unknown> {
	if (!rawDsl?.trim()) return {};

	let parsed: unknown;
	try {
		parsed = JSON.parse(rawDsl);
	} catch {
		throw new Error(i18n.global.t('aiFlowMessages.failedToParseTheWorkflowDsl'));
	}

	if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
		throw new Error(i18n.global.t('aiFlowMessages.theWorkflowDslMustBeAnObject'));
	}

	return parsed as Record<string, unknown>;
}

export function normalizeWorkflowState(rawDsl: string | null | undefined): WorkflowState {
	const parsed = parseDsl(rawDsl);
	const { greetingText, ...state } = parsed;
	const greeting = typeof state.greeting === 'string' ? state.greeting : typeof greetingText === 'string' ? greetingText : '';

	return {
		...state,
		nodes: Array.isArray(state.nodes) ? (state.nodes as Node[]) : [],
		connections: Array.isArray(state.connections) ? (state.connections as Connection[]) : [],
		env: Array.isArray(state.env) ? (state.env as FlowEnvironmentVariable[]) : [],
		greeting,
		questions: Array.isArray(state.questions) ? (state.questions as WorkflowQuestion[]) : [],
	};
}

export function createWorkflowSavePayload(source: WorkflowSaveSource, publish: unknown = false): WorkflowSavePayload {
	const dsl = source.dsl || {};
	// 保留历史 DSL 的其他顶层字段；greetingText 是旧开场白字段，迁移到 greeting 后不再重复写出
	const { greetingText, ...persisted } = dsl;
	const greeting = typeof dsl.greeting === 'string' ? dsl.greeting : typeof greetingText === 'string' ? greetingText : '';
	const state = {
		...persisted,
		nodes: source.nodes,
		connections: source.connections,
		env: source.env || [],
		greeting,
		questions: Array.isArray(dsl.questions) ? dsl.questions : [],
	};
	const payload: WorkflowSavePayload = {
		id: source.id,
		dsl: JSON.stringify(state),
	};

	if (publish === true) payload.enabled = '1';
	return payload;
}
