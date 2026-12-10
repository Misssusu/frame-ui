import { test } from '@e2e-dev/web';
import { expect, type JsonValue } from 'e2e';
import { act, setup, type Context } from '../support/flow-version';

const prefix = process.env.E2E_KNOWLEDGE_PREFIX || '/admin';

for (const target of ['local', 'remote'] as const) {
	test(`审查修复：远端历史切换到${target === 'local' ? '本地' : '另一远端'}会话`, async (c) => {
		const rows = ['A', 'B'].map((name, i) => ({
			recordId: i + 1,
			conversationId: `chat-0-987001-review-${name}`,
			questionText: `验收会话${name}`,
			answerText: `隔离回答${name}`,
			datasetId: '0',
			modelName: 'fixture-chat',
			createTime: `2026-10-16 10:0${i}:00`,
		}));
		const release: Record<string, () => void> = {};
		let hold = false;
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
						{ id: 'review-chat', name: 'review-chat', path: '/knowledge/aiChat/index', meta: { title: 'AI助手', isKeepAlive: false, isHide: false } },
					]);
					return true;
				}
				if (call.path === `${prefix}/aiDataset/list`) {
					await json([]);
					return true;
				}
				if (call.path === `${prefix}/aiModel/list`) {
					await json([{ id: 'fixture', name: 'fixture-chat', modelType: 'Chat', provider: 'OpenAI', enabled: '1', defaultModel: '1' }]);
					return true;
				}
				if (call.path === `${prefix}/aiChatRecord/conversation/recent`) {
					await json(call.query.datasetId === '0' ? rows : []);
					return true;
				}
				if (call.method === 'GET' && call.path.startsWith(`${prefix}/aiChatRecord/conversation/chat-0-987001-review-`)) {
					const id = call.path.slice(-1);
					if (hold)
						await new Promise<void>((resolve) => {
							release[id] = resolve;
						});
					await json(rows.filter((r) => r.conversationId.endsWith(id)));
					return true;
				}
				return false;
			},
			'/#/knowledge/aiChat/index'
		);
		const choice = (name: string) => c.browser.locator(`button[title="验收会话${name}"]`);
		const answer = (name: string) => c.browser.locator('.message-assistant .markdown-container').filter({ hasText: `隔离回答${name}` });
		const batch = c.screen.getByRole('button', { name: '删除', exact: true });
		try {
			await expect(choice('A')).toBeVisible();
			if (target === 'local') {
				await choice('B').tap();
				await expect(answer('B')).toBeVisible();
			}
			hold = true;
			// 驱动制造未完成请求，Agent 执行实际切换；不依赖模型操作速度制造竞态。
			await choice('A').tap();
			await expect.poll(() => Boolean(release.A)).toBe(true);
			await expect(batch).toBeDisabled();
			await act(c, '点击左侧最近会话“验收会话B”一次，然后立即停止。远端响应可能仍在等待，这是预期，不重试、不刷新、不发送消息。', async () => {
				await choice('B').tap();
			});
			if (target === 'remote') await expect.poll(() => Boolean(release.B)).toBe(true);
			else {
				await expect(batch).toBeEnabled();
				await expect(answer('B')).toBeVisible();
			}
			release.A();
			await expect.poll(() => c.browser.evaluate(() => Object.keys(localStorage).some((k) => k.endsWith('chat-0-987001-review-A')))).toBe(true);
			if (target === 'remote') {
				await expect(batch).toBeDisabled();
				release.B();
			}
			await expect(batch).toBeEnabled();
			await expect(answer('B')).toBeVisible();
			await expect(answer('A')).toHaveCount(0);
			await expect(c.browser.locator('button[title="验收会话B"].bg-base-200')).toBeVisible();
			await act(c, '点击左侧“最近会话”右侧的垃圾桶“删除”按钮进入批量模式，勾选“选择会话 验收会话B”，然后停止，不点击删除。', async () => {
				await batch.tap();
				await c.screen.getByRole('checkbox', { name: '选择会话 验收会话B', exact: true }).tap();
			});
			await expect(c.screen.getByRole('button', { name: '删除（1）', exact: true })).toBeEnabled();
			expect(f.calls.filter((x) => x.method !== 'GET')).toHaveLength(0);
			expect(f.calls.filter((x) => x.path.endsWith('/chat-0-987001-review-B'))).toHaveLength(1);
			f.verify();
		} finally {
			Object.values(release).forEach((fn) => fn());
			f.save(`review-history-${target}`);
		}
	});
}

test('审查修复：品牌预览明暗主题与窄屏布局', async (c: Context) => {
	const f = await setup(
		c,
		false,
		async (route, call) => {
			const json = (data: JsonValue) => route.fulfill({ json: { code: 0, data } });
			if (call.path === '/auth/token/check_token') {
				await json({ expiresAt: '2099-01-01T00:00:00Z' });
				return true;
			}
			if (call.path === '/admin/user/info') {
				await json({
					userId: 987001,
					username: '预览验收',
					tenantId: 987001,
					roleList: [],
					permissions: ['knowledge_ai_work_brand_edit'],
					deptList: [],
				});
				return true;
			}
			if (call.path === '/admin/menu') {
				await json([
					{ id: 'brand', name: 'brand', path: '/knowledge/aiExpert/index', meta: { title: '资源管理', isKeepAlive: false, isHide: false } },
				]);
				return true;
			}
			if ([`${prefix}/aiExpert/list`, `${prefix}/aiSkills/desktop/list`].includes(call.path)) {
				await json([]);
				return true;
			}
			if (call.path === `${prefix}/ai-work-brand` && call.method === 'GET') {
				await json({
					appName: '隔离品牌',
					logoLight: '',
					logoDark: '',
					loginDescription: '预览验收说明',
					copyright: '隔离版权',
					termsUrl: 'https://example.invalid/terms',
					privacyUrl: 'https://example.invalid/privacy',
				});
				return true;
			}
			return false;
		},
		'/#/knowledge/aiExpert/index'
	);
	try {
		await act(c, '点击“品牌配置”标签页，等待出现“效果预览”，然后停止，不保存。', async () => {
			await c.screen.getByRole('tab', { name: '品牌配置', exact: true }).tap();
		});
		await expect(c.screen.getByRole('textbox', { name: '* 产品名称', exact: true })).toHaveValue('隔离品牌');
		await expect(c.browser.locator('.preview-viewport')).toBeVisible();
		for (const dark of [false, true]) {
			await c.browser.evaluate((value) => {
				document.documentElement.classList.toggle('dark', value);
				return true;
			}, dark);
			await act(
				c,
				`将效果预览设为“${dark ? '深色' : '浅色'}”主题和“${
					dark ? '应用内' : '登录页'
				}”场景。已选中的选项保持不动。需要切换时，点击对应的可见 text 文字节点，不点击 role=radio 的隐藏输入节点（它被文字覆盖）。完成即停止，不保存。`,
				async () => {
					await c.screen.getByText(dark ? '深色' : '浅色', { exact: true }).tap();
					await c.screen.getByText(dark ? '应用内' : '登录页', { exact: true }).tap();
				}
			);
			await expect.poll(() => c.browser.evaluate(() => document.querySelector('.preview-viewport')!.classList.contains('preview-dark'))).toBe(dark);
			if (dark) await expect(c.browser.locator('.preview-viewport main')).toContainText('今天有什么可以帮你');
			else await expect(c.browser.locator('.preview-viewport')).toContainText('预览验收说明');
			for (const width of [1440, 1000]) {
				await c.browser.setViewport({ width, height: 1000 });
				await expect
					.poll(() =>
						c.browser.evaluate(() => {
							const preview = document.querySelector<HTMLElement>('.preview-viewport')!;
							const section = preview.closest('section')!;
							const form = document.querySelector('.brand-form')!.closest('section')!;
							const grid = form.parentElement!;
							const box = preview.getBoundingClientRect();
							return {
								ratio: Math.abs(box.width / box.height - 1180 / 820) < 0.02,
								fits: box.right <= innerWidth && box.left >= 0,
								order:
									innerWidth <= 1100
										? section.getBoundingClientRect().top < form.getBoundingClientRect().top
										: Math.abs(section.getBoundingClientRect().top - form.getBoundingClientRect().top) < 1,
								overflow: grid.scrollWidth <= grid.clientWidth,
								image: [...preview.querySelectorAll('img')].every((img) => img.complete && img.naturalWidth > 0),
							};
						})
					)
					.toEqual({ ratio: true, fits: true, order: true, overflow: true, image: true });
				await c.app.screenshot(`review-brand-${dark ? 'dark' : 'light'}-${width}`);
			}
			await c.browser.setViewport({ width: 1440, height: 1000 });
		}
		expect(f.calls.filter((x) => x.method !== 'GET')).toHaveLength(0);
		f.verify();
	} finally {
		f.save('review-brand');
	}
});
