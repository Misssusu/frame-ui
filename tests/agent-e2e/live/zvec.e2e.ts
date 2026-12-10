import { test } from '@e2e-dev/web';
import { credentials, expect } from 'e2e';
import { mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { resolve } from 'node:path';

const material = JSON.parse(readFileSync(new URL('../fixtures/zvec/knowledge.json', import.meta.url), 'utf8')) as {
	id: string;
	documentTitle: string;
	matchText: string;
	entries: { question: string; answer: string }[];
};
// 保留首条已入库样本作为基础回归，扩充资料不自动写入现有知识库。
const knowledge = { ...material, ...material.entries[0] };
const generalText = readFileSync(new URL('../fixtures/zvec/general.txt', import.meta.url), 'utf8');
if (material.entries.length === 0 || material.entries.some((entry) => !generalText.includes(entry.question) || !generalText.includes(entry.answer))) {
	throw new Error('通用文本与统一知识资料不一致');
}

for (const mode of ['0', '1'])
	test(`ZVec 真实联调：${mode === '0' ? '通用文本' : '客服问答'}入库与中文召回`, async (c) => {
		const dir = resolve(process.env.E2E_EVIDENCE_DIR || '.e2e/zvec-evidence', mode);
		const existingId = mode === '1' ? process.env.E2E_ZVEC_DATASET_ID : process.env.E2E_ZVEC_TEXT_DATASET_ID;
		mkdirSync(dir, { recursive: true });
		const evidence: any = { name: `ZVec-${Date.now()}`, materialId: knowledge.id, checks: [], cleanup: '保留本次测试数据，未删除已有数据' };
		const save = () => writeFileSync(resolve(dir, 'result.json'), JSON.stringify(evidence, null, 2));
		const api = async (module: string, operation: string, data?: any) =>
			c.browser.evaluate(
				async ({ module, operation, data }) => {
					const path = `/src/api/knowledge/${module}.ts`;
					const mod = await import(path);
					try {
						const r = await mod[operation](data);
						return { code: r.code, data: r.data, msg: r.msg };
					} catch (error: any) {
						return { code: error.code ?? -1, msg: error.msg || error.message || String(error) };
					}
				},
				{ module, operation, data }
			);
		try {
			await c.app.open('/#/login');
			const account = credentials.user('site');
			await c.browser.locator('input[placeholder="请输入用户名"]').fill(account.username);
			await c.browser.locator('input[type="password"]').fill(account.password);
			await c.screen.getByRole('button', { name: '登 录', exact: true }).tap();
			await expect.poll(async () => (await c.browser.url()).includes('/login'), { timeout: 30000 }).toBe(false);
			evidence.checks.push('真实登录成功');
			const models = await api('aiModel', 'list', { modelType: 'Embedding' });
			evidence.models = models.data?.map((x: any) => ({ name: x.name, modelType: x.modelType }));
			const stores = await api('aiEmbedStore', 'fetchList', { current: 1, size: 100 });
			evidence.stores = (stores.data?.records || stores.data || []).map((x: any) => ({ storeId: x.storeId, name: x.name, storeType: x.storeType }));
			save();
			expect(models.code).toBe(0);
			expect(models.data.length).toBeGreaterThan(0);
			const parseModels = await c.browser.evaluate(async () => {
				const apiPath = '/src/api/knowledge/aiModel.ts';
				const utilPath = '/src/utils/aiModel.ts';
				const { list } = await import(apiPath);
				const { isChatVisionEnabled } = await import(utilPath);
				const r = await list({ modelType: ['Chat', 'Parse'] });
				return {
					data: r.data
						.filter((x: any) =>
							x.modelType === 'Chat' ? isChatVisionEnabled(x.extData) : ['mineru', 'ppocr', 'docling', 'knowhere'].includes(x.modelName)
						)
						.map((x: any) => ({ name: x.name, modelType: x.modelType })),
				};
			});
			evidence.parseModels = parseModels.data;
			save();
			expect(parseModels.data.length).toBeGreaterThan(0);
			const userId = await c.browser.evaluate(async () => {
				const path = '/src/utils/request.ts';
				const { default: request } = await import(path);
				const r = await request.get('/admin/user/info');
				return r.data.userId ?? r.data.user?.userId;
			});
			const created = existingId
				? { code: 0 }
				: await api('aiDataset', 'addObj', {
						name: evidence.name,
						description: 'ZVec真实联调测试专用',
						knowledgeMode: mode,
						embeddingModel: models.data[0].name,
						storeId: null,
						publicFlag: '0',
						parseModelType: parseModels.data[0].modelType,
						parseModel: parseModels.data[0].name,
						score: 0,
						topK: 5,
						sortOrder: 9999,
						fragmentSize: 1000,
						preSummary: '0',
						preCompress: '0',
						aiTagFlag: '0',
						similarQuestionFlag: '0',
						visibleUsers: [{ id: String(userId) }],
				  });
			evidence.created = created;
			save();
			expect(created.code).toBe(0);
			const detail = await api('aiDataset', 'getDetails', existingId ? { id: existingId } : { name: evidence.name });
			evidence.dataset = detail.data;
			save();
			evidence.name = detail.data.name;
			expect(detail.data.storeId == null).toBe(true);
			expect(detail.data.knowledgeMode).toBe(mode);
			const qa = existingId
				? { code: 0 }
				: mode === '0'
				? await api('aiDocument', 'addObj', {
						datasetId: detail.data.id,
						sourceType: '2',
						name: knowledge.documentTitle,
						content: knowledge.answer,
						sliceType: 'recursive',
						maxSegmentSizeInTokens: 500,
						maxOverlapSizeInTokens: 50,
				  })
				: await api('aiSlice', 'saveManualQa', {
						datasetId: detail.data.id,
						question: knowledge.question,
						answer: knowledge.answer,
						similarQuestions: [],
						images: [],
				  });
			evidence.qa = qa;
			save();
			expect(qa.code).toBe(0);
			await expect
				.poll(
					async () => {
						const docs = await api('aiDocument', 'fetchList', { datasetId: detail.data.id, current: 1, size: 100 });
						evidence.documents = docs.data?.records;
						const document = docs.data?.records?.find((item: any) => item.name === (mode === '0' ? knowledge.documentTitle : knowledge.question));
						if (!document) return false;
						evidence.documentId = document.id;
						const slices = await api('aiSlice', 'fetchList', { documentId: document.id, current: 1, size: 100 });
						evidence.slices = slices.data?.records;
						save();
						return slices.data?.records?.length > 0 && slices.data.records.every((x: any) => x.sliceStatus === '1');
					},
					{ timeout: 60000 }
				)
				.toBe(true);
			const recall = await api('aiSlice', 'fetchRecall', {
				datasetId: detail.data.id,
				content: knowledge.question,
				topK: 5,
				fullTextSearch: true,
				reRanking: false,
			});
			evidence.recall = recall;
			save();
			expect(recall.code).toBe(0);
			await c.app.open('/#/knowledge/aiDataset/index');
			await expect(c.screen.getByText(evidence.name, { exact: true })).toBeVisible();
			await c.browser.locator(`.group:has-text("${evidence.name}") button`).nth(2).tap();
			await expect(c.screen.getByRole('button', { name: '测试', exact: true })).toBeDisabled();
			const act = async (instruction: string, fn: () => Promise<void>) => {
				if (process.env.E2E_AGENT === '1') await c.agent.act(instruction);
				else await fn();
			};
			await act(`在召回测试抽屉的“问题”输入框填写“${knowledge.question}”。只填写，不点击测试。`, () =>
				c.browser.locator('.el-drawer:visible textarea').fill(knowledge.question)
			);
			await expect(c.browser.locator('.el-drawer:visible textarea')).toHaveValue(knowledge.question);
			await c.browser.locator('.el-form-item:has-text("重排")').getByText('否', { exact: true }).tap();
			const response = c.browser.waitForResponse('**/aiSlice/recall?**');
			await act('点击抽屉底部“测试”按钮一次，等待请求完成。出现召回结果或“未查询到数据”都停止，不要重试。', () =>
				c.screen.getByRole('button', { name: '测试', exact: true }).tap()
			);
			const r = await response;
			evidence.uiRecall = { status: r.status, url: r.url, body: await r.json() };
			save();
			expect(evidence.uiRecall.body.code).toBe(0);
			expect(evidence.uiRecall.body.data.map((x: any) => String(x.sliceId))).toEqual(recall.data.map((x: any) => String(x.sliceId)));
			writeFileSync(resolve(dir, 'page.txt'), await c.browser.evaluate(() => document.body.innerText));
			evidence.screenshot = await c.app.screenshot();
			const matched = recall.data.find((item: any) => String(item.documentId) === String(evidence.documentId));
			expect(matched).toBeDefined();
			expect(mode === '0' ? matched.content : matched.metadata).toContain(mode === '0' ? knowledge.answer : `answerText=${knowledge.answer}`);
			if (mode === '1') expect(matched.content).toBe(knowledge.question);
			await expect(c.browser.locator('.el-drawer:visible')).toContainText(knowledge.matchText);
		} catch (error) {
			evidence.error = String(error);
			throw error;
		} finally {
			save();
		}
	});

test('ZVec 入口：不选外部向量库可使用本地存储', async (c) => {
	const dir = resolve(process.env.E2E_EVIDENCE_DIR || '.e2e/zvec-evidence', 'entry');
	mkdirSync(dir, { recursive: true });
	await c.app.open('/#/login');
	const account = credentials.user('site');
	await c.browser.locator('input[placeholder="请输入用户名"]').fill(account.username);
	await c.browser.locator('input[type="password"]').fill(account.password);
	await c.screen.getByRole('button', { name: '登 录', exact: true }).tap();
	await expect.poll(async () => (await c.browser.url()).includes('/login'), { timeout: 30000 }).toBe(false);
	await c.app.open('/#/knowledge/aiDataset/index');
	const act = async (instruction: string, fn: () => Promise<void>) => {
		if (process.env.E2E_AGENT === '1') await c.agent.act(instruction);
		else await fn();
	};
	await act('点击知识库列表的“新增”按钮一次，打开模式选择窗口。', () => c.screen.getByRole('button', { name: '新 增', exact: true }).tap());
	await expect(c.screen.getByText('通用模式', { exact: true })).toBeVisible();
	await act('在模式选择窗口点击“通用模式”，只打开新建知识库表单，不保存。', () => c.screen.getByText('通用模式', { exact: true }).tap());
	await expect(c.browser.locator('.el-drawer:visible')).toBeVisible();
	await c.screen.getByRole('tab', { name: /高级配置/ }).tap();
	const storeSelector = '.el-form-item:has(label:text-is("向量库"))';
	const store = c.browser.locator(storeSelector);
	await expect(store).toBeVisible();
	await expect(c.browser.locator(storeSelector + ' input')).toHaveValue('');
	await c.screen.getByRole('button', { name: '保存', exact: true }).tap();
	// 空名称阻止任何业务提交；只检查向量库字段是否允许后端支持的 null fallback。
	await c.screen.getByRole('tab', { name: /高级配置/ }).tap();
	await expect(c.browser.locator(storeSelector + ' input')).toHaveValue('');
	const text = await c.browser.evaluate(() => document.body.innerText);
	writeFileSync(resolve(dir, 'page.txt'), text);
	const screenshot = await c.app.screenshot();
	writeFileSync(
		resolve(dir, 'result.json'),
		JSON.stringify(
			{
				screenshot,
				expected: '空向量库可回退本地 ZVec',
				actual: text.includes('请选择向量库') ? '空值触发必填校验' : '未发现必填提示',
				sideEffects: '未提交业务数据',
			},
			null,
			2
		)
	);
	await expect(c.browser.locator(storeSelector + ' .el-form-item__error')).toHaveCount(0);
});
