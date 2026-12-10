import { test } from '@e2e-dev/web';
import { expect } from 'e2e';
import { act, setup } from '../support/knowledge-i18n';
import { mkdirSync, writeFileSync } from 'node:fs';

for (const type of ['llm', 'coze', 'http', 'dify', 'structured', 'db', 'rag']) {
	test(`AI Flow ${type}：输入变量编辑、重开保留、删除与草稿协议`, { timeout: process.env.E2E_AGENT === '1' ? 480000 : 45000 }, async (context) => {
		const { browser, screen, app } = context;
		const fixture = await setup(context, 'aiFlow');
		await expect(screen.getByRole('textbox', { name: '业务名称', exact: true })).toBeVisible();
		const saves: { id: string; dsl: string; enabled?: string }[] = [];
		const unknown: string[] = [];
		const state = await browser.evaluate(async (nodeType) => {
			const modulePath = '/src/views/knowledge/aiFlow/nodes/nodeTypes.ts';
			const { getNodeConfig } = await import(modulePath);
			const make = (kind: string, id: string, x: number) => ({ ...getNodeConfig(kind), id, name: id, x, y: 150 });
			const target = { ...make(nodeType, 'target', 500), inputParams: [{ name: 'original', type: 'source.query' }] };
			// Keep manual input editing independent of default-template auto completion.
			// Auto completion is covered by ai-flow-template-inputs.e2e.ts.
			if (target.llmParams) target.llmParams.messages = [{ role: 'USER', content: '' }];
			if (target.structuredParams) target.structuredParams.messages = [{ role: 'USER', content: '' }];
			if (target.ragParams) target.ragParams.prompt = '';
			return {
				nodes: [{ ...make('start', 'source', 100), outputParams: [{ name: 'query', type: 'String' }] }, target, make('end', 'finish', 900)],
				connections: [
					{ sourceId: 'source', targetId: 'target' },
					{ sourceId: 'target', targetId: 'finish' },
				],
				env: [],
				greeting: '',
				questions: [],
			};
		}, type);
		const origin = new URL(process.env.E2E_BASE_URL || 'http://127.0.0.1:8888').origin;
		await browser.route(`${origin}/api/admin/aiFlow**`, async (route) => {
			const { method, url, postData } = route.request;
			if (method === 'GET' && new URL(url).pathname === '/api/admin/aiFlow/details') {
				return route.fulfill({ json: { code: 0, data: { id: 'fixture-inputs', name: '输入回归', dsl: JSON.stringify(state) } } });
			}
			if (method === 'PUT' && new URL(url).pathname === '/api/admin/aiFlow') {
				saves.push(JSON.parse(postData || '{}'));
				return route.fulfill({ json: { code: 0, data: true } });
			}
			unknown.push(`${method} ${new URL(url).pathname}`);
			return route.fulfill({ status: 501, json: { code: 1 } });
		});
		try {
			await app.open('/#/aiFlow/process/fixture-inputs');
			await expect(browser.locator('#target')).toBeVisible();
			await act(context, '双击画布上的 target 节点，打开节点设置，停止。', () => browser.locator('#target .node-header').doubleTap());
			const selector = '.ai-flow-node-panel:visible .panel-content > .panel-section:first-child';
			const section = browser.locator(selector);
			const names = browser.locator(selector + ' ' + 'input[placeholder="变量名"]');
			await expect(names).toHaveCount(1);
			await expect(names.first()).toHaveValue('original');
			await act(context, '在右侧节点设置顶部“变量输入”区域点击一次“添加”，不要点击其他区域的添加。', () =>
				section.getByRole('button', { name: '添加', exact: true }).tap()
			);
			await expect(names).toHaveCount(2);
			await act(context, '将“变量输入”的第二行变量名改为 added，停止。', () => names.nth(1).fill('added'));
			await expect(names.nth(1)).toHaveValue('added');
			await act(context, '在“变量输入”第二行打开变量值下拉框，选择 source 分组下的 query，停止。', async () => {
				await browser
					.locator(selector + ' ' + '.el-select')
					.nth(1)
					.tap();
				await screen.getByRole('option', { name: 'query', exact: true }).tap();
			});
			await expect(browser.locator(selector + ' ' + '.el-select').nth(1)).toContainText('query');
			await act(context, '点击节点设置右上角的关闭按钮，关闭设置，不要离开页面。', () => screen.getByRole('button', { name: '关闭节点设置' }).tap());
			await expect(browser.locator('.ai-flow-node-panel:visible')).toHaveCount(0);
			await act(context, '再次双击画布上的 target 节点，打开节点设置，停止。', () => browser.locator('#target .node-header').doubleTap());
			await expect(names.nth(1)).toHaveValue('added');
			await expect(browser.locator(selector + ' ' + '.el-select').nth(1)).toContainText('query');
			await act(context, '删除“变量输入”第一行 original：点击该行最右侧垃圾桶按钮一次，保留 added 行。', () =>
				browser
					.locator(selector + ' ' + '.params-list .el-button')
					.first()
					.tap()
			);
			await expect(names).toHaveCount(1);
			await expect(names.first()).toHaveValue('added');
			// Close is setup for saving; the input editing above is driven by Agent in online mode.
			await screen.getByRole('button', { name: '关闭节点设置' }).tap();
			await act(context, '点击顶部“保存”按钮一次保存草稿，不要选择保存并发布。', () =>
				screen.getByRole('button', { name: '保存', exact: true }).tap()
			);
			await expect.poll(() => saves.length).toBe(1);
			expect(saves[0].enabled).toBeUndefined();
			expect(saves[0].id).toBe('fixture-inputs');
			const saved = JSON.parse(saves[0].dsl);
			expect(saved.nodes.find((node: { id: string }) => node.id === 'target').inputParams).toEqual([{ name: 'added', type: 'source.query' }]);
			expect(saved.nodes.find((node: { id: string }) => node.id === 'source').outputParams).toEqual([{ name: 'query', type: 'String' }]);
			expect(saved.connections.map(({ sourceId, targetId }: { sourceId: string; targetId: string }) => ({ sourceId, targetId }))).toEqual(
				state.connections
			);
			expect(unknown).toEqual([]);
			await fixture.verify();
		} finally {
			const dir = process.env.E2E_EVIDENCE_DIR || '.e2e/ai-flow-inputs-evidence';
			mkdirSync(dir, { recursive: true });
			writeFileSync(`${dir}/${type}.json`, JSON.stringify({ calls: fixture.calls, unexpected: [...fixture.unexpected, ...unknown], saves }, null, 2));
		}
	});
}
