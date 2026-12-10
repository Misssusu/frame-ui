import { i18n } from '/@/i18n';
const t = (key: string, params?: Record<string, unknown>) => i18n.global.t(key, params ?? {});
export interface AipptSseLifecycleState {
	userCancelled: boolean;
	internalAbort: boolean;
	terminalReceived: boolean;
	terminalError: Error | null;
}

export function createAipptSseLifecycle(): AipptSseLifecycleState {
	return { userCancelled: false, internalAbort: false, terminalReceived: false, terminalError: null };
}

export function markAipptSseUserCancelled(state: AipptSseLifecycleState): void {
	if (state.terminalReceived) return;
	state.userCancelled = true;
}

export function markAipptSseDone(state: AipptSseLifecycleState): void {
	state.terminalReceived = true;
	state.internalAbort = true;
}

export function markAipptSseError(state: AipptSseLifecycleState, error: Error): void {
	state.terminalReceived = true;
	state.terminalError = error;
	state.internalAbort = true;
}

export function resolveAipptSseLifecycle(state: AipptSseLifecycleState): 'done' | 'cancelled' {
	if (state.userCancelled) return 'cancelled';
	if (state.terminalError) throw state.terminalError;
	if (state.terminalReceived && state.internalAbort) return 'done';
	throw new Error(t('aippt.generationDidNotReturnACompletionEventGenerateAgain'));
}
