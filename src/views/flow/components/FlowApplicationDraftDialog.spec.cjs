const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const ts = require('typescript');
function setup() {
	const source = fs.readFileSync(`${__dirname}/FlowApplicationDraftDialog.vue`, 'utf8');
	const code = source.slice(source.indexOf('type StartFlow'), source.indexOf('</script>'));
	const events = [],
		calls = [],
		errors = [];
	const ctx = {
		ref: (value) => ({ value }),
		onBeforeUnmount() {},
		onDeactivated() {},
		defineExpose() {},
		defineEmits:
			() =>
			(...args) =>
				events.push(args),
		listDrafts: async (...args) => {
			calls.push(['list', ...args]);
			return { data: { records: [], total: 0 } };
		},
		getDraft: async (id) => ({ data: { id, payload: '{"formData":{"reason":"saved"}}' } }),
		deleteDraft: async (...args) => {
			calls.push(['delete', ...args]);
			return { data: true };
		},
		messageBox: { confirm: async () => {} },
		useMessageBox: () => ctx.messageBox,
		useMessage: () => ({ error: (msg) => errors.push(msg), success() {}, warning() {} }),
	};
	vm.createContext(ctx);
	vm.runInContext(
		ts.transpile(code + '\nglobalThis.api={open,startNew,restore,remove,close,visible,rows,busy,total};', { target: ts.ScriptTarget.ES2022 }),
		ctx
	);
	return { ctx, api: ctx.api, events, calls, errors };
}
test('当前流程草稿：无草稿直接新建，有草稿可继续、确认删除或保留旧稿新建', async () => {
	const h = setup();
	await h.api.open({ flowId: 'empty' });
	assert.equal(h.events[0][0], 'start');
	assert.equal(h.api.visible.value, false);
	assert.deepEqual(JSON.parse(JSON.stringify(h.calls[0])), ['list', { kind: 'APPLICATION', flowId: 'empty', current: 1, size: 10 }]);
	const draft = { id: 'draft-a', flowId: 'a', title: '申请', updatedAt: '2026-10-14 10:32', revision: 3 };
	h.ctx.listDrafts = async (...args) => {
		h.calls.push(['list', ...args]);
		return { data: { records: [draft], total: 1 } };
	};
	await h.api.open({ flowId: 'a' });
	assert.equal(h.api.visible.value, true);
	await h.api.restore(draft);
	assert.equal(h.events.at(-1)[0], 'select');
	assert.equal(h.events.at(-1)[1].id, 'draft-a');
	await h.api.open({ flowId: 'a' });
	h.ctx.messageBox.confirm = async () => {
		throw 'cancel';
	};
	await h.api.remove(draft);
	assert.equal(h.calls.filter((c) => c[0] === 'delete').length, 0);
	assert.equal(h.api.rows.value.length, 1);
	h.api.startNew();
	assert.equal(h.events.at(-1)[0], 'start');
	assert.equal(h.events.at(-1)[1].flowId, 'a');
	assert.equal(h.calls.filter((c) => c[0] === 'delete').length, 0);
	await h.api.open({ flowId: 'a' });
	h.ctx.messageBox.confirm = async () => {};
	h.ctx.listDrafts = async () => ({ data: { records: [], total: 0 } });
	await h.api.remove(draft);
	assert.deepEqual(h.calls.at(-1), ['delete', 'draft-a', 3]);
	assert.equal(h.api.rows.value.length, 0);
	assert.equal(h.api.visible.value, true);
});
test('请求失败不误判为无草稿，切换流程后丢弃旧请求结果', async () => {
	const h = setup();
	h.ctx.listDrafts = async () => {
		throw new Error('offline');
	};
	await h.api.open({ flowId: 'a' });
	assert.equal(h.events.length, 0);
	assert.equal(h.errors.length, 1);
	let release;
	h.ctx.listDrafts = async ({ flowId: id }) =>
		id === 'a'
			? new Promise((r) => {
					release = r;
			  })
			: { data: { records: [], total: 0 } };
	const old = h.api.open({ flowId: 'a' });
	await h.api.open({ flowId: 'b' });
	release({ data: { records: [{ id: 'old', flowId: 'a' }], total: 1 } });
	await old;
	assert.equal(h.events.length, 1);
	assert.equal(h.events[0][1].flowId, 'b');
	assert.equal(h.api.visible.value, false);
	assert.equal(h.api.rows.value.length, 0);
});
