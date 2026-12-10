import { test, surfaceOf } from '@e2e-dev/web';
import { credentials, expect } from 'e2e';
import { mkdirSync, writeFileSync } from 'node:fs';
import type { Context } from '../support/flow-version';
import config from '../site-captcha-live.config';

// 完整终端对象仅保留在浏览器内存，用于恢复，不进入模型和报告。
async function operation(c: Context, action: string, mode = '') {
	return c.browser.evaluate(async (input) => {
		const { action, mode } = JSON.parse(String(input));
		const modulePath = '/src/utils/request.ts';
		const { default: request } = await import(modulePath);
		const api = async (url: string, method = 'get', data?: unknown) => {
			const r = await request({ url, method, data });
			if (r.code !== 0) throw new Error(`API ${url} failed: ${r.code}`);
			return r.data;
		};
		const w = window as any;
		const list = async () => {
			const p = await api('/admin/client/page?current=1&size=1000');
			if (p.records.length !== Number(p.total)) throw new Error('终端分页不完整');
			return p.records.map((r: any) => {
				const info = JSON.parse(r.additionalInformation || '{}');
				return { ...r, captchaFlag: info.captcha_flag, encFlag: info.enc_flag, onlineQuantity: info.online_quantity };
			});
		};
		const flags = (rows: any[]) =>
			rows.map((r) => ({ clientId: r.clientId, captchaFlag: r.captchaFlag ?? null })).sort((a, b) => a.clientId.localeCompare(b.clientId));
		if (action === 'snapshot') {
			const clients = await list();
			const site = await api('/admin/system/site-config');
			// 默认密码终端由页面源码同一配置决定，传入值仅是 client ID。
			w.__captcha7631 = { clients, site };
			return { siteMode: site.captchaType, flags: flags(clients) };
		}
		if (action === 'prepare') {
			const s = w.__captcha7631;
			const client = s.clients.find((r: any) => r.clientId === mode);
			if (!client) throw new Error('默认终端不存在');
			await api('/admin/client', 'put', { ...client, captchaFlag: '0' });
			await api('/admin/system/site-config', 'put', { captchaType: 'none' });
			return flags(await list());
		}
		if (action === 'mode') {
			await api('/admin/system/site-config', 'put', { captchaType: mode });
			return { siteMode: (await api('/admin/system/site-config')).captchaType, flags: flags(await list()) };
		}
		if (action === 'read') return { siteMode: (await api('/admin/system/site-config')).captchaType, flags: flags(await list()) };
		if (action === 'restore') {
			const s = w.__captcha7631;
			await api('/admin/system/site-config', 'put', { captchaType: s.site.captchaType });
			const current = await list();
			for (const old of s.clients) {
				const now = current.find((r: any) => r.clientId === old.clientId);
				if (now.captchaFlag !== old.captchaFlag) await api('/admin/client', 'put', { ...now, captchaFlag: old.captchaFlag });
			}
			return {
				restored: JSON.stringify(flags(await list())) === JSON.stringify(flags(s.clients)),
				siteMode: (await api('/admin/system/site-config')).captchaType,
			};
		}
	}, JSON.stringify({ action, mode }));
}
async function login(c: Context) {
	await c.app.open('/#/login');
	const page = surfaceOf(config.targets[0].engine)!.page();
	page.on('response', async (r) => {
		if (new URL(r.url()).pathname.endsWith('/oauth2/token')) {
			const b = await r.json().catch(() => ({}));
			console.log('login result', JSON.stringify({ status: r.status(), error: b.error, message: b.msg || b.error_description }));
		}
	});
	const account = credentials.user('site');
	await c.browser.locator('input[placeholder="请输入用户名"]').fill(account.username);
	await c.browser.locator('input[type="password"]').fill(account.password);
	await c.screen.getByRole('button', { name: '登 录', exact: true }).tap();
	await expect.poll(async () => (await c.browser.url()).includes('/login'), { timeout: 30000 }).toBe(false);
}
for (const scenario of ['api', 'ui']) {
	test(`7631 ${scenario}: 验证码模式变更保留终端开关`, async (c) => {
		await login(c);
		const evidence: any = { scenario, agent: process.env.E2E_AGENT === '1', checks: [], requests: [] };
		const defaultId = (process.env.VITE_OAUTH2_PASSWORD_CLIENT || '').split(':')[0];
		if (!defaultId) throw new Error('缺少默认终端配置');
		evidence.original = await operation(c, 'snapshot');
		try {
			const before = await operation(c, 'prepare', defaultId);
			evidence.before = before;
			if (scenario === 'api') {
				for (const mode of ['math', 'clickWord', 'blockPuzzle', 'none']) {
					const after: any = await operation(c, 'mode', mode);
					evidence.checks.push(after);
					expect(after.siteMode).toBe(mode);
					expect(after.flags).toEqual(before);
				}
			} else {
				const page = surfaceOf(config.targets[0].engine)!.page();
				page.on('request', (r) => {
					const path = new URL(r.url()).pathname;
					if (r.method() === 'PUT' && /\/admin\/(client|system\/site-config)$/.test(path)) {
						const body = r.postDataJSON();
						evidence.requests.push({
							path,
							method: r.method(),
							clientId: body?.clientId,
							captchaFlag: body?.captchaFlag,
							captchaType: body?.captchaType,
						});
					}
				});
				await c.browser.evaluate(() => {
					location.hash = '/admin/siteconfig/index';
					return true;
				});
				await expect(c.screen.getByRole('button', { name: '数学题', exact: true })).toBeVisible();
				if (process.env.E2E_AGENT === '1') {
					await c.agent.act('在网站设置的安全策略中点击验证码模式“数学题”一次，然后点击“保存配置”一次。完成后停止，不操作其他配置。');
				} else {
					await c.screen.getByRole('button', { name: '数学题', exact: true }).tap();
					await expect.poll(async () => evidence.requests.filter((r: any) => r.path.endsWith('/client')).length).toBe(1);
					await c.screen.getByRole('button', { name: '保存配置', exact: true }).tap();
				}
				await expect.poll(async () => ((await operation(c, 'read')) as any).siteMode).toBe('math');
				const after: any = await operation(c, 'read');
				evidence.checks.push(after);
				expect(after.flags).toEqual(before);
			}
		} finally {
			evidence.cleanup = await operation(c, 'restore');
			const folder = process.env.E2E_CAPTCHA_EVIDENCE || '.e2e/captcha-evidence';
			mkdirSync(folder, { recursive: true });
			writeFileSync(`${folder}/${scenario}.json`, JSON.stringify(evidence, null, 2));
			expect(evidence.cleanup.restored).toBe(true);
			expect(evidence.cleanup.siteMode).toBe(evidence.original.siteMode);
		}
	});
}
