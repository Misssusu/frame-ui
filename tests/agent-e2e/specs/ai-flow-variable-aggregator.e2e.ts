import { test } from '@e2e-dev/web';
import { expect } from 'e2e';
import { act, setup, type Context } from '../support/knowledge-i18n';
import { mkdirSync, writeFileSync } from 'node:fs';

async function openFlow(context: Context, legacy = false) {
	const fixture = await setup(context, 'aiFlow');
	const { browser, app, screen } = context;
	await expect(screen.getByRole('textbox', { name: '业务名称', exact: true })).toBeVisible();
	let state = await browser.evaluate(async () => {
		const path = '/src/views/knowledge/aiFlow/nodes/nodeTypes.ts';
		const { getNodeConfig } = await import(path);
		const make = (type: string, id: string, x: number, y = 150) => ({ ...getNodeConfig(type), id, name: id, x, y, inputParams: [] });
		return {
			nodes: [
				{
					...make('start', 'start', 0),
					inputParams: [{ name: '用户问题', type: 'query', inputType: 'input' }],
					outputParams: [{ name: 'query', type: 'String' }],
				},
				{
					...make('switch', 'branch', 240),
					switchParams: {
						code: 'function main() { return [0,1]; }',
						cases: [
							{ name: '分支1', value: 0 },
							{ name: '分支2', value: 1 },
						],
					},
				},
				{ ...make('text', 'alpha', 480, 50), textParams: { content: 'A' } },
				{ ...make('text', 'beta', 480, 350), textParams: { content: 'B' } },
				{ ...make('variableAggregator', 'aggregate', 720), variableAggregatorParams: { sourceNodeId: '', mappings: [] as unknown[] } },
				{ ...make('end', 'finish', 960), inputParams: [{ name: 'answer', type: '' }], endParams: { template: '固定结束文本' } },
			],
			connections: [
				{ sourceId: 'start', targetId: 'branch' },
				{ sourceId: 'branch', targetId: 'alpha', portIndex: 0 },
				{ sourceId: 'branch', targetId: 'beta', portIndex: 1 },
				{ sourceId: 'alpha', targetId: 'aggregate' },
				{ sourceId: 'beta', targetId: 'aggregate' },
				{ sourceId: 'aggregate', targetId: 'finish' },
			],
			env: [],
			greeting: '',
			questions: [],
		};
	});
	if (legacy)
		state.nodes[4].variableAggregatorParams = { sourceNodeId: 'branch', mappings: [{ name: 'answer', branchIndex: 0, source: 'alpha.result' }] };
	const saves: { dsl: string; enabled?: string }[] = [];
	const unknown: string[] = [];
	const origin = new URL(process.env.E2E_BASE_URL || 'http://127.0.0.1:8888').origin;
	await browser.route(`${origin}/api/admin/aiFlow**`, async (route) => {
		const { method, url, postData } = route.request;
		if (method === 'GET' && new URL(url).pathname === '/api/admin/aiFlow/details')
			return route.fulfill({ json: { code: 0, data: { id: 'fixture-aggregate', name: '聚合测试', dsl: JSON.stringify(state) } } });
		if (method === 'PUT' && new URL(url).pathname === '/api/admin/aiFlow') {
			const data = JSON.parse(postData || '{}');
			saves.push(data);
			state = JSON.parse(data.dsl);
			return route.fulfill({ json: { code: 0, data: true } });
		}
		unknown.push(`${method} ${new URL(url).pathname}`);
		return route.fulfill({ status: 501, json: { code: 1 } });
	});
	await app.open('/#/aiFlow/process/fixture-aggregate');
	await expect(browser.locator('#aggregate')).toBeVisible();
	await browser.locator('#aggregate .node-header').doubleTap();
	await expect(browser.locator('.ai-flow-node-panel:visible')).toContainText('聚合字段');
	const panel = '.ai-flow-node-panel:visible';
	const editor = `${panel} .mapping-editor`;
	return {
		panel,
		editor,
		saves,
		state: () => state,
		async verify(label: string) {
			expect(unknown).toEqual([]);
			await fixture.verify();
			const dir = process.env.E2E_EVIDENCE_DIR || '.e2e/aggregate-evidence';
			mkdirSync(dir, { recursive: true });
			writeFileSync(`${dir}/${label}.json`, JSON.stringify({ saves, unknown }, null, 2));
		},
	};
}

test('变量聚合：自动来源、双分支映射、命名去重、下游引用及保存', { timeout: 480000 }, async (context) => {
	const f = await openFlow(context);
	const { browser, screen, app } = context;
	await expect(browser.locator(`${f.panel} .el-select`).first()).toContainText('branch');
	await act(context, '在聚合字段区域点击“添加”一次。', () => browser.locator(`${f.editor} .el-button--primary`).tap());
	await expect(browser.locator(`${f.editor} input.el-input__inner`)).toHaveValue('field1');
	await act(context, '将第一个聚合字段的分支1来源选择为 alpha · result。', async () => {
		await browser.locator(`${f.editor} .el-select`).nth(0).tap();
		await screen.getByRole('option', { name: 'alpha · result String' }).tap();
	});
	await expect(browser.locator(`${f.editor} input.el-input__inner`)).toHaveValue('result');
	await act(context, '将第一个聚合字段的分支2来源选择为 beta · result。', async () => {
		await browser.locator(`${f.editor} .el-select`).nth(1).tap();
		await screen.getByRole('option', { name: 'beta · result String' }).tap();
	});
	await expect(browser.locator(`${f.editor} .el-select`).nth(1)).toContainText('beta · result');
	await act(context, '在聚合字段区域再点击“添加”一次，新增第二个字段。', () => browser.locator(`${f.editor} .el-button--primary`).tap());
	await expect(browser.locator(`${f.editor} input.el-input__inner`).nth(1)).toHaveValue('field2');
	await act(context, '将第二个字段的分支1来源选择为 alpha · result；其分支2保持空。', async () => {
		await browser.locator(`${f.editor} .el-select`).nth(2).tap();
		await screen.getByRole('option', { name: 'alpha · result String' }).tap();
	});
	await expect(browser.locator(`${f.editor} input.el-input__inner`).nth(1)).toHaveValue('result2');
	await expect(browser.locator(`${f.editor} [role="alert"]`)).toHaveCount(0);
	await app.screenshot('aggregate-two-fields');
	await screen.getByRole('button', { name: '关闭节点设置' }).tap();
	await browser.locator('#finish .node-header').doubleTap();
	await act(context, '将结束节点变量输入 answer 的变量值选择为 aggregate 分组下的 result.result。', async () => {
		await browser.locator(`${f.panel} .params-list .el-select`).first().tap();
		await screen.getByRole('option', { name: 'result.result', exact: true }).tap();
	});
	await expect(browser.locator(`${f.panel} .params-list .el-select`).first()).toContainText('result.result');
	await screen.getByRole('button', { name: '关闭节点设置' }).tap();
	await act(context, '点击顶部“保存”一次保存草稿。', () => screen.getByRole('button', { name: '保存', exact: true }).tap());
	await expect.poll(() => f.saves.length).toBe(1);
	expect(f.state().nodes[4].variableAggregatorParams).toEqual({
		sourceNodeId: 'branch',
		mappings: [
			{
				name: 'result',
				sources: [
					{ branchIndex: 0, source: 'alpha.result' },
					{ branchIndex: 1, source: 'beta.result' },
				],
			},
			{ name: 'result2', sources: [{ branchIndex: 0, source: 'alpha.result' }] },
		],
	});
	expect(f.state().nodes[5].inputParams).toEqual([{ name: 'answer', type: 'aggregate.result.result' }]);
	await f.verify('main');
});

test('变量聚合：旧格式迁移、空来源阻断发布及删除恢复', { timeout: 480000 }, async (context) => {
	const f = await openFlow(context, true);
	const { browser, screen, app } = context;
	await expect(browser.locator(`${f.editor} input.el-input__inner`)).toHaveValue('answer');
	await expect(browser.locator(`${f.editor} .el-select`).first()).toContainText('alpha · result');
	await screen.getByRole('button', { name: '关闭节点设置' }).tap();
	await act(context, '点击顶部“保存”一次保存草稿。', () => screen.getByRole('button', { name: '保存', exact: true }).tap());
	await expect.poll(() => f.saves.length).toBe(1);
	expect(f.state().nodes[4].variableAggregatorParams?.mappings).toEqual([{ name: 'answer', sources: [{ branchIndex: 0, source: 'alpha.result' }] }]);
	await browser.locator('#aggregate .node-header').doubleTap();
	await act(context, '在聚合字段区域点击“添加”一次，保留新字段的所有来源为空。', () => browser.locator(`${f.editor} .el-button--primary`).tap());
	await expect(browser.locator(`${f.editor} [role="alert"]`)).toContainText('字段field2请选择分支变量');
	await app.screenshot('aggregate-empty-source-error');
	await screen.getByRole('button', { name: '关闭节点设置' }).tap();
	await expect(screen.getByRole('button', { name: '试运行', exact: true })).toBeDisabled();
	await act(context, '打开顶部保存下拉菜单并点击“保存并发布”一次。预期校验失败，出现错误就停止，不重试不修复。', async () => {
		await screen.getByRole('button', { name: '保存', exact: true }).press('ArrowDown');
		await screen.getByRole('menuitem', { name: '保存并发布' }).tap();
	});
	await expect(browser.locator('.check-list-panel:visible')).toContainText('字段field2请选择分支变量');
	expect(f.saves).toHaveLength(1);
	await browser.locator('.check-list-panel .close-btn').tap();
	await browser.locator('#aggregate .node-header').doubleTap();
	await act(context, '删除第二个聚合字段 field2，保留第一个字段 answer。', () => screen.getByRole('button', { name: '删除聚合字段' }).nth(1).tap());
	await expect(browser.locator(`${f.editor} input.el-input__inner`)).toHaveCount(1);
	await expect(browser.locator(`${f.editor} [role="alert"]`)).toHaveCount(0);
	await screen.getByRole('button', { name: '关闭节点设置' }).tap();
	await expect(screen.getByRole('button', { name: '试运行', exact: true })).toBeEnabled();
	await f.verify('legacy');
});
