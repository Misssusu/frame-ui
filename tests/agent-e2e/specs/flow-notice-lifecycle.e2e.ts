import { test } from '@e2e-dev/web';
import { expect } from 'e2e';
import { act, setup, type Context } from '../support/flow-version';

async function fixture(c: Context, fail = false) {
	const pending = new Set(['task-A', 'task-B']);
	const notices = ['待办', '催办', '超时提醒', '下一任务待办'].map((kind, index) => ({
		id: `lifecycle-${index}`,
		title: `${kind}自动清理验收`,
		content: '虚构流程消息',
		category: '1',
		businessType: 'FLOW_TASK',
		businessId: index === 3 ? 'task-B' : 'task-A',
		readFlag: '0',
		createTime: '2026-11-03 10:00:00',
	}));
	let completedAt = 0;
	let refreshedAt = 0;
	const f = await setup(c, false, async (route, call) => {
		let data: unknown;
		if (call.path === '/admin/sse/info') data = { enabled: false };
		else if (call.path === '/admin/sysMessage/user/page') {
			const records = notices.filter((notice) => pending.has(notice.businessId));
			data = { records, total: records.length };
			if (completedAt) refreshedAt = Date.now();
		} else if (call.path === '/admin/process-instance/queryMineTask') {
			const records = [...pending].map((taskId) => ({
				taskId,
				processInstanceId: taskId.replace('task', 'instance'),
				flowId: 'leave',
				processName: taskId === 'task-A' ? '旧版A报销' : '新版B报销',
				groupName: '消息生命周期验收',
				rootUserName: '虚构发起人',
				taskName: '审批节点',
				startTime: '2026-11-03 10:00:00',
			}));
			data = { records, total: records.length, current: 1, size: 10 };
		} else if (call.path === '/admin/task/completeTask' && call.method === 'POST') {
			const body = call.body as { taskId: string; paramMap: Record<string, unknown>; formData: { amount: string } };
			expect([...pending]).toContain(body.taskId);
			expect(body.paramMap).toEqual({ approve_approve_condition: true });
			expect(body.formData.amount).toBe(body.taskId === 'task-A' ? '100' : '200');
			if (fail) {
				await route.fulfill({ json: { code: 1, msg: '模拟审批失败，任务尚未处理' } });
				return true;
			}
			pending.delete(body.taskId);
			completedAt = Date.now();
			refreshedAt = 0;
			data = true;
		} else return false;
		await route.fulfill({ json: { code: 0, data } });
		return true;
	});
	return {
		...f,
		pending,
		refreshDelay: () => (refreshedAt ? refreshedAt - completedAt : -1),
		verifyLifecycle() {
			expect(f.unexpected).toEqual([]);
			expect(f.calls.filter((call) => call.path === '/admin/sysMessage/read' || call.method === 'DELETE')).toHaveLength(0);
		},
	};
}

async function openApproval(c: Context, name: string) {
	await act(
		c,
		`从待办表格中找到“${name}”，点击该行“开始处理”，再点击审批抽屉最底部、与“拒绝”和“转办”并排的“提交”，停在“提交审核”确认框。不要点击铃铛，不要点确定。`,
		async () => {
			await c.browser.locator('.el-table__row').filter({ hasText: name }).getByRole('button', { name: '开始处理', exact: true }).tap();
			await c.browser.locator('.el-drawer:visible .el-drawer__footer').getByRole('button', { name: '提交', exact: true }).tap();
		}
	);
	await expect(c.screen.getByRole('dialog', { name: '提交审核', exact: true })).toBeVisible();
}

async function confirmApproval(c: Context, fail = false) {
	await act(
		c,
		fail
			? '在“提交审核”框点击“确定”一次。此步骤故意返回审批失败，出现失败后停止，不重试、不操作铃铛。'
			: '在“提交审核”框点击“确定”一次，提交后停止，不操作铃铛或其他任务。',
		() => c.screen.getByRole('dialog', { name: '提交审核', exact: true }).getByRole('button', { name: '确定', exact: true }).tap()
	);
	await expect(c.browser.locator('.el-dialog:visible')).toHaveCount(0);
}

test('任务消息生命周期：手动审批立即移除关联提醒，保留其他任务直到处理', async (c) => {
	const f = await fixture(c);
	try {
		await expect(c.browser.locator('.el-badge__content.is-dot:visible')).toBeVisible();
		await openApproval(c, '旧版A报销');
		await confirmApproval(c);
		await expect.poll(f.refreshDelay, { timeout: 4000 }).toBeGreaterThanOrEqual(0);
		expect(f.refreshDelay()).toBeLessThan(4000);
		await expect(c.browser.locator('.el-table__row').filter({ hasText: '旧版A报销' })).toHaveCount(0);
		await expect(c.browser.locator('.el-badge__content.is-dot:visible')).toBeVisible();
		await c.browser.locator('.el-icon[title="消息"]').tap();
		await expect(c.browser.locator('.content-box-item')).toHaveCount(1);
		await expect(c.screen.getByText('下一任务待办自动清理验收', { exact: true })).toBeVisible();
		await c.app.screenshot();
		await c.browser.locator('.el-icon[title="消息"]').tap();
		await openApproval(c, '新版B报销');
		await confirmApproval(c);
		await expect(c.browser.locator('.el-badge__content.is-dot:visible')).toHaveCount(0);
		expect(f.pending.size).toBe(0);
		expect(f.calls.filter((call) => call.path === '/admin/task/completeTask')).toHaveLength(2);
		f.verifyLifecycle();
		await c.app.screenshot();
	} finally {
		f.save('notice-lifecycle-success');
	}
});

test('任务消息生命周期：审批失败保留任务和未读提醒', async (c) => {
	const f = await fixture(c, true);
	try {
		await openApproval(c, '旧版A报销');
		await confirmApproval(c, true);
		await expect(c.browser.locator('.el-table__row').filter({ hasText: '旧版A报销' })).toBeVisible();
		await expect(c.browser.locator('.el-badge__content.is-dot:visible')).toBeVisible();
		await c.browser.locator('.el-icon[title="消息"]').tap();
		await expect(c.browser.locator('.content-box-item')).toHaveCount(4);
		expect(f.calls.filter((call) => call.path === '/admin/task/completeTask')).toHaveLength(1);
		f.verifyLifecycle();
		await c.app.screenshot();
	} finally {
		f.save('notice-lifecycle-failure');
	}
});
