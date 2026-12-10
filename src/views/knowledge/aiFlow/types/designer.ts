import type { InjectionKey } from 'vue';
import type { Connection, Node } from './node';

export interface FlowEnvironmentVariable {
	name: string;
	value: unknown;
}

export interface FlowDesignerContext {
	id: string | number | null;
	nodes: Node[];
	connections: Connection[];
	env: FlowEnvironmentVariable[];
	dsl: Record<string, unknown>;
	form: Record<string, unknown>;
	loadStatus: 'idle' | 'loading' | 'loaded' | 'empty' | 'error';
	readonly isWorkflowLoaded: boolean;
	readonly isChatFlow: boolean;
	startNodeParams: Array<Record<string, unknown>>;
	isRunning: boolean;
	isStream: boolean;
}

export const flowDesignerContextKey: InjectionKey<FlowDesignerContext> = Symbol('ai-flow-designer-context');
