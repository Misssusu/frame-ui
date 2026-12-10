import { test } from '@e2e-dev/web';
import { expect } from 'e2e';
import { act } from '../support/flow-version';
import { workspace } from '../support/flow-workspace';

test('任务完成通知：非法协议提示，修正后草稿保存与回显', async (c) => {
	const f = await workspace(c);
	const seed = f.drafts.get('design-seed')!;
	const payload = JSON.parse(String(seed.payload));
	Object.assign(payload.process.childNode, {
		nobody: { handler: 'TO_PASS', assignedUser: [] },
		refuse: { handler: 'TO_END', nodeId: '' },
		formPerms: {},
	});
	f.drafts.set('design-seed', { ...seed, payload: JSON.stringify(payload) });
	const input = c.screen.getByRole('textbox', { name: '任务完成通知', exact: true });
	const open = async () => {
		await c.screen.getByRole('button', { name: '设计草稿箱', exact: true }).tap();
		await c.browser.locator('tr').filter({ hasText: '草稿验收' }).getByRole('button', { name: '恢复', exact: true }).tap();
		await c.browser.locator('[data-testid="flow-step-3"]').tap();
		await c.browser.locator('.node-wrap-box .content').filter({ hasText: '虚构审批人' }).tap();
		await c.screen.getByRole('tab', { name: '事件通知', exact: true }).tap();
	};
	try {
		await c.app.open('/#/flow/create/all');
		await open();
		await act(c, '在“任务完成通知”输入 ftp://example.invalid/callback，看到地址错误提示后停止，不关闭抽屉。', () =>
			input.fill('ftp://example.invalid/callback')
		);
		await expect(c.screen.getByRole('alert').filter({ hasText: '接口地址必须以 http:// 或 https:// 开头' })).toBeVisible();
		await act(c, '将“任务完成通知”改为 https://example.invalid/callback，保持抽屉打开。', () => input.fill('https://example.invalid/callback'));
		await expect(c.screen.getByText('接口地址必须以 http:// 或 https:// 开头', { exact: true })).toHaveCount(0);
		await expect(input).toHaveValue('https://example.invalid/callback');
		await act(c, '关闭审批人设置抽屉，再点击页面底部“保存草稿”一次，不发布流程。', async () => {
			await c.screen.getByRole('button', { name: '关闭此对话框', exact: true }).tap();
			await c.screen.getByRole('button', { name: '保存草稿', exact: true }).tap();
		});
		await expect
			.poll(() => JSON.parse(String(f.drafts.get('design-seed')?.payload)).process.childNode.eventConfig)
			.toBe('https://example.invalid/callback');
		await c.browser.reload();
		await open();
		await expect(input).toHaveValue('https://example.invalid/callback');
		expect(f.calls.filter((call) => /process\/create|startProcessInstance/.test(call.path))).toHaveLength(0);
		f.verify();
	} finally {
		f.save('callback-validation');
	}
});
