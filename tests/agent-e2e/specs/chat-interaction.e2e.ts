import { test } from '@e2e-dev/web';
import { expect, type JsonValue } from 'e2e';
import { act, setup, type Context } from '../support/flow-version';

const knowledgePrefix = process.env.E2E_KNOWLEDGE_PREFIX || '/knowledge';

async function fixture(c: Context) {
	let fail = false;
	let rows = ['甲', '乙'].map((name, index) => ({
		recordId: index + 1,
		conversationId: `chat-fixture-${index}`,
		questionText: `验收会话${name}`,
		answerText: `隔离回答${name}`,
		datasetId: '0',
		modelName: 'fixture-chat',
		createTime: `2026-10-15 10:0${index}:00`,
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
				await json([
					{
						id: 'chat',
						path: '/knowledge/aiChat/index',
						name: 'chat',
						meta: { title: 'AI助手', isKeepAlive: false, isHide: false, icon: 'ele-ChatDotRound' },
					},
				]);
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
				await json(call.query.datasetId === '0' ? rows : []);
				return true;
			}
			if (call.path.startsWith(`${knowledgePrefix}/aiChatRecord/conversation/chat-fixture-`)) {
				const id = call.path.split('/').pop();
				if (call.method === 'DELETE') {
					if (fail) await route.fulfill({ json: { code: 1, msg: '模拟删除失败' } });
					else {
						rows = rows.filter((row) => row.conversationId !== id);
						await json(true);
					}
				} else await json(rows.filter((row) => row.conversationId === id));
				return true;
			}
			return false;
		},
		'/#/knowledge/aiChat/index'
	);
	await expect(c.screen.getByRole('button', { name: '新对话', exact: true })).toBeVisible();
	await expect(c.screen.getByRole('button', { name: '验收会话甲', exact: true })).toBeVisible();
	return {
		...f,
		setFail: (value: boolean) => {
			fail = value;
		},
		deletes: () => f.calls.filter((call) => call.method === 'DELETE'),
	};
}
const confirm = (c: Context, cancel = false) =>
	c.browser
		.locator('.el-message-box:visible')
		.getByRole('button', { name: cancel ? '取消' : '确定', exact: true })
		.tap();
const conversation = (c: Context, name: string) => c.browser.locator(`button[title="验收会话${name}"]`);
const scene = async (c: Context, name: string) => {
	await c.browser
		.locator('.el-select')
		.filter({ has: c.browser.locator('#chat-dataset') })
		.tap();
	await c.browser.locator('.el-select-dropdown:visible').getByText(name, { exact: true }).tap();
};

test('聊天交互：默认会话、场景切换、新建和删除', async (c) => {
	const f = await fixture(c);
	try {
		await act(c, '在 AI场景选择“深度推理”，然后停止。', () => scene(c, '深度推理'));
		await expect(c.screen.getByText('暂无历史记录', { exact: true })).toBeVisible();
		expect(f.calls.some((call) => call.path.endsWith('/conversation/recent') && call.query.datasetId === '-7')).toBe(true);
		await act(c, '将 AI场景切回“自由对话”，然后停止。', () => scene(c, '自由对话'));
		await expect(conversation(c, '甲')).toBeVisible();
		await act(c, '点击左侧“验收会话甲”打开历史记录。', () => conversation(c, '甲').tap());
		await expect(c.browser.locator('.message-assistant .markdown-container').filter({ hasText: '隔离回答甲' })).toBeVisible();
		await act(c, '点击左侧“新对话”一次，不发送消息。', () => c.screen.getByRole('button', { name: '新对话', exact: true }).tap());
		await expect(c.browser.locator('.message-assistant .markdown-container').filter({ hasText: '隔离回答甲' })).toHaveCount(0);
		await expect(conversation(c, '甲')).toBeVisible();
		await selectForDeletion(c, '乙');
		await act(c, '点击“删除（1）”，在确认框点击确定。只删除已选择的验收会话乙。', async () => {
			await c.screen.getByRole('button', { name: '删除（1）', exact: true }).tap();
			await confirm(c);
		});
		await expect(conversation(c, '乙')).toHaveCount(0);
		await expect(conversation(c, '甲')).toBeVisible();
		expect(f.deletes().map((call) => call.path)).toEqual([`${knowledgePrefix}/aiChatRecord/conversation/chat-fixture-1`]);
		f.verify();
	} finally { f.save('chat-main'); }
});

async function selectForDeletion(c: Context, name: string) {
	await act(c, '点击“最近会话”右侧的垃圾桶“删除”按钮进入批量选择。', () => c.screen.getByRole('button', { name: '删除', exact: true }).tap());
	await expect(c.screen.getByRole('checkbox', { name: `选择会话 验收会话${name}`, exact: true })).toBeVisible();
	await act(c, `勾选“选择会话 验收会话${name}”，停止。`, () => c.screen.getByRole('checkbox', { name: `选择会话 验收会话${name}`, exact: true }).tap());
	await expect(c.screen.getByRole('button', { name: '删除（1）', exact: true })).toBeEnabled();
}

test('聊天交互：删除取消、失败保留和重试', async (c) => {
	const f = await fixture(c);
	try {
		await selectForDeletion(c, '甲');
		await act(c, '点击“删除（1）”，在确认框点击取消。', async () => {
			await c.screen.getByRole('button', { name: '删除（1）', exact: true }).tap();
			await confirm(c, true);
		});
		expect(f.deletes()).toHaveLength(0);
		await expect(conversation(c, '甲')).toBeVisible();
		f.setFail(true);
		await act(c, '点击“删除（1）”并在确认框点确定。这次故意模拟失败，操作后停止，不重试。', async () => {
			await c.screen.getByRole('button', { name: '删除（1）', exact: true }).tap();
			await confirm(c);
		});
		await expect(conversation(c, '甲')).toBeVisible();
		await expect(c.screen.getByRole('checkbox', { name: '选择会话 验收会话甲', exact: true })).toBeChecked();
		expect(f.deletes()).toHaveLength(1);
		f.setFail(false);
		await act(c, '再次点击“删除（1）”，在确认框点击确定。', async () => {
			await c.screen.getByRole('button', { name: '删除（1）', exact: true }).tap();
			await confirm(c);
		});
		await expect(conversation(c, '甲')).toHaveCount(0);
		await expect(conversation(c, '乙')).toBeVisible();
		expect(f.deletes().map((call) => call.path)).toEqual([
			`${knowledgePrefix}/aiChatRecord/conversation/chat-fixture-0`,
			`${knowledgePrefix}/aiChatRecord/conversation/chat-fixture-0`,
		]);
		f.verify();
	} finally { f.save('chat-failure'); }
});
