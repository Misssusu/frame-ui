import { test } from '@e2e-dev/web';
import { expect } from 'e2e';
import { act, setup } from '../support/knowledge-i18n';

test('使用中的变量：未绑定可存草稿，阻断试运行发布，绑定后恢复', { timeout: 480000 }, async (context) => {
	const fixture = await setup(context, 'aiFlow');
	const { screen, browser, app } = context;
	await expect(screen.getByRole('textbox', { name: '业务名称', exact: true })).toBeVisible();
	let state = await browser.evaluate(async () => {
		const modulePath = '/src/views/knowledge/aiFlow/nodes/nodeTypes.ts';
		const { getNodeConfig } = await import(modulePath);
		const make = (type: string, id: string, x: number) => ({ ...getNodeConfig(type), id, name: id, x, y: 150 });
		return {
			nodes: [
				{
					...make('start', 'source', 100),
					inputParams: [{ name: '用户问题', type: 'query', inputType: 'input' }],
					outputParams: [{ name: 'query', type: 'String' }],
				},
				{
					...make('text', 'target', 500),
					inputParams: [
						{ name: 'arg1', type: '' },
						{ name: 'unused', type: '' },
					],
					textParams: { content: '收到 ${arg1}' },
				},
				{ ...make('end', 'finish', 900), inputParams: [{ name: 'result', type: 'target.result' }], endParams: { template: '${result}' } },
			],
			connections: [
				{ sourceId: 'source', targetId: 'target' },
				{ sourceId: 'target', targetId: 'finish' },
			],
			env: [],
			greeting: '',
			questions: [],
		};
	});
	const saves: { dsl: string; enabled?: string }[] = [];
	const unknown: string[] = [];
	const origin = new URL(process.env.E2E_BASE_URL || 'http://127.0.0.1:8888').origin;
	await browser.route(`${origin}/api/admin/aiFlow**`, async (route) => {
		const { method, url, postData } = route.request;
		const path = new URL(url).pathname;
		if (method === 'GET' && path === '/api/admin/aiFlow/details')
			return route.fulfill({ json: { code: 0, data: { id: 'fixture-required', name: '来源校验', dsl: JSON.stringify(state) } } });
		if (method === 'PUT' && path === '/api/admin/aiFlow') {
			const save = JSON.parse(postData || '{}');
			saves.push(save);
			state = JSON.parse(save.dsl);
			return route.fulfill({ json: { code: 0, data: true } });
		}
		unknown.push(`${method} ${path}`);
		return route.fulfill({ status: 501, json: { code: 1 } });
	});
	await app.open('/#/aiFlow/process/fixture-required');
	await expect(browser.locator('#target')).toBeVisible();
	await browser.locator('#target .node-header').doubleTap();
	await expect(browser.locator('.ai-flow-node-panel:visible .params-list p[role="alert"]')).toBeVisible();
	await screen.getByRole('button', { name: '关闭节点设置' }).tap();
	await act(context, '点击顶部“保存”一次保存草稿，不要选择保存并发布。', () => screen.getByRole('button', { name: '保存', exact: true }).tap());
	await expect.poll(() => saves.length).toBe(1);
	expect(saves[0].enabled).toBeUndefined();
	expect(state.nodes[1].inputParams).toEqual([
		{ name: 'arg1', type: '' },
		{ name: 'unused', type: '' },
	]);
	await expect(screen.getByRole('button', { name: '试运行', exact: true })).toBeDisabled();
	await act(context, '通过顶部“保存”的下拉菜单选择“保存并发布”一次。预期变量来源校验阻断，看到错误就停止，不修复不重试。', async () => {
		await screen.getByRole('button', { name: '保存', exact: true }).press('ArrowDown');
		await screen.getByRole('menuitem', { name: '保存并发布' }).tap();
	});
	await expect(browser.locator('.check-list-panel:visible')).toContainText('变量 arg1 必须选择有效来源');
	expect(saves).toHaveLength(1);
	expect(unknown).toEqual([]);
	await browser.locator('.check-list-panel .close-btn').tap();
	await browser.locator('#target .node-header').doubleTap();
	const section = '.ai-flow-node-panel:visible .panel-content > .panel-section:first-child';
	await act(context, '仅将变量输入 arg1 这一行的变量值选择为 source 分组下的 query，unused 保持空来源。', async () => {
		await browser
			.locator(section + ' .el-select')
			.first()
			.tap();
		await screen.getByRole('option', { name: 'query', exact: true }).tap();
	});
	await expect(browser.locator(section + ' .el-select').first()).toContainText('query');
	await expect(browser.locator('.ai-flow-node-panel:visible .params-list p[role="alert"]')).toHaveCount(0);
	await screen.getByRole('button', { name: '关闭节点设置' }).tap();
	await expect(screen.getByRole('button', { name: '试运行', exact: true })).toBeEnabled();
	await screen.getByRole('button', { name: '保存', exact: true }).press('ArrowDown');
	await expect(screen.getByRole('menuitem', { name: '保存并发布' })).toBeVisible();
	await act(context, '点击已展开菜单中的“保存并发布”一次，完成后停止。不要点击关闭图标，不要离开、返回或刷新页面。', () =>
		screen.getByRole('menuitem', { name: '保存并发布' }).tap()
	);
	await expect.poll(() => saves.length).toBe(2);
	expect(saves[1].enabled).toBe('1');
	expect(state.nodes[1].inputParams).toEqual([
		{ name: 'arg1', type: 'source.query' },
		{ name: 'unused', type: '' },
	]);
	expect(unknown).toEqual([]);
	await fixture.verify();
	await app.screenshot('required-source-restored');
});

test('来源有效性：失效节点、字段、连线、环境及循环作用域（确定性）', async (context) => {
	await setup(context, 'aiFlow');
	const results = await context.browser.evaluate(async () => {
		const modulePath = '/src/views/knowledge/aiFlow/utils/nodeValidation.ts';
		const { validateNode } = await import(modulePath);
		const source = { id: 'source', type: 'start', outputParams: [{ name: 'query', type: 'String' }] };
		const other = { id: 'other', type: 'text', outputParams: [{ name: 'query', type: 'String' }] };
		const node = {
			id: 'target',
			type: 'llm',
			inputParams: [
				{ name: 'arg1', type: '' },
				{ name: 'unused', type: '' },
			],
			llmParams: { messages: [{ role: 'USER', content: '${arg1}' }], modelConfig: { model: 'fixture' } },
		};
		const ctx = { connections: [{ sourceId: 'source', targetId: 'target' }], env: [{ name: 'token' }] };
		const checks: Record<string, boolean> = {};
		for (const [key, binding] of Object.entries({
			empty: '',
			malformed: 'source.',
			deletedNode: 'gone.query',
			deletedField: 'source.deleted',
			disconnected: 'other.query',
			deletedEnv: 'global.gone',
			leakedLoop: 'loop.index',
			upstream: 'source.query',
			environment: 'global.token',
		})) {
			node.inputParams[0].type = binding;
			checks[key] = validateNode(node, [source, other, node], ctx).valid;
		}
		node.inputParams[0].type = 'source.query';
		checks.removedConnection = validateNode(node, [source, node], { ...ctx, connections: [] }).valid;
		const loop = { id: 'parent', type: 'loop', loopParams: { iterationVarName: 'turn' } };
		node.inputParams[0].type = 'loop.turn';
		checks.loopBody = validateNode(node, [source, node, loop], { ...ctx, loopNode: loop }).valid;
		node.inputParams[0].type = '';
		node.llmParams.messages = [{ role: 'USER', content: '固定文本，无变量引用' }];
		checks.unusedRetained = validateNode(node, [source, node], ctx).valid;
		return checks;
	});
	expect(results).toEqual({
		empty: false,
		malformed: false,
		deletedNode: false,
		deletedField: false,
		disconnected: false,
		deletedEnv: false,
		leakedLoop: false,
		upstream: true,
		environment: true,
		removedConnection: false,
		loopBody: true,
		unusedRetained: true,
	});
});
