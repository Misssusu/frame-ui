import { surfaceOf, test } from '@e2e-dev/web';
import { expect } from 'e2e';
import config from '../dbschedule-job-live.config';
import { live } from '../support/job-live';

for (const [handler, status, label] of [
	['e2e-annotation-ok', 'SUCCESS', '成功'],
	['e2e-annotation-throw', 'FAILED', '失败'],
] as const) {
	test('普通任务真实生命周期 ' + handler, async (c) => {
		const f = await live(c, handler);
		const p = surfaceOf(config.targets[0].engine)!.page();
		const click = (name: string) => p.getByRole('button', { name, exact: true }).click();
		const dlg = p.getByRole('dialog');
		const row = p.getByRole('row').filter({ hasText: f.name });
		const operation = async (button: string) => {
			await row.getByRole('button', { name: button, exact: true }).click();
			await p.locator('.el-message-box:visible .el-message-box__btns .el-button--primary').click();
		};
		try {
			for (const path of ['tasks', 'logs']) {
				const res = await f.api(f.prefix + '/' + path + '?current=1&size=1&name=' + encodeURIComponent(f.name));
				f.checks[path + 'Control'] = { http: res.status, body: res.body };
				expect(res.status).toBe(200);
				expect(res.body.code).toBe(0);
			}
			await click('新增任务');
			await dlg.getByRole('textbox', { name: '任务名称' }).fill(f.name);
			await dlg.locator('.el-select').click();
			await p.getByRole('option').filter({ hasText: handler }).click();
			await dlg.getByPlaceholder('0 0 2 * * *').fill('0 0 0 1 1 *');
			await dlg.locator('textarea').fill('initial');
			await dlg.getByRole('button', { name: '保存', exact: true }).click();
			await expect.poll(async () => (await f.tasks()).length).toBe(1);
			const job = (await f.tasks())[0];
			f.checks.jobId = job.id;
			await row.getByRole('button', { name: '编辑任务', exact: true }).click();
			await dlg.locator('textarea').fill('dbschedule edited');
			await dlg.getByRole('button', { name: '保存', exact: true }).click();
			await expect.poll(async () => (await f.tasks())[0]?.parameters).toBe('dbschedule edited');
			await operation('启用调度');
			await expect.poll(async () => (await f.tasks())[0]?.enabled).toBe(true);
			await operation('暂停调度');
			await expect.poll(async () => (await f.tasks())[0]?.enabled).toBe(false);
			if (process.env.E2E_AGENT === '1') {
				await c.agent.act('仅对名称为 ' + f.name + ' 的行点击立即执行，并确认一次，确认后停止。');
			} else {
				await operation('立即执行');
			}
			await expect.poll(async () => (await f.history(job.id))[0]?.status, { timeout: 40000 }).toBe(status);
			const logs = await f.history(job.id);
			expect(logs).toHaveLength(1);
			const log = logs[0];
			f.checks.log = log;
			expect(log.triggerType).toBe('MANUAL');
			if (status === 'FAILED') expect(log.exception).toContain('E2E_THROWN_EXCEPTION');
			else expect(log.messages).toContain('dbschedule edited');
			await row.getByRole('button', { name: '日志', exact: true }).click();
			const search = async (value: string) => {
				await p.locator('.job-page .el-form .el-select__wrapper').click();
				await p.getByRole('option', { name: value, exact: true }).click();
				const pending = p.waitForResponse((r) => {
					const url = new URL(r.url());
					return (
						url.pathname.endsWith('/logs') &&
						url.searchParams.get('jobId') === job.id &&
						url.searchParams.get('status') === (value === '成功' ? 'SUCCESS' : 'FAILED')
					);
				});
				await click('查询');
				const response = await pending;
				const body = await response.json();
				expect(response.status()).toBe(200);
				expect(body.code).toBe(0);
				return body.data.records.map((entry: { id: string }) => entry.id);
			};
			expect(await search(status === 'SUCCESS' ? '失败' : '成功')).toEqual([]);
			expect(await search(label)).toEqual([log.id]);
			await operation('删除');
			await expect.poll(async () => (await f.history(job.id)).length).toBe(0);
			await p.getByRole('tab', { name: '任务管理' }).click();
			await click('查询');
			await operation('删除');
			await expect.poll(async () => (await f.tasks()).length).toBe(0);
			f.checks.filteredAndDeleted = true;
		} finally {
			await f.cleanup();
		}
	});
}
