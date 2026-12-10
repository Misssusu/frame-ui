import { test } from '@e2e-dev/web';
import { expect } from 'e2e';
import { act } from '../support/flow-version';
import { workspace } from '../support/flow-workspace';

test('两类草稿：设计恢复修改保存、申请填写保存后重新打开恢复', async (context) => {
	const fixture = await workspace(context);
	const { app, browser, screen } = context;
	try {
		await app.open('/#/flow/create/all');
		await act(
			context,
			'点击“设计草稿箱”，在“草稿验收”一行点击“恢复”。将流程名称改成“草稿修改验收”，然后点击页面底部“保存草稿”一次。看到保存成功后停止，不发布流程。',
			async () => {
				await screen.getByRole('button', { name: '设计草稿箱', exact: true }).tap();
				await browser.locator('tr').filter({ hasText: '草稿验收' }).getByRole('button', { name: '恢复', exact: true }).tap();
				await browser.locator('input[placeholder="请输入流程名称"]').fill('草稿修改验收');
				await screen.getByRole('button', { name: '保存草稿', exact: true }).tap();
			}
		);
		await expect.poll(() => fixture.drafts.get('design-seed')?.revision).toBe(2);
		expect(fixture.drafts.get('design-seed')?.revision).toBe(2);
		const design = JSON.parse(String(fixture.drafts.get('design-seed')?.payload));
		expect(design.step1.name).toBe('草稿修改验收');
		expect(design.process.childNode.reminderMinutes).toBe(60);
		await app.open('/#/flow/list/index');
		await act(
			context,
			'在流程列表中点击“草稿报销”打开申请抽屉，将“申请金额”填写为“321”，点击“保存申请草稿”一次，然后点击“取消”关闭申请抽屉。不要提交申请。',
			async () => {
				await screen.getByText('草稿报销', { exact: true }).tap();
				await browser.locator('input[placeholder="申请金额"]').fill('321');
				await screen.getByRole('button', { name: '保存申请草稿', exact: true }).tap();
				await expect.poll(() => fixture.calls.filter((c) => c.path === '/admin/workspace/drafts' && c.method === 'POST').length).toBe(2);
				await browser.locator('.el-drawer:visible').getByRole('button', { name: '取消', exact: true }).tap();
			}
		);
		await act(context, '点击“草稿报销”的“立即发起”，在草稿弹窗点击“继续填写”。看到申请金额恢复后停止，不修改或提交。', async () => {
			await screen.getByText('草稿报销', { exact: true }).tap();
			await screen.getByRole('button', { name: '继续填写', exact: true }).tap();
		});
		await expect(browser.locator('input[placeholder="申请金额"]')).toHaveValue('321');
		expect(fixture.calls.filter((c) => c.path === '/admin/workspace/drafts' && c.method === 'POST')).toHaveLength(2);
		expect(fixture.calls.filter((c) => /startProcessInstance|process\/create/.test(c.path))).toHaveLength(0);
		fixture.verify();
	} finally {
		fixture.save('workspace-drafts');
	}
});

test('催办成功与限频错误提示', async (context) => {
	const fixture = await workspace(context);
	const { app, browser, screen } = context;
	try {
		await app.open('/#/flow/task/started');
		await act(context, '找到“催办验收流程”一行，点击“催办”一次。看到发送成功后停止。', async () => {
			await browser.locator('tr').filter({ hasText: '催办验收流程' }).getByRole('button', { name: '催办', exact: true }).tap();
		});
		await Promise.all([
			expect(screen.getByText('已发送催办，请十分钟后再试', { exact: true })).toBeVisible({ timeout: 180000 }),
			act(context, '再次点击“催办验收流程”一行的“催办”一次。预期出现“已发送催办，请十分钟后再试”，出现即完成，停止且不要重试。', async () => {
				await browser.locator('tr').filter({ hasText: '催办验收流程' }).getByRole('button', { name: '催办', exact: true }).tap();
			}),
		]);
		expect(fixture.urgeCount()).toBe(2);
		await expect(screen.getByRole('button', { name: '回调记录', exact: true })).toHaveCount(0);
		fixture.verify();
	} finally {
		fixture.save('workspace-notices');
	}
});
