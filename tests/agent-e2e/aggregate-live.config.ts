import base from './site-captcha-live.config';
import type { E2EConfig } from 'e2e';
export default {
	...base,
	tests: ['live/ai-flow-variable-aggregator.e2e.ts'],
	timeout: 480000,
	retries: 0,
	workers: 1,
	trace: 'off',
	video: 'off',
} satisfies E2EConfig;
