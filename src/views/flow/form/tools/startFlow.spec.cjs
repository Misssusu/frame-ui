const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const ts = require('typescript');

// 重放组件实际函数的请求时序，不复制保存/提交实现，不依赖新的测试框架。
const source = fs.readFileSync(`${__dirname}/startFlow.vue`, 'utf8');
const extract = (start, end) => source.slice(source.indexOf(start), source.indexOf(end, source.indexOf(start)));
function setup() {
	const ref = (value) => ({ value });
	const saves = [];
	const deleted = [];
	const errors = [];
	let releaseSave;
	let releaseValidation;
	const ctx = {
		currentOpenFlow: ref(undefined),
		savingDraft: ref(false),
		submitLoading: ref(false),
		currentDraft: ref(undefined),
		definitionVersion: ref('version'),
		formData: ref({}),
		initialFormData: ref({}),
		drawerVisible: ref(true),
		dynamicFormComponent: ref(null),
		businessFormData: ref({}),
		flowNodeFormatRef: ref({ nodeUser: {}, validate: () => true, formatSelectNodeUser: () => ({}) }),
		fApi: ref({
			submit: () =>
				new Promise((resolve) => {
					releaseValidation = resolve;
				}),
		}),
		ElMessage: {
			success() {},
			error(message) {
				errors.push(message);
			},
			warning() {},
		},
		loadDefinition: async () => {
			throw { msg: '流程详情暂不可用' };
		},
		startProcess: async (row, initialData, draftVersion) => {
			if (draftVersion !== undefined) await ctx.loadDefinition();
		},
		nextTick: async () => {},
		saveDraft: async (input) => {
			saves.push(input);
			if (saves.length === 1)
				return new Promise((resolve) => {
					releaseSave = () => resolve({ data: { id: 'draft-A', revision: 1 } });
				});
			return { data: { id: 'draft-new', revision: 1 } };
		},
		startFlow: async () => {},
		deleteDraft: async (id) => {
			deleted.push(id);
			return { data: true };
		},
	};
	vm.createContext(ctx);
	vm.runInContext(
		ts.transpile(
			'let applicationSession = 0;\n' +
				extract('const saveApplicationDraft =', 'const restoreDraft =') +
				extract('const restoreDraft =', 'const isFullscreen =') +
				extract('const submitProcess =', 'const handle =') +
				extract('const handle =', 'defineExpose(') +
				'\nglobalThis.save = saveApplicationDraft; globalThis.open = handle; globalThis.submit = submitProcess; globalThis.restore = restoreDraft;',
			{ target: ts.ScriptTarget.ES2022 }
		),
		ctx
	);
	return { ctx, saves, deleted, errors, releaseSave: () => releaseSave(), releaseValidation: () => releaseValidation() };
}

test('旧保存响应不能绑定到另一次打开，包括同一个流程', async () => {
	for (const nextFlow of ['B', 'A']) {
		const h = setup();
		h.ctx.open({ flowId: 'A', name: 'A' });
		const pending = h.ctx.save();
		h.ctx.open({ flowId: nextFlow, name: nextFlow });
		h.releaseSave();
		await pending;
		assert.equal(h.ctx.currentDraft.value, undefined);
		await h.ctx.save();
		assert.equal(h.saves[1].id, undefined);
		assert.equal(h.saves[1].flowId, nextFlow);
	}
});

test('保存和提交互斥，验证期间不能重入，提交只清理所捕获的草稿', async () => {
	const h = setup();
	h.ctx.open({ flowId: 'A', name: 'A' });
	const pending = h.ctx.save();
	await h.ctx.submit();
	assert.equal(h.ctx.submitLoading.value, false);
	h.releaseSave();
	await pending;
	const submitting = h.ctx.submit();
	assert.equal(h.ctx.submitLoading.value, true);
	await h.ctx.save();
	await h.ctx.submit();
	assert.equal(h.saves.length, 1);
	h.ctx.currentDraft.value = { id: 'unrelated-draft', revision: 3 };
	h.releaseValidation();
	await submitting;
	assert.deepEqual(h.deleted, ['draft-A']);
	assert.equal(h.ctx.submitLoading.value, false);
});

test('恢复和提交请求失败时给出提示并保留待重试输入，过期错误不污染新会话', async () => {
	const h = setup();
	await h.ctx.restore({ payload: '{"version":"v"}', flowId: 'A' });
	assert.deepEqual(h.errors, ['流程详情暂不可用']);
	await h.ctx.restore({ payload: '{broken', flowId: 'A' });
	assert.equal(h.errors.at(-1), '申请草稿恢复失败，请稍后重试');
	h.ctx.open({ flowId: 'A', name: 'A' });
	h.ctx.formData.value = { amount: 7 };
	h.ctx.fApi.value.submit = async () => {};
	h.ctx.startFlow = async () => {
		throw { msg: '申请被拒绝' };
	};
	await h.ctx.submit();
	assert.equal(h.errors.at(-1), '申请被拒绝');
	assert.equal(h.ctx.formData.value.amount, 7);
	assert.equal(h.ctx.submitLoading.value, false);
	let rejectDetail;
	h.ctx.loadDefinition = () =>
		new Promise((resolve, reject) => {
			rejectDetail = reject;
		});
	const restoring = h.ctx.restore({ payload: '{"version":"v"}', flowId: 'A' });
	h.ctx.open({ flowId: 'B', name: 'B' });
	rejectDetail({ msg: '旧请求失败' });
	await restoring;
	assert.equal(h.errors.includes('旧请求失败'), false);
});
