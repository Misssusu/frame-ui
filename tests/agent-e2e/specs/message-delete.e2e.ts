import { test } from '@e2e-dev/web';
import { expect } from 'e2e';
import { act, setup, type Context } from '../support/flow-version';

async function fixture(c: Context, count = 1) {
	let rows = Array.from({ length: count }, (_, i) => ({
		id: `message-${i}`,
		title: `删除验收消息${i}`,
		content: '删除验收正文',
		category: '1',
		readFlag: i === count - 1 ? '0' : '1',
		createTime: '2026-10-14 10:00:00',
	}));
	let fail = false;
	const f = await setup(c, false, async (route, call) => {
		if (call.path === '/admin/sysMessage/user/page') {
			const filtered = rows.filter((r) => !call.query.readFlag || r.readFlag === call.query.readFlag);
			const size = Number(call.query.size || 10),
				current = Number(call.query.current || 1);
			await route.fulfill({ json: { code: 0, data: { records: filtered.slice((current - 1) * size, current * size), total: filtered.length } } });
			return true;
		}
		if (call.path.startsWith('/admin/sysMessage/user/') && call.method === 'DELETE') {
			if (fail) await route.fulfill({ json: { code: 1, msg: '模拟删除失败' } });
			else {
				rows = rows.filter((r) => r.id !== call.path.split('/').pop());
				await route.fulfill({ json: { code: 0, data: true } });
			}
			return true;
		}
		return false;
	});
	return {
		...f,
		fail: (value: boolean) => {
			fail = value;
		},
		deletes: () => f.calls.filter((c) => c.method === 'DELETE'),
		verifyDelete: () => {
			f.verify();
			expect(f.calls.filter((c) => c.path === '/admin/sysMessage/read')).toHaveLength(0);
		},
	};
}
const confirm = (c: Context, cancel = false) =>
	c.browser
		.locator('.el-message-box:visible')
		.getByRole('button', { name: cancel ? '取消' : '确定', exact: true })
		.tap();

test('个人消息删除：铃铛快捷列表删除成功并清除未读标记', async (c) => {
	const f = await fixture(c);
	try {
		await c.browser.locator('.el-icon[title="消息"]').tap();
		await expect(c.browser.locator('.content-box-item').filter({ hasText: '删除验收消息0' })).toBeVisible();
		await act(c, '点击“删除验收消息0”右侧的删除按钮，在确认框点击取消，然后停止。', async () => {
			await c.screen.getByRole('button', { name: '删除', exact: true }).tap();
			await confirm(c, true);
		});
		expect(f.deletes()).toHaveLength(0);
		f.verifyDelete();
		// 取消确认框后，外层铃铛浮层会收起，重新打开再验证确认删除。
		await expect(c.browser.locator('.layout-navbars-breadcrumb-user-news:visible')).toHaveCount(0);
		await c.browser.locator('.el-icon[title="消息"]').tap();
		await expect(c.browser.locator('.content-box-item').filter({ hasText: '删除验收消息0' })).toBeVisible();
		await act(c, '点击“删除验收消息0”右侧的删除按钮，再在确认框点击确定。只删除这一条，不打开消息正文。', async () => {
			await c.screen.getByRole('button', { name: '删除', exact: true }).tap();
			await confirm(c);
		});
		await expect(c.browser.locator('.content-box-item').filter({ hasText: '删除验收消息0' })).toHaveCount(0);
		await expect(c.browser.locator('.el-badge__content.is-dot:visible')).toHaveCount(0);
		expect(f.deletes().map((c) => c.path)).toEqual(['/admin/sysMessage/user/message-0']);
		f.verifyDelete();
	} finally {
		f.save('delete-preview');
	}
});

test('个人消息删除：全部列表取消、失败保留、重试后末页回退', async (c) => {
	const f = await fixture(c, 11);
	try {
		await c.browser.locator('.el-icon[title="消息"]').tap();
		await c.screen.getByText('全部', { exact: true }).tap();
		await c.browser.locator('.el-drawer:visible .btn-next').tap();
		const row = c.browser.locator('.el-drawer:visible tr').filter({ hasText: '删除验收消息10' });
		await expect(row).toBeVisible();
		await act(c, '在全部消息列表中点击“删除验收消息10”行的删除，再在确认框点击取消，然后停止。', async () => {
			await row.getByRole('button', { name: '删除', exact: true }).tap();
			await confirm(c, true);
		});
		expect(f.deletes()).toHaveLength(0);
		await expect(row).toBeVisible();
		f.fail(true);
		await act(c, '再次删除“删除验收消息10”，在确认框点击确定。此步骤会故意显示删除失败，出现错误后立刻停止，不重试。', async () => {
			await row.getByRole('button', { name: '删除', exact: true }).tap();
			await confirm(c);
		});
		expect(f.deletes()).toHaveLength(1);
		await expect(row).toBeVisible();
		f.fail(false);
		await act(c, '重试删除“删除验收消息10”，在确认框点击确定，完成后停止。', async () => {
			await row.getByRole('button', { name: '删除', exact: true }).tap();
			await confirm(c);
		});
		await expect(row).toHaveCount(0);
		await expect(c.browser.locator('.el-drawer:visible tr').filter({ hasText: '删除验收消息0' })).toBeVisible();
		await expect(c.browser.locator('.el-badge__content.is-dot:visible')).toHaveCount(0);
		expect(f.deletes().map((c) => c.path)).toEqual(['/admin/sysMessage/user/message-10', '/admin/sysMessage/user/message-10']);
		f.verifyDelete();
	} finally {
		f.save('delete-list');
	}
});
