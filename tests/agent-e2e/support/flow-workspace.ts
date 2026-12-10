import { expect, type JsonValue } from 'e2e';
import { setup, type Context } from './flow-version';

export async function workspace(context: Context, flows = [{ flowId: 'leave', name: '草稿报销' }]) {
	const drafts = new Map<string, Record<string, JsonValue>>();
	let urgeCount = 0;
	let callbackStatus = 'FAILED';
	const formItems = JSON.stringify([{ type: 'input', field: 'amount', title: '申请金额', props: { placeholder: '申请金额' } }]);
	const process = {
		id: 'root',
		type: 0,
		nodeName: '发起人',
		formPerms: {},
		childNode: {
			id: 'approve',
			type: 1,
			nodeName: '财务审批',
			reminderMinutes: 60,
			eventConfig: '',
			assignedType: 1,
			nodeUserList: [{ id: '987002', name: '虚构审批人', type: 'user' }],
			childNode: {},
		},
	};
	drafts.set('design-seed', {
		id: 'design-seed',
		kind: 'DESIGN',
		flowId: '',
		title: '草稿验收',
		revision: 1,
		updatedAt: '2026-10-14 01:00:00',
		payload: JSON.stringify({
			step1: { logo: '', name: '草稿验收', flowId: '', groupId: '1', adminList: [], remark: '' },
			step2: { formType: 10, formRule: JSON.parse(formItems), formOption: {} },
			process,
			activeStep: 0,
		}),
	});
	const fixture = await setup(context, false, async (route, call) => {
		const ok = async (data: JsonValue) => {
			await route.fulfill({ json: { code: 0, data } });
			return true;
		};
		const { path, method, query } = call;
		if (path === '/admin/menu')
			return ok([
				{ id: 'pending', path: '/flow/task/pending', name: 'pending', meta: { title: '流程待办', isKeepAlive: false, isHide: false } },
				{ id: 'started', path: '/flow/task/started', name: 'started', meta: { title: '我发起的', isKeepAlive: false, isHide: false } },
				{ id: 'catalog', path: '/flow/list/index', name: 'catalog', meta: { title: '流程列表', isKeepAlive: false, isHide: false } },
				{ id: 'designer', path: '/flow/create/all', name: 'designer', meta: { title: '流程设计', isKeepAlive: false, isHide: false } },
			]);
		if (path === '/admin/processGroup/list') return ok([{ id: '1', groupName: '验收分组' }]);
		if (path === '/admin/combination/group/listCurrentUserStartGroup')
			return ok([{ id: '1', groupName: '验收分组', items: flows.map((flow) => ({ ...flow, formName: flow.name, logo: '' })) }]);
		if (path === '/admin/process/getDetail')
			return ok({
				flowId: query.flowId,
				name: flows.find((flow) => flow.flowId === query.flowId)?.name || '草稿报销',
				uniqueId: 'deployment-A',
				formItems,
				formConfig: JSON.stringify({ formType: 10, formOption: { submitBtn: false, resetBtn: false } }),
				formPerms: { amount: 'E' },
				selectUserNodeId: [],
				process: JSON.stringify(process),
			});
		if (path === '/admin/workspace/drafts' && method === 'GET') {
			const size = Number(query.size || 10);
			const offset = Math.max(0, Number(query.current || 1) - 1) * size;
			const matched = [...drafts.values()].filter((d) => d.kind === query.kind && (!query.flowId || d.flowId === query.flowId));
			return ok({ records: matched.slice(offset, offset + size), total: matched.length });
		}
		if (path === '/admin/workspace/drafts' && method === 'POST') {
			const body = call.body as Record<string, JsonValue>;
			const id = String(body.id || `draft-${drafts.size + 1}`);
			const saved = { ...body, id, flowId: body.flowId, revision: Number(body.revision) + 1, updatedAt: '2026-10-14 01:01:00' };
			drafts.set(id, saved);
			return ok(saved);
		}
		if (path.startsWith('/admin/workspace/drafts/') && method === 'DELETE') {
			const id = path.split('/').pop()!;
			const draft = drafts.get(id);
			if (!draft || Number(draft.revision) !== Number(query.revision)) return ok(false);
			drafts.delete(id);
			return ok(true);
		}
		if (path.startsWith('/admin/workspace/drafts/') && method === 'GET') return ok(drafts.get(path.split('/').pop()!) || null);
		if (path === '/admin/process-instance/queryMineStarted')
			return ok({
				records: [
					{
						name: '催办验收流程',
						processInstanceId: 'instance-A',
						groupName: '验收分组',
						status: 1,
						createTime: '2026-10-14 01:00:00',
						canWithdraw: false,
					},
				],
				total: 1,
				current: 1,
				size: 10,
			});
		if (path === '/admin/workspace/instances/instance-A/urge') {
			urgeCount++;
			if (urgeCount === 1) return ok(1);
			await route.fulfill({ json: { code: 1, msg: '已发送催办，请十分钟后再试' } });
			return true;
		}
		if (path === '/admin/workspace/instances/instance-A/callbacks')
			return ok([
				{ id: 'callback-A', task_id: 'task-A', status: callbackStatus, attempts: 5, last_error: 'HTTP 503', updatedAt: '2026-10-14 01:00:00' },
			]);
		if (path === '/admin/workspace/callbacks/callback-A/retry') {
			callbackStatus = 'PENDING';
			return ok(null);
		}
		return false;
	});
	await expect(context.screen.getByText('旧版A报销', { exact: true })).toBeVisible();
	return { ...fixture, drafts, urgeCount: () => urgeCount };
}
