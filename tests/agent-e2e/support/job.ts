import { expect } from 'e2e';
import { setup, type Context } from './flow-version';
import type { Job, JobLog } from '../../../src/types/job';
export { act, type Context } from './flow-version';

export const permissions = ['add', 'edit', 'del', 'start_job', 'shutdown_job', 'run_job'].map((p) => `job_sys_job_${p}`);
export const confirm = (c: Context, cancel = false) =>
	c.browser.locator(`.el-message-box:visible .el-message-box__btns button:${cancel ? 'first' : 'last'}-child`).tap();
export const row = (c: Context, name: string) => c.browser.locator('.job-page .el-table__body tr').filter({ hasText: name });
export const dialog = (c: Context) => c.browser.locator('.el-dialog:visible');
export const formField = (c: Context, label: string) =>
	c.browser.locator(`.el-dialog:visible .el-form-item:has-text("${label}") input, .el-dialog:visible .el-form-item:has-text("${label}") textarea`);
export const makeJob = (i: number, extra = {}): Job => ({
	id: `00000000-0000-4000-8000-${String(i).padStart(12, '0')}`,
	name: `隔离任务${String(i).padStart(2, '0')}`,
	handler: 'example',
	parameters: 'synthetic',
	cron: '0 0 2 * * *',
	zone: 'Asia/Shanghai',
	enabled: false,
	running: false,
	nextExecution: null,
	createdAt: 1700000000000,
	...extra,
});
export const makeLog = (i: number, job: Job, extra = {}): JobLog => ({
	id: `10000000-0000-4000-8000-${String(i).padStart(12, '0')}`,
	jobId: job.id,
	jobName: job.name,
	handler: job.handler,
	parameters: job.parameters,
	triggerType: 'MANUAL',
	status: 'SUCCESS',
	node: 'fixture-node',
	scheduledAt: 1700000000000,
	startedAt: 1700000000000,
	finishedAt: 1700000000010,
	durationMs: 10,
	messages: '隔离业务日志',
	exception: null,
	resultJson: JSON.stringify({ code: 0, msg: '执行成功', data: null }),
	...extra,
});

export async function fixture(c: Context, options: { jobs?: Job[]; logs?: JobLog[]; readonly?: boolean; noHandlers?: boolean } = {}) {
	const jobs: Record<string, Job[]> = { 'service-a': options.jobs || [makeJob(1)], 'service-b': [makeJob(99, { name: '乙服务任务' })] };
	let logs = options.logs || [];
	let offline = false,
		saveFailure = false,
		deleteFailure = false;
	let nextId = 100;
	const f = await setup(
		c,
		false,
		async (route, call) => {
			const ok = async (data: unknown) => {
				await route.fulfill({ headers: { 'content-type': 'application/json' }, body: JSON.stringify({ code: 0, data }) });
				return true;
			};
			const fail = async (msg: string) => {
				await route.fulfill({ json: { code: 1, msg } });
				return true;
			};
			if (call.path === '/admin/user/info')
				return ok({
					userId: 987001,
					username: '任务测试用户',
					name: '任务测试用户',
					tenantId: 987001,
					tenantName: '隔离租户',
					roleList: [],
					permissions: options.readonly ? [] : permissions,
					deptList: [],
					deptId: 987001,
				});
			if (call.path === '/admin/menu')
				return ok([
					{
						id: 'jobs',
						path: '/tools/job-manage/index',
						name: 'jobs',
						meta: { title: '任务管理', isKeepAlive: false, isHide: false, icon: 'ele-List' },
					},
				]);
			if (call.path === '/admin/job-manager/services') return ok(Object.keys(jobs));
			const match = call.path.match(/^\/admin\/job-manager\/services\/(service-[ab])\/(handlers|tasks|logs)(?:\/([^/]+))?(?:\/(enable|pause|run))?$/);
			if (!match) return false;
			if (offline) return fail('隔离服务暂不可用');
			const [, service, resource, id, action] = match;
			if (resource === 'handlers') return ok(options.noHandlers ? [] : [{ name: 'example', description: '示例任务' }]);
			const paginate = <T>(data: T[]) => ({
				records: data.slice((Number(call.query.current) - 1) * Number(call.query.size), Number(call.query.current) * Number(call.query.size)),
				total: data.length,
			});
			if (resource === 'tasks' && call.method === 'GET')
				return ok(
					paginate(
						jobs[service].filter(
							(j) => (!call.query.name || j.name.includes(call.query.name)) && (!call.query.enabled || j.enabled === (call.query.enabled === 'true'))
						)
					)
				);
			if (resource === 'tasks' && action) {
				const job = jobs[service].find((j) => j.id === id)!;
				if (action === 'enable') job.enabled = true;
				if (action === 'pause') job.enabled = false;
				return ok(null);
			}
			if (resource === 'tasks' && ['POST', 'PUT'].includes(call.method)) {
				if (saveFailure) return fail('隔离保存失败');
				const data = call.body as Partial<Job>;
				if (id) Object.assign(jobs[service].find((j) => j.id === id)!, data);
				else jobs[service].push(makeJob(nextId++, data));
				return ok(null);
			}
			if (resource === 'tasks' && call.method === 'DELETE') {
				jobs[service] = jobs[service].filter((j) => j.id !== id);
				return ok(null);
			}
			if (resource === 'logs' && call.method === 'GET')
				return ok(
					paginate(
						logs.filter(
							(l) =>
								(!call.query.jobId || l.jobId === call.query.jobId) &&
								(!call.query.name || l.jobName.includes(call.query.name)) &&
								(!call.query.status || l.status === call.query.status)
						)
					)
				);
			if (resource === 'logs' && call.method === 'DELETE') {
				if (deleteFailure) return fail('隔离删除失败');
				logs = logs.filter((l) => l.id !== id);
				return ok(null);
			}
			return false;
		},
		'/#/tools/job-manage/index'
	);
	await expect(c.screen.getByRole('tab', { name: '执行记录', exact: true })).toBeVisible();
	await expect(row(c, jobs['service-a'][0]?.name || 'missing')).toBeVisible();
	return {
		...f,
		jobs,
		logs: () => logs,
		offline: (v: boolean) => {
			offline = v;
		},
		saveFailure: (v: boolean) => {
			saveFailure = v;
		},
		deleteFailure: (v: boolean) => {
			deleteFailure = v;
		},
	};
}
