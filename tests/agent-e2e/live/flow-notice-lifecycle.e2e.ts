import { test, surfaceOf } from '@e2e-dev/web';
import { expect, credentials } from 'e2e';
import { mkdirSync, writeFileSync } from 'node:fs';
import { resolve } from 'node:path';
import config from '../flow-notice-live.config';

test('真实联调：手动审批删除关联通知且不影响另一待办', async (c) => {
	const dir = resolve(process.env.E2E_EVIDENCE_DIR || '.e2e/notice-live/evidence');
	mkdirSync(dir, { recursive: true });
	const overdue = process.env.E2E_NOTICE_OVERDUE === '1';
	const marker = `通知验收${Date.now().toString().slice(-7)}`;
	const evidence: any = { marker, stages: [], flows: [], checks: [], uiRequests: [], refreshes: [] };
	const save = () => writeFileSync(resolve(dir, 'result.json'), JSON.stringify(evidence, null, 2));
	const stage = (s: string) => {
		evidence.stages.push(s);
		save();
	};
	await c.app.open('/#/login');
	const page = surfaceOf(config.targets[0].engine)!.page();
	page.setDefaultTimeout(15000);
	page.on('response', async (r) => {
		const path = new URL(r.url()).pathname;
		if (path.endsWith('/task/completeTask')) {
			const body = await r.json().catch(() => null);
			evidence.uiRequests.push({ path, status: r.status(), code: body?.code, taskId: r.request().postDataJSON()?.taskId, at: Date.now() });
			save();
		}
		if (path.endsWith('/sysMessage/user/page') && ['', '5'].includes(new URL(r.url()).searchParams.get('size') || '')) {
			evidence.refreshes.push({ at: Date.now(), size: new URL(r.url()).searchParams.get('size') });
		}
		if (path.endsWith('/sysMessage/read') || (r.request().method() === 'DELETE' && path.includes('/sysMessage/'))) {
			evidence.uiRequests.push({ forbidden: true, path });
			save();
		}
	});
	const api = async (url: string, data: any = {}, method = 'get') => {
		const response = await c.browser.evaluate(
			async ({ url, data, method }) => {
				const modulePath = '/src/utils/request.ts';
				const { default: request } = await import(modulePath);
				try {
					const r = await request({
						url,
						method,
						...(method === 'get' && Object.keys(data).length ? { params: data } : method === 'get' ? {} : { data }),
					});
					return { code: r.code, data: r.data, msg: r.msg };
				} catch (error: any) {
					throw new Error(url + ': ' + (error?.msg || error?.message || 'request failed'));
				}
			},
			{ url, data, method }
		);
		expect(response.code).toBe(0);
		return response.data;
	};
	const act = async (prompt: string, fn: () => Promise<any>) => {
		if (process.env.E2E_AGENT === '1') await c.agent.act(prompt);
		else await fn();
	};
	try {
		const account = credentials.user('site');
		await c.browser.locator('input[placeholder="请输入用户名"]').fill(account.username);
		await c.browser.locator('input[type="password"]').fill(account.password);
		await c.screen.getByRole('button', { name: '登 录', exact: true }).tap();
		await expect.poll(async () => !(await c.browser.url()).includes('/login'), { timeout: 30000 }).toBe(true);
		stage('logged-in');
		const me = await api('/admin/user/info');
		const userId = me.userId || me.sysUser?.userId;
		expect(Boolean(userId)).toBe(true);
		const groups = await api('/task/processGroup/list');
		expect(groups.length).toBeGreaterThan(0);
		for (const suffix of ['A', 'B']) {
			const name = marker + suffix;
			const approval = {
				id: 'approval',
				type: 1,
				nodeName: name + '审批',
				assignedType: 5,
				nodeUserList: [],
				multiple: false,
				multipleMode: 1,
				reminderMinutes: suffix === 'A' && overdue ? 1 : 0,
				nobody: { handler: 'TO_PASS', assignedUser: [] },
				refuse: { handler: 'TO_END', nodeId: '' },
				formPerms: { reason: 'R' },
				childNode: {},
			};
			const formRule = [{ type: 'input', field: 'reason', title: '验收事由' }];
			await api(
				'/task/process/create',
				{
					name,
					groupId: groups[0].id,
					logo: 'ele-Document',
					adminList: JSON.stringify([{ id: String(userId), type: 'user', name: '联调管理员' }]),
					remark: '本轮真实通知生命周期验收，保留审查证据',
					settings: '{}',
					formItems: JSON.stringify(formRule),
					formConfig: JSON.stringify({ formType: 10, formRule, formOption: { submitBtn: false, resetBtn: false } }),
					process: JSON.stringify({ id: 'root', type: 0, nodeName: '发起人', nodeUserList: [], formPerms: { reason: 'E' }, childNode: approval }),
				},
				'post'
			);
			const list = await api('/task/combination/group/listGroupWithProcess', { current: 1, size: 1000, name });
			const flow = list.records.find((r: any) => r.name === name);
			expect(Boolean(flow)).toBe(true);
			evidence.flows.push({ name, flowId: flow.flowId });
			save();
			const instance = await api('/task/process-instance/startProcessInstance', { flowId: flow.flowId, paramMap: { reason: marker } }, 'post');
			const tasks = await api('/task/process-instance/queryMineTask', { current: 1, size: 100, processName: name }, 'post');
			const task = tasks.records.find((t: any) => t.processInstanceId === instance);
			expect(Boolean(task)).toBe(true);
			Object.assign(evidence.flows[evidence.flows.length - 1], { instance, taskId: task.taskId });
			save();
		}
		const [a, b] = evidence.flows;
		await api(`/task/workspace/instances/${a.instance}/urge`, {}, 'post');
		const notices = async (unread = true) => {
			const result = await api('/admin/sysMessage/user/page', { current: 1, size: 1000, category: '1', ...(unread ? { readFlag: '0' } : {}) });
			expect(Number(result.total)).toBeLessThan(1000);
			return result.records
				.filter((n: any) => [a.taskId, b.taskId].includes(n.businessId))
				.map((n: any) => ({ id: n.id, title: n.title, taskId: n.businessId, readFlag: n.readFlag }));
		};
		await expect
			.poll(async () => (await notices()).filter((n: any) => n.taskId === a.taskId).length, { timeout: 180000, intervals: [2000] })
			.toBe(overdue ? 3 : 2);
		evidence.before = await notices();
		save();
		expect(evidence.before.filter((n: any) => n.taskId === b.taskId).length).toBe(1);
		stage(overdue ? 'three-types-delivered-unread' : 'todo-and-urge-delivered-unread');
		for (const flow of [a, b]) {
			await c.app.open('/#/flow/task/pending');
			await c.browser.locator('input[placeholder="请输入流程名称"]').fill(flow.name);
			await c.screen.getByRole('button', { name: '查询', exact: true }).tap();
			await act(`在待办表格“${flow.name}”这一行点击“开始处理”，再点击抽屉底部与拒绝、转办并排的“提交”，停在提交审核弹窗，不点击铃铛。`, async () => {
				await page.locator('.el-table__row').filter({ hasText: flow.name }).getByRole('button', { name: '开始处理', exact: true }).click();
				await page.locator('.el-drawer:visible .el-drawer__footer').getByRole('button', { name: '提交', exact: true }).click();
			});
			await expect(c.screen.getByRole('dialog', { name: '提交审核', exact: true })).toBeVisible();
			await act('在提交审核弹窗点击“确定”一次，审批完成后停止，不操作铃铛。', () =>
				page.locator('.el-dialog:visible').getByRole('button', { name: '确定', exact: true }).click()
			);
			await expect.poll(() => evidence.uiRequests.filter((r: any) => r.taskId === flow.taskId && r.code === 0).length).toBe(1);
			await expect.poll(async () => (await notices(false)).filter((n: any) => n.taskId === flow.taskId).length, { timeout: 10000 }).toBe(0);
			const completed = evidence.uiRequests.find((r: any) => r.taskId === flow.taskId);
			await expect.poll(() => evidence.refreshes.some((r: any) => r.at >= completed.at && r.at - completed.at < 4000), { timeout: 4000 }).toBe(true);
			await expect.poll(() => page.locator('.el-table__row').filter({ hasText: flow.name }).count()).toBe(0);
			const remaining = await notices();
			evidence.checks.push({ completed: flow.taskId, remaining });
			save();
			if (flow === a) expect(remaining.filter((n: any) => n.taskId === b.taskId).length).toBe(1);
			await c.browser.locator('.el-icon[title="消息"]').tap();
			await expect.poll(() => page.locator('.content-box-item:visible').filter({ hasText: flow.name }).count()).toBe(0);
			if (flow === a) {
				await expect(c.browser.locator('.content-box-item:visible').filter({ hasText: b.name })).toBeVisible();
				await expect(c.browser.locator('.el-badge__content.is-dot:visible')).toBeVisible();
			}
			await c.app.screenshot();
			await c.browser.locator('.el-icon[title="消息"]').tap();
		}
		expect(evidence.uiRequests.filter((r: any) => r.forbidden)).toHaveLength(0);
		stage('both-completed-no-manual-notice-actions');
	} catch (error) {
		evidence.error = String(error);
		throw error;
	} finally {
		save();
	}
});
