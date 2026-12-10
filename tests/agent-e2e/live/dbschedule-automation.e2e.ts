import { surfaceOf, test } from '@e2e-dev/web';
import { expect } from 'e2e';
import config from '../dbschedule-live.config';
import { live } from '../support/job-live';

test('真实自动化任务保存、启停、执行记录与通用任务筛选', async (c) => {
	const f = await live(c, 'automation');
	const page = surfaceOf(config.targets[0].engine)!.page();
	const list = async (history = false) => {
		const result = await f.api('/automation/' + (history ? 'history' : 'page') + '?' + new URLSearchParams({ name: f.name, current: '1', size: '20' }));
		expect(result.body.code).toBe(0);
		return result.body.data.records;
	};
	const act = async (instruction: string, direct: () => Promise<void>) => {
		if (process.env.E2E_AGENT === '1') await c.agent.act(instruction);
		else await direct();
	};
	try {
		await c.app.open('/#/knowledge/automation/index');
		const create = page.getByRole('button', { name: '新增任务', exact: true });
		await act('点击新增任务，打开表单后停止。', () => create.click());
		const dialog = page.getByRole('dialog');
		await dialog.getByRole('textbox').nth(0).fill(f.name);
		await dialog.locator('textarea').fill('仅回复 OK。');
		await dialog.getByPlaceholder('0 0 9 * * MON-FRI').fill('0 0 0 1 1 *');
		const save = dialog.getByRole('button', { name: '保存', exact: true });
		await act('点击保存一次。', () => save.click());
		await expect.poll(async () => (await list()).length).toBe(1);
		const task = (await list())[0];
		f.checks.taskId = task.id;
		expect(await f.tasks()).toHaveLength(0);
		const row = page.getByRole('row').filter({ hasText: f.name });
		await row.getByRole('button', { name: '编辑', exact: true }).click();
		await dialog.locator('textarea').fill('仅回复 OK，不调用工具。');
		await save.click();
		await expect.poll(async () => (await list())[0]?.prompt).toBe('仅回复 OK，不调用工具。');
		f.checks.edited = true;
		for (const [button, enabled] of [['启用', true], ['暂停', false]] as const) {
			await act('仅对名称为 ' + f.name + ' 的行点击“' + button + '”一次。', () => row.getByRole('button', { name: button, exact: true }).click());
			await expect.poll(async () => (await list())[0]?.enabled).toBe(enabled);
		}
		f.checks.toggled = true;
		await row.getByRole('button', { name: '执行', exact: true }).click();
		await expect.poll(async () => (await list(true)).length).toBe(1);
		const run = (await list(true))[0];
		f.checks.run = { id: run.id, status: run.status, trigger: run.trigger_type };
		await row.getByRole('button', { name: '历史', exact: true }).click();
		await expect.poll(() => page.getByRole('row').filter({ hasText: f.name }).count()).toBe(1);
		expect(await f.history()).toHaveLength(0);
		f.checks.generalTasksAndLogsEmpty = true;
	} finally {
		// 通用清理器只覆盖通用任务与日志；托管任务按报告记录的 UUID 单独清理。
		await f.cleanup();
	}
});
