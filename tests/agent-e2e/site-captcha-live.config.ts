import base from './e2e.config';
import { existsSync } from 'node:fs';
import type { E2EConfig } from 'e2e';
for (const path of ['../../.env.development.local', '../../.env.local', '../../.env']) {
	if (existsSync(path)) process.loadEnvFile(path);
}
const username = process.env.E2E_LIVE_USERNAME || process.env.VITE_PREVIEW_USERNAME;
const password = process.env.E2E_LIVE_PASSWORD || process.env.VITE_PREVIEW_PASSWORD;
if (!username || !password) throw new Error('缺少真实联调账号');
export default {
	...base,
	tests: ['live/site-captcha.e2e.ts'],
	credentials: { site: { username, password } },
	trace: 'off',
	video: 'off',
	timeout: 240000,
} satisfies E2EConfig;
