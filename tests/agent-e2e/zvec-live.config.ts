import base from './site-captcha-live.config';
import type { E2EConfig } from 'e2e';

export default {
	...base,
	tests: ['live/zvec.e2e.ts'],
	timeout: 360000,
	workers: 1,
	retries: 0,
} satisfies E2EConfig;
