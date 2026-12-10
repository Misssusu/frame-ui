import { web } from '@e2e-dev/web';
import type { E2EConfig } from 'e2e';
import { chatgpt } from 'e2e/oauth/chatgpt';
import { existsSync } from 'node:fs';
import { fileURLToPath } from 'node:url';

const envFile = fileURLToPath(new URL('.env.local', import.meta.url));
if (existsSync(envFile)) process.loadEnvFile(envFile);

const useAgent = process.env.E2E_AGENT === '1';
const modelId = process.env.E2E_MODEL_ID || 'gpt-6.2-sol';

export default {
	tests: ['specs/*.e2e.ts'],
	targets: [
		{
			name: 'chromium',
			engine: web({
				browser: 'chromium',
				viewport: { width: 1440, height: 1000 },
			}),
			app: { url: process.env.E2E_BASE_URL || 'http://127.0.0.1:8888' },
		},
	],
	...(useAgent
		? {
				agents: {
					default: {
						model: chatgpt(modelId),
						providerOptions: { openai: { reasoningEffort: 'max', serviceTier: 'ultrafast' } },
						maxSteps: 8,
						maxModelCalls: 8,
					},
				},
		  }
		: {}),
	workers: 1,
	retries: 0,
	timeout: useAgent ? 360000 : 45000,
	assertionTimeout: 10000,
	trace: 'retain-on-failure',
	reporters: ['list', 'markdown'],
} satisfies E2EConfig;
