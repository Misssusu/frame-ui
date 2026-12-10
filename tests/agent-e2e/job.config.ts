import base from './e2e.config';
import type { E2EConfig } from 'e2e';
export default {
	...base,
	tests: ['specs/job-management.e2e.ts'],
	timeout: process.env.E2E_AGENT === '1' ? 600000 : 60000,
} satisfies E2EConfig;
