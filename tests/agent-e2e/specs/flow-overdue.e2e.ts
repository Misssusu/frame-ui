import { test } from '@e2e-dev/web';
import { expect } from 'e2e';
import { act, setup, type Context } from '../support/flow-version';
import { workspace } from '../support/flow-workspace';

async function openReminder(c: Context) {
	await c.browser.locator('[data-testid="flow-step-3"]').tap();
	await c.browser.locator('.node-wrap-box .content').filter({ hasText: '虚构审批人' }).tap();
	await c.screen.getByRole('tab', { name: '事件通知', exact: true }).tap();
}
async function restore(c: Context) {
	await c.screen.getByRole('button', { name: '设计草稿箱', exact: true }).tap();
	await c.browser.locator('tr').filter({ hasText: '草稿验收' }).getByRole('button', { name: '恢复', exact: true }).tap();
	await openReminder(c);
}

test('超时配置：开启、边界、草稿回显与关闭', async (c) => {
	const f = await workspace(c);
	// 旧草稿 fixture 仅供保存协议测试；补齐真实节点编辑器必需的审批策略。
	const seed = f.drafts.get('design-seed')!;
	const payload = JSON.parse(String(seed.payload));
	payload.process.childNode.nobody = { handler: 'TO_PASS', assignedUser: [] };
	payload.process.childNode.refuse = { handler: 'TO_END', nodeId: '' };
	payload.process.childNode.formPerms = {};
	f.drafts.set('design-seed', { ...seed, payload: JSON.stringify(payload) });
	const input = c.screen.getByRole('spinbutton', { name: '超时提醒', exact: true });
	const close = () => c.screen.getByRole('button', { name: '关闭此对话框', exact: true }).tap();
	const saved = () => JSON.parse(String(f.drafts.get('design-seed')?.payload)).process.childNode;
	try {
		await c.app.open('/#/flow/create/all');
		await restore(c);
		await expect(input).toHaveValue('60');
		await act(c, '将“超时提醒”数值改为120，点击抽屉右上角关闭按钮，再点击页面底部“保存草稿”一次。不要发布流程。', async () => {
			await input.fill('120');
			await close();
			await c.screen.getByRole('button', { name: '保存草稿', exact: true }).tap();
		});
		await expect.poll(() => saved().reminderMinutes).toBe(120);
		expect(saved().eventConfig).toBe('');
		await c.browser.reload();
		await restore(c);
		await expect(input).toHaveValue('120');
		// 时序敏感的非法输入由驱动执行，断言组件提交的是范围内整数。
		for (const value of ['-1', '1.5', '525601']) {
			const revision = Number(f.drafts.get('design-seed')?.revision);
			await input.fill(value);
			await close();
			await c.screen.getByRole('button', { name: '保存草稿', exact: true }).tap();
			await expect.poll(() => Number(f.drafts.get('design-seed')?.revision)).toBe(revision + 1);
			await openReminder(c);
			const actual = Number(saved().reminderMinutes);
			expect(Number.isInteger(actual) && actual >= 0 && actual <= 525600).toBe(true);
		}
		await act(c, '将“超时提醒”设为0关闭提醒，关闭抽屉，再点击“保存草稿”一次。不要发布。', async () => {
			await input.fill('0');
			await close();
			await c.screen.getByRole('button', { name: '保存草稿', exact: true }).tap();
		});
		await expect.poll(() => saved().reminderMinutes).toBe(0);
		await c.browser.reload();
		await restore(c);
		await expect(input).toHaveValue('0');
		expect(f.calls.filter((call) => /process\/create|startProcessInstance/.test(call.path))).toHaveLength(0);
		f.verify();
	} finally {
		f.save('overdue-config');
	}
});

for (const unavailable of [false, true]) {
	test(`超时消息：${unavailable ? '任务失效提示' : '打开对应审批并标记已读'}`, async (c) => {
		let read = false;
		const f = await setup(c, false, async (route, call) => {
			if (call.path === '/admin/sysMessage/user/page') {
				const records =
					read && call.query.readFlag === '0'
						? []
						: [
								{
									id: 'overdue-1',
									category: '1',
									title: '超时提醒：隔离财务审批',
									content: '请处理审批',
									businessType: 'FLOW_TASK',
									businessId: 'task-A',
									readFlag: read ? '1' : '0',
									createTime: '2026-10-14 10:00:00',
								},
						  ];
				await route.fulfill({ json: { code: 0, data: { records, total: records.length } } });
				return true;
			}
			if (call.path === '/admin/sysMessage/read') {
				read = true;
				await route.fulfill({ json: { code: 0, data: true } });
				return true;
			}
			if (unavailable && call.path === '/admin/task/queryTask') {
				await route.fulfill({ json: { code: 1, msg: '任务已结束或已转交，无法办理' } });
				return true;
			}
			return false;
		});
		try {
			await expect(c.screen.getByText('旧版A报销', { exact: true })).toBeVisible();
			const action = () =>
				act(
					c,
					'点击顶部消息铃铛，再点击“超时提醒：隔离财务审批”一次。出现审批表单或“任务已结束或已转交，无法办理”即停止，不重试、不提交审批。',
					async () => {
						await c.browser.locator('.el-icon[title="消息"]').tap();
						await c.browser.locator('.content-box-item').filter({ hasText: '超时提醒：隔离财务审批' }).tap();
					}
				);
			if (unavailable) {
				await Promise.all([action(), expect(c.screen.getByText('任务已结束或已转交，无法办理', { exact: true })).toBeVisible({ timeout: 180000 })]);
				await expect(c.browser.locator('.el-drawer:visible')).toHaveCount(0);
			} else {
				await action();
				await expect(c.browser.locator('input[placeholder="报销金额"]')).toHaveValue('100');
			}
			expect(f.calls.filter((call) => call.path === '/admin/task/queryTask').map((call) => call.query.taskId)).toEqual(['task-A']);
			expect(f.calls.filter((call) => call.path === '/admin/sysMessage/read')).toHaveLength(1);
			f.verify();
		} finally {
			f.save(unavailable ? 'overdue-unavailable' : 'overdue-message');
		}
	});
}
