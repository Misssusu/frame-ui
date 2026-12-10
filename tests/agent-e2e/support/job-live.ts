import { credentials, expect } from 'e2e';
import { createCipheriv } from 'node:crypto';
import { mkdirSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import type { Context } from './job';
import type { Job, JobLog } from '../../../src/types/job';

export async function live(c: Context, suffix: string, react = false) {
	const name = `AgentE2E-Job-${Date.now()}-${suffix}`;
	const username = process.env.E2E_LIVE_USERNAME,
		password = process.env.E2E_LIVE_PASSWORD;
	if (!username || !password) throw new Error('缺少 E2E_LIVE_USERNAME / E2E_LIVE_PASSWORD');
	const key = Buffer.from(process.env.VITE_PWD_ENC_KEY!);
	const cipher = createCipheriv('aes-128-cfb', key, key);
	cipher.setAutoPadding(false);
	const encrypted = Buffer.concat([cipher.update(password), cipher.final()]).toString('base64');
	const baseUrl = process.env.E2E_BACKEND_URL || 'http://127.0.0.1:9999/admin';
	const response = await fetch(baseUrl + '/oauth2/token?' + new URLSearchParams({ username, grant_type: 'password', scope: 'server' }), {
		method: 'POST',
		headers: {
			Authorization: 'Basic ' + Buffer.from(process.env.VITE_OAUTH2_PASSWORD_CLIENT!).toString('base64'),
			'Content-Type': 'application/x-www-form-urlencoded',
			'Enc-Flag': 'false',
		},
		body: new URLSearchParams({ password: encrypted }),
	});
	const auth = await response.json();
	if (typeof auth.access_token !== 'string') throw new Error(`真实测试登录失败，HTTP ${response.status}`);
	const api = async (path: string, method = 'GET', data?: unknown, tenant = '1') => {
		const res = await fetch(baseUrl + path, {
			method,
			headers: { Authorization: `Bearer ${auth.access_token}`, 'TENANT-ID': tenant, 'Content-Type': 'application/json', 'Enc-Flag': 'false' },
			body: data === undefined ? undefined : JSON.stringify(data),
		});
		return { status: res.status, body: await res.json() };
	};
	const services = await api('/job-manager/services');
	expect(services.body.code).toBe(0);
	const service = services.body.data[0] as string;
	expect(typeof service).toBe('string');
	const prefix = '/job-manager/services/' + encodeURIComponent(service);
	const tasks = async () => (await api(prefix + '/tasks?' + new URLSearchParams({ name, current: '1', size: '100' }))).body.data.records as Job[];
	const history = async (jobId = '') =>
		(await api(prefix + '/logs?' + new URLSearchParams({ name, jobId, current: '1', size: '100' }))).body.data.records as JobLog[];
	await c.app.open(react ? '/#/sign-in' : '/#/login');
	const account = credentials.user('site');
	await c.browser.locator(react ? 'input[name="username"]' : 'input[placeholder="请输入用户名"]').fill(account.username);
	await c.browser.locator('input[type="password"]').fill(account.password);
	await c.screen.getByRole('button', { name: react ? '登录' : '登 录', exact: true }).tap();
	await expect.poll(async () => !(await c.browser.url()).includes(react ? '/sign-in' : '/login'), { timeout: 30000 }).toBe(true);
	await c.app.open('/#/tools/job-manage/index');
	await expect(c.screen.getByRole('button', { name: '新增任务', exact: true })).toBeVisible();
	const checks: Record<string, unknown> = { agent: process.env.E2E_AGENT === '1', service, name, mockedBusinessApi: false };
	return {
		name,
		service,
		prefix,
		api,
		tasks,
		history,
		checks,
		async cleanup() {
			for (const job of await tasks()) {
				if (!job.name.startsWith(name)) throw new Error('拒绝清理非本次测试数据');
				await api(prefix + '/tasks/' + job.id + '/pause', 'POST');
				await expect.poll(async () => (await tasks()).find((j) => j.id === job.id)?.running, { timeout: 20000 }).toBe(false);
				expect((await api(prefix + '/tasks/' + job.id, 'DELETE')).body.code).toBe(0);
			}
			for (const log of await history()) {
				if (!log.jobName.startsWith(name) || log.status === 'RUNNING') throw new Error('拒绝清理非本次或仍在执行的数据');
				expect((await api(prefix + '/logs/' + log.id, 'DELETE')).body.code).toBe(0);
			}
			expect(await tasks()).toHaveLength(0);
			expect(await history()).toHaveLength(0);
			checks.cleaned = true;
			const dir = process.env.E2E_EVIDENCE_DIR || '.e2e/job-live-evidence';
			mkdirSync(dir, { recursive: true });
			writeFileSync(join(dir, suffix + '.json'), JSON.stringify(checks, null, 2));
		},
	};
}
