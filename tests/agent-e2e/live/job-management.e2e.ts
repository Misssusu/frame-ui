import { test } from '@e2e-dev/web';
import { expect } from 'e2e';
import { act, confirm, dialog, formField, row } from '../support/job';
import { live } from '../support/job-live';

test('真实任务生命周期：新增编辑、启停、手动执行、日志详情、删除保留历史与清理', async (c) => {
	const f = await live(c, 'lifecycle');
	try {
		await act(c, '点击“新增任务”。', async () => {
			await c.screen.getByRole('button', { name: '新增任务', exact: true }).tap();
		});
		await act(
			c,
			`填写任务名称“${f.name}”，任务处理器选择“示例任务 (example)”，Cron 表达式填“0 0 0 1 1 *”，业务参数填“Agent E2E synthetic payload”，先不要保存。`,
			async () => {
				await formField(c, '任务名称').fill(f.name);
				await c.browser.locator('.el-dialog:visible .el-select').tap();
				await c.screen.getByRole('option', { name: '示例任务 (example)', exact: true }).tap();
				await formField(c, 'Cron 表达式').fill('0 0 0 1 1 *');
				await c.browser.locator('.el-dialog:visible textarea').fill('Agent E2E synthetic payload');
			}
		);
		await act(c, '点击新增任务表单的“保存”一次。', async () => {
			await dialog(c).getByRole('button', { name: '保存', exact: true }).tap();
		});
		await expect.poll(async () => (await f.tasks()).length).toBe(1);
		const job = (await f.tasks())[0];
		expect(job.enabled).toBe(false);
		expect(job.nextExecution).toBeNull();
		f.checks.createdPaused = true;
		await c.screen.getByRole('textbox', { name: '任务名称', exact: true }).fill(f.name);
		await c.screen.getByRole('button', { name: '查询', exact: true }).tap();
		await expect(row(c, f.name)).toBeVisible();
		await act(c, `点击任务“${f.name}”的“编辑任务”。`, async () => {
			await row(c, f.name).getByRole('button', { name: '编辑任务', exact: true }).tap();
		});
		await expect(c.browser.locator('.el-dialog:visible textarea')).toHaveValue('Agent E2E synthetic payload');
		await act(c, '把业务参数替换为“Agent E2E updated payload”，然后点击“保存”。', async () => {
			await c.browser.locator('.el-dialog:visible textarea').fill('Agent E2E updated payload');
			await dialog(c).getByRole('button', { name: '保存', exact: true }).tap();
		});
		await expect.poll(async () => (await f.tasks())[0].parameters).toBe('Agent E2E updated payload');
		f.checks.editPersisted = true;
		await act(c, '点击该任务“启用调度”，在确认框点击“确 认”。', async () => {
			await row(c, f.name).getByRole('button', { name: '启用调度', exact: true }).tap();
			await confirm(c);
		});
		await expect.poll(async () => (await f.tasks())[0].enabled).toBe(true);
		expect((await f.tasks())[0].nextExecution).not.toBeNull();
		await act(c, '点击该任务“暂停调度”，在确认框点击“确 认”。', async () => {
			await row(c, f.name).getByRole('button', { name: '暂停调度', exact: true }).tap();
			await confirm(c);
		});
		await expect.poll(async () => (await f.tasks())[0].enabled).toBe(false);
		expect((await f.tasks())[0].nextExecution).toBeNull();
		f.checks.enablePause = true;
		await act(c, '点击该任务“立即执行”，在确认框点击“确 认”，只执行一次。', async () => {
			await row(c, f.name).getByRole('button', { name: '立即执行', exact: true }).tap();
			await confirm(c);
		});
		await expect.poll(async () => (await f.history(job.id))[0]?.status, { timeout: 30000 }).toBe('SUCCESS');
		const log = (await f.history(job.id))[0];
		expect(log.triggerType).toBe('MANUAL');
		expect(log.messages).toContain('Agent E2E updated payload');
		expect(log.durationMs).not.toBeNull();
		expect((await f.tasks())[0].enabled).toBe(false);
		f.checks.manualExecutionAndLog = true;
		await act(c, '点击该任务的“日志”按钮。', async () => {
			await row(c, f.name).getByRole('button', { name: '日志', exact: true }).tap();
		});
		await expect(dialog(c)).toContainText('成功');
		f.checks.validLogTime = !(await c.browser.evaluate(() =>
			Array.from(document.querySelectorAll('.el-dialog')).some((el) => el.textContent?.includes('Invalid Date'))
		));
		f.checks.startedAtWireType = typeof log.startedAt;
		await act(c, '点击执行记录的“执行详情”。', async () => {
			await dialog(c).getByRole('button', { name: '执行详情', exact: true }).tap();
		});
		await expect(c.browser.locator('.el-dialog:visible').filter({ hasText: '业务日志' })).toContainText('Agent E2E updated payload');
		await c.browser.locator('.el-dialog:visible').filter({ hasText: '业务日志' }).getByRole('button', { name: '关闭此对话框', exact: true }).tap();
		await expect(dialog(c)).toHaveCount(1);
		await dialog(c).getByRole('button', { name: '关闭此对话框', exact: true }).tap();
		await act(c, '点击任务列表的“查询”，更新任务执行状态。', async () => {
			await c.screen.getByRole('button', { name: '查询', exact: true }).tap();
		});
		await expect(row(c, f.name).getByRole('button', { name: '删除', exact: true })).toBeEnabled();
		await act(c, '点击该任务的“删除”，在确认框点击“取消”，不要删除。', async () => {
			await row(c, f.name).getByRole('button', { name: '删除', exact: true }).tap();
			await confirm(c, true);
		});
		expect(await f.tasks()).toHaveLength(1);
		f.checks.cancelDelete = true;
		await act(c, '再次点击该任务的“删除”，在确认框点击“确 认”。', async () => {
			await row(c, f.name).getByRole('button', { name: '删除', exact: true }).tap();
			await confirm(c);
		});
		await expect.poll(async () => (await f.tasks()).length).toBe(0);
		expect(await f.history(job.id)).toHaveLength(1);
		f.checks.historyRetainedAfterDelete = true;
		await c.screen.getByRole('button', { name: '执行记录', exact: true }).tap();
		await dialog(c).getByRole('textbox', { name: '任务名称', exact: true }).fill(f.name);
		await dialog(c).getByRole('button', { name: '查询', exact: true }).tap();
		await expect(c.browser.locator('.el-dialog:visible .el-table__body tr')).toHaveCount(1);
		await act(c, '删除弹窗中这一条测试执行记录，在确认框点击“确 认”。', async () => {
			await dialog(c).getByRole('button', { name: '删除', exact: true }).tap();
			await confirm(c);
		});
		await expect.poll(async () => (await f.history()).length).toBe(0);
		f.checks.logDeleted = true;
		expect(f.checks.validLogTime).toBe(true);
	} finally {
		await f.cleanup();
	}
});

test('真实校验：非法 Cron 不落库，修正后保存；伪造租户头不改变任务归属', async (c) => {
	const f = await live(c, 'validation');
	try {
		await c.screen.getByRole('button', { name: '新增任务', exact: true }).tap();
		await act(c, `填写任务名称“${f.name}”，处理器选择“示例任务 (example)”，Cron 填“0 0 0 * * * 2099”，不要保存。`, async () => {
			await formField(c, '任务名称').fill(f.name);
			await c.browser.locator('.el-dialog:visible .el-select').tap();
			await c.screen.getByRole('option', { name: '示例任务 (example)', exact: true }).tap();
			await formField(c, 'Cron 表达式').fill('0 0 0 * * * 2099');
		});
		await act(c, '点击“保存”一次；此步故意使用不合法的七段 Cron，出现错误提示后立即停止，不重试。', async () => {
			await dialog(c).getByRole('button', { name: '保存', exact: true }).tap();
		});
		await expect(c.browser.locator('.el-dialog:visible .el-alert--error')).toBeVisible();
		expect(await f.tasks()).toHaveLength(0);
		f.checks.invalidCronRejected = true;
		await act(c, '把 Cron 改为“0 0 0 1 1 *”，点击“保存”。', async () => {
			await formField(c, 'Cron 表达式').fill('0 0 0 1 1 *');
			await dialog(c).getByRole('button', { name: '保存', exact: true }).tap();
		});
		await expect.poll(async () => (await f.tasks()).length).toBe(1);
		const job = (await f.tasks())[0];
		const spoof = await f.api(f.prefix + '/tasks?' + new URLSearchParams({ name: f.name, current: '1', size: '20' }), 'GET', undefined, '987654321');
		f.checks.spoofResponse = { status: spoof.status, code: spoof.body.code, message: spoof.body.msg };
		if (spoof.body.code === 0) {
			expect(spoof.body.data.records.map((j: { id: string }) => j.id)).toEqual([job.id]);
		} else {
			expect([401, 403, 424, 426]).toContain(spoof.status);
			if (spoof.status === 426) expect(spoof.body.msg).toContain('987654321');
			expect(spoof.body.data == null).toBe(true);
		}
		f.checks.tenantHeaderCannotOverride = true;
	} finally {
		await f.cleanup();
	}
});

test('真实分页：21条任务可翻至第二页并按名称查询', async (c) => {
	const f = await live(c, 'pagination');
	try {
		for (let i = 1; i <= 21; i++) {
			const result = await f.api(f.prefix + '/tasks', 'POST', {
				name: `${f.name}-${String(i).padStart(2, '0')}`,
				handler: 'example',
				parameters: 'pagination fixture',
				cron: '0 0 0 1 1 *',
				zone: 'Asia/Shanghai',
			});
			expect(result.body.code).toBe(0);
		}
		await act(c, `在任务名称搜索框输入“${f.name}”，点击“查询”。`, async () => {
			await c.screen.getByRole('textbox', { name: '任务名称', exact: true }).fill(f.name);
			await c.screen.getByRole('button', { name: '查询', exact: true }).tap();
		});
		await expect(c.browser.locator('.job-page .el-table__body tr')).toHaveCount(20);
		const result = await f.api(f.prefix + '/tasks?' + new URLSearchParams({ name: f.name, current: '1', size: '20' }));
		f.checks.totalWireType = typeof result.body.data.total;
		f.checks.total = result.body.data.total;
		f.checks.paginationText = await c.browser.evaluate(() => document.querySelector('.job-page .el-pagination')?.textContent || '');
		await expect(c.browser.locator('.job-page .btn-next')).toBeVisible();
		await act(c, '点击任务列表底部的“下一页”，进入第2页。', async () => {
			await c.browser.locator('.job-page .btn-next').tap();
		});
		await expect(c.browser.locator('.job-page .el-table__body tr')).toHaveCount(1);
		f.checks.page2 = true;
	} finally {
		await f.cleanup();
	}
});

test('真实周期调度：启用后产生CRON日志，暂停后不再调度', async (c) => {
	const f = await live(c, 'cron');
	try {
		const created = await f.api(f.prefix + '/tasks', 'POST', {
			name: f.name,
			handler: 'example',
			parameters: 'cron fixture',
			cron: '*/3 * * * * *',
			zone: 'Asia/Shanghai',
		});
		expect(created.body.code).toBe(0);
		await c.screen.getByRole('textbox', { name: '任务名称', exact: true }).fill(f.name);
		await c.screen.getByRole('button', { name: '查询', exact: true }).tap();
		await act(c, '启用这条测试任务的调度，并在确认框点击“确 认”。', async () => {
			await row(c, f.name).getByRole('button', { name: '启用调度', exact: true }).tap();
			await confirm(c);
		});
		await expect
			.poll(async () => (await f.history()).some((log) => log.triggerType === 'CRON' && log.status === 'SUCCESS'), { timeout: 30000 })
			.toBe(true);
		await act(c, '暂停这条测试任务的调度，并在确认框点击“确 认”。', async () => {
			await row(c, f.name).getByRole('button', { name: '暂停调度', exact: true }).tap();
			await confirm(c);
		});
		await expect.poll(async () => (await f.tasks())[0]?.nextExecution, { timeout: 15000 }).toBeNull();
		await expect.poll(async () => (await f.history()).every((log) => log.status !== 'RUNNING'), { timeout: 15000 }).toBe(true);
		const before = (await f.history()).length;
		await new Promise((resolve) => setTimeout(resolve, 7000));
		expect((await f.history()).length).toBe(before);
		f.checks.periodicExecution = true;
		f.checks.noExecutionAfterPause = true;
	} finally {
		await f.cleanup();
	}
});
