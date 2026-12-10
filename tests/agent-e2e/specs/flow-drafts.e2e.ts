import { test } from '@e2e-dev/web';
import { expect } from 'e2e';
import { act, type Context } from '../support/flow-version';
import { workspace } from '../support/flow-workspace';

const flows = [
	{ flowId: 'draft-flow-a', name: '差旅申请甲' },
	{ flowId: 'draft-flow-b', name: '采购申请乙' },
];
const seed = (fixture: Awaited<ReturnType<typeof workspace>>, id: string, index: number, amount: string) => {
	fixture.drafts.set(id, {
		id,
		kind: 'APPLICATION',
		flowId: flows[index].flowId,
		title: flows[index].name,
		revision: 3,
		updatedAt: '2026-10-14 10:30:00',
		payload: JSON.stringify({ version: 'deployment-A', formData: { amount }, nodeUser: {} }),
	});
};
const dialog = (context: Context) => context.browser.locator('.application-draft-dialog:visible');
const input = (context: Context) => context.browser.locator('input[placeholder="申请金额"]');
const openFlow = (context: Context, name: string) =>
	act(context, `点击流程卡片“${name}”的“立即发起”一次，看到申请表单或草稿弹窗后停止，不提交。`, () =>
		context.browser.locator('.flow-card').filter({ hasText: name }).tap()
	);
const closeForm = async (context: Context) => {
	await context.browser.locator('.el-drawer:visible').getByRole('button', { name: '取消', exact: true }).tap();
	await expect(context.browser.locator('.el-drawer:visible')).toHaveCount(0);
};
const verify = (fixture: Awaited<ReturnType<typeof workspace>>) => {
	fixture.verify();
	expect(fixture.calls.filter((c) => /startProcessInstance|process\/create/.test(c.path))).toHaveLength(0);
	expect(
		fixture.calls
			.filter((c) => c.path === '/admin/workspace/drafts' && c.method === 'GET')
			.every((c) => flows.some((f) => f.flowId === c.query.flowId))
	).toBe(true);
};

test('申请草稿：无草稿直接新建，保存后继续填写恢复原值', async (context) => {
	const fixture = await workspace(context, flows);
	try {
		await context.app.open('/#/flow/list/index');
		await expect(context.screen.getByRole('button', { name: '申请草稿箱', exact: true })).toHaveCount(0);
		await openFlow(context, flows[0].name);
		await expect(dialog(context)).toHaveCount(0);
		await expect(input(context)).toHaveValue('');
		await act(context, '把“申请金额”填为“321”，点击“保存申请草稿”一次，保存后停止，不提交申请。', async () => {
			await input(context).fill('321');
			await context.screen.getByRole('button', { name: '保存申请草稿', exact: true }).tap();
		});
		await expect.poll(() => [...fixture.drafts.values()].filter((d) => d.kind === 'APPLICATION').length).toBe(1);
		const saved = [...fixture.drafts.values()].find((d) => d.kind === 'APPLICATION')!;
		expect(saved.flowId).toBe(flows[0].flowId);
		expect(JSON.parse(String(saved.payload)).formData.amount).toBe('321');
		await closeForm(context);
		await openFlow(context, flows[0].name);
		await expect(dialog(context)).toBeVisible();
		await act(context, '点击草稿弹窗中这一条草稿的“继续填写”，看到表单后停止，不修改、不提交。', () =>
			dialog(context).getByRole('button', { name: '继续填写', exact: true }).tap()
		);
		await expect(input(context)).toHaveValue('321');
		expect(fixture.calls.filter((c) => c.method === 'DELETE')).toHaveLength(0);
		verify(fixture);
	} finally {
		fixture.save('drafts-create-resume');
	}
});

test('申请草稿：取消删除保留原稿，确认删除仅删除目标草稿', async (context) => {
	const fixture = await workspace(context, flows);
	seed(fixture, 'draft-a', 0, '111');
	seed(fixture, 'draft-b', 1, '222');
	const originalB = JSON.stringify(fixture.drafts.get('draft-b'));
	try {
		await context.app.open('/#/flow/list/index');
		await openFlow(context, flows[0].name);
		await act(context, '点击草稿行的“删除”一次。在“系统提示”确认框里点击“取消”。回到草稿列表后停止。', async () => {
			await dialog(context).getByRole('button', { name: '删除', exact: true }).tap();
			await expect(context.browser.locator('.el-message-box:visible')).toBeVisible();
			await context.browser
				.locator('.el-message-box:visible')
				.getByRole('button', { name: /取\s*消/ })
				.tap();
		});
		await expect(dialog(context).getByRole('button', { name: '继续填写', exact: true })).toHaveCount(1);
		expect(fixture.calls.filter((c) => c.method === 'DELETE')).toHaveLength(0);
		expect(fixture.drafts.has('draft-a')).toBe(true);
		await act(
			context,
			'再次点击草稿行的“删除”。在“系统提示”确认框里点击“确认”确认，仅删除这一份草稿。看到“暂无草稿，可以新建申请”后停止。',
			async () => {
				await dialog(context).getByRole('button', { name: '删除', exact: true }).tap();
				await context.browser
					.locator('.el-message-box:visible')
					.getByRole('button', { name: /确\s*认/ })
					.tap();
			}
		);
		await expect(context.screen.getByText('暂无草稿，可以新建申请', { exact: true })).toBeVisible();
		const deletes = fixture.calls.filter((c) => c.method === 'DELETE');
		expect(deletes).toHaveLength(1);
		expect(deletes[0].path).toBe('/admin/workspace/drafts/draft-a');
		expect(deletes[0].query.revision).toBe('3');
		expect(fixture.drafts.has('draft-a')).toBe(false);
		expect(JSON.stringify(fixture.drafts.get('draft-b'))).toBe(originalB);
		verify(fixture);
	} finally {
		fixture.save('drafts-delete');
	}
});

test('申请草稿：新建保留旧稿，不同流程的列表与恢复内容隔离', async (context) => {
	const fixture = await workspace(context, flows);
	seed(fixture, 'draft-a', 0, '111');
	seed(fixture, 'draft-b', 1, '222');
	const originalA = JSON.stringify(fixture.drafts.get('draft-a'));
	const originalB = JSON.stringify(fixture.drafts.get('draft-b'));
	try {
		await context.app.open('/#/flow/list/index');
		await openFlow(context, flows[0].name);
		await expect(dialog(context).getByRole('button', { name: '继续填写', exact: true })).toHaveCount(1);
		await expect(dialog(context).getByText(flows[1].name, { exact: true })).toHaveCount(0);
		await act(context, '点击弹窗底部“新建申请”，看到空白表单后停止，不填写或保存。', () =>
			dialog(context).getByRole('button', { name: '新建申请', exact: true }).tap()
		);
		await expect(input(context)).toHaveValue('');
		expect(JSON.stringify(fixture.drafts.get('draft-a'))).toBe(originalA);
		await closeForm(context);
		await openFlow(context, flows[1].name);
		await expect(dialog(context).getByRole('button', { name: '继续填写', exact: true })).toHaveCount(1);
		await expect(dialog(context).getByText(flows[0].name, { exact: true })).toHaveCount(0);
		await act(context, '点击采购申请乙草稿的“继续填写”，看到表单后停止，不修改或提交。', () =>
			dialog(context).getByRole('button', { name: '继续填写', exact: true }).tap()
		);
		await expect(input(context)).toHaveValue('222');
		await closeForm(context);
		await openFlow(context, flows[0].name);
		await act(context, '点击差旅申请甲草稿的“继续填写”，看到表单后停止，不修改或提交。', () =>
			dialog(context).getByRole('button', { name: '继续填写', exact: true }).tap()
		);
		await expect(input(context)).toHaveValue('111');
		expect(JSON.stringify(fixture.drafts.get('draft-a'))).toBe(originalA);
		expect(JSON.stringify(fixture.drafts.get('draft-b'))).toBe(originalB);
		expect(fixture.calls.filter((c) => c.method === 'DELETE' || (c.path === '/admin/workspace/drafts' && c.method === 'POST'))).toHaveLength(0);
		verify(fixture);
	} finally {
		fixture.save('drafts-isolation');
	}
});
