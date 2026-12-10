import { i18n } from '/@/i18n';
export interface ExecutionParamLike {
	type?: string;
	value?: unknown;
	required?: boolean;
	[key: string]: unknown;
}

export interface ExecutionEnvironmentItem {
	name: string;
	value: unknown;
}

export type ExecutionConnectionState = 'idle' | 'connecting' | 'connected' | 'error' | 'closed';

export function isExecutionValueEmpty(value: unknown): boolean {
	return value === undefined || value === null || value === '' || (Array.isArray(value) && value.length === 0);
}

export function hasMissingRequiredExecutionParam(params: readonly ExecutionParamLike[]): boolean {
	return params.some((param) => Boolean(param.required) && isExecutionValueEmpty(param.value));
}

export function buildExecutionParams<T extends ExecutionParamLike>(params: readonly T[], contentParamType?: string, contentValue?: unknown): T[] {
	return params.map((param) => {
		const snapshot = { ...param };
		if (contentParamType && param.type === contentParamType) {
			snapshot.value = contentValue;
		}
		return snapshot;
	});
}

export function buildExecutionEnvironmentSnapshot(env: readonly ExecutionEnvironmentItem[] | null | undefined): Record<string, unknown> {
	return (env || []).reduce<Record<string, unknown>>((snapshot, item) => {
		if (item.name) {
			snapshot[`global.${item.name}`] = item.value;
		}
		return snapshot;
	}, {});
}

export function requireStartNode<T extends { type?: string }>(nodes: readonly T[]): T {
	const startNode = nodes.find((node) => node.type === 'start');
	if (!startNode) {
		throw new Error(i18n.global.t('aiFlowMessages.theWorkflowNeedsAStartNodeBeforeItCanRun'));
	}
	return startNode;
}

export function assertCanStartExecution(connectionState: ExecutionConnectionState): void {
	if (!['idle', 'error', 'closed'].includes(connectionState)) {
		throw new Error(i18n.global.t('aiFlowMessages.cannotStartANewSseConnectionAnExecutionIsAlreadyRunning'));
	}
}

export function getElapsedDurationMs(startTime: number, endTime: number): number {
	return Math.max(0, Math.round(endTime - startTime));
}
