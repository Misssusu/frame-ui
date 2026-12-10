import { test } from '@e2e-dev/web';
import { expect } from 'e2e';
import { act, setup } from '../support/flow-version';

test('自动化执行记录：执行中可取消，取消前提示停止时间，已取消可重新执行', async (c) => {
	const runs = [
		{ id: 'run-1', name: '隔离日报', executor: '测试用户', trigger_type: 'MANUAL', status: 'RUNNING' },
		{ id: 'run-2', name: '隔离周报', executor: '测试用户', trigger_type: 'MANUAL', status: 'CANCELLED' },
	];
	const f = await setup(
		c,
		false,
		async (route, call) => {
			const ok = async (data: unknown) => {
				await route.fulfill({ headers: { 'content-type': 'application/json' }, body: JSON.stringify({ code: 0, data }) });
				return true;
			};
			if (call.path === '/admin/user/info')
				return ok({
					userId: 987001,
					username: '自动化测试用户',
					name: '自动化测试用户',
					tenantId: 987001,
					roleList: [],
					permissions: ['knowledge_automation_view', 'knowledge_automation_run'],
					deptList: [],
					deptId: 987001,
				});
			if (call.path === '/admin/menu')
				return ok([
					{
						id: 'automation',
						path: '/knowledge/automation/index',
						name: 'automation',
						meta: { title: '自动化任务', isKeepAlive: false, isHide: false, icon: 'ele-List' },
					},
				]);
			// 单体与微服务模式下接口前缀不同（/admin 或 /knowledge），按后缀匹配。
			if (call.path.endsWith('/automation/page')) return ok({ records: [], total: 0 });
			if (call.path.endsWith('/automation/history')) return ok({ records: runs, total: runs.length });
			if (call.path.endsWith('/automation/history/run-1/cancel') && call.method === 'POST') {
				runs[0].status = 'CANCELLED';
				return ok(null);
			}
			return false;
		},
		'/#/knowledge/automation/index'
	);
	const row = (name: string) => c.browser.locator('.el-table__body tr').filter({ hasText: name });
	try {
		await act(c, '切换到“执行历史”标签页。', async () => {
			await c.screen.getByRole('tab', { name: '执行历史', exact: true }).tap();
		});
		await expect(row('隔离周报').getByRole('button', { name: '重新执行', exact: true })).toBeVisible();
		await expect(row('隔离周报').getByRole('button', { name: '取消执行', exact: true })).toHaveCount(0);
		await expect(row('隔离日报').getByRole('button', { name: '重新执行', exact: true })).toHaveCount(0);
		await act(c, '点击“隔离日报”的“取消执行”。', async () => {
			await row('隔离日报').getByRole('button', { name: '取消执行', exact: true }).tap();
		});
		await expect(c.browser.locator('.el-message-box:visible')).toContainText('几秒内停止');
		await act(c, '在确认框点击“确 认”。', async () => {
			await c.browser.locator('.el-message-box:visible .el-message-box__btns button:last-child').tap();
		});
		await expect(c.browser.locator('.el-message:visible')).toContainText('已取消执行');
		await expect(row('隔离日报').getByRole('button', { name: '重新执行', exact: true })).toBeVisible();
		expect(f.calls.filter((x) => x.path.endsWith('/cancel') && x.method === 'POST')).toHaveLength(1);
		f.verify();
	} finally {
		f.save('automation-cancel');
	}
});
