export type ApplyStateResult = {
	appliedIds: readonly string[];
	affectedIds: readonly string[];
	invalidIds: readonly string[];
};

export const resolveApplyHandleStatus = <T extends string>(current: T, hitId: string, result: ApplyStateResult) => {
	if (result.appliedIds.includes(hitId)) return 'APPLIED';
	if (result.affectedIds.includes(hitId) || result.invalidIds.includes(hitId)) return 'AFFECTED';
	return current;
};

export const historyStatesFor = <T>(operation: { beforeStates: T; afterStates: T }, direction: 'undo' | 'redo') =>
	direction === 'undo' ? operation.beforeStates : operation.afterStates;

export const persistOrRollback = async (persist: () => Promise<boolean>, rollback: () => void | Promise<void>) => {
	if (await persist()) return true;
	await rollback();
	return false;
};
