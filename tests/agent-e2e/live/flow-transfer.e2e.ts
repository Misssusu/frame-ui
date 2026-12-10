import { test, surfaceOf } from '@e2e-dev/web';
import { credentials, expect } from 'e2e';
import { mkdirSync, writeFileSync } from 'node:fs';
import { resolve } from 'node:path';
import config from '../flow-transfer-live.config';

interface Evidence {
	name: string;
	marker: string;
	expectedTemplate: string;
	stages: string[];
	requests: { path: string; name: string; printTemplate: string }[];
	responses: { path: string; status: number; code?: number; data?: unknown }[];
	draftId?: string;
	readback?: { flowId: string; printTemplate: string; draftPresent: boolean; draftsTotal: number; logo: string };
	editorText?: string;
	error?: string;
	visibleText?: string;
}

test('真实打印模板：导入发布后刷新重新打开仍保留内容', async (c) => {
	const dir = resolve(process.env.E2E_EVIDENCE_DIR || '.e2e/transfer-live/evidence');
	mkdirSync(dir, { recursive: true });
	const name = process.env.E2E_FLOW_LIVE_NAME || `V印${Date.now().toString().slice(-6)}`;
	const marker = `PRINT-TEMPLATE-${name}`;
	const printTemplate = `<h1>${marker}</h1><p>真实后端持久化验收</p><p>流程：{{process.name}}</p>`;
	const evidence: Evidence = { name, marker, expectedTemplate: printTemplate, stages: [], requests: [], responses: [] };
	const save = () => writeFileSync(resolve(dir, 'result.json'), JSON.stringify(evidence, null, 2));
	const stage = (text: string) => {
		evidence.stages.push(text);
		save();
	};
	await c.app.open('/#/login');
	const page = surfaceOf(config.targets[0].engine)!.page();
	page.setDefaultTimeout(10000);
	page.on('request', (r) => {
		if (new URL(r.url()).pathname.endsWith('/process/create')) {
			const data = r.postDataJSON();
			evidence.requests.push({ path: '/process/create', name: data.name, printTemplate: data.printTemplate });
			save();
		}
	});
	page.on('response', async (r) => {
		const path = new URL(r.url()).pathname;
		if (/\/workspace\/drafts$/.test(path) && r.request().method() === 'POST') {
			const body = await r.json().catch(() => null);
			if (body?.data?.title === name) {
				evidence.draftId = body.data.id;
				save();
			}
		}
		if (path.endsWith('/process/create') || path.includes('/process/printTemplate/')) {
			const body = await r.json().catch(() => null);
			evidence.responses.push({ path, status: r.status(), code: body?.code, data: body?.data });
			save();
		}
	});
	try {
		await c.app.open('/#/login');
		const account = credentials.user('site');
		await c.browser.locator('input[placeholder="请输入用户名"]').fill(account.username);
		await c.browser.locator('input[type="password"]').fill(account.password);
		await c.screen.getByRole('button', { name: '登 录', exact: true }).tap();
		await expect.poll(async () => (await c.browser.url()).includes('/login'), { timeout: 30000 }).toBe(false);
		stage('logged-in');
		await c.app.open('/#/flow/group/index');
		await expect(c.screen.getByRole('button', { name: '导入流程', exact: true })).toBeVisible();
		if (!process.env.E2E_LIVE_VERIFY_ONLY) {
			if (process.env.E2E_LIVE_DRAFT_ID) {
				evidence.draftId = process.env.E2E_LIVE_DRAFT_ID;
				await c.app.open(`/#/flow/create/all?draftId=${evidence.draftId}`);
			} else {
				const file = resolve(dir, `${name}.json`);
				writeFileSync(
					file,
					JSON.stringify(
						{
							version: 1,
							name,
							remark: '真实模板测试',
							printTemplate,
							formConfig: {
								formType: 10,
								formRule: [{ type: 'input', field: 'reason', title: '验收事由' }],
								formOption: { submitBtn: false, resetBtn: false },
							},
							process: {
								id: 'root',
								type: 0,
								nodeName: '发起人',
								formPerms: { reason: 'E' },
								nodeUserList: [],
								childNode: {
									id: 'approval',
									type: 1,
									nodeName: '发起人审批',
									assignedType: 5,
									nodeUserList: [],
									multiple: false,
									multipleMode: 1,
									nobody: { handler: 'TO_PASS', assignedUser: [] },
									refuse: { handler: 'TO_END', nodeId: '' },
									formPerms: { reason: 'R' },
									childNode: {},
								},
							},
						},
						null,
						2
					)
				);
				await c.browser.locator('input[type="file"]').setInputFiles(file);
			}
			await expect(c.browser.locator('input[placeholder="请输入流程名称"]')).toHaveValue(name);
			stage('imported-draft');
			const group = page.locator('.flow-info-form .el-select');
			await group.click();
			await page.locator('.el-select-dropdown:visible .el-select-dropdown__item').first().click();
			await c.browser.locator('.admin-selector button').tap();
			const dialog = page.locator('.el-dialog:visible');
			await dialog.locator('input').first().fill(String(account.username));
			await dialog
				.locator('label.el-checkbox')
				.filter({ hasText: String(account.username) })
				.first()
				.click();
			await dialog.getByRole('button', { name: /确.*定|确.*认/ }).click();
			const icon = resolve(dir, 'test-icon.png');
			writeFileSync(icon, Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jRZkAAAAASUVORK5CYII=', 'base64'));
			await c.browser.locator('input[type=file]').first().setInputFiles(icon);
			await expect.poll(() => page.locator('.logo-uploader img').count()).toBe(1);
			stage('completed-basic-info');
			await c.browser.locator('[data-testid="flow-step-3"]').tap();
			await c.screen.getByRole('button', { name: '发布流程', exact: true }).tap();
			await expect(c.browser.locator('.flow-validation-dialog .icon-success')).toBeVisible();
			stage('validation-passed');
			const submit = page.locator('.flow-validation-dialog:visible .el-result__extra button');
			await submit.click();
			await expect
				.poll(() => evidence.responses.filter((r) => r.path.endsWith('/process/create') && r.code === 0).length, { timeout: 30000 })
				.toBe(1);
			stage('published');
		}
		await c.app.open('/#/flow/group/index');
		await c.browser.reload();
		const row = page.locator('.el-table__row:visible').filter({ hasText: name });
		await expect.poll(() => row.count()).toBe(1);
		const readback = await c.browser.evaluate(async (name) => {
			const mod = '/src/utils/request.ts';
			const { default: request } = await import(mod);
			const list = await request({ url: '/task/combination/group/listGroupWithProcess', params: { current: 1, size: 1000 } });
			const flow = list.data.records.find((x: { name: string; flowId: string }) => x.name === name);
			if (!flow) throw new Error('已发布流程未找到');
			const detail = await request({ url: '/task/process/getDetail', params: { flowId: flow.flowId } });
			const drafts = await request({ url: '/task/workspace/drafts', params: { kind: 'DESIGN', current: 1, size: 1000 } });
			return {
				flowId: flow.flowId,
				printTemplate: detail.data.printTemplate,
				logo: detail.data.logo,
				draftPresent: drafts.data.records.some((x: { title: string }) => x.title === name),
				draftsTotal: Number(drafts.data.total),
			};
		}, name);
		evidence.readback = readback;
		save();
		expect(readback.printTemplate).toBe(printTemplate);
		expect(readback.draftsTotal).toBeLessThan(1000);
		expect(readback.draftPresent).toBe(false);
		// The print action immediately follows the named export button.
		await row
			.getByRole('button', { name: '导出' + name, exact: true })
			.locator('xpath=following-sibling::button[1]')
			.click();
		await expect(c.screen.getByRole('dialog', { name: '编辑打印模板' })).toBeVisible();
		await expect(c.browser.locator('.w-e-text-container [contenteditable=true]')).toContainText(marker);
		evidence.editorText = await page.locator('.w-e-text-container [contenteditable=true]').innerText();
		stage('reopened-template-matches');
		await expect
			.poll(() =>
				evidence.responses.some((r) => r.path.includes('/process/printTemplate/') && r.status === 200 && r.code === 0 && r.data === printTemplate)
			)
			.toBe(true);
		if (!process.env.E2E_LIVE_VERIFY_ONLY) {
			expect(evidence.requests).toHaveLength(1);
			expect(evidence.requests[0].printTemplate).toBe(printTemplate);
		}
	} catch (error) {
		evidence.error = String(error);
		if (evidence.stages.includes('logged-in')) evidence.visibleText = (await page.locator('body').innerText()).slice(-5000);
		throw error;
	} finally {
		save();
	}
});
