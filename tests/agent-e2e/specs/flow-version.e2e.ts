import { test } from '@e2e-dev/web';
import { expect } from 'e2e';
import { act, missingMessage, setup } from '../support/flow-version';

test('版本切换：旧版只读与隐藏、新版可编辑、原有嵌套字段保留', async (context) => {
	const fixture = await setup(context);
	const { browser, screen } = context;
	try {
		await expect(screen.getByText('旧版A报销', { exact: true })).toBeVisible();
		await act(context, '在待办表格中找到“旧版A报销”这一行，点击该行的“开始处理”一次。等待详情抽屉打开后停止，不提交或关闭。', async () => {
			await browser.locator('tr').filter({ hasText: '旧版A报销' }).getByRole('button', { name: '开始处理' }).tap();
		});
		const amount = browser.locator('input[placeholder="报销金额"]');
		const memo = browser.locator('input[placeholder="原有嵌套备注"]');
		const extra = browser.locator('input[placeholder="新版专属字段"]');
		await expect(amount).toHaveValue('100');
		await expect(amount).toBeDisabled();
		await expect(memo).toHaveValue('版本A原有备注');
		await expect(memo).toBeEnabled();
		await expect(extra).not.toBeVisible();
		expect(fixture.calls.filter((c) => c.path === '/admin/task/queryTask').map((c) => c.query)).toEqual([{ taskId: 'task-A', view: 'false' }]);
		await act(
			context,
			'关闭当前“旧版A报销”详情抽屉，然后在待办表格“新版B报销”这一行点击一次“开始处理”。等待新版详情打开后停止，不提交。',
			async () => {
				await browser.locator('.el-drawer:visible .el-drawer__close-btn').tap();
				await browser.locator('tr').filter({ hasText: '新版B报销' }).getByRole('button', { name: '开始处理' }).tap();
			}
		);
		await expect(amount).toHaveValue('200');
		await expect(amount).toBeEnabled();
		await expect(extra).toBeVisible();
		await expect(extra).toBeEnabled();
		await expect(memo).toHaveValue('版本B原有备注');
		await act(context, '把“报销金额”输入框的值改为“250”，然后停止。不要点击提交、拒绝、转办或关闭。', async () => {
			await amount.fill('250');
		});
		await expect(amount).toHaveValue('250');
		expect(fixture.calls.filter((c) => c.path === '/admin/task/queryTask').map((c) => c.query.taskId)).toEqual(['task-A', 'task-B']);
		fixture.verify();
	} finally {
		fixture.save('version-switch');
	}
});

test('缺少快照：提示错误且不打开任务详情、不发送审批', async (context) => {
	const fixture = await setup(context, true);
	const { browser, screen } = context;
	try {
		await expect(screen.getByText('旧版A报销', { exact: true })).toBeVisible();
		await Promise.all([
			expect(screen.getByText(missingMessage, { exact: true })).toBeVisible(),
			act(
				context,
				'在待办表格“旧版A报销”这一行点击一次“开始处理”。预期会出现“缺少节点版本快照”错误提示；看到该错误即结束，绝对不要重试或操作其他任务。',
				async () => {
					await browser.locator('tr').filter({ hasText: '旧版A报销' }).getByRole('button', { name: '开始处理' }).tap();
				}
			),
		]);
		await expect(browser.locator('.el-drawer:visible')).not.toBeVisible();
		await expect(screen.getByRole('button', { name: '提交', exact: true })).not.toBeVisible();
		expect(fixture.calls.filter((c) => c.path === '/admin/task/queryTask')).toHaveLength(1);
		fixture.verify();
	} finally {
		fixture.save('missing-snapshot');
	}
});
