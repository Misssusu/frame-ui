const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const ts = require('typescript');
const vue = require('vue');

function setup(fail = false) {
	const calls = [];
	const submitted = [];
	const modules = {
		vue,
		'@vueuse/core': {
			useAsyncState: (fn, initial, options) => ({
				isLoading: vue.ref(false),
				execute: async () => {
					try {
						return await fn();
					} catch (error) {
						options.onError(error);
					}
				},
			}),
		},
		'element-plus': { ElMessage: { warning() {}, error() {} } },
		'@form-create/designer': { default: { formCreate: { parseJson: JSON.parse } } },
		'/@/api/flow/flow': {
			openFlowForm: async (id) => {
				calls.push(id);
				if (fail) throw { msg: '表单权限加载失败，无法填写或办理' };
				return { data: { flowId: id, formItems: '[{"field":"a"}]', formPerms: { a: 'H' }, formData: { a: '保留值', businessId: '123' } } };
			},
			startFlow: async (input) => submitted.push(input),
		},
		'/@/views/flow/workflow/utils/formPermissions': {
			processFormItemsWithPerms: (items, permissions) => items.map((item) => ({ ...item, permission: permissions[item.field] })),
		},
		'/@/views/flow/workflow/utils/dynamicComponent': { createDynamicFormComponent: () => null },
		'/@/views/flow/workflow/utils/formCreateFetch': { initFormCreateFetch() {} },
	};
	const context = { exports: {}, require: (name) => modules[name] };
	vm.runInNewContext(
		ts.transpileModule(fs.readFileSync(`${__dirname}/useMobileStartFlow.ts`, 'utf8'), {
			compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
		}).outputText,
		context
	);
	const flow = context.exports.useMobileStartFlow({ flowId: () => 'leave', onSubmitted: () => {} });
	flow.flowNodeFormatRef.value = { validate: () => true, formatSelectNodeUser: () => ({}) };
	return { flow, calls, submitted };
}

test('移动发起查询 REST 权限并保留服务端初值到提交', async () => {
	const { flow, calls, submitted } = setup();
	await flow.loadFlow();
	assert.deepEqual(calls, ['leave']);
	assert.equal(flow.rule.value[0].permission, 'H');
	assert.equal(flow.formData.value.a, '保留值');
	flow.formData.value = {};
	await flow.submitProcess();
	assert.equal(submitted[0].paramMap.a, '保留值');
	assert.equal(submitted[0].paramMap.businessId, '123');
});

test('权限失败阻断移动发起且移动页面不提供权限重试入口', async () => {
	const { flow, calls, submitted } = setup(true);
	await flow.loadFlow();
	assert.deepEqual(calls, ['leave']);
	assert.match(flow.pageError.value, /表单权限加载失败/);
	await flow.submitProcess();
	assert.equal(submitted.length, 0);
	assert.doesNotMatch(fs.readFileSync(`${__dirname}/start.vue`, 'utf8'), /@click="loadFlow"/);
	assert.match(fs.readFileSync(`${__dirname}/task.vue`, 'utf8'), /<template v-if="taskType === 'completed' \|\| taskType === 'started'" #default>/);
});
