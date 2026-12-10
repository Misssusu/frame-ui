import base from './job.config';
import type { E2EConfig } from 'e2e';
import { existsSync } from 'node:fs';
for (const file of ['../../.env', '../../.env.development', '../../.env.development.local', process.env.E2E_LIVE_ENV]) {
	if (file && existsSync(file)) process.loadEnvFile(file);
}
export default {
	...base,
	tests: ['live/job-management.e2e.ts'],
	credentials: { site: { username: process.env.E2E_LIVE_USERNAME!, password: process.env.E2E_LIVE_PASSWORD! } },
	trace: 'off',
	video: 'off',
	workers: 1,
	retries: 0,
	timeout: process.env.E2E_AGENT === '1' ? 900000 : 120000,
} satisfies E2EConfig;
