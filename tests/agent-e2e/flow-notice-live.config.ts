import base from './site-captcha-live.config';
import type { E2EConfig } from 'e2e';
export default {
	...base,
	tests: ['live/flow-notice-lifecycle.e2e.ts'],
	timeout: 480000,
	workers: 1,
	retries: 0,
	trace: 'off',
	video: 'off',
} satisfies E2EConfig;
