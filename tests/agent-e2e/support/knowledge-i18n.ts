import type { Browser, WebRoute } from '@e2e-dev/web';
import { expect, type JsonValue, type TestFixtures } from 'e2e';
import { mkdirSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';

export type Context = TestFixtures & { browser: Browser };
export const pages = [
	'aiDataset',
	'aiChatRecord',
	'aiDataTable',
	'aiTerminology',
	'aiDocument',
	'aiStorage',
	'aiEditor',
	'aiPoster',
	'aiFlow',
	'aiRisk',
	'aiExpert',
	'aiModel',
	'ocr',
	'aiPromptTemplate',
	'aiData',
	'apiSkills',
	'aiDatasource',
	'aiSkills',
	'aiEmbedStore',
	'aiReport',
	'aiSecurity',
	'aiMcpConfig',
	'aiOffice/crmAgent',
	'aiSlice',
	'aiTender',
	'aiChat',
	'aiBill',
	'aiGateway',
	'aiWritter/templates',
	'aiProofreading',
	'aippt',
	'aiDataReport',
];
export const englishMarkers: Record<string, string> = {
	aiDataset: 'Add',
	aiChatRecord: 'Knowledge base name',
	aiDataTable: 'Manage data tables',
	aiTerminology: 'Term name',
	aiDocument: 'Knowledge base name',
	aiStorage: 'No data',
	aiEditor: 'Paragraph',
	aiPoster: 'GENERATE POSTER',
	aiFlow: 'Business name',
	aiRisk: 'Chat risk control',
	aiExpert: 'Expert',
	aiModel: 'Add provider',
	ocr: 'Title',
	aiPromptTemplate: 'Code',
	aiData: 'Dataset name',
	apiSkills: 'Generate Skills',
	aiDatasource: 'Import',
	aiSkills: 'Skill name',
	aiEmbedStore: 'Name',
	aiReport: 'Title',
	aiSecurity: 'Workplace safety analysis',
	aiMcpConfig: 'Server name',
	'aiOffice/crmAgent': 'CRM follow-up assistant',
	aiSlice: 'Knowledge base name',
	aiTender: 'Recent projects',
	aiChat: 'Select a model',
	aiBill: 'Username',
	aiGateway: 'AI gateway',
	'aiWritter/templates': 'Template name',
	aiProofreading: 'Upload a file to start checking',
	aippt: 'AI presentations',
	aiDataReport: 'Report title',
};
// The local dev service uses monolith URLs after request adaptation.
const readPages = new Set([
	'/admin/ocr/page',
	'/admin/aiReportConf/page',
	'/admin/ai-writer/template/page',
	'/admin/storage/files',
	'/admin/aippt/project/page',
	'/admin/aiTender/project/page',
	'/admin/aiDataReport/page',
	'/admin/aiProofreadCheckJob/page',
	'/admin/ai-security/history',
	'/admin/aiDataset/page',
	'/admin/aiChatRecord/page',
	'/admin/aiDataTable/page',
	'/admin/aiTerminology/page',
	'/admin/aiDocument/page',
	'/admin/aiFlow/page',
	'/admin/aiPromptTemplate/page',
	'/admin/aiData/page',
	'/admin/aiDatasource/page',
	'/admin/aiSkills/page',
	'/admin/aiEmbedStore/page',
	'/admin/aiMcpConfig/page',
	'/admin/aiSlice/page',
	'/admin/aiBill/page',
	'/admin/aiGateway/accounts',
	'/admin/aiGateway/events',
	'/admin/aiGateway/daily',
]);
const readLists = new Set([
	'/admin/aiSkills/desktop/list',
	'/admin/storage/groups',
	'/admin/aiChatRecord/conversation/recent',
	'/admin/dict/type/yes_no_type',
	'/admin/dict/type/source_type',
	'/admin/dict/type/slice_status',
	'/admin/dict/type/summary_status',
	'/admin/aippt/template/list',
	'/admin/aiProofreadCheckDimension/tree',
	'/admin/aiPoster/list',
	'/admin/ai-security/ai-services',
	'/admin/aiModel/list',
	'/admin/aiModel/providers',
	'/admin/aiExpert/list',
	'/admin/aiEmbedStore/list',
	'/admin/aiDataset/list',
	'/admin/aiDatasource/list',
	'/admin/aiPromptTemplate/list',
	'/admin/aiMcpConfig/list',
	'/admin/aiSkills/list',
	'/admin/api-skills/services',
]);
export async function setup(context: Context, page: string) {
	const { app, browser } = context;
	await browser.addInitScript(() => {
		const target = window as typeof window & { __knowledgeI18nErrors: string[] };
		target.__knowledgeI18nErrors = [];
		window.addEventListener('error', (event) => {
			if (event.message) target.__knowledgeI18nErrors.push(event.message);
		});
		window.addEventListener('unhandledrejection', (event) => {
			target.__knowledgeI18nErrors.push(String(event.reason));
		});
	});
	const calls: { path: string; method: string; query: Record<string, string>; body: string | null }[] = [];
	const unexpected: string[] = [];
	const json = (route: WebRoute, data: JsonValue) => route.fulfill({ json: { code: 0, data } });
	const origin = new URL(process.env.E2E_BASE_URL || 'http://127.0.0.1:8888').origin;
	await browser.route(new RegExp(`^${origin.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}/api/`), async (route) => {
		const request = route.request;
		const url = new URL(request.url);
		const path = url.pathname.replace(/^\/api/, '');
		calls.push({ path, method: request.method, query: Object.fromEntries(url.searchParams), body: request.postData || null });
		if (request.method === 'GET') {
			if (path === '/admin/user/info')
				return json(route, {
					userId: 987001,
					username: 'I18N fixture',
					name: 'I18N fixture',
					tenantId: 987001,
					tenantName: 'Fixture',
					roleList: [],
					permissions: ['knowledge_aiEmbedStore_add', 'knowledge_aiDocument_add', 'knowledge_aiDataset_add', 'knowledge_aiDatasource_add'],
					deptList: [],
					deptId: 987001,
				});
			if (path === '/admin/menu')
				return json(
					route,
					pages.map((name, index) => ({
						id: `i18n-${index}`,
						path: `/knowledge/${name}${name === 'aippt' ? '/index' : ''}`,
						componentPath: `/knowledge/${name}${name.endsWith('templates') ? '' : '/index'}`,
						meta: { title: name, isKeepAlive: false, isHide: false, icon: 'ele-List' },
					}))
				);
			if (path === '/admin/system/config')
				return json(route, {
					site: { title: 'I18N fixture', i18nEnable: true },
					i18n: { en: { fixture: 'Fixture' }, 'zh-cn': { fixture: 'Fixture' } },
				});
			if (path === '/admin/token/check_token') return json(route, { expiresAt: '2099-01-01T00:00:00Z' });
			if (path === '/admin/tenant/user-tenant') return json(route, [{ id: 987001, name: 'Fixture' }]);
			if (path === '/admin/sysMessage/user/page' || readPages.has(path)) return json(route, { records: [], total: 0, current: 1, size: 10 });
			if (readLists.has(path)) return json(route, []);
			if (path === '/admin/api-skills/schema') return json(route, { openapi: '3.0.1', info: { title: 'Fixture', version: '1' }, paths: {} });
			if (path === '/admin/dict/type/embed_store_type') return json(route, [{ label: 'Milvus', value: 'milvus' }]);
			if (path === '/admin/aiGateway/accounts/tenant') return json(route, null);
			if (path === '/admin/aiBill/sum') return json(route, []);
			if (path === '/admin/storage/group/stats') return json(route, { total: 0 });
			if (path === '/admin/aiRisk')
				return json(route, {
					tenantId: '987001',
					version: 1,
					enabled: false,
					times: 10,
					errorMsg: 'Limit reached',
					sensitiveWord: false,
					sensitiveMsg: 'Blocked',
					noLimitUsernames: [],
					whitelist: [],
				});
		}
		unexpected.push(`${request.method} ${path}`);
		return route.fulfill({ status: 501, json: { code: 1, msg: 'Undeclared fixture API' } });
	});
	await browser.route('**/__knowledge_i18n_bootstrap', (route) =>
		route.fulfill({ headers: { 'content-type': 'text/html' }, body: '<html><body>Fixture</body></html>' })
	);
	await app.open('/__knowledge_i18n_bootstrap');
	await browser.evaluate(() => {
		sessionStorage.clear();
		localStorage.clear();
		document.cookie = 'token=knowledge-i18n-fixture; path=/';
		document.cookie = 'tenantId=987001; path=/';
		sessionStorage.setItem('frame-ai-ui:token', JSON.stringify('knowledge-i18n-fixture'));
		return true;
	});
	await app.open(`/#/knowledge/${page}${page === 'aippt' ? '/index' : ''}`);
	return {
		calls,
		unexpected,
		async verify() {
			if (process.env.E2E_VERIFY_TOKEN_POLL === '1' && page === 'aiStorage') {
				await expect.poll(() => calls.some((call) => call.path === '/admin/token/check_token'), { timeout: 65_000 }).toBe(true);
			}
			const errors = await browser.evaluate(() => (window as typeof window & { __knowledgeI18nErrors: string[] }).__knowledgeI18nErrors);
			expect(errors).toEqual([]);
			expect(unexpected).toEqual([]);
			expect(calls.filter((call) => call.method !== 'GET')).toHaveLength(0);
		},
		save(name: string) {
			const dir = process.env.E2E_EVIDENCE_DIR || '.e2e/knowledge-i18n-evidence';
			mkdirSync(dir, { recursive: true });
			writeFileSync(join(dir, `${name.replaceAll('/', '-')}-requests.json`), JSON.stringify({ calls, unexpected }, null, 2));
		},
	};
}
export async function act(context: Context, instruction: string, deterministic: () => Promise<void>) {
	if (process.env.E2E_AGENT === '1') await context.agent.act(instruction);
	else await deterministic();
}
export async function toggleLanguage(context: Context, current: 'zh-cn' | 'en') {
	await act(
		context,
		`打开顶部右侧“更多”菜单，点击“${current === 'zh-cn' ? '简体中文' : 'English'}”切换语言。只切换一次，不刷新页面，不操作业务数据。`,
		async () => {
			await context.browser.locator(`i[title="${current === 'zh-cn' ? '更多' : 'More'}"]`).tap();
			await context.screen.getByText(current === 'zh-cn' ? '简体中文' : 'English', { exact: true }).tap();
		}
	);
}
export async function assertPageText(context: Context, locale: 'zh-cn' | 'en', page = '') {
	await expect(context.browser.locator('.layout-parent > .w100').first()).toBeVisible();
	const text = await context.browser.evaluate(() => {
		const root = document.querySelector('.layout-parent > .w100') as HTMLElement | null;
		return root
			? [
					root.innerText,
					...Array.from(root.querySelectorAll('[placeholder],[title],[aria-label]'))
						.filter((el) => (el as HTMLElement).getClientRects().length > 0)
						.map((el) => ['placeholder', 'title', 'aria-label'].map((attr) => el.getAttribute(attr) || '').join(' ')),
			  ].join('\n')
			: '';
	});
	expect(text.length).toBeGreaterThan(15);
	expect(text).not.toMatch(/\b(?:knowledge\w*|ai\w+|k[A-Z]\w*)\.[A-Za-z]\w*/);
	const fixedText =
		page === 'aiOffice/crmAgent'
			? ['上海云启科技有限公司', '王晓峰', 'PIG AI 知识库'].reduce((value, sample) => value.replaceAll(sample, ''), text)
			: text;
	if (locale === 'en') expect(fixedText).not.toMatch(/[\u3400-\u9fff]/);
	else expect(text).toMatch(/[\u3400-\u9fff]/);
	return text;
}
