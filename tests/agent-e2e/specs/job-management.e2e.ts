import { test } from '@e2e-dev/web';
import { expect } from 'e2e';
import { act, confirm, dialog, fixture, formField, makeJob, makeLog, row } from '../support/job';

test('任务列表：分页、名称和状态筛选、重置、切换服务', async (c) => {
	const f = await fixture(c, { jobs: Array.from({ length: 21 }, (_, i) => makeJob(i + 1, { enabled: i === 0 })) });
	try {
		await expect(c.browser.locator('.job-page .el-table__body tr')).toHaveCount(20);
		await act(c, '点击任务列表底部分页的下一页按钮，停在第2页。', async () => {
			await c.browser.locator('.job-page .btn-next').tap();
		});
		await expect(row(c, '隔离任务21')).toBeVisible();
		expect(f.calls.filter((x) => x.path.endsWith('/tasks')).at(-1)?.query.current).toBe('2');
		await act(c, '在任务名称搜索框输入“隔离任务01”，点击“查询”。', async () => {
			await c.screen.getByRole('textbox', { name: '任务名称', exact: true }).fill('隔离任务01');
			await c.screen.getByRole('button', { name: '查询', exact: true }).tap();
		});
		await expect(row(c, '隔离任务01')).toBeVisible();
		await expect(c.browser.locator('.job-page .el-table__body tr')).toHaveCount(1);
		expect(f.calls.filter((x) => x.path.endsWith('/tasks')).at(-1)?.query.current).toBe('1');
		await act(c, '把调度状态筛选选择为“已暂停”，然后点击“查询”。', async () => {
			await c.browser.locator('.status-select .el-select__wrapper').tap();
			await c.screen.getByRole('option', { name: '已暂停', exact: true }).tap();
			await c.screen.getByRole('button', { name: '查询', exact: true }).tap();
		});
		await expect(c.browser.locator('.job-page .el-table__body tr')).toHaveCount(0);
		expect(f.calls.filter((x) => x.path.endsWith('/tasks')).at(-1)?.query.enabled).toBe('false');
		await act(c, '点击“重置”，清空列表筛选。', async () => {
			await c.screen.getByRole('button', { name: '重置', exact: true }).tap();
		});
		await expect(c.browser.locator('.job-page .el-table__body tr')).toHaveCount(20);
		await act(c, '在“所属服务”下拉框选择 service-b，等待任务列表切换。', async () => {
			await c.browser.locator('.service-select .el-select__wrapper').tap();
			await c.screen.getByRole('option', { name: 'service-b', exact: true }).tap();
		});
		await expect(row(c, '乙服务任务')).toBeVisible();
		await expect(row(c, '隔离任务01')).toHaveCount(0);
		expect(f.calls.filter((x) => x.path.endsWith('/tasks')).at(-1)?.path).toContain('/service-b/');
		f.verify();
	} finally {
		f.save('job-list');
	}
});

test('任务表单：必填拦截、取消无提交、保存失败保留输入并重试', async (c) => {
	const f = await fixture(c);
	try {
		await act(c, '点击“新增任务”打开表单。', async () => {
			await c.screen.getByRole('button', { name: '新增任务', exact: true }).tap();
		});
		await act(c, '不填写表单，直接点击弹窗底部“保存”，出现必填提示即停止。', async () => {
			await dialog(c).getByRole('button', { name: '保存', exact: true }).tap();
		});
		await expect(dialog(c).getByText('请填写此项', { exact: true }).first()).toBeVisible();
		expect(f.calls.filter((x) => x.method === 'POST')).toHaveLength(0);
		await act(c, '点击新增任务弹窗的“取消”，关闭表单。', async () => {
			await dialog(c).getByRole('button', { name: '取消', exact: true }).tap();
		});
		await expect(dialog(c)).toHaveCount(0);
		await c.screen.getByRole('button', { name: '新增任务', exact: true }).tap();
		await formField(c, '任务处理器').fill('no-matching-handler');
		await expect(c.screen.getByRole('option', { name: '示例任务 (example)', exact: true })).not.toBeVisible();
		await formField(c, '任务处理器').fill('示例');
		await expect(c.screen.getByRole('option', { name: '示例任务 (example)', exact: true })).toBeVisible();
		await formField(c, '任务处理器').fill('example');
		await expect(c.screen.getByRole('option', { name: '示例任务 (example)', exact: true })).toBeVisible();
		await act(c, '填写任务名称为“表单重试验收”，任务处理器选择“示例任务 (example)”，业务参数填“保留输入”；保持其他默认值，不要保存。', async () => {
			await formField(c, '任务名称').fill('表单重试验收');
			await c.browser.locator('.el-dialog:visible .el-select').tap();
			await c.screen.getByRole('option', { name: '示例任务 (example)', exact: true }).tap();
			await c.browser.locator('.el-dialog:visible textarea').fill('保留输入');
		});
		f.saveFailure(true);
		await act(c, '点击“保存”一次；此步故意返回“隔离保存失败”，看到错误后立即停止，不重试。', async () => {
			await dialog(c).getByRole('button', { name: '保存', exact: true }).tap();
		});
		await expect(dialog(c).getByText('隔离保存失败', { exact: true })).toBeVisible();
		await expect(formField(c, '任务名称')).toHaveValue('表单重试验收');
		await expect(c.browser.locator('.el-dialog:visible textarea')).toHaveValue('保留输入');
		expect(f.calls.filter((x) => x.method === 'POST')).toHaveLength(1);
		f.saveFailure(false);
		await act(c, '再次点击表单“保存”一次，保存成功后停止。', async () => {
			await dialog(c).getByRole('button', { name: '保存', exact: true }).tap();
		});
		await expect(dialog(c)).toHaveCount(0);
		await expect(row(c, '表单重试验收')).toContainText('已暂停');
		expect(f.calls.filter((x) => x.method === 'POST')).toHaveLength(2);
		f.verify();
	} finally {
		f.save('job-form');
	}
});

test('运行中任务：禁止编辑、执行、删除和暂停；运行中日志禁止删除', async (c) => {
	const job = makeJob(1, { enabled: true, running: true });
	const f = await fixture(c, { jobs: [job], logs: [makeLog(1, job, { status: 'RUNNING', finishedAt: null, durationMs: null })] });
	try {
		// 后端拒绝修改已被领取的任务，暂停也要等本次执行结束。
		for (const name of ['编辑任务', '立即执行', '删除', '暂停调度'])
			await expect(row(c, job.name).getByRole('button', { name, exact: true })).toBeDisabled();
		await expect(row(c, job.name)).toContainText('执行中');
		expect(f.calls.filter((x) => x.path.endsWith('/pause'))).toHaveLength(0);
		await act(c, '点击“隔离任务01”的“日志”查看执行记录。', async () => {
			await row(c, job.name).getByRole('button', { name: '日志', exact: true }).tap();
		});
		// 日志现在显示在“执行记录”标签页的表格中。
		const log = c.browser.locator('.job-page .el-table__body tr').filter({ hasText: 'fixture-node' });
		await expect(log.getByRole('button', { name: '删除', exact: true })).toBeDisabled();
		await expect(log).toContainText('执行中');
		expect(f.calls.filter((x) => x.method === 'DELETE')).toHaveLength(0);
		f.verify();
	} finally {
		f.save('job-running');
	}
});

test('只读权限：查询和日志可见，任务操作隐藏', async (c) => {
	const job = makeJob(1);
	const f = await fixture(c, { readonly: true, logs: [makeLog(1, job)] });
	try {
		for (const name of ['新增任务', '编辑任务', '启用调度', '立即执行', '删除'])
			await expect(c.screen.getByRole('button', { name, exact: true })).toHaveCount(0);
		await act(c, '点击“执行记录”，查看日志列表。', async () => {
			await c.screen.getByRole('tab', { name: '执行记录', exact: true }).tap();
		});
		await expect(dialog(c)).toContainText('隔离任务01');
		await expect(dialog(c).getByRole('button', { name: '删除', exact: true })).toHaveCount(0);
		await act(c, '点击执行记录的“执行详情”，查看业务日志。', async () => {
			await dialog(c).getByRole('button', { name: '执行详情', exact: true }).tap();
		});
		await expect(c.screen.getByText('隔离业务日志', { exact: true })).toBeVisible();
		expect(f.calls.every((x) => x.method === 'GET')).toBe(true);
		f.verify();
	} finally {
		f.save('job-readonly');
	}
});

test('日志：失败详情、状态筛选、取消删除、删除失败保留并重试', async (c) => {
	const job = makeJob(1);
	const f = await fixture(c, { logs: [makeLog(1, job, { status: 'FAILED', exception: 'SyntheticFailure: 隔离失败详情' }), makeLog(2, makeJob(2))] });
	try {
		await c.screen.getByRole('tab', { name: '执行记录', exact: true }).tap();
		await act(c, '在执行记录弹窗的“执行状态”筛选中选择“失败”，点击弹窗内“查询”。', async () => {
			await c.browser.locator('.el-dialog:visible .el-form .el-select__wrapper').tap();
			await c.screen.getByRole('option', { name: '失败', exact: true }).tap();
			await dialog(c).getByRole('button', { name: '查询', exact: true }).tap();
		});
		await expect(c.browser.locator('.el-dialog:visible .el-table__body tr')).toHaveCount(1);
		expect(f.calls.filter((x) => x.path.endsWith('/logs')).at(-1)?.query.status).toBe('FAILED');
		await act(c, '点击这条失败记录的“执行详情”。', async () => {
			await dialog(c).getByRole('button', { name: '执行详情', exact: true }).tap();
		});
		await expect(c.screen.getByText('SyntheticFailure: 隔离失败详情', { exact: true })).toBeVisible();
		await c.browser
			.locator('.el-dialog:visible')
			.filter({ hasText: 'SyntheticFailure: 隔离失败详情' })
			.getByRole('button', { name: '关闭此对话框', exact: true })
			.tap();
		await act(c, '点击失败记录的“删除”，在确认框点击“取消”，不要删除。', async () => {
			await dialog(c).getByRole('button', { name: '删除', exact: true }).tap();
			await confirm(c, true);
		});
		expect(f.calls.filter((x) => x.method === 'DELETE')).toHaveLength(0);
		f.deleteFailure(true);
		await act(c, '点击失败记录的“删除”，在确认框点击“确 认”；此步故意提示删除失败，出现后立即停止，不重试。', async () => {
			await dialog(c).getByRole('button', { name: '删除', exact: true }).tap();
			await confirm(c);
		});
		expect(f.calls.filter((x) => x.method === 'DELETE')).toHaveLength(1);
		await expect(c.browser.locator('.el-dialog:visible .el-table__body tr')).toHaveCount(1);
		f.deleteFailure(false);
		await act(c, '重新删除失败记录，在确认框点击“确 认”。', async () => {
			await dialog(c).getByRole('button', { name: '删除', exact: true }).tap();
			await confirm(c);
		});
		await expect(c.browser.locator('.el-dialog:visible .el-table__body tr')).toHaveCount(0);
		expect(f.logs()).toHaveLength(1);
		f.verify();
	} finally {
		f.save('job-logs');
	}
});

test('服务故障：列表错误可见、恢复查询；无处理器时不允许保存', async (c) => {
	const f = await fixture(c, { noHandlers: true });
	try {
		f.offline(true);
		await act(c, '点击页面“查询”一次；出现“隔离服务暂不可用”后停止，不重试。', async () => {
			await c.screen.getByRole('button', { name: '查询', exact: true }).tap();
		});
		await expect(c.browser.locator('.job-page .el-alert')).toContainText('隔离服务暂不可用');
		await expect(c.browser.locator('.job-page .el-table__body tr')).toHaveCount(0);
		f.offline(false);
		await act(c, '点击“查询”一次重新加载任务列表。', async () => {
			await c.screen.getByRole('button', { name: '查询', exact: true }).tap();
		});
		await expect(row(c, '隔离任务01')).toBeVisible();
		await expect(c.browser.locator('.job-page .el-alert')).toHaveCount(0);
		await act(c, '点击“新增任务”，填写任务名称“无处理器验收”，点击“保存”；出现必填提示后停止。', async () => {
			await c.screen.getByRole('button', { name: '新增任务', exact: true }).tap();
			await formField(c, '任务名称').fill('无处理器验收');
			await dialog(c).getByRole('button', { name: '保存', exact: true }).tap();
		});
		await expect(dialog(c).getByText('请填写此项', { exact: true })).toBeVisible();
		expect(f.calls.filter((x) => x.method === 'POST')).toHaveLength(0);
		f.verify();
	} finally {
		f.save('job-unavailable');
	}
});

test('任务表单：拦截超长回填与纯空白，修正后允许边界长度保存', async (c) => {
	const job = makeJob(1, {
		name: '边界校验任务',
		cron: `${Array.from({ length: 60 }, (_, i) => i).join(',')} * * * * *`,
		parameters: 'x'.repeat(10001),
	});
	const f = await fixture(c, { jobs: [job] });
	try {
		await row(c, job.name).getByRole('button', { name: '编辑任务', exact: true }).tap();
		await dialog(c).getByRole('button', { name: '保存', exact: true }).tap();
		await expect(dialog(c).getByText('Cron 表达式不能超过100个字符', { exact: true })).toBeVisible();
		await expect(dialog(c).getByText('业务参数不能超过10000个字符', { exact: true })).toBeVisible();
		expect(f.calls.filter((x) => x.method === 'PUT')).toHaveLength(0);
		await formField(c, '任务名称').fill('   ');
		await formField(c, 'Cron 表达式').fill('0 0 2 * * *');
		await formField(c, '业务参数').fill('');
		await dialog(c).getByRole('button', { name: '保存', exact: true }).tap();
		await expect(dialog(c).getByText('请填写此项', { exact: true })).toBeVisible();
		expect(f.calls.filter((x) => x.method === 'PUT')).toHaveLength(0);
		await formField(c, '任务名称').fill('😀'.repeat(50));
		await dialog(c).getByRole('button', { name: '保存', exact: true }).tap();
		await expect(dialog(c)).toHaveCount(0);
		const writes = f.calls.filter((x) => x.method === 'PUT');
		expect(writes).toHaveLength(1);
		expect(writes[0].body).toMatchObject({ name: '😀'.repeat(50), cron: '0 0 2 * * *', parameters: '' });
		f.verify();
	} finally {
		f.save('job-validation');
	}
});
