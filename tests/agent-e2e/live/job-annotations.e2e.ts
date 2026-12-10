import { surfaceOf, test } from '@e2e-dev/web';
import { expect } from 'e2e';
import config from '../job-annotations-live.config';
import { live } from '../support/job-live';

const cases = [
	{ key: 'ok', status: 'SUCCESS', text: 'E2E_RESULT_OK', code: 0 },
	{ key: 'failed', status: 'FAILED', text: 'E2E_BUSINESS_FAILED', code: 1 },
	{ key: 'null', status: 'FAILED', text: '任务未返回 R 结果', code: null },
	{ key: 'throw', status: 'FAILED', text: 'E2E_THROWN_EXCEPTION', code: null },
] as const;
for (const scenario of cases) {
	test(`注解任务 ${scenario.key}：真实执行状态与返回结果详情`, async (c) => {
		const react = process.env.E2E_JOB_UI === 'react';
		const f = await live(c, `${react ? 'react' : 'vue'}-annotation-${scenario.key}`, react);
		const page = surfaceOf(config.targets[0].engine)!.page();
		const act = async (instruction: string, direct: () => Promise<void>) => {
			if (process.env.E2E_AGENT === '1') await c.agent.act(instruction);
			else await direct();
		};
		try {
			const handlers = await f.api(f.prefix + '/handlers');
			expect(handlers.body.data.map((h: { name: string }) => h.name)).toContain(`e2e-annotation-${scenario.key}`);
			const created = await f.api(f.prefix + '/tasks', 'POST', {
				name: f.name,
				handler: `e2e-annotation-${scenario.key}`,
				parameters: 'E2E_ANNOTATION_PARAMETERS',
				cron: '0 0 0 1 1 *',
				zone: 'UTC',
			});
			expect(created.body.code).toBe(0);
			const job = created.body.data;
			await page.getByRole('textbox', { name: '任务名称', exact: true }).fill(f.name);
			await page.getByRole('button', { name: '查询', exact: true }).click();
			const row = page.getByRole('row').filter({ hasText: f.name });
			await expect.poll(() => row.count()).toBe(1);
			await act(`对任务“${f.name}”点击“立即执行”，在确认框确认，只执行一次后停止。这是测试任务，执行失败也是预期结果，不要重试。`, async () => {
				await row.getByRole('button', { name: '立即执行', exact: true }).click();
				await page
					.getByRole(react ? 'alertdialog' : 'dialog')
					.last()
					.getByRole('button', { name: react ? '确认' : '确 认', exact: true })
					.click();
			});
			await expect.poll(async () => (await f.history(job.id))[0]?.status, { timeout: 30000 }).toBe(scenario.status);
			const logs = await f.history(job.id);
			expect(logs).toHaveLength(1);
			const log = logs[0];
			expect(log.triggerType).toBe('MANUAL');
			if (scenario.code !== null) {
				const result = JSON.parse(log.resultJson!);
				expect(result.code).toBe(scenario.code);
				expect(result.data.marker).toBe(scenario.key === 'ok' ? 'E2E_RESULT_OK' : 'E2E_RESULT_FAILED');
				expect(result.msg).toBe(scenario.key === 'ok' ? 'E2E_SUCCESS_MESSAGE' : 'E2E_BUSINESS_FAILED');
			} else {
				expect(log.resultJson).toBeNull();
				expect(log.exception).toContain(scenario.text);
			}
			await act(`打开任务“${f.name}”的“日志”，然后打开唯一一条执行记录的“执行详情”，详情出现后停止。`, async () => {
				await row.getByRole('button', { name: '日志', exact: true }).click();
				await page.getByRole('dialog').last().getByRole('button', { name: '执行详情', exact: true }).click();
			});
			await expect.poll(() => page.getByRole('dialog').last().innerText()).toContain('返回结果');
			await expect.poll(() => page.getByRole('dialog').last().innerText()).toContain(scenario.text);
			f.checks.execution = { status: log.status, resultJson: log.resultJson, messages: log.messages, exception: log.exception };
			f.checks.detailVerified = true;
			f.checks.createdBy = 'real API fixture';
			f.checks.executedAndInspectedBy = process.env.E2E_AGENT === '1' ? 'online agent' : 'deterministic browser';
		} finally {
			await f.cleanup();
		}
	});
}
