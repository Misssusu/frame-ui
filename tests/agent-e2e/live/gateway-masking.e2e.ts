import { test } from '@e2e-dev/web';
import { credentials, expect } from 'e2e';
import { writeFileSync } from 'node:fs';
import { createCipheriv } from 'node:crypto';

test('租户网关脱敏独立于聊天风控，保存回读并阻断用户覆盖', async (c) => {
	// 当前环境登录使用前端同款 AES-CFB；凭据只来自 runner 环境，不写入报告。
	const key = Buffer.from(process.env.VITE_PWD_ENC_KEY!);
	const cipher = createCipheriv('aes-128-cfb', key, key);
	cipher.setAutoPadding(false);
	const encrypted = Buffer.concat([cipher.update(process.env.E2E_LIVE_PASSWORD!), cipher.final()]).toString('base64');
	const login = await fetch(
		'http://127.0.0.1:9999/admin/oauth2/token?' +
			new URLSearchParams({ username: process.env.E2E_LIVE_USERNAME!, grant_type: 'password', scope: 'server' }),
		{
			method: 'POST',
			headers: {
				Authorization: 'Basic ' + Buffer.from(process.env.VITE_OAUTH2_PASSWORD_CLIENT!).toString('base64'),
				'Content-Type': 'application/x-www-form-urlencoded',
				'Enc-Flag': 'false',
			},
			body: new URLSearchParams({ password: encrypted }),
		}
	);
	const auth = await login.json();
	expect(typeof auth.access_token).toBe('string');
	const api = async (path: string, method = 'GET', data?: unknown) => {
		const r = await fetch('http://127.0.0.1:9999/admin' + path, {
			method,
			headers: { Authorization: 'Bearer ' + auth.access_token, 'TENANT-ID': '1', 'Content-Type': 'application/json', 'Enc-Flag': 'false' },
			body: data ? JSON.stringify(data) : undefined,
		});
		return { status: r.status, body: await r.json() };
	};
	const original = (await api('/aiGateway/accounts/tenant')).body.data;
	const chatRisk = (await api('/aiRisk')).body.data;
	// 测试前由运行准备关闭聊天风控，验证网关脱敏完全独立。
	expect(chatRisk.enabled).toBe(false);
	expect(chatRisk).not.toHaveProperty('gatewayMaskingEnabled');
	expect(chatRisk).not.toHaveProperty('gatewayMaskingWords');
	const word = 'E2E-Agent-合成内部项目';
	expect(original.gatewayMaskingEnabled).toBe(false);
	expect(original.gatewayMaskingWords ?? []).toEqual([]);
	const fields = (account: Record<string, unknown>) =>
		Object.fromEntries(
			['status', 'rpmLimit', 'tpmLimit', 'concurrencyLimit', 'allowedIps', 'gatewayMaskingEnabled', 'gatewayMaskingWords'].map((key) => [
				key,
				key === 'gatewayMaskingWords' ? account[key] ?? [] : account[key],
			])
		);
	let saved: Record<string, unknown> | undefined;
	const act = async (instruction: string, deterministic: () => Promise<void>) => {
		if (process.env.E2E_AGENT === '1') await c.agent.act(instruction);
		else await deterministic();
	};
	try {
		await c.app.open('/#/login');
		const account = credentials.user('site');
		await c.browser.locator('input[placeholder="请输入用户名"]').fill(account.username);
		await c.browser.locator('input[type="password"]').fill(account.password);
		await c.screen.getByRole('button', { name: '登 录', exact: true }).tap();
		await expect.poll(async () => !(await c.browser.url()).includes('/login'), { timeout: 30000 }).toBe(true);
		await c.app.open('/#/knowledge/aiRisk/index');
		await expect(c.browser.locator('#risk-whitelist')).toBeVisible();
		await expect(c.browser.locator('#risk-masking')).toHaveCount(0);
		await c.app.open('/#/knowledge/aiGateway/index');
		await c.screen.getByRole('tab', { name: '默认策略', exact: true }).tap();
		await act('点击“配置策略”，打开租户默认策略面板后停止。', async () => {
			await c.screen.getByRole('button', { name: '配置策略', exact: true }).tap();
		});
		const wordsInput = c.browser.locator('textarea[aria-label="自定义脱敏词"]');
		await expect(wordsInput).toBeVisible();
		await act('点击“数据脱敏”下面的开关一次；看到旁边显示“已启用”即完成并停止，不再重复点击或检查，不修改其他配置。', async () => {
			await c.browser.locator('.el-drawer .el-switch').tap();
		});
		await expect(c.screen.getByRole('switch', { name: '启用网关数据脱敏', exact: true })).toBeChecked();
		await act(`在“自定义脱敏词”文本框中填写一行“${word}”，完成后停止，不保存。`, async () => {
			await wordsInput.fill(word);
		});
		await expect(wordsInput).toHaveValue(word);
		await act('点击租户策略面板底部的“保存”一次，完成保存后停止。', async () => {
			await c.browser.locator('.el-drawer').getByRole('button', { name: '保存', exact: true }).tap();
		});
		await expect
			.poll(async () => {
				const r = (await api('/aiGateway/accounts/tenant')).body.data;
				if (r.gatewayMaskingEnabled && r.gatewayMaskingWords.includes(word)) {
					saved = fields(r);
					return true;
				}
				return false;
			})
			.toBe(true);
		await c.browser.reload();
		await c.screen.getByRole('tab', { name: '默认策略', exact: true }).tap();
		await c.screen.getByRole('button', { name: '配置策略', exact: true }).tap();
		await expect(wordsInput).toHaveValue(word);
		await expect(c.screen.getByRole('switch', { name: '启用网关数据脱敏', exact: true })).toBeChecked();
		await expect
			.poll(() =>
				c.browser.evaluate(() =>
					Array.from(document.querySelectorAll('.el-drawer')).some((el) => {
						const rect = el.getBoundingClientRect();
						return rect.width > 0 && rect.left >= 0 && Math.abs(rect.right - window.innerWidth) < 1;
					})
				)
			)
			.toBe(true);
		const screenshot = await c.app.screenshot();
		await c.browser.evaluate(() => document.documentElement.classList.add('dark'));
		await c.app.screenshot();
		await c.browser.evaluate(() => document.documentElement.classList.remove('dark'));
		const selfAccounts = (await api('/aiGateway/me/accounts')).body.data;
		expect(selfAccounts.find((item: { accountType: string }) => item.accountType === 'TENANT').gatewayMaskingWords).toBeNull();
		const userAccount = selfAccounts.find((item: { accountType: string }) => item.accountType === 'USER');
		const override = await api('/aiGateway/accounts/' + userAccount.id, 'PUT', { ...fields(userAccount), gatewayMaskingEnabled: false });
		expect(override.status).toBe(400);
		expect(override.body.msg).toContain('仅租户默认策略');
		expect((await api('/aiRisk')).body.data.enabled).toBe(false);
		const blocked = await api('/openai/v1/chat/completions', 'POST', {
			model: 'deepseek-flash',
			messages: [{ role: 'user', content: 'password: synthetic-e2e-not-real' }],
		});
		expect(blocked.status).toBe(400);
		expect(blocked.body.error.code).toBe('masking_credential_blocked');
		writeFileSync(
			process.env.E2E_MASKING_EVIDENCE! + '.checks.json',
			JSON.stringify({
				agent: process.env.E2E_AGENT === '1',
				screenshot,
				chatRiskDisabled: true,
				userOverrideRejected: true,
				credentialBlocked: true,
			})
		);
	} finally {
		const now = (await api('/aiGateway/accounts/tenant')).body.data;
		if (now.gatewayMaskingWords?.includes(word)) {
			if (saved) expect(fields(now)).toEqual(saved);
			const restored = await api('/aiGateway/accounts/' + original.id, 'PUT', fields(original));
			expect(restored.body.code).toBe(0);
			const back = (await api('/aiGateway/accounts/tenant')).body.data;
			expect(fields(back)).toEqual(fields(original));
			writeFileSync(process.env.E2E_MASKING_EVIDENCE!, JSON.stringify({ restored: true, agent: process.env.E2E_AGENT === '1' }));
		}
	}
});
