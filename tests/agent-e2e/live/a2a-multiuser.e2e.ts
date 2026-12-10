import { test } from '@e2e-dev/web';
import { credentials, expect } from 'e2e';
import { mkdirSync, writeFileSync } from 'node:fs';
for (const i of [0, 1]) {
	test(`A2A 用户 ${i + 1} ${process.env.A2A_SEND === '1' ? '超级模式真实发送' : '登录并检查 AI 助手入口'}`, async (c) => {
		await c.app.open('/#/login');
		const account = credentials.user('user' + i);
		await c.browser.locator('input[placeholder="请输入用户名"]').fill(account.username);
		await c.browser.locator('input[type="password"]').fill(account.password);
		const response = c.browser.waitForResponse(/oauth2\/token/, { timeout: 15000 });
		await c.screen.getByRole('button', { name: '登 录', exact: true }).tap();
		const login = await response;
		expect(login.status).toBe(200);
		await expect.poll(async () => !(await c.browser.url()).includes('/login'), { timeout: 30000 }).toBe(true);
		await c.app.open('/#/knowledge/aiChat/index');
		await expect(c.screen.getByRole('textbox', { name: 'Enter 发送，Alt + Enter 换行', exact: true })).toBeVisible();
		if (process.env.A2A_SEND === '1') {
			if (!process.env.A2A_OUTPUT_DIR) throw new Error('真实发送需要 A2A_OUTPUT_DIR');
			const act = async (instruction: string, deterministic: () => Promise<void>) => {
				if (process.env.E2E_AGENT === '1') await c.agent.act(instruction);
				else await deterministic();
			};
			await act('将左侧 AI场景切换为 Agent Skills，完成后停止，不发送消息。', async () => {
				await c.browser.locator('.el-select__wrapper').first().tap();
				await c.screen.getByRole('option', { name: 'Agent Skills', exact: true }).tap();
			});
			const toggle = c.screen.getByRole('checkbox');
			await expect(toggle).toBeVisible();
			await act('勾选聊天输入框左侧的“超级模式”开关，完成后停止，不发送消息。', async () => {
				await toggle.tap();
			});
			await expect(toggle).toBeChecked();
			const marker = `A2A_UI_USER_${i + 1}_${Date.now()}`;
			const browserProbe = process.env.A2A_BROWSER_PROBE === '1';
			const prompt = browserProbe
				? `请通过终端实际执行以下验证：node -e "console.log('NODE_OK')"；python -c "print('PYTHON_OK')"；agent-browser open 'data:text/html,<title>A2A_BROWSER_OK</title><h1>Browser OK</h1>'；agent-browser get title。确认工具输出包含 NODE_OK、PYTHON_OK、A2A_BROWSER_OK 后，最终只回复 ${marker}。不要读取业务文件，不要访问外部网站。`
				: `只回复 ${marker}，不调用工具，不读取或修改文件。`;
			// 旁路读取真实 SSE；页面收到 DONE 后会主动 abort，不能依赖 response.text()。
			await c.browser.evaluate(() => {
				const state = window as Window & { __a2aStream?: string };
				state.__a2aStream = '';
				const Original = window.EventSource;
				window.EventSource = class extends Original {
					constructor(url: string | URL, init?: EventSourceInit) {
						super(url, init);
						if (String(url).includes('/chat/msg/list')) {
							this.addEventListener('message', (event) => {
								state.__a2aStream += `data:${event.data}\n`;
							});
						}
					}
				};
				return null;
			});
			const creation = c.browser.waitForResponse(/\/chat\/create/, { timeout: 60000 });
			const stream = c.browser.waitForResponse(/\/chat\/msg\/list/, { timeout: 90000 });
			await act(`在聊天输入框输入“${prompt}”并发送一次，发出后立即停止，不再发送或重试。`, async () => {
				const input = c.screen.getByRole('textbox', { name: 'Enter 发送，Alt + Enter 换行', exact: true });
				await input.fill(prompt);
				await input.press('Enter');
			});
			const created = await (await creation).json<{ code: number; data: string }>();
			expect(created.code).toBe(0);
			const response = await stream;
			expect(response.status).toBe(200);
			await expect
				.poll(async () => c.browser.evaluate(() => (window as Window & { __a2aStream?: string }).__a2aStream?.includes('[DONE]') || false), {
					timeout: 90000,
				})
				.toBe(true);
			const body = await c.browser.evaluate(() => (window as Window & { __a2aStream?: string }).__a2aStream || '');
			const events = body
				.split('\n')
				.filter((l) => l.startsWith('data:'))
				.map((l) => JSON.parse(l.slice(5)));
			const answer = events.map((e) => (e.message === '[DONE]' ? '' : e.message || '')).join('');
			const tools = events.filter((e) => e.toolInfo).map((e) => e.toolInfo);
			const terminal = events.find((e) => e.agentInfo && e.finish)?.agentInfo;
			mkdirSync(process.env.A2A_OUTPUT_DIR, { recursive: true });
			writeFileSync(
				`${process.env.A2A_OUTPUT_DIR}/ui-user-${i + 1}.json`,
				JSON.stringify({ recordKey: created.data, marker, answer, terminal, tools }, null, 2)
			);
			// 工具调用前允许进度说明；工具场景验证最终文本以唯一标记结尾。
			if (browserProbe) {
				expect(answer.trim().endsWith(marker)).toBe(true);
				expect(answer.split(marker).length).toBe(2);
			} else expect(answer.trim()).toBe(marker);
			expect(terminal?.status).toBe('1');
			expect(terminal?.error).toBe(null);
			await expect(c.browser.locator('.message-assistant .markdown-content .ai-md').last()).toContainText(marker);
			if (browserProbe) {
				const output = tools.map((t) => t.params || '').join('\n');
				expect(output).toMatch(/(?:^|\n)NODE_OK(?:\r?\n|$)/);
				expect(output).toMatch(/(?:^|\n)PYTHON_OK(?:\r?\n|$)/);
				expect(output).toMatch(/(?:^|\n)A2A_BROWSER_OK(?:\r?\n|$)/);
			}
		}
	});
}
