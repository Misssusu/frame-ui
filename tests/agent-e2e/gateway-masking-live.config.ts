import base from './e2e.config';
import type { E2EConfig } from 'e2e';
import { existsSync } from 'node:fs';
for (const file of ['../../.env', '../../.env.development', '../../.env.development.local']) {
	if (existsSync(file)) process.loadEnvFile(file);
}
export default {
	...base,
	tests: ['live/gateway-masking.e2e.ts'],
	credentials: { site: { username: process.env.E2E_LIVE_USERNAME!, password: process.env.E2E_LIVE_PASSWORD! } },
	trace: 'off',
	video: 'off',
	workers: 1,
	retries: 0,
	timeout: 360000,
} satisfies E2EConfig;
