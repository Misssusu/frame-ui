import { web } from '@e2e-dev/web';
import type { E2EConfig } from 'e2e';
import base from './e2e.config';
import { readFileSync } from 'node:fs';
const accounts = JSON.parse(readFileSync(process.env.A2A_ACCOUNTS_FILE!, 'utf8'));
export default {
	tests: ['live/a2a-multiuser.e2e.ts'],
	targets: [
		{ name: 'chromium', engine: web({ browser: 'chromium', viewport: { width: 1440, height: 1000 } }), app: { url: 'http://127.0.0.1:8888' } },
	],
	credentials: Object.fromEntries(
		accounts.map((a: { username: string; password: string }, i: number) => ['user' + i, { username: a.username, password: a.password }])
	),
	agents: base.agents,
	workers: 1,
	retries: 0,
	timeout: 180000,
	trace: 'off',
	video: 'off',
	reporters: ['list', 'markdown'],
} satisfies E2EConfig;
