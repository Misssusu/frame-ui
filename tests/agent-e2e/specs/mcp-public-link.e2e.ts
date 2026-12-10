import { test } from '@e2e-dev/web';
import { expect } from 'e2e';
import { act } from '../support/flow-version';

for (const missing of [false, true]) {
	test(`发布链接匿名 MCP：${missing ? '配置缺失显示明确错误' : '发送并显示成功响应'}`, async (context) => {
		const { browser, app, screen } = context;
		const calls: { path: string; body: { id?: string; accessKey?: string; params?: { prompt?: string } }; authorization: string | undefined }[] = [];
		const unexpected: string[] = [];
		const origin = new URL(process.env.E2E_BASE_URL || 'http://127.0.0.1:8888').origin;
		const message = missing ? '指定 MCP 配置不存在或不可访问' : 'MCP 匿名调用隔离测试成功';
		await browser.route(`${origin}/api/**`, async (route) => {
			const request = route.request;
			const path = new URL(request.url).pathname;
			if (path === '/api/admin/aiFlow/details') {
				return route.fulfill({
					json: {
						code: 0,
						data: {
							id: '987635',
							name: 'MCP 发布链接验收',
							publicFlag: '1',
							dsl: JSON.stringify({ nodes: [{ id: 'start', type: 'start', inputParams: [], outputParams: [] }], edges: [] }),
						},
					},
				});
			}
			if (path === '/api/admin/aiFlow/execute/stream') {
				calls.push({ path, body: JSON.parse(request.postData || '{}'), authorization: request.headers.authorization });
				const events = missing
					? [{ type: 'ERROR', error: message }]
					: [
							{ type: 'CONTENT', content: message },
							{ type: 'FLOW_DONE', result: {}, nodes: [] },
					  ];
				return route.fulfill({
					headers: { 'content-type': 'text/event-stream' },
					body: events.map((event) => `data: ${JSON.stringify(event)}\n\n`).join(''),
				});
			}
			unexpected.push(path);
			return route.fulfill({ status: 501, json: { code: 1, msg: '未声明的隔离接口' } });
		});
		await app.open('/bot/index.html#/false/flow/987635/1/chat');
		await expect(screen.getByRole('textbox', { name: '向 MCP 发布链接验收 发送消息' })).toBeVisible();
		await act(context, `在底部聊天输入框输入“检查 MCP”，发送一次。等待出现“${message}”后停止。这是预期结果，不要重试或进行其他操作。`, async () => {
			await browser.locator('textarea').fill('检查 MCP');
			await browser.locator('textarea').press('Enter');
		});
		await expect(browser.locator('main').getByText(message, { exact: true })).toBeVisible();
		expect(calls).toHaveLength(1);
		expect(calls[0].body.id).toBe('987635');
		expect(calls[0].body.params?.prompt).toBe('检查 MCP');
		expect(calls[0].authorization || '').toBe('');
		expect(calls[0].body.accessKey).toBeUndefined();
		expect(unexpected).toEqual([]);
	});
}
