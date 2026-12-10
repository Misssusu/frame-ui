import { test } from '@e2e-dev/web';
import { expect, type JsonValue } from 'e2e';
import { act, setup, type Context } from '../support/flow-version';

const knowledgePrefix = process.env.E2E_KNOWLEDGE_PREFIX || '/admin';

const cases = [
	{ scene: 'MCP服务', dataset: '-8', field: 'mcpId', endpoint: 'aiMcpConfig/list', drawer: '选择 MCP', button: 'MCP服务' },
	{ scene: 'Agent Skills', dataset: '-10', field: 'skillId', endpoint: 'aiSkills/list', drawer: '选择 Skills', button: '更多功能' },
	{ scene: 'Chat2BI', dataset: '-2', field: 'dataId', endpoint: 'aiData/page', drawer: '数据表', button: '更多功能' },
];

for (const scenario of cases) {
	test(`历史选择回显：${scenario.scene} 远端、本地切换与旧记录`, async (c: Context) => {
		const rows = ['A', 'B', '旧记录'].map((label, index) => ({
			recordId: index + 1,
			conversationId: `chat-${scenario.dataset}-987001-selection-${label}`,
			questionText: `回显验收${label}`,
			answerText: `隔离回答${label}`,
			datasetId: scenario.dataset,
			createTime: `2026-10-15 10:0${index}:00`,
			extDetails: label === '旧记录' ? null : JSON.stringify({ [scenario.field]: label }),
		}));
		const choices = ['A', 'B'].map((id) => ({
			mcpId: id,
			skillId: id,
			dataId: id,
			name: `选项${id}`,
			datasetName: `数据集${id}`,
			skillEnabled: '1',
		}));
		const f = await setup(
			c,
			false,
			async (route, call) => {
				const json = (data: JsonValue) => route.fulfill({ json: { code: 0, data } });
				if (call.path === '/auth/token/check_token') {
					await json({ expiresAt: '2099-01-01T00:00:00Z' });
					return true;
				}
				if (call.path === '/admin/menu') {
					await json([{ id: 'chat', path: '/knowledge/aiChat/index', name: 'chat', meta: { title: 'AI助手', isKeepAlive: false, isHide: false } }]);
					return true;
				}
				if (call.path === `${knowledgePrefix}/aiDataset/list`) {
					await json([]);
					return true;
				}
				if (call.path === `${knowledgePrefix}/aiModel/list`) {
					await json([{ id: 'fixture', name: 'fixture-chat', modelType: 'Chat', provider: 'OpenAI', enabled: '1', defaultModel: '1' }]);
					return true;
				}
				if (call.path === `${knowledgePrefix}/aiChatRecord/conversation/recent`) {
					await json(call.query.datasetId === scenario.dataset ? rows : []);
					return true;
				}
				if (call.method === 'GET' && call.path.startsWith(`${knowledgePrefix}/aiChatRecord/conversation/chat-`)) {
					await json(rows.filter((row) => decodeURIComponent(call.path).endsWith(row.conversationId)));
					return true;
				}
				if (call.path === `${knowledgePrefix}/${scenario.endpoint}`) {
					await json(scenario.field === 'dataId' ? { records: choices, total: 2 } : choices);
					return true;
				}
				if (scenario.field === 'dataId' && ['A', 'B'].some((id) => call.path === `${knowledgePrefix}/aiData/${id}`)) {
					await json(choices.find((item) => call.path.endsWith(item.dataId))!);
					return true;
				}
				return false;
			},
			'/#/knowledge/aiChat/index'
		);
		try {
			await c.browser
				.locator('.el-select')
				.filter({ has: c.browser.locator('#chat-dataset') })
				.tap();
			await c.browser.locator('.el-select-dropdown:visible').getByText(scenario.scene, { exact: true }).tap();
			await expect(c.browser.locator('button[title="回显验收A"]')).toBeVisible();
			for (const label of ['A', 'B', 'A', '旧记录']) {
				await act(
					c,
					`点击左侧最近会话“回显验收${label}”，然后点击输入框旁的“${scenario.button}”打开“${scenario.drawer}”抽屉，停止。不要选择抽屉里的任何项，不发送消息。`,
					async () => {
						await c.browser.locator(`button[title="回显验收${label}"]`).tap();
						await c.screen.getByRole('button', { name: scenario.button, exact: scenario.field !== 'mcpId' }).tap();
					}
				);
				const drawer = c.screen.getByRole('dialog', { name: scenario.drawer, exact: true });
				await expect(drawer).toBeVisible();
				if (scenario.field === 'mcpId') {
					await expect(drawer.getByText('选项A', { exact: true })).toBeVisible();
					const selected = c.browser.locator('.el-drawer:visible li[aria-current="true"]');
					await expect(selected).toHaveCount(label === '旧记录' ? 0 : 1);
					if (label !== '旧记录') await expect(selected).toContainText(`选项${label}`);
				} else if (scenario.field === 'skillId') {
					await expect(drawer.getByText('选项A', { exact: true })).toBeVisible();
					const selected = c.browser.locator('.el-drawer:visible li').filter({ hasText: '✓' });
					await expect(selected).toHaveCount(label === '旧记录' ? 0 : 1);
					if (label !== '旧记录') await expect(selected).toContainText(`选项${label}`);
				} else {
					const tag = c.browser.locator('.el-drawer:visible .el-tag');
					await expect(tag).toHaveCount(label === '旧记录' ? 0 : 1);
					if (label !== '旧记录') await expect(tag).toContainText(`数据集${label}`);
				}
				await drawer.getByRole('button', { name: '关闭此对话框', exact: true }).tap();
			}
			expect(f.calls.filter((call) => call.method !== 'GET')).toHaveLength(0);
			f.verify();
		} finally {
			f.save(`selection-${scenario.field}`);
		}
	});
}
