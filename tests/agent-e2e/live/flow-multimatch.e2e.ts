import { test, surfaceOf } from '@e2e-dev/web';
import { credentials, expect } from 'e2e';
import { mkdirSync, writeFileSync } from 'node:fs';
import { resolve } from 'node:path';
import config from '../flow-multimatch-live.config';

const cases = ['multi', 'one', 'fallback', 'single', 'empty', 'nested', 'reject', 'parallel', 'singleReject'] as const;
for (const scenario of cases)
	test(`包容网关真实联调：${scenario}`, async (c) => {
		const dir = resolve(process.env.E2E_EVIDENCE_DIR || '.e2e/multimatch/evidence', scenario);
		mkdirSync(dir, { recursive: true });
		const name = `包容${cases.indexOf(scenario)}${Date.now().toString().slice(-6)}`;
		const evidence: any = { name, scenario, stages: [], calls: [], checks: [] };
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
			if (/\/(startProcessInstance|completeTask|resubmitTask|create)$/.test(path) && r.request().method() === 'POST') {
				const body = await r.json().catch(() => null);
				evidence.calls.push({ url: path, method: 'post', request: r.request().postDataJSON(), response: body, source: 'browser-network' });
				save();
			}
		});
		const account = credentials.user('site');
		const act = async (instruction: string, fn: () => Promise<any>) => {
			if (process.env.E2E_AGENT === '1') await c.agent.act(instruction);
			else await fn();
		};
		const api = async (url: string, data?: any, method = 'post') => {
			const response = await c.browser.evaluate(
				async ({ url, data, method }) => {
					const mod = '/src/utils/request.ts';
					const { default: request } = await import(mod);
					const r = await request({ url, method, ...(method === 'get' ? { params: data } : { data }) });
					return { code: r.code, data: r.data, msg: r.msg };
				},
				{ url, data, method }
			);
			evidence.calls.push({ url, method, request: data, response });
			save();
			expect(response.code).toBe(0);
			return response.data;
		};
		try {
			await c.browser.locator('input[placeholder="请输入用户名"]').fill(account.username);
			await c.browser.locator('input[type="password"]').fill(account.password);
			await c.screen.getByRole('button', { name: '登 录', exact: true }).tap();
			await expect.poll(async () => (await c.browser.url()).includes('/login'), { timeout: 30000 }).toBe(false);
			stage('logged-in');
			const approval = (id: string) => ({
				id,
				type: 1,
				nodeName: `审批${id}`,
				assignedType: 5,
				nodeUserList: [],
				multiple: false,
				multipleMode: 1,
				nobody: { handler: 'TO_PASS', assignedUser: [] },
				refuse: { handler: 'TO_START', nodeId: '' },
				formPerms: { amount: 'R' },
				childNode: {},
			});
			const branch = (id: string, expressionText: string | undefined, childNode: any) => ({
				id,
				type: 3,
				nodeName: expressionText ? id : '其他情况',
				priorityLevel: id === 'ca' ? 1 : id === 'cb' ? 2 : 3,
				conditionType: expressionText ? 1 : 0,
				ruleName: expressionText ? id : undefined,
				expressionText,
				conditionList: [],
				childNode,
			});
			let b: any = approval('b');
			if (scenario === 'empty') b = {};
			if (scenario === 'nested')
				b = {
					id: 'inner',
					type: 4,
					nodeName: '内层条件',
					multiMatch: true,
					conditionNodes: [branch('ci', 'amount > 100', approval('b1')), branch('cj', undefined, approval('b2'))],
					childNode: {},
				};
			const gateway: any = {
				id: 'gw',
				type: scenario === 'parallel' ? 5 : 4,
				nodeName: '条件分支',
				conditionNodes: [branch('ca', 'amount > 100', approval('a')), branch('cb', 'amount > 150', b), branch('cc', undefined, approval('other'))],
				childNode: approval('after'),
			};
			if (scenario === 'parallel') gateway.conditionNodes = gateway.conditionNodes.slice(0, 2);
			const file = resolve(dir, 'flow.json');
			writeFileSync(
				file,
				JSON.stringify({
					version: 1,
					name,
					remark: '包容网关 E2E 测试，请保留审查证据',
					formConfig: {
						formType: 10,
						formRule: [{ type: 'inputNumber', field: 'amount', title: '金额', value: 200 }],
						formOption: { submitBtn: false, resetBtn: false },
					},
					process: { id: 'root', type: 0, nodeName: '发起人', formPerms: { amount: 'E' }, nodeUserList: [], childNode: gateway },
				})
			);
			await c.app.open('/#/flow/group/index');
			await expect(c.screen.getByRole('button', { name: '导入流程', exact: true })).toBeVisible();
			await c.browser.locator('input[accept=".json,application/json"]').setInputFiles(file);
			await expect(c.browser.locator('input[placeholder="请输入流程名称"]')).toHaveValue(name);
			stage('imported');
			const group = page.locator('.flow-info-form .el-select');
			await group.click();
			await page.locator('.el-select-dropdown:visible .el-select-dropdown__item').first().click();
			await c.browser.locator('.admin-selector button').tap();
			const dialog = page.locator('.el-dialog:visible');
			await dialog.locator('input').first().fill(String(account.username));
			await dialog
				.locator('label.el-checkbox')
				.filter({ hasText: String(account.username) })
				.first()
				.click();
			await dialog.getByRole('button', { name: /确.*定|确.*认/ }).click();
			const icon = resolve(dir, 'test-icon.png');
			writeFileSync(icon, Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jRZkAAAAASUVORK5CYII=', 'base64'));
			await c.browser.locator('input[type=file]').first().setInputFiles(icon);
			await expect.poll(() => page.locator('.logo-uploader img').count()).toBe(1);

			await c.browser.locator('[data-testid="flow-step-3"]').tap();
			if (scenario !== 'parallel') {
				const switchNode = page.locator('.branch-box').first().locator(':scope > .el-switch');
				expect(await switchNode.locator('input').getAttribute('aria-checked')).toBe('false');
				if (process.env.E2E_EXTRA_UI === '1') {
					evidence.switchStyle = await switchNode.evaluate((el) => ({
						position: getComputedStyle(el).position,
						rect: el.getBoundingClientRect().toJSON(),
					}));
					evidence.singleLight = await switchNode.evaluate((el) => ({
						text: el.textContent,
						core: getComputedStyle(el.querySelector('.el-switch__core')!).backgroundColor,
					}));
				}
				if (!['single', 'singleReject'].includes(scenario)) {
					await act('在最外层“添加条件”右侧点击“单选”开关一次，将它改为“多选”，然后停止。不要修改内层条件。', async () => switchNode.click());
					expect(await switchNode.locator('input').getAttribute('aria-checked')).toBe('true');
					expect(await page.locator('.branch-box').first().locator(':scope > .col-box > .condition-node .priority-title').count()).toBe(0);
					if (process.env.E2E_EXTRA_UI === '1') {
						evidence.multiLight = await switchNode.evaluate((el) => ({
							text: el.textContent,
							core: getComputedStyle(el.querySelector('.el-switch__core')!).backgroundColor,
						}));
						await switchNode.click();
						expect(await page.locator('.branch-box').first().locator(':scope > .col-box > .condition-node .priority-title').count()).toBe(3);
						await switchNode.click();
						await page.evaluate(() => document.documentElement.classList.add('dark'));
						evidence.multiDark = await switchNode.evaluate((el) => ({
							text: el.textContent,
							core: getComputedStyle(el.querySelector('.el-switch__core')!).backgroundColor,
						}));
						await page.evaluate(() => document.documentElement.classList.remove('dark'));
						stage('toggle-roundtrip-and-theme-dom');
					}
				}
			}
			await c.screen.getByRole('button', { name: '发布流程', exact: true }).tap();
			await expect(c.browser.locator('.flow-validation-dialog .icon-success')).toBeVisible();
			await page.locator('.flow-validation-dialog:visible .el-result__extra button').click();
			await expect.poll(async () => (await c.browser.url()).includes('/flow/list/index'), { timeout: 30000 }).toBe(true);
			stage('published');
			const list = await api('/task/combination/group/listGroupWithProcess', { current: 1, size: 1000 }, 'get');
			const flow = list.records.find((x: any) => x.name === name);
			expect(Boolean(flow)).toBe(true);
			evidence.flowId = flow.flowId;
			save();
			const detail = await api('/task/process/getDetail', { flowId: flow.flowId }, 'get');
			const readback = JSON.parse(detail.process).childNode;
			expect(Boolean(readback.multiMatch)).toBe(!['single', 'parallel', 'singleReject'].includes(scenario));
			const amount = scenario === 'fallback' ? 1 : scenario === 'one' ? 120 : 200;
			await c.app.open(`/#/flow/list/index?flowId=${flow.flowId}`);
			await expect(c.browser.locator('.el-drawer:visible input')).toBeVisible();
			await c.browser.locator('.el-drawer:visible input').fill(String(amount));
			await act(`在“发起流程”抽屉中点击“提交”一次，等待提交完成后停止。`, async () =>
				page.locator('.el-drawer:visible').getByRole('button', { name: '提交', exact: true }).click()
			);
			await expect
				.poll(
					() =>
						evidence.calls.filter((x: any) => x.source === 'browser-network' && x.url.endsWith('/startProcessInstance') && x.response?.code === 0)
							.length,
					{ timeout: 30000 }
				)
				.toBe(1);
			const started = evidence.calls.find((x: any) => x.source === 'browser-network' && x.url.endsWith('/startProcessInstance'));
			expect(started.request.paramMap.amount).toBe(amount);
			const instance = started.response.data;
			evidence.instance = instance;
			stage('started');
			const tasks = async () =>
				(await api('/task/process-instance/queryMineTask', { current: 1, size: 100, processName: name })).records.filter(
					(t: any) => t.processInstanceId === instance
				);
			const check = async (keys: string[]) => {
				const t = await tasks();
				evidence.checks.push({ expected: keys, actual: t.map((x: any) => x.nodeId) });
				save();
				expect(t.map((x: any) => x.nodeId).sort()).toEqual([...keys].sort());
				return t;
			};
			const complete = async (key: string, agree = true) => {
				const t = (await tasks()).find((x: any) => x.nodeId === key);
				expect(Boolean(t)).toBe(true);
				await c.app.open('/#/flow/task/pending');
				await c.browser.locator('input[placeholder="请输入流程名称"]').fill(name);
				await c.screen.getByRole('button', { name: '查询', exact: true }).tap();
				const row = page
					.locator('.el-table__body-wrapper .el-table__row')
					.filter({ hasText: name })
					.filter({ hasText: `审批${key}` });
				await row.getByRole('button', { name: '开始处理' }).click();
				await expect(c.browser.locator('.el-drawer:visible')).toBeVisible();
				await page
					.locator('.el-drawer:visible')
					.getByRole('button', { name: agree ? '提交' : '拒绝', exact: true })
					.click();
				const before = evidence.calls.filter((x: any) => x.source === 'browser-network' && x.url.endsWith('/completeTask')).length;
				await act(`在当前审核弹窗中点击“确定”一次，完成${agree ? '同意' : '拒绝'}审批，然后停止。`, async () =>
					page.locator('.el-dialog:visible').getByRole('button', { name: '确定', exact: true }).click()
				);
				await expect
					.poll(() => evidence.calls.filter((x: any) => x.source === 'browser-network' && x.url.endsWith('/completeTask')).length, { timeout: 30000 })
					.toBe(before + 1);
				const call = evidence.calls.filter((x: any) => x.source === 'browser-network' && x.url.endsWith('/completeTask')).at(-1);
				expect(call.response.code).toBe(0);
				expect(call.request.taskId).toBe(t.taskId);
				expect(call.request.paramMap[`${key}_approve_condition`]).toBe(agree);
			};
			let keys =
				scenario === 'fallback'
					? ['other']
					: ['single', 'singleReject', 'empty', 'one'].includes(scenario)
					? ['a']
					: scenario === 'nested'
					? ['a', 'b1']
					: ['a', 'b'];
			await check(keys);
			await c.app.open('/#/flow/task/pending');
			await c.browser.locator('input[placeholder="请输入流程名称"]').fill(name);
			await c.screen.getByRole('button', { name: '查询', exact: true }).tap();
			await expect.poll(() => page.locator('.el-table__body-wrapper .el-table__row').count()).toBe(keys.length);
			stage('ui-tasks-match');
			if (scenario === 'reject' || scenario === 'parallel' || scenario === 'singleReject') {
				await complete('a', false);
				const root = await check(['root']);
				await c.app.open('/#/flow/task/started');
				await c.browser.locator('input[placeholder="请输入流程名称"]').fill(name);
				await c.screen.getByRole('button', { name: '查询', exact: true }).tap();
				const row = page.locator('.el-table__body-wrapper .el-table__row').filter({ hasText: name });
				await row.getByRole('button', { name: '重新提交', exact: true }).click();
				await expect(c.browser.locator('.el-drawer:visible input')).toBeVisible();
				await c.browser.locator('.el-drawer:visible input').fill(String(amount));
				await act('在重新提交抽屉中点击“提交”一次，等待重新提交成功后停止。', async () =>
					page.locator('.el-drawer:visible').getByRole('button', { name: '提交', exact: true }).click()
				);
				await expect
					.poll(() => evidence.calls.filter((x: any) => x.source === 'browser-network' && x.url.endsWith('/resubmitTask')).length, { timeout: 30000 })
					.toBe(1);
				const resubmit = evidence.calls.find((x: any) => x.source === 'browser-network' && x.url.endsWith('/resubmitTask'));
				expect(resubmit.response.code).toBe(0);
				expect(resubmit.request.taskId).toBe(root[0].taskId);
				stage('ui-resubmitted');
				await check(keys);
				stage('reject-resubmit-ok');
			}
			for (const key of keys) {
				await complete(key);
				await check(key === keys.at(-1) ? ['after'] : keys.slice(keys.indexOf(key) + 1));
			}
			await complete('after');
			await check([]);
			stage('finished-once');
		} catch (e) {
			evidence.error = String(e);
			if (evidence.stages.includes('logged-in')) evidence.visibleText = (await page.locator('body').innerText()).slice(-5000);
			throw e;
		} finally {
			save();
		}
	});
