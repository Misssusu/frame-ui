import { test } from '@e2e-dev/web';
import { expect } from 'e2e';
import { act, setup } from '../support/knowledge-i18n';

type Context = Parameters<typeof setup>[0];

async function openCanvas(context: Context) {
	const fixture = await setup(context, 'aiFlow');
	const { browser, app, screen } = context;
	await expect(screen.getByRole('textbox', { name: '业务名称', exact: true })).toBeVisible();
	const dsl = await browser.evaluate(async () => {
		const path = '/src/views/knowledge/aiFlow/nodes/nodeTypes.ts';
		const { getNodeConfig } = await import(path);
		const make = (type: string, id: string, x: number) => ({ ...getNodeConfig(type), id, name: id, x, y: 180 });
		const start = make('start', 'source', 80);
		start.inputParams = [{ name: '用户问题', type: 'question', inputType: 'input' }];
		start.outputParams = [{ name: 'question', type: 'String', inputType: 'input' }];
		const text = make('text', 'target', 450);
		text.textParams = { content: '已保存文本' };
		text.inputParams = [];
		const end = make('end', 'finish', 820);
		end.inputParams = [{ name: 'result', type: 'target.result' }];
		return JSON.stringify({ nodes: [start, text, end], connections: [{ sourceId: 'source', targetId: 'target' }, { sourceId: 'target', targetId: 'finish' }], env: [] });
	});
	const runs: { dsl: string }[] = [];
	const unexpected: string[] = [];
	const origin = new URL(process.env.E2E_BASE_URL || 'http://127.0.0.1:8888').origin;
	await browser.route(origin + '/api/admin/aiFlow**', async (route) => {
		const { method, url, postData } = route.request;
		const path = new URL(url).pathname;
		if (method === 'GET' && path.endsWith('/details')) return route.fulfill({ json: { code: 0, data: { id: 'review', name: '验收流程', dsl } } });
		if (method === 'POST' && path.endsWith('/execute')) {
			runs.push(JSON.parse(postData || '{}'));
			return route.fulfill({ json: { code: 0, data: { result: { content: '测试结果' }, nodes: [] } } });
		}
		unexpected.push(method + ' ' + path);
		return route.fulfill({ status: 501, body: 'Unexpected API' });
	});
	await app.open('/#/aiFlow/process/review');
	await expect(browser.locator('#target')).toBeVisible();
	return { runs, verify: async () => { expect(unexpected).toEqual([]); await fixture.verify(); } };
}

test('画布优化：搜索添加、避让已有节点、撤销及重做', async (context) => {
	const fixture = await openCanvas(context);
	const { screen, browser } = context;
	for (const count of [4, 5]) {
		await screen.getByRole('button', { name: '添加节点', exact: true }).tap();
		await act(context, '在当前节点选择器搜索“文本节点”，选择“文本节点”一次，停止。', async () => {
			await screen.getByRole('textbox', { name: '搜索节点' }).fill('文本节点');
			await screen.getByRole('option', { name: '文本节点', exact: true }).tap();
		});
		await expect(browser.locator('.workflow-node')).toHaveCount(count);
	}
	const overlaps = await browser.evaluate(() => {
		const rectangles = Array.from(document.querySelectorAll('.workflow-node'), (node) => node.getBoundingClientRect());
		return rectangles.some((a, i) => rectangles.slice(i + 1).some((b) => a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom));
	});
	expect(overlaps).toBe(false);
	await act(context, '点击底部“撤销”按钮一次，停止。', () => screen.getByRole('button', { name: /撤销/ }).tap());
	await expect(browser.locator('.workflow-node')).toHaveCount(4);
	await screen.getByRole('button', { name: /重做/ }).tap();
	await expect(browser.locator('.workflow-node')).toHaveCount(5);
	await fixture.verify();
});

test('画布优化：未保存的节点修改随试运行请求发送', async (context) => {
	const fixture = await openCanvas(context);
	const { screen, browser } = context;
	await browser.locator('#target .node-header').doubleTap();
	await browser.locator('.ai-flow-node-panel input').first().fill('未保存节点B');
	await act(context, '在右侧文本节点配置点“插入变量”，选 source 分组中的 question，停止。', async () => {
		await screen.getByRole('button', { name: '插入变量', exact: true }).tap();
		await screen.getByRole('menuitem', { name: 'question', exact: true }).tap();
	});
	await screen.getByRole('button', { name: '关闭节点设置' }).tap();
	await expect(browser.locator('#target')).toContainText('未保存节点B');
	await screen.getByRole('button', { name: '试运行', exact: true }).tap();
	await browser.locator('.el-drawer:visible .el-switch__core').tap();
	await act(context, '在试运行底部的消息输入框填写“验收”并点击“发送”一次，停止。', async () => {
		await browser.locator('.el-drawer:visible input.flex-1').fill('验收');
		await screen.getByRole('button', { name: '发送', exact: true }).tap();
	});
	await expect.poll(() => fixture.runs.length).toBe(1);
	const changed = JSON.parse(fixture.runs[0].dsl).nodes.find((node: { id: string }) => node.id === 'target');
	expect(changed.name).toBe('未保存节点B');
	expect(changed.textParams.content).toContain('${question}');
	expect(changed.inputParams.find((param: { name: string }) => param.name === 'question')?.type).toBe('source.question');
	await fixture.verify();
});

test('画布优化：文本问答模板创建后进入可试跑的三节点画布', async (context) => {
	const fixture = await setup(context, 'aiFlow');
	const { browser, screen } = context;
	const origin = new URL(process.env.E2E_BASE_URL || 'http://127.0.0.1:8888').origin;
	let created: { name: string; dsl: string } | undefined;
	await browser.route(origin + '/api/admin/aiModel/list**', (route) => route.fulfill({ json: { code: 0, data: [{ name: 'Provider:fixture' }] } }));
	await browser.route(origin + '/api/admin/aiFlow', async (route) => {
		expect(route.request.method).toBe('POST');
		created = JSON.parse(route.request.postData || '{}');
		return route.fulfill({ json: { code: 0, data: 'fixture-new-flow' } });
	});
	await browser.route(origin + '/api/admin/aiFlow/details**', (route) => route.fulfill({ json: { code: 0, data: { ...created, id: 'fixture-new-flow' } } }));
	await screen.getByRole('button', { name: /新\s*增/ }).tap();
	await screen.getByRole('textbox', { name: /编排名称/ }).fill('模板验收');
	await act(context, '在新建表单中选择“文本问答”模板，然后点“确认”创建一次，停止。', async () => {
		await screen.getByRole('radio', { name: /文本问答/ }).tap();
		await screen.getByRole('button', { name: '确认', exact: true }).tap();
	});
	await expect(browser.locator('.workflow-node')).toHaveCount(3);
	expect(await browser.evaluate(() => location.hash)).toBe('#/aiFlow/process/fixture-new-flow');
	const graph = JSON.parse(created!.dsl);
	expect(graph.nodes.map((node: { type: string }) => node.type)).toEqual(['start', 'llm', 'end']);
	expect(graph.connections).toHaveLength(2);
	expect(graph.nodes[1].llmParams.modelConfig.model).toBe('Provider:fixture');
	await expect(screen.getByRole('button', { name: '试运行', exact: true })).toBeEnabled();
	await fixture.verify();
});

test('画布优化：输入端口菜单拒绝结束节点，检查清单定位新增节点', async (context) => {
	const fixture = await openCanvas(context);
	const { screen, browser } = context;
	await browser.locator('#target .node-header').tap();
	const port = browser.locator('#target .node-port-input');
	await expect(port).toBeVisible();
	await port.tap();
	const search = screen.getByRole('textbox', { name: '搜索节点' });
	await search.fill('结束');
	await expect(screen.getByRole('option', { name: '结束', exact: true })).toHaveCount(0);
	await expect(screen.getByText('暂无可用节点', { exact: true })).toBeVisible();
	await search.press('Escape');
	await screen.getByRole('button', { name: '添加节点', exact: true }).tap();
	await search.fill('文本节点');
	await search.press('Enter');
	await expect(browser.locator('.workflow-node')).toHaveCount(4);
	await screen.getByRole('button', { name: '保存', exact: true }).press('ArrowDown');
	await screen.getByRole('menuitem', { name: '保存并发布' }).tap();
	await expect(browser.locator('.check-list-panel:visible')).toBeVisible();
	const errorRow = browser.locator('.check-list-panel .check-item[role=button]').first();
	await act(context, '点击检查清单中新增文本节点的一条错误，定位到对应节点，点一次后停止。', () => errorRow.tap());
	await expect(browser.locator('.ai-flow-node-panel:visible')).toBeVisible();
	await expect(browser.locator('.workflow-node.node-selected .node-title')).toContainText('文本节点');
	await fixture.verify();
});

test('已发布的旧流程：取消零写入，确认保存后保留旧配置和连线', async (context) => {
	const fixture = await setup(context, 'aiFlow');
	const { browser, screen, app } = context;
	await expect(screen.getByRole('textbox', { name: '业务名称', exact: true })).toBeVisible();
	const connections = [{ sourceId: 'first', targetId: 'last', portIndex: 0 }];
	let dsl = JSON.stringify({
		nodes: [
			{ id: 'first', type: 'start', name: '旧开始', x: 100, y: 180, inputParams: [], outputParams: [] },
			{ id: 'last', type: 'end', name: '旧结束', x: 450, y: 180, inputParams: [], outputParams: [] },
		],
		connections,
		greetingText: '旧开场白',
		questions: [{ text: '旧问题' }],
		legacySettings: { version: 7 },
	});
	const saves: { id: string; dsl: string; enabled?: string }[] = [];
	const unexpected: string[] = [];
	const origin = new URL(process.env.E2E_BASE_URL || 'http://127.0.0.1:8888').origin;
	await browser.route(origin + '/api/admin/aiFlow**', async (route) => {
		const path = new URL(route.request.url).pathname;
		if (route.request.method === 'GET' && path.endsWith('/details')) {
			return route.fulfill({ json: { code: 0, data: { id: 'legacy', enabled: '1', name: '旧流程', dsl } } });
		}
		if (route.request.method === 'PUT' && path.endsWith('/aiFlow')) {
			const payload = JSON.parse(route.request.postData || '{}');
			saves.push(payload);
			dsl = payload.dsl;
			return route.fulfill({ json: { code: 0, data: true } });
		}
		unexpected.push(route.request.method + ' ' + path);
		return route.fulfill({ status: 501, body: 'Unexpected API' });
	});
	await app.open('/#/aiFlow/process/legacy');
	await expect(browser.locator('#first')).toContainText('旧开始');
	const save = screen.getByRole('button', { name: '保存', exact: true });
	await save.tap();
	const confirm = screen.getByRole('button', { name: '继续保存', exact: true });
	await expect(confirm).toBeVisible();
	await act(context, '点击已发布流程保存提示中的“取消”，停止。', () => screen.getByRole('button', { name: '取 消', exact: true }).tap());
	await expect(confirm).toHaveCount(0);
	expect(saves).toHaveLength(0);
	await save.tap();
	await act(context, '点击确认框中的“继续保存”一次，停止。', () => confirm.tap());
	await expect.poll(() => saves.length).toBe(1);
	expect(saves[0].id).toBe('legacy');
	expect(saves[0].enabled).toBeUndefined();
	const stored = JSON.parse(saves[0].dsl);
	expect(stored.greeting).toBe('旧开场白');
	expect(stored.questions).toEqual([{ text: '旧问题' }]);
	expect(stored.legacySettings).toEqual({ version: 7 });
	expect(stored.connections).toEqual(connections);
	expect(stored.nodes.map((node: { id: string }) => node.id)).toEqual(['first', 'last']);
	expect(unexpected).toEqual([]);
	await fixture.verify();
});

test('流式试运行失败：按返回的节点定位，且不保存流程', async (context) => {
	const fixture = await openCanvas(context);
	const { browser, screen } = context;
	const requests: { dsl: string }[] = [];
	const origin = new URL(process.env.E2E_BASE_URL || 'http://127.0.0.1:8888').origin;
	await browser.route(origin + '/api/admin/aiFlow/execute/stream', async (route) => {
		expect(route.request.method).toBe('POST');
		requests.push(JSON.parse(route.request.postData || '{}'));
		return route.fulfill({
			headers: { 'Content-Type': 'text/event-stream' },
			body: 'data: {"type":"ERROR","nodeId":"target","error":"测试节点执行失败"}\n\n',
		});
	});
	await screen.getByRole('button', { name: '试运行', exact: true }).tap();
	await browser.locator('.el-drawer:visible input.flex-1').fill('定位测试');
	await screen.getByRole('button', { name: '发送', exact: true }).tap();
	const locate = screen.getByRole('button', { name: '定位节点', exact: true });
	await expect(locate).toBeVisible();
	await act(context, '点击试运行面板中的“定位节点”一次，停止。', () => locate.tap());
	await expect(browser.locator('#target.node-error.node-selected')).toBeVisible();
	expect(requests).toHaveLength(1);
	expect(JSON.parse(requests[0].dsl).nodes.some((node: { id: string }) => node.id === 'target')).toBe(true);
	await fixture.verify();
});
