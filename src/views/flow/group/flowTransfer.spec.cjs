const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const ts = require('typescript');

const source = ts.transpile(fs.readFileSync(`${__dirname}/flowTransfer.ts`, 'utf8'), { module: ts.ModuleKind.CommonJS });
const mod = { exports: {} };
new Function('module', 'exports', source)(mod, mod.exports);
const { toFlowFile, toDraftPayload } = mod.exports;

test('导出清空组织引用，保留节点结构与表单字段引用', () => {
	const user = { id: '1', name: '张三', type: 'user' };
	const process = {
		id: 'root',
		type: 0,
		nodeUserList: [{ id: '9', name: '财务部', type: 'dept' }],
		childNode: {
			id: 'a1',
			type: 1,
			assignedType: 3,
			nodeUserList: [{ id: '2', name: '经理', type: 'role' }],
			nobody: { handler: 'TO_USER', assignedUser: [user] },
			refuse: { handler: 'TO_NODE', nodeId: 'root' },
			formPerms: { amount: 'R' },
			childNode: {
				id: 'c1',
				type: 4,
				multiMatch: true,
				conditionNodes: [{ id: 'k1', type: 3, conditionList: [{ conditionList: [{ key: 'root', value: [user] }, { key: 'amount', value: 100 }] }] }],
			},
		},
	};
	const formConfig = { formType: 10, formRule: [{ type: 'OrgSelector', field: 'u', value: [user], props: { type: 'user' } }] };
	const file = toFlowFile({ flowId: 'P1', groupId: 3, logo: 'x.png', adminList: '[]', name: '请假', remark: 'r', printTemplate: '<p>t</p>', formConfig: JSON.stringify(formConfig), process: JSON.stringify(process) });

	assert.deepEqual(Object.keys(file), ['version', 'name', 'remark', 'printTemplate', 'formConfig', 'process']);
	assert.deepEqual(file.process.nodeUserList, []);
	assert.deepEqual(file.process.childNode.nodeUserList, []);
	assert.equal(file.process.childNode.assignedType, 3);
	assert.deepEqual(file.process.childNode.nobody, { handler: 'TO_USER', assignedUser: [] });
	assert.equal(file.process.childNode.refuse.nodeId, 'root');
	assert.deepEqual(file.process.childNode.formPerms, { amount: 'R' });
	assert.equal(file.process.childNode.childNode.multiMatch, true);
	const conditions = file.process.childNode.childNode.conditionNodes[0].conditionList[0].conditionList;
	assert.deepEqual(conditions, [{ key: 'root', value: [] }, { key: 'amount', value: 100 }]);
	assert.deepEqual(file.formConfig.formRule[0].value, []);
	assert.deepEqual(file.formConfig.formRule[0].props, { type: 'user' });

	const draft = JSON.parse(toDraftPayload(file));
	assert.deepEqual(draft.step1, { name: '请假', logo: '', flowId: '', groupId: '', adminList: [], remark: 'r', printTemplate: '<p>t</p>' });
	assert.equal(draft.process.id, 'root');
	assert.equal(draft.activeStep, 0);
});
