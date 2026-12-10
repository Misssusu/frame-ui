import type { Browser, WebRoute } from '@e2e-dev/web';
import { expect, type JsonValue, type TestFixtures } from 'e2e';
import { mkdirSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';

export type Context = TestFixtures & { browser: Browser };
export type Call = { path: string; method: string; query: Record<string, string>; body: unknown };
export const missingMessage = '流程定义 leave:1:fixture 缺少节点版本快照，请先核对并迁移存量配置';

export async function setup(
	context: Context,
	missing = false,
	extra?: (route: WebRoute, call: Call) => Promise<boolean>,
	pagePath = '/#/flow/task/pending'
) {
	const { app, browser } = context;
	const calls: Call[] = [];
	const unexpected: string[] = [];
	const records = ['A', 'B'].map((version) => ({
		taskId: `task-${version}`,
		processInstanceId: `instance-${version}`,
		flowId: 'leave',
		processName: `${version === 'A' ? '旧版A' : '新版B'}报销`,
		groupName: '版本隔离验收',
		rootUserName: '虚构发起人',
		taskName: '审批节点',
		startTime: '2026-10-13 10:00:00',
		taskCreateTime: '2026-10-13 10:00:00',
	}));
	const json = (route: WebRoute, data: JsonValue) => route.fulfill({ json: { code: 0, data } });
	const origin = new URL(process.env.E2E_BASE_URL || 'http://127.0.0.1:8888').origin;
	await browser.route(`${origin}/api/**`, async (route) => {
		const request = route.request;
		const url = new URL(request.url);
		const path = url.pathname.replace(/^\/api/, '');
		let body: unknown = request.postData || null;
		try {
			body = JSON.parse(request.postData || 'null');
		} catch {
			/* retain diagnostic */
		}
		const call = { path, method: request.method, query: Object.fromEntries(url.searchParams), body };
		calls.push(call);
		if (extra && (await extra(route, call))) return;
		if (path === '/admin/user/info')
			return json(route, {
				userId: 987001,
				username: '版本验收用户',
				name: '版本验收用户',
				tenantId: 987001,
				tenantName: '隔离租户',
				roleList: [],
				permissions: [],
				deptList: [],
				deptId: 987001,
			});
		if (path === '/admin/menu')
			return json(route, [
				{
					id: 'flow-pending',
					path: '/flow/task/pending',
					name: 'flow-pending',
					meta: { title: '版本隔离待办', isKeepAlive: false, isHide: false, icon: 'ele-List' },
				},
			]);
		if (path === '/admin/token/check_token') return json(route, { expiresAt: '2099-01-01T00:00:00Z' });
		if (path === '/admin/system/config') return json(route, { site: { title: '版本隔离验收' }, i18n: {} });
		if (path === '/admin/tenant/user-tenant') return json(route, [{ id: 987001, name: '隔离租户' }]);
		if (path === '/admin/sysMessage/user/page') return json(route, { records: [], total: 0 });
		if (path === '/admin/process-instance/queryMineTask') return json(route, { records, total: 2, current: 1, size: 10 });
		if (path === '/admin/process-instance/formatStartNodeShow') return json(route, []);
		if (path === '/admin/task/queryTask') {
			if (missing) return route.fulfill({ json: { code: 1, msg: missingMessage } });
			const id = url.searchParams.get('taskId');
			if (!['task-A', 'task-B'].includes(id || '')) {
				unexpected.push(`unexpected taskId: ${id}`);
				return route.fulfill({ status: 400, json: { code: 1, msg: '未知任务' } });
			}
			const version = id === 'task-A' ? 'A' : 'B';
			return json(route, {
				taskId: id,
				nodeId: 'approve',
				processInstanceId: `instance-${version}`,
				delegateAgain: false,
				delegationTask: false,
				canAddSign: false,
				participantUserIds: [],
				process: '{}',
				node: { id: 'approve', name: '审批节点' },
				formItems: JSON.stringify([
					{ type: 'input', field: 'amount', title: '报销金额', props: { placeholder: '报销金额' } },
					{
						type: 'div',
						children: [
							{ type: 'input', field: 'memo', title: '原有嵌套备注', props: { placeholder: '原有嵌套备注' } },
							{ type: 'input', field: 'extra', title: '新版专属字段', props: { placeholder: '新版专属字段' } },
						],
					},
				]),
				formData: { amount: version === 'A' ? '100' : '200', memo: `版本${version}原有备注`, extra: '新版字段值' },
				formConfig: null,
				formPerms: { amount: version === 'A' ? 'R' : 'E', memo: 'E', extra: version === 'A' ? 'H' : 'E' },
			});
		}
		unexpected.push(`${request.method} ${path}`);
		return route.fulfill({ status: 501, json: { code: 1, msg: '未声明的隔离接口' } });
	});
	await browser.route('**/__flow_e2e_bootstrap', (route) =>
		route.fulfill({
			headers: { 'content-type': 'text/html' },
			body: '<html><body>隔离会话</body></html>',
		})
	);
	await app.open('/__flow_e2e_bootstrap');
	await browser.evaluate(() => {
		sessionStorage.clear();
		localStorage.clear();
		document.cookie = 'token=flow-version-fixture; path=/';
		document.cookie = 'tenantId=987001; path=/';
		sessionStorage.setItem('frame-ai-ui:token', JSON.stringify('flow-version-fixture'));
		return true;
	});
	await app.open(pagePath);
	return {
		calls,
		unexpected,
		verify() {
			expect(unexpected).toEqual([]);
			expect(calls.filter((c) => /completeTask|resubmitTask|addSign|setAssignee/.test(c.path))).toHaveLength(0);
		},
		save(name: string) {
			const dir = process.env.E2E_EVIDENCE_DIR || '.e2e/flow-version-evidence';
			mkdirSync(dir, { recursive: true });
			writeFileSync(join(dir, `${name}-requests.json`), JSON.stringify({ calls, unexpected }, null, 2));
		},
	};
}

export async function act(context: Context, instruction: string, deterministic: () => Promise<void>) {
	if (process.env.E2E_AGENT === '1') await context.agent.act(instruction);
	else await deterministic();
}
