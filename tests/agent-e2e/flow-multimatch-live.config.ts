import base from './site-captcha-live.config';
import type { E2EConfig } from 'e2e';
export default {
	...base,
	tests: ['live/flow-multimatch.e2e.ts'],
	timeout: 360000,
	retries: 0,
	workers: 1,
	trace: 'off',
	video: 'off',
} satisfies E2EConfig;
