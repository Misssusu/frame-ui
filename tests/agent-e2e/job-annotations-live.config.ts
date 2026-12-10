import base from './e2e.config';
import { readFileSync, existsSync } from 'node:fs';
import { parseEnv } from 'node:util';
import type { E2EConfig } from 'e2e';

for (const file of ['../../.env', '../../.env.development', '../../.env.development.local']) {
	if (existsSync(file)) process.loadEnvFile(file);
}
const file = process.env.E2E_CREDENTIALS_FILE;
const local = file ? parseEnv(readFileSync(file, 'utf8')) : process.env;
const username = local.E2E_LIVE_USERNAME || local.VITE_PREVIEW_USERNAME;
const password = local.E2E_LIVE_PASSWORD || local.VITE_PREVIEW_PASSWORD;
if (!username || !password) throw new Error('缺少真实联调账号配置');
process.env.E2E_LIVE_USERNAME = username;
process.env.E2E_LIVE_PASSWORD = password;
export default {
	...base,
	tests: ['live/job-annotations.e2e.ts'],
	credentials: { site: { username, password } },
	trace: 'off',
	video: 'off',
	workers: 1,
	retries: 0,
	timeout: process.env.E2E_AGENT === '1' ? 360000 : 90000,
} satisfies E2EConfig;
