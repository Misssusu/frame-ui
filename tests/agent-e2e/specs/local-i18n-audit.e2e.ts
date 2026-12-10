import { test } from '@e2e-dev/web';
import { expect } from 'e2e';
import { readFileSync, writeFileSync, mkdirSync } from 'node:fs';
import { act, toggleLanguage, type Context } from '../support/knowledge-i18n';

const evidence = process.env.E2E_EVIDENCE_DIR || '.e2e/local-i18n-audit';
mkdirSync(evidence, { recursive: true });
const rows = JSON.parse(readFileSync('support/local-i18n-changes.json', 'utf8'));
async function setup(context: Context, page: string, analytics: Record<string, unknown> = {}) {
	const calls: string[] = [],
		unexpected: string[] = [];
	const { browser, app } = context;
	await browser.route(/^http:\/\/127\.0\.0\.1:8888\/api\//, async (route) => {
		const path = new URL(route.request.url).pathname.replace(/^\/api/, '');
		calls.push(`${route.request.method} ${path}`);
		const data: Record<string, unknown> = {
			'/admin/user/info': { userId: 987001, username: 'Fixture', name: 'Fixture', tenantId: 987001, roleList: [], permissions: [], deptList: [] },
			'/admin/menu': ['tools/route/index', 'tools/data/clarity', 'admin/system/dept/index', 'admin/system/user/index', 'gen/table/index'].map(
				(p, i) => ({
					id: `audit-${i}`,
					path: `/${p}`,
					componentPath: `/${p}`,
					meta: { title: p, isKeepAlive: false, isHide: false, icon: 'ele-List' },
				})
			),
			'/admin/system/config': {
				site: { title: 'I18N audit', i18nEnable: true, syncDingtalkEnabled: true, syncWechatEnabled: true },
				i18n: { en: { fixture: 'Fixture' }, 'zh-cn': { fixture: 'Fixture' } },
			},
			'/admin/tenant/user-tenant': [{ id: 987001, name: 'Fixture' }],
			'/admin/sysMessage/user/page': { records: [], total: 0 },
			'/admin/token/check_token': { expiresAt: '2099-01-01T00:00:00Z' },
			'/admin/route': [],
			'/admin/dsconf/list': [],
			'/admin/table/page': { records: [{ id: 1, name: 'fixture_table', comment: 'Fixture' }], total: 1 },
			'/admin/table/sync/master/fixture_table': { id: 1, tableName: 'fixture_table' },
			'/admin/group/list': [{ id: 'fixture', groupName: 'Fixture' }],
			'/admin/menu/tree': [],
			'/admin/dept/tree': [],
			'/admin/dept/org': [],
			'/admin/user/page': { records: [], total: 0 },
			'/admin/dict/type/sex': [],
			'/admin/dict/type/lock_flag': [],
			'/admin/system/analytics': {
				provider: 'clarity',
				totalSessions: 10,
				distinctUsers: 5,
				pagesPerSession: 2,
				scrollDepth: 50,
				deadClickRate: 1,
				rageClickRate: 2,
				...analytics,
			},
		};
		if (route.request.method === 'GET' && path in data) return route.fulfill({ json: { code: 0, data: data[path] } as any });
		unexpected.push(`${route.request.method} ${path}`);
		return route.fulfill({ status: 501, json: { code: 1, msg: 'Undeclared fixture API' } });
	});
	await browser.route('**/__local_i18n_bootstrap', (route) =>
		route.fulfill({ headers: { 'content-type': 'text/html' }, body: '<html><body>Fixture</body></html>' })
	);
	await app.open('/__local_i18n_bootstrap');
	await browser.evaluate(() => {
		localStorage.clear();
		sessionStorage.clear();
		document.cookie = 'token=local-i18n-fixture; path=/';
		document.cookie = 'tenantId=987001; path=/';
		sessionStorage.setItem('frame-ai-ui:token', JSON.stringify('local-i18n-fixture'));
		return true;
	});
	await app.open(`/#/${page}`);
	await expect(browser.locator('i[title="更多"]')).toBeVisible();
	return () => {
		mkdirSync(evidence, { recursive: true });
		writeFileSync(
			`${evidence}/${page.replaceAll('/', '-')}-${process.env.E2E_AGENT || '0'}-requests.json`,
			JSON.stringify({ calls, unexpected }, null, 2)
		);
		expect(unexpected).toEqual([]);
		expect(calls.every((c) => c.startsWith('GET '))).toBe(true);
	};
}

test('local I18N: all retained entries resolve in the actual runtime', async (context) => {
	const verify = await setup(context, 'tools/route/index');
	const result = await context.browser.evaluate(async (entries: any[]) => {
		const { i18n } = await import('/src/i18n/index.ts');
		return entries.map((row) => ({
			...row,
			exists: i18n.global.te(row.key, row.locale),
			actual: i18n.global.t(row.key, {}, { locale: row.locale }),
		}));
	}, rows);
	writeFileSync(`${evidence}/runtime-entries.json`, JSON.stringify(result, null, 2));
	for (const row of result) {
		expect(row.exists).toBe(true);
		expect(row.actual).toBe(row.value);
	}
	verify();
});

test('local I18N: route drawer title follows Chinese English switching', async (context) => {
	const verify = await setup(context, 'tools/route/index');
	await act(context, '点击“新增”按钮，打开路由配置抽屉，不输入和提交数据。', () =>
		context.screen.getByRole('button', { name: '新 增', exact: true }).tap()
	);
	await expect(context.browser.locator('.el-drawer:visible .el-drawer__title')).toHaveText('路由配置');
	await act(context, '点击路由配置抽屉右上角关闭按钮。', () => context.browser.locator('.el-drawer:visible .el-drawer__close-btn').tap());
	await toggleLanguage(context, 'zh-cn');
	await act(context, '点击 Add 按钮打开路由配置抽屉，不输入或提交数据。', () =>
		context.screen.getByRole('button', { name: 'Add', exact: true }).tap()
	);
	await expect(context.browser.locator('.el-drawer:visible .el-drawer__title')).toHaveText('Route configuration');
	verify();
});

test('local I18N: Clarity 11 labels switch; detect residual Chinese', async (context) => {
	const verify = await setup(context, 'tools/data/clarity');
	const labels = rows.filter((r: any) => r.key.startsWith('clarity.'));
	for (const row of labels.filter((r: any) => r.locale === 'zh-cn')) await expect(context.screen.getByText(row.value, { exact: true })).toBeVisible();
	await toggleLanguage(context, 'zh-cn');
	for (const row of labels.filter((r: any) => r.locale === 'en')) await expect(context.screen.getByText(row.value, { exact: true })).toBeVisible();
	const residual = await context.browser.evaluate(() =>
		Array.from(document.querySelectorAll('.layout-parent'))
			.filter((el) => el.getClientRects().length > 0)
			.map((el) => el.innerText)
			.filter((t) => /[\u3400-\u9fff]/.test(t))
	);
	writeFileSync(`${evidence}/clarity-residual-${process.env.E2E_AGENT || '0'}.json`, JSON.stringify(residual, null, 2));
	verify();
	expect(residual).toEqual([]);
	// The existing floating assistant overlaps the export button at 1440x1000.
	// Verify content in a taller viewport; use the driver for the timed download trigger.
	await context.browser.setViewport({ width: 1440, height: 1200 });
	const download = await context.browser.waitForDownload(() => context.screen.getByRole('button', { name: 'Export CSV', exact: true }).tap());
	expect(download.suggestedFilename).toMatch(/^clarity-top-pages-.*\.csv$/);
	writeFileSync(`${evidence}/download-reference.json`, JSON.stringify(download));
});

for (const entity of ['dept', 'user']) {
	test(`local I18N: ${entity} import buttons and dialog titles`, async (context) => {
		const verify = await setup(context, `admin/system/${entity}/index`);
		await toggleLanguage(context, 'zh-cn');
		for (const [provider, brand] of [
			['WeChat', 'WeCom'],
			['DingTalk', 'DingTalk'],
		]) {
			const key = entity === 'dept' && provider === 'DingTalk' ? 'sysdept.syncDingTalkBtn' : `sys${entity}.import${provider}Btn`;
			const label = await context.browser.evaluate(async (key: string) => {
				const { i18n } = await import('/src/i18n/index.ts');
				return i18n.global.t(key);
			}, key);
			await act(context, `点击“${label}”打开导入弹窗。不要上传、下载或提交。`, () =>
				context.screen.getByRole('button', { name: label, exact: true }).tap()
			);
			await expect(context.browser.locator('.el-dialog:visible .el-dialog__title')).toHaveText(
				`Import ${entity === 'dept' ? 'department' : 'user'} data from ${brand}`
			);
			await act(context, '点击当前导入弹窗右上角关闭按钮。', () => context.browser.locator('.el-dialog:visible .el-dialog__headerbtn').tap());
		}
		verify();
	});
}

for (const analytics of [{ provider: 'umami' }, { provider: 'clarity', loading: true }]) {
	test(`local I18N: analytics ${analytics.loading ? 'loading' : 'Umami'} complete English`, async (context) => {
		const verify = await setup(context, 'tools/data/clarity', analytics);
		await toggleLanguage(context, 'zh-cn');
		await expect(context.screen.getByText(analytics.loading ? 'Fetching data from Clarity' : 'Page views', { exact: true })).toBeVisible();
		const text = await context.browser.evaluate(() => (document.querySelector('.layout-parent') as HTMLElement).innerText);
		expect(text).not.toMatch(/[\u3400-\u9fff]/);
		expect(text).not.toMatch(/\b(?:clarity|gen)\.[A-Za-z]/);
		verify();
	});
}

test('local I18N: generator English page and batch dialog', async (context) => {
	const verify = await setup(context, 'gen/table/index');
	await toggleLanguage(context, 'zh-cn');
	await expect(context.screen.getByText('Default data source', { exact: true }).first()).toBeVisible();
	await act(context, '勾选 fixture_table 数据行的复选框，只勾选一次。', () =>
		context.browser.locator('.el-table__body-wrapper .el-checkbox').first().tap()
	);
	await act(context, '点击 Batch Generate 打开批量生成表单。不要点击 Confirm，不要生成文件。', () =>
		context.screen.getByRole('button', { name: 'Batch Generate', exact: true }).tap()
	);
	await expect(context.browser.locator('.el-dialog:visible input[placeholder="Enter the package name"]')).toBeVisible();
	await expect(context.browser.locator('.el-dialog:visible input[placeholder="Enter the module name"]')).toBeVisible();
	const text = await context.browser.evaluate(() =>
		Array.from(document.querySelectorAll('.layout-parent,.el-dialog'))
			.filter((el) => el.getClientRects().length > 0)
			.map((el) => (el as HTMLElement).innerText)
			.join('\n')
	);
	expect(text).not.toMatch(/[\u3400-\u9fff]/);
	expect(text).not.toMatch(/\b(?:clarity|gen)\.[A-Za-z]/);
	await act(context, '点击 Cancel 关闭批量生成弹窗。', () =>
		context.browser.locator('.el-dialog:visible').getByRole('button', { name: 'Cancel', exact: true }).tap()
	);
	verify();
});
