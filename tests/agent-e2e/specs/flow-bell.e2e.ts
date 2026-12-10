import { test } from '@e2e-dev/web';
import { expect } from 'e2e';
import { act, setup, type Context } from '../support/flow-version';

async function bell(context: Context, unavailable = false) {
	const notices = ['待办', '催办', '超时提醒', '普通站内信'].map((kind, i) => ({
		id: `notice-${i}`,
		category: '1',
		title: `${kind}铃铛验收`,
		content: '普通消息正文验收',
		businessType: i === 3 ? null : 'FLOW_TASK',
		businessId: i === 1 ? 'task-B' : 'task-A',
		createTime: '2026-10-14 10:00:00',
		readFlag: '0',
	}));
	return setup(context, false, async (route, call) => {
		let data: unknown;
		if (call.path === '/admin/menu')
			data = [
				{ id: 'pending', path: '/flow/task/pending', name: 'pending', meta: { title: '流程待办', isKeepAlive: false } },
				{ id: 'started', path: '/flow/task/started', name: 'started', meta: { title: '我发起的', isKeepAlive: true } },
			];
		else if (call.path === '/admin/process-instance/queryMineStarted') data = { records: [], total: 0 };
		else if (call.path === '/admin/sysMessage/user/page') {
			const records = notices.filter((n) => !call.query.readFlag || n.readFlag === call.query.readFlag);
			data = { total: records.length, records };
		} else if (call.path === '/admin/sysMessage/read' && call.method === 'POST') {
			notices.find((n) => n.id === call.query.id)!.readFlag = '1';
			data = true;
		} else if (unavailable && call.path === '/admin/task/queryTask') {
			await route.fulfill({ json: { code: 1, msg: '任务已结束或已转交，无法办理' } });
			return true;
		} else return false;
		await route.fulfill({ json: { code: 0, data } });
		return true;
	});
}

test('统一铃铛：三类流程消息跳审批、普通消息读正文、已读与更多入口', async (context) => {
	const fixture = await bell(context);
	const { app, browser, screen } = context;
	const openBell = () => browser.locator('.el-icon[title="消息"]').tap();
	const closeDrawer = async () => {
		await expect(browser.locator('.el-drawer__close-btn:visible')).toHaveCount(1);
		await browser.locator('.el-drawer__close-btn:visible').tap();
		await expect(browser.locator('.el-drawer:visible')).toHaveCount(0);
	};
	const openNotice = (title: string) =>
		act(context, `点击铃铛列表中的“${title}”一次，打开内容后停止，不提交审批。`, () =>
			browser.locator('.content-box-item').filter({ hasText: title }).tap()
		);
	try {
		await screen.getByRole('menuitem', { name: '我发起的', exact: true }).tap();
		await expect(screen.getByRole('combobox', { name: '状态', exact: true })).toBeVisible();
		await expect(browser.locator('.el-badge__content.is-dot:visible')).toBeVisible();
		await openBell();
		await expect(screen.getByText('流程消息', { exact: true })).toHaveCount(0);
		await expect(screen.getByRole('button', { name: '流程通知', exact: true })).toHaveCount(0);
		await openNotice('待办铃铛验收');
		await expect(browser.locator('input[placeholder="报销金额"]')).toHaveValue('100');
		expect(await browser.url()).toBe('http://127.0.0.1:8888/#/flow/task/pending');
		await closeDrawer();
		await openBell();
		await screen.getByText('全部', { exact: true }).tap();
		if (process.env.E2E_AGENT === '1') {
			await context.agent.act('点击全部通知中的“待办铃铛验收”这一行，打开审批表单后停止，不提交审批。');
		} else {
			await browser.locator('tr').filter({ hasText: '待办铃铛验收' }).tap();
		}
		await expect(browser.locator('input[placeholder="报销金额"]')).toHaveValue('100');
		await closeDrawer();
		await openBell();
		await expect(browser.locator('.content-box-item').filter({ hasText: '待办铃铛验收' })).toHaveCount(0);
		await openNotice('催办铃铛验收');
		await expect(browser.locator('input[placeholder="报销金额"]')).toHaveValue('200');
		await expect(browser.locator('.layout-navbars-tagsview-ul-li').filter({ hasText: '流程待办' })).toHaveCount(1);
		await closeDrawer();
		await openBell();
		await openNotice('超时提醒铃铛验收');
		await expect(browser.locator('input[placeholder="报销金额"]')).toHaveValue('100');
		await expect(browser.locator('.layout-navbars-tagsview-ul-li').filter({ hasText: '流程待办' })).toHaveCount(1);
		await closeDrawer();
		await expect(browser.locator('.el-badge__content.is-dot:visible')).toBeVisible();
		await openBell();
		await openNotice('普通站内信铃铛验收');
		await expect(screen.getByText('普通消息正文验收', { exact: true })).toBeVisible();
		await expect(browser.locator('.el-badge__content.is-dot:visible')).toHaveCount(0);
		await closeDrawer();
		await openBell();
		const refreshCount = fixture.calls.filter((c) => c.path === '/admin/sysMessage/user/page').length;
		await browser.evaluate(() => new Promise((resolve) => setTimeout(() => resolve(true), 16000)));
		expect(fixture.calls.filter((c) => c.path === '/admin/sysMessage/user/page').length).toBeGreaterThan(refreshCount);
		await openBell();
		await screen.getByText('全部', { exact: true }).tap();
		await browser.locator('tr').filter({ hasText: '待办铃铛验收' }).tap();
		await expect(browser.locator('input[placeholder="报销金额"]')).toHaveValue('100');
		expect(fixture.calls.filter((c) => c.path === '/admin/sysMessage/read')).toHaveLength(4);
		expect(fixture.calls.filter((c) => c.path.includes('/workspace/notices'))).toHaveLength(0);
		await closeDrawer();
		await app.open('/#/flow/task/started');
		await expect(screen.getByRole('combobox', { name: '状态', exact: true })).toBeVisible();
		await app.open('/#/flow/task/pending');
		await expect(screen.getByRole('textbox', { name: '流程', exact: true })).toBeVisible();
		await expect(browser.locator('.el-drawer:visible')).toHaveCount(0);
		await expect(browser.locator('.layout-navbars-tagsview-ul-li').filter({ hasText: '流程待办' })).toHaveCount(1);
		fixture.verify();
	} finally {
		fixture.save('bell-main');
	}
});

test('统一铃铛：已结束或转交任务提示错误，不打开空审批', async (context) => {
	const fixture = await bell(context, true);
	try {
		await context.browser.locator('.el-icon[title="消息"]').tap();
		await context.browser.locator('.content-box-item').filter({ hasText: '待办铃铛验收' }).tap();
		await expect(context.screen.getByText('任务已结束或已转交，无法办理', { exact: true })).toBeVisible();
		await expect(context.browser.locator('.el-drawer:visible')).toHaveCount(0);
		fixture.verify();
	} finally {
		fixture.save('bell-unavailable');
	}
});

test('铃铛消息标题点击不触发删除确认', async (context) => {
	const fixture = await bell(context);
	try {
		await context.browser.locator('.el-icon[title="消息"]').tap();
		const layout = await context.browser.evaluate(() => {
			const rows = Array.from(document.querySelectorAll('.purple_border'));
			const check = () =>
				rows.every((row) => {
					const title = row.querySelector('span')!.getBoundingClientRect();
					const button = row.querySelector('button')!.getBoundingClientRect();
					return title.width > 0 && title.right <= button.left;
				});
			const light = check();
			document.documentElement.classList.add('dark');
			const dark = check();
			document.documentElement.classList.remove('dark');
			return { light, dark };
		});
		expect(layout).toEqual({ light: true, dark: true });
		// 容器中心曾落在内联删除按钮上，固定落点保留该回归检查。
		await context.browser.locator('.purple_border').filter({ hasText: '超时提醒铃铛验收' }).tap();
		await expect(context.browser.locator('.el-message-box:visible')).toHaveCount(0);
		await expect(context.browser.locator('input[placeholder="报销金额"]')).toHaveValue('100');
		expect(fixture.calls.filter((call) => call.method === 'DELETE')).toHaveLength(0);
		await context.browser.locator('.el-drawer__close-btn:visible').tap();
		await context.browser.locator('.el-icon[title="消息"]').tap();
		await act(context, '点击“普通站内信铃铛验收”的标题文字，打开消息正文后停止，不点击删除。', () =>
			context.screen.getByText('普通站内信铃铛验收', { exact: true }).tap()
		);
		await expect(context.screen.getByText('普通消息正文验收', { exact: true })).toBeVisible();
		await expect(context.browser.locator('.el-message-box:visible')).toHaveCount(0);
		expect(fixture.calls.filter((call) => call.method === 'DELETE')).toHaveLength(0);
		fixture.verify();
	} finally {
		fixture.save('bell-title-click');
	}
});
