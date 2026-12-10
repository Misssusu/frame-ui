import { describe, expect, it, vi } from 'vitest';
import { historyStatesFor, persistOrRollback, resolveApplyHandleStatus } from './workingStateTransaction';

describe('working state transaction', () => {
	it('rolls the mutation back when persistence fails', async () => {
		const rollback = vi.fn();

		await expect(persistOrRollback(async () => false, rollback)).resolves.toBe(false);
		expect(rollback).toHaveBeenCalledOnce();
	});

	it('does not roll a committed mutation back', async () => {
		const rollback = vi.fn();

		await expect(persistOrRollback(async () => true, rollback)).resolves.toBe(true);
		expect(rollback).not.toHaveBeenCalled();
	});

	it('restores PENDING after apply then Undo and reapplies APPLIED on Redo', () => {
		const operation = {
			beforeStates: { hit: { handleStatus: 'PENDING' } },
			afterStates: { hit: { handleStatus: 'APPLIED' } },
		};

		expect(historyStatesFor(operation, 'undo').hit.handleStatus).toBe('PENDING');
		expect(historyStatesFor(operation, 'redo').hit.handleStatus).toBe('APPLIED');
	});

	it('uses AFFECTED consistently for invalid and collateral hits', () => {
		const result = { appliedIds: ['applied'], affectedIds: ['collateral'], invalidIds: ['invalid'] };

		expect(resolveApplyHandleStatus('PENDING', 'applied', result)).toBe('APPLIED');
		expect(resolveApplyHandleStatus('PENDING', 'collateral', result)).toBe('AFFECTED');
		expect(resolveApplyHandleStatus('PENDING', 'invalid', result)).toBe('AFFECTED');
	});
});
