const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const ts = require('typescript');
const vue = require('vue');
const extract = (source, start, end) => source.slice(source.indexOf(start), source.indexOf(end, source.indexOf(start)));

// 执行实际恢复函数和 Vue watcher，验证一次草稿恢复的完整状态边界。
test('设计草稿恢复使旧详情失效，画布和驳回候选立即使用恢复后的流程树', async () => {
	const source = fs.readFileSync(`${__dirname}/all.vue`, 'utf8');
	const { ref } = vue;
	let mounted;
	let release;
	const ctx = {
		store: {
			step1: {},
			step2: {},
			clearStep1() {
				this.step1 = {};
			},
			clearStep2() {
				this.step2 = {};
			},
		},
		route: { query: { flowId: 'editing-A' } },
		useUserInfo: () => ({ userInfos: { user: { userId: 7, username: 'test', avatar: '' } } }),
		getFlowDetail: () =>
			new Promise((resolve) => {
				release = resolve;
			}),
		onMounted: (callback) => {
			mounted = callback;
		},
		watch: vue.watch,
		step2Ref: ref({
			saveFormDesign() {
				ctx.store.step2 = { marker: 'stale' };
			},
		}),
		savingDraft: ref(false),
		isSubmitting: ref(false),
		FcDesigner: { formCreate: { parseJson: JSON.parse } },
		step3NodeConfig: ref({}),
		activeStep: ref(1),
		currentDraft: ref(),
		designEpoch: ref(0),
		savedLabel: ref(''),
		paramGroupId: ref(''),
		ElMessage: { warning() {}, error() {} },
		BpmModelFormType: { NORMAL: 0 },
		t: (key) => key,
	};
	vm.createContext(ctx);
	vm.runInContext(
		ts.transpile(
			extract(source, 'const restoreDraft =', 'const navigateToStep =') +
				extract(source, 'const getQueryValue =', 'watch([activeStep, designEpoch]') +
				extract(source, 'watch([activeStep, designEpoch]', '</script>') +
				'\nglobalThis.restore = restoreDraft;',
			{ target: ts.ScriptTarget.ES2022 }
		),
		ctx
	);
	mounted();
	ctx.restore({
		id: 'draft-B',
		payload: JSON.stringify({ step1: { flowId: 'B', name: 'B' }, step2: { marker: 'restored' }, process: { id: 'restored' } }),
	});
	release({ data: { adminList: '[]', name: 'A', logo: '', remark: '', groupId: '', process: '{"id":"A"}' } });
	await vue.nextTick();
	assert.equal(ctx.currentDraft.value.id, 'draft-B');
	assert.equal(ctx.store.step1.flowId, 'B');
	assert.equal(ctx.store.step2.marker, 'restored');
	assert.equal(ctx.step3NodeConfig.value.id, 'restored');

	// React 端保存的 buzzform 草稿不能覆盖 Vue 设计器状态。
	ctx.restore({
		id: 'draft-react',
		payload: JSON.stringify({ step1: { flowId: 'R' }, step2: { engine: 'buzzform' }, process: { id: 'react' } }),
	});
	assert.equal(ctx.currentDraft.value.id, 'draft-B');
	assert.equal(ctx.store.step2.marker, 'restored');

	const step3 = fs.readFileSync(`${__dirname}/step3.vue`, 'utf8');
	const state = {
		...vue,
		props: { nodeConfigObj: ctx.step3NodeConfig.value },
		store: {
			step3: { id: 'old' },
			setStep3(value) {
				this.step3 = value;
			},
		},
		t: (value) => value,
	};
	vm.createContext(state);
	vm.runInContext(
		ts.transpile(extract(step3, 'const nodeConfig =', 'const collectNodeErrors =') + '\nglobalThis.config = nodeConfig;', {
			target: ts.ScriptTarget.ES2022,
		}),
		state
	);
	await vue.nextTick();
	assert.equal(state.config.value.id, 'restored');
	assert.equal(state.store.step3.id, 'restored');
});
