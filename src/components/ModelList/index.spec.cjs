const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const ts = require('typescript');
const vue = require('vue');

function execute(file, start, end, context, exposed) {
	const source = fs.readFileSync(file, 'utf8');
	const code = source
		.slice(source.indexOf(start), source.indexOf(end, source.indexOf(start)))
		.replace('void loadModels();', 'const initialLoad = loadModels();');
	vm.createContext(context);
	vm.runInContext(ts.transpile(`${code}\nglobalThis.api = {${exposed}};`, { target: ts.ScriptTarget.ES2022 }), context);
	return context.api;
}

function setup(t, modelType, failure = false, options = {}) {
	const props = vue.reactive({ modelType, ...options.props });
	const key = `selectedAiModel:${modelType}`;
	const staleModel = options.storedModel || { id: 'deleted-model', name: 'Deleted model', modelType };
	const cache = new Map([
		[key, staleModel],
		['selectedAiModel:Chat:thinking', staleModel],
	]);
	const events = [];
	const context = {
		...vue,
		defineProps: () => props,
		defineEmits:
			() =>
			(...args) =>
				events.push(args),
		watchDebounced() {},
		i18n: { global: { t: (key) => key } },
		AiModelType: { Chat: 'Chat' },
		Local: {
			get: (key) => cache.get(key),
			set: (key, value) => cache.set(key, value),
			remove: (key) => cache.delete(key),
		},
		response: options.response || [],
		failure,
		list: async () => {
			if (context.failure) throw new Error('offline');
			return { data: context.response };
		},
	};
	const scope = vue.effectScope();
	t.after(() => scope.stop());
	const api = scope.run(() =>
		execute(`${__dirname}/index.vue`, 'interface AiModel', '</script>', context, 'initialLoad, loadModels, selectedModel, storageKey')
	);
	return { context, api, key, cache, events, staleModel, props };
}

test('模型列表成功为空时清除当前缓存和选择，并安全通知聊天、报表和安防消费者', async (t) => {
	for (const modelType of ['Chat', 'Image', 'Video']) {
		const h = setup(t, modelType);
		await h.api.initialLoad;
		await vue.nextTick();
		assert.equal(h.cache.has(h.key), false, `${modelType} 不得继续使用已删除模型`);
		assert.equal(h.api.selectedModel.value, null);
		assert.equal(h.cache.get('selectedAiModel:Chat:thinking'), h.staleModel);
		assert.deepEqual(h.events, [
			['update:model', null],
			['change', null],
		]);

		// 正常模型仍可选择；已选模型消失后，父组件必须收到清空通知。
		h.context.response = [{ id: 'available', name: 'Available model', modelType }];
		await h.api.loadModels();
		await vue.nextTick();
		assert.equal(h.api.selectedModel.value.id, 'available');
		assert.equal(h.events.at(-1)[1].id, 'available');
		h.context.response = [];
		await h.api.loadModels();
		await vue.nextTick();
		assert.equal(h.cache.has(h.key), false);
		assert.equal(h.events.at(-1)[1], null);
	}

	const knowledge = path.resolve(__dirname, '../../views/knowledge');
	const chat = {
		currentModelName: vue.ref('Deleted model'),
		selectedModelVisionEnabled: vue.ref(true),
		uploadedImages: vue.ref(['pending-image']),
		isChatVisionEnabled: (value) => Boolean(value),
		warning() {},
		i18n: { global: { t: (key) => key } },
	};
	execute(`${knowledge}/aiChat/components/chat-window.vue`, 'const handleModelChange =', 'onMounted(', chat, 'handleModelChange').handleModelChange(
		null
	);
	assert.equal(chat.currentModelName.value, '');
	assert.equal(chat.selectedModelVisionEnabled.value, false);
	assert.equal(chat.uploadedImages.value.length, 0);
	const report = { form: vue.ref({ model: 'Deleted model' }) };
	execute(
		`${knowledge}/aiReport/components/ReportConfigPanel.vue`,
		'const handleModelChange =',
		'const validate =',
		report,
		'handleModelChange'
	).handleModelChange(null);
	assert.equal(report.form.value.model, '');
	const security = { selectedModelName: vue.ref('Deleted model'), t: (key) => key };
	execute(`${knowledge}/aiSecurity/index.vue`, 'function onModelChange(', 'function onReportExport(', security, 'onModelChange').onModelChange(null);
	assert.equal(security.selectedModelName.value, 'aiSecurityUi.aiVisionModel');
});

test('模型请求失败时保留原缓存和已选模型，不误报成功空列表', async (t) => {
	const h = setup(t, 'Chat', true);
	await h.api.initialLoad;
	await vue.nextTick();
	assert.equal(h.cache.get(h.key), h.staleModel);
	assert.equal(h.events.length, 0);

	h.context.failure = false;
	h.context.response = [{ id: 'available', name: 'Available model', modelType: 'Chat' }];
	await h.api.loadModels();
	await vue.nextTick();
	const selectedModel = h.api.selectedModel.value;
	h.events.length = 0;
	h.context.failure = true;
	await h.api.loadModels();
	await vue.nextTick();
	assert.equal(h.api.selectedModel.value, selectedModel);
	assert.equal(h.cache.get(h.key), selectedModel);
	assert.equal(h.events.length, 0);
});

test('JSON 筛选为空时保留仍有效的普通聊天偏好，切回普通聊天后恢复选择', async (t) => {
	const first = { id: 'first', name: 'First', modelType: 'Chat', extData: '{"json":false}' };
	const preferred = { ...first, id: 'preferred', name: 'Preferred' };
	const h = setup(t, 'Chat', false, {
		props: { supportJson: true },
		response: [first, preferred],
		storedModel: preferred,
	});
	await h.api.initialLoad;
	await vue.nextTick();
	assert.equal(h.api.selectedModel.value, null);
	assert.equal(h.cache.get(h.key), preferred);
	assert.deepEqual(h.events, [
		['update:model', null],
		['change', null],
	]);

	h.props.supportJson = false;
	await h.api.loadModels();
	await vue.nextTick();
	assert.equal(h.api.selectedModel.value.id, 'preferred');
	assert.equal(h.events.at(-1)[1].id, 'preferred');

	h.props.supportJson = true;
	await h.api.loadModels();
	await vue.nextTick();
	assert.equal(h.api.selectedModel.value, null);
	assert.equal(h.cache.get(h.key).id, 'preferred');
	assert.equal(h.events.at(-1)[1], null);
});

test('JSON 筛选为空时仍清除已删除模型的缓存', async (t) => {
	const available = { id: 'available', name: 'Available', modelType: 'Chat', extData: '{"json":false}' };
	const h = setup(t, 'Chat', false, {
		props: { supportJson: true },
		response: [available],
	});
	await h.api.initialLoad;
	await vue.nextTick();
	assert.equal(h.cache.has(h.key), false);
	assert.equal(h.api.selectedModel.value, null);
	assert.equal(h.events.at(-1)[1], null);

	// 全部模型被删除时，也不能因为启用了 JSON 筛选而保留缓存。
	h.cache.set(h.key, available);
	h.context.response = [];
	await h.api.loadModels();
	await vue.nextTick();
	assert.equal(h.cache.has(h.key), false);
	assert.equal(h.api.selectedModel.value, null);
});
