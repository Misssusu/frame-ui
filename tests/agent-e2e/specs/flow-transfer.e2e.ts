import { test } from '@e2e-dev/web';
import { expect } from 'e2e';
import { globSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { setup, act, type Context } from '../support/flow-version';

const isReact = false;
const b = (c: Context, name: string) => c.screen.getByRole('button', { name, exact: true });
const template = '<h1>迁移打印模板</h1><p>{{process.name}}</p>';
const form = isReact
	? { engine: 'buzzform', version: 1, formType: 10, fields: [{ type: 'textarea', name: 'reason', label: '申请事由' }] }
	: { formType: 10, formRule: [{ type: 'input', field: 'reason', title: '申请事由' }], formOption: { submitBtn: false, resetBtn: false } };
const processTree = {
	id: 'root',
	type: 0,
	nodeName: '发起人',
	nodeUserList: [{ id: 'foreign-user', type: 'user' }],
	childNode: {
		id: 'approval',
		type: 1,
		nodeName: '财务审批',
		assignedType: 1,
		nodeUserList: [{ id: 'foreign-role', type: 'role' }],
		nobody: { assignedUser: [{ id: 'foreign-dept', type: 'dept' }] },
		refuse: { nodeId: 'root' },
		childNode: {},
	},
};
async function fixture(c: Context) {
	const drafts: Record<string, any>[] = [];
	const detail = {
		flowId: 'transfer-source',
		name: '迁移验收',
		groupId: 'g1',
		logo: 'old-logo',
		adminList: '[]',
		remark: '迁移测试',
		printTemplate: template,
		formConfig: JSON.stringify(form),
		process: JSON.stringify(processTree),
		settings: 'private',
	};
	const respond = async (route: any, call: any) => {
		const path = call.path,
			method = call.method;
		const ok = async (data: any) => {
			await route.fulfill({ json: { code: 0, data } });
			return true;
		};
		if (path === '/admin/sse/info') return ok({ enabled: false });
		if (path === '/admin/menu')
			return ok(
				['group/index', 'create/all'].map((p, i) => ({
					id: 'transfer' + i,
					name: 'transfer' + i,
					path: '/flow/' + p,
					componentPath: '/flow/' + p,
					meta: { title: i ? '流程设计' : '流程管理', isKeepAlive: false, isHide: false },
				}))
			);
		if (path === '/admin/processGroup/list') return ok([{ id: 'g1', groupName: '迁移分组' }]);
		if (path === '/admin/combination/group/listGroupWithProcess') return ok({ records: [detail], total: 1, current: 1, size: 10 });
		if (path === '/admin/process/getDetail') return ok(detail);
		if (path === '/admin/workspace/drafts' && method === 'POST') {
			const d = { ...(call.data || call.body), id: 'transfer-draft', revision: 1 };
			drafts.push(d);
			return ok(d);
		}
		if (path === '/admin/workspace/drafts' && method === 'GET') return ok({ records: drafts, total: drafts.length });
		if (path === '/admin/workspace/drafts/transfer-draft') return ok(drafts[drafts.length - 1]);
		if (path === '/admin/dept/org') return ok({ childDepartments: [], titleDepartments: [], roleList: [], postList: [], employees: [] });
		return false;
	};
	const f = await setup(c, false, respond, '/#/flow/group/index');
	const dir = resolve(process.env.E2E_EVIDENCE_DIR || '.e2e/transfer-evidence');
	mkdirSync(dir, { recursive: true });
	return {
		...f,
		drafts,
		dir,
		save(name: string) {
			writeFileSync(
				resolve(dir, name + '.json'),
				JSON.stringify(
					{ calls: f.calls.map((x: any) => ({ ...x, query: x.query instanceof URLSearchParams ? Object.fromEntries(x.query) : x.query })), drafts },
					null,
					2
				)
			);
		},
	};
}
async function upload(c: Context, dir: string, name: string, content: string) {
	const file = resolve(dir, name + '.json');
	writeFileSync(file, content);
	await c.browser.locator('input[type="file"]').first().setInputFiles(file);
}
test('流程迁移：导出清理组织引用，改名导入恢复草稿与打印模板', async (c) => {
	const f = await fixture(c);
	try {
		await expect(b(c, '导出迁移验收')).toBeVisible();
		await expect(c.browser.locator('.loading-next')).toHaveCount(0);
		for (const width of [1440, 1024]) {
			await c.browser.setViewport({ width, height: 1000 });
			for (const dark of [false, true]) {
				await c.browser.evaluate((dark) => {
					document.documentElement.setAttribute('data-theme', dark ? 'dark' : 'light');
					return document.documentElement.classList.toggle('dark', dark);
				}, dark);
				await expect
					.poll(() =>
						c.browser.evaluate(() => {
							const cell = document.querySelector('.el-table__row td:last-child')!;
							const bounds = cell.getBoundingClientRect();
							const buttons = [...cell.querySelectorAll('button')].map((button) => button.getBoundingClientRect());
							return (
								buttons.length === 7 &&
								Math.max(...buttons.map((r) => r.top)) - Math.min(...buttons.map((r) => r.top)) < 2 &&
								buttons.every((r) => r.left >= bounds.left && r.right <= bounds.right)
							);
						})
					)
					.toBe(true);
				await c.browser.evaluate(() => {
					const wrap = document.querySelector('.el-table .el-scrollbar__wrap')!;
					wrap.scrollLeft = wrap.scrollWidth;
					return true;
				});
				await c.app.screenshot();
			}
		}
		await c.browser.setViewport({ width: 1440, height: 1000 });
		await c.browser.evaluate(() => {
			document.documentElement.setAttribute('data-theme', 'light');
			return document.documentElement.classList.toggle('dark', false);
		});
		const d = await c.browser.waitForDownload(
			() =>
				act(c, '点击流程“迁移验收”行的“导出”一次，点击即完成并停止。无需检查下载结果，文件由后续驱动断言验证。', () => b(c, '导出迁移验收').tap()),
			{ timeout: 210000 }
		);
		expect(d.suggestedFilename).toBe('迁移验收.json');
		const raw = readFileSync(globSync(resolve(f.dir, '../results/**/attempt-1', d.path))[0], 'utf8'),
			file = JSON.parse(raw);
		writeFileSync(resolve(f.dir, 'export.json'), raw);
		expect(Object.keys(file).sort()).toEqual(['version', 'name', 'remark', 'printTemplate', 'formConfig', 'process'].sort());
		expect(file.printTemplate).toBe(template);
		expect(file.process.nodeUserList).toEqual([]);
		expect(file.process.childNode.nodeUserList).toEqual([]);
		expect(file.process.childNode.nobody.assignedUser).toEqual([]);
		expect(file.process.childNode.refuse.nodeId).toBe('root');
		expect(file.process.childNode.assignedType).toBe(1);
		expect(file.formConfig).toEqual(form);
		await upload(c, f.dir, 'renamed', JSON.stringify({ ...file, name: '导入验收' }));
		await expect.poll(() => f.drafts.length).toBe(1);
		const payload = JSON.parse(f.drafts[0].payload);
		expect(f.drafts[0]).toMatchObject({ kind: 'DESIGN', flowId: '', title: '导入验收' });
		expect(payload.step1).toMatchObject({ name: '导入验收', groupId: '', logo: '', adminList: [], printTemplate: template });
		await expect(c.browser.locator('input[placeholder="请输入流程名称"]')).toBeVisible();
		await expect.poll(() => c.browser.evaluate(() => location.href)).toContain('draftId=transfer-draft');
		await expect(c.browser.locator('input[placeholder="请输入流程名称"]')).toHaveValue('导入验收');
		await act(c, '点击“保存草稿”一次，保存后停止，不发布流程。', () => b(c, '保存草稿').tap());
		await expect.poll(() => f.drafts.length).toBe(2);
		expect(JSON.parse(f.drafts[1].payload).step1).toMatchObject({ groupId: '', logo: '', adminList: [], printTemplate: template });
		await act(c, '点击顶部第 3 步“流程设计”，切换后停止。', () => c.browser.locator('[data-testid="flow-step-3"]').tap());
		await act(c, '点击“发布流程”一次，预期被缺少基础信息的校验拦截，出现错误提示后停止，不补填不重试。', () => b(c, '发布流程').tap());
		await expect(c.screen.getByText('检查失败', { exact: true })).toBeVisible();
		expect(f.calls.filter((x: any) => x.path === '/admin/process/create')).toHaveLength(0);
		f.verify();
	} finally {
		f.save('roundtrip');
	}
});
test('流程迁移：非法 JSON 拒绝后可重试，同名跨分组拒绝且不写草稿', async (c) => {
	const f = await fixture(c);
	try {
		await expect(b(c, '导入流程')).toBeVisible();
		await upload(c, f.dir, 'invalid', '{broken');
		await expect(c.screen.getByText('文件不是有效的 JSON', { exact: true })).toBeVisible();
		expect(f.drafts).toHaveLength(0);
		await upload(c, f.dir, 'duplicate', JSON.stringify({ version: 1, name: '迁移验收', formConfig: form, process: processTree }));
		await expect(c.screen.getByText('已存在同名流程：迁移验收', { exact: true })).toBeVisible();
		expect(f.drafts).toHaveLength(0);
		const checks = f.calls.filter(
			(x: any) => x.path.includes('listGroupWithProcess') && (x.query instanceof URLSearchParams ? x.query.get('size') : x.query.size) === '1000'
		);
		expect(checks).toHaveLength(1);
		expect(checks.map((x: any) => (x.query instanceof URLSearchParams ? x.query.get('groupId') : x.query.groupId)).filter(Boolean)).toHaveLength(0);
		await act(c, '点击“创建流程”一次，打开空白设计器后停止，不保存或发布。', () => b(c, '创建流程').tap());
		await expect(c.screen.getByText('迁移分组', { exact: true }).first()).toBeVisible();
		f.verify();
	} finally {
		f.save('negative');
	}
});
