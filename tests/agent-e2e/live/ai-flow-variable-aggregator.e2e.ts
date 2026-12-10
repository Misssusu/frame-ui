import { test } from '@e2e-dev/web';
import { credentials, expect } from 'e2e';
import { mkdirSync, writeFileSync } from 'node:fs';
import { resolve } from 'node:path';

test('变量聚合真实后端：倒序多分支、空来源及下游单次执行', async (c) => {
	const dir = resolve(process.env.E2E_EVIDENCE_DIR || '.e2e/aggregate-live-evidence');
	mkdirSync(dir, { recursive: true });
	const evidence: any = { name: `E2E聚合-${Date.now()}`, runs: [], flowId: null, cleanup: '保留本次私有草稿供复核，未删除已有数据' };
	const save = () => writeFileSync(resolve(dir, 'result.json'), JSON.stringify(evidence, null, 2));
	// 读取真实 fetch 响应副本，避免 Agent 的 CDP 网络会话切换使 response.text() 失效。
	await c.browser.addInitScript(() => {
		const host = window as typeof window & { __aggregateStreams: any[] };
		host.__aggregateStreams = [];
		const originalFetch = window.fetch.bind(window);
		window.fetch = async (input, init) => {
			const response = await originalFetch(input, init);
			const url = typeof input === 'string' ? input : input instanceof URL ? input.href : input.url;
			if (new URL(url, location.href).pathname.endsWith('/aiFlow/execute/stream')) {
				const record: any = { status: response.status, request: JSON.parse(String(init?.body || '{}')) };
				host.__aggregateStreams.push(record);
				const reader = response.clone().body!.getReader();
				void (async () => {
					const decoder = new TextDecoder();
					record.raw = '';
					try {
						while (true) {
							const { value, done } = await reader.read();
							if (done) break;
							record.raw += decoder.decode(value, { stream: true });
							record.events = record.raw
								.slice(0, record.raw.lastIndexOf('\n'))
								.split('\n')
								.filter((line: string) => line.startsWith('data:'))
								.map((line: string) => JSON.parse(line.slice(5)));
							if (record.events.some((event: any) => event.type === 'FLOW_DONE' || event.type === 'ERROR')) {
								void reader.cancel().catch(() => {});
								break;
							}
						}
					} catch (error) {
						record.error = String(error);
					}
				})();
			}
			return response;
		};
	});
	const readStreams = () => c.browser.evaluate(() => (window as typeof window & { __aggregateStreams: any[] }).__aggregateStreams);
	await c.app.open('/#/login');
	const api = async (operation: string, data: any) =>
		c.browser.evaluate(
			async ({ operation, data }) => {
				const path = '/src/api/knowledge/aiFlow.ts';
				const mod = await import(path);
				const r = await mod[operation](data);
				return { code: r.code, data: r.data, msg: r.msg };
			},
			{ operation, data }
		);
	const act = async (instruction: string, fn: () => Promise<void>) => {
		if (process.env.E2E_AGENT === '1') await c.agent.act(instruction);
		else await fn();
	};
	try {
		const account = credentials.user('site');
		await c.browser.locator('input[placeholder="请输入用户名"]').fill(account.username);
		await c.browser.locator('input[type="password"]').fill(account.password);
		await c.screen.getByRole('button', { name: '登 录', exact: true }).tap();
		await expect.poll(async () => (await c.browser.url()).includes('/login'), { timeout: 30000 }).toBe(false);
		const userId = await c.browser.evaluate(async () => {
			const path = '/src/utils/request.ts';
			const { default: request } = await import(path);
			const r = await request.get('/admin/user/info');
			return r.data.userId ?? r.data.user?.userId;
		});
		expect(Boolean(userId)).toBe(true);
		const dsl = await c.browser.evaluate(async () => {
			const path = '/src/views/knowledge/aiFlow/nodes/nodeTypes.ts';
			const { getNodeConfig } = await import(path);
			const make = (type: string, id: string, x: number, y = 150) => ({ ...getNodeConfig(type), id, name: id, x, y, inputParams: [] });
			const src = (branchIndex: number, source: string) => ({ branchIndex, source });
			return {
				nodes: [
					{
						...make('start', 'start', 0),
						inputParams: [{ name: '场景', type: 'mode', inputType: 'input', required: true }],
						outputParams: [{ name: 'mode', type: 'String' }],
					},
					{
						...make('switch', 'branch', 230),
						inputParams: [{ name: 'mode', type: 'start.mode' }],
						switchParams: {
							code: 'function main(args) { return args.mode === "single" ? [1] : [1,0]; }',
							cases: [
								{ name: '端口0', value: 0 },
								{ name: '端口1', value: 1 },
								{ name: '端口2', value: 2 },
							],
						},
					},
					{ ...make('text', 'alpha', 460, 0), textParams: { content: 'PORT_ZERO' } },
					{ ...make('text', 'beta', 460, 220), textParams: { content: 'PORT_ONE' } },
					{ ...make('text', 'gamma', 460, 440), textParams: { content: 'PORT_TWO' } },
					{
						...make('variableAggregator', 'aggregate', 700),
						variableAggregatorParams: {
							sourceNodeId: 'branch',
							mappings: [
								{ name: 'chosen', sources: [src(1, 'beta.result'), src(0, 'alpha.result')] },
								{ name: 'onlyZero', sources: [src(0, 'alpha.result')] },
								{ name: 'inactive', sources: [src(2, 'gamma.result')] },
							],
						},
					},
					{
						...make('text', 'after', 930),
						inputParams: [{ name: 'chosen', type: 'aggregate.result.chosen' }],
						textParams: { content: 'AFTER_ONCE:${chosen}' },
					},
					{ ...make('end', 'finish', 1160), inputParams: [{ name: 'result', type: 'after.result' }], endParams: { template: '${result}' } },
				],
				connections: [
					{ sourceId: 'start', targetId: 'branch' },
					...['alpha', 'beta', 'gamma'].flatMap((id, portIndex) => [
						{ sourceId: 'branch', targetId: id, portIndex },
						{ sourceId: id, targetId: 'aggregate' },
					]),
					{ sourceId: 'aggregate', targetId: 'after' },
					{ sourceId: 'after', targetId: 'finish' },
				],
				env: [],
				greeting: '',
				questions: [],
			};
		});
		evidence.dsl = dsl;
		if (process.env.E2E_LIVE_FLOW_ID) {
			evidence.flowId = process.env.E2E_LIVE_FLOW_ID;
		} else {
			const created = await api('addObj', {
				name: evidence.name,
				type: 'WORK_FLOW',
				description: '变量聚合真实联调临时草稿',
				enabled: '0',
				visibleUsers: [{ id: String(userId) }],
				dsl: JSON.stringify(dsl),
			});
			expect(created.code).toBe(0);
			const list = await api('fetchList', { name: evidence.name, current: 1, size: 100 });
			expect(list.code).toBe(0);
			const matches = list.data.records.filter((x: any) => x.name === evidence.name);
			expect(matches).toHaveLength(1);
			evidence.flowId = String(matches[0].id);
			save();
		}
		const detail = await api('getObj', evidence.flowId);
		expect(JSON.parse(detail.data.dsl)).toEqual(dsl);
		evidence.name = detail.data.name;
		await c.app.open(`/#/aiFlow/process/${evidence.flowId}`);
		await expect(c.screen.getByRole('button', { name: '试运行', exact: true })).toBeEnabled();
		await act('点击“试运行”一次，打开运行面板，不发送消息。', () => c.screen.getByRole('button', { name: '试运行', exact: true }).tap());
		const rounds = Number(process.env.E2E_AGGREGATE_ROUNDS || 1);
		expect(Number.isInteger(rounds) && rounds > 0 && rounds <= 20).toBe(true);
		for (const mode of Array.from({ length: rounds }, () => ['multi', 'single']).flat()) {
			const run: any = { mode };
			evidence.runs.push(run);
			save();
			await c.browser.locator('.el-drawer:visible input[placeholder="输入您的问题..."]').fill(mode);
			const before = (await readStreams()).length;
			await act(`在运行面板中点击“发送”一次，执行已输入的 ${mode} 场景。等待回复后停止，不重复发送。`, () =>
				c.screen.getByRole('button', { name: '发送', exact: true }).tap()
			);
			await expect
				.poll(
					async () => (await readStreams())[before]?.events?.filter((event: any) => event.type === 'FLOW_DONE' || event.type === 'ERROR').length || 0,
					{ timeout: 60000 }
				)
				.toBeGreaterThan(0);
			const streams = await readStreams();
			expect(streams.length).toBe(before + 1);
			run.stream = streams[before];
			save();
			expect(run.stream.status).toBe(200);
			expect(run.stream.request.params['start.mode']).toBe(mode);
			const events = run.stream.events;
			expect(events.filter((e: any) => e.type === 'ERROR')).toHaveLength(0);
			const done = events.filter((e: any) => e.type === 'FLOW_DONE');
			expect(done).toHaveLength(1);
			const nodes = done[0].nodes;
			const result = nodes.find((n: any) => n.id === 'aggregate').output.result;
			run.result = result;
			run.counts = Object.fromEntries(
				['start', 'branch', 'alpha', 'beta', 'gamma', 'aggregate', 'after', 'finish'].map((id) => [
					id,
					{
						events: events.filter((e: any) => e.type === 'NODE_DONE' && e.nodeId === id).length,
						nodes: nodes.filter((n: any) => n.id === id).length,
					},
				])
			);
			save();
			expect(result).toEqual(
				mode === 'multi' ? { chosen: 'PORT_ZERO', onlyZero: 'PORT_ZERO', inactive: null } : { chosen: 'PORT_ONE', onlyZero: null, inactive: null }
			);
			for (const id of ['start', 'branch', 'aggregate', 'after', 'finish']) expect(run.counts[id]).toEqual({ events: 1, nodes: 1 });
			expect(run.counts.beta).toEqual({ events: 1, nodes: 1 });
			expect(run.counts.alpha).toEqual({ events: mode === 'multi' ? 1 : 0, nodes: mode === 'multi' ? 1 : 0 });
			expect(run.counts.gamma).toEqual({ events: 0, nodes: 0 });
			expect(nodes.find((n: any) => n.id === 'after').output.result).toBe(`AFTER_ONCE:${mode === 'multi' ? 'PORT_ZERO' : 'PORT_ONE'}`);
			await expect(c.browser.locator('.el-drawer:visible')).toContainText(`AFTER_ONCE:${mode === 'multi' ? 'PORT_ZERO' : 'PORT_ONE'}`);
			run.passed = true;
			save();
			await c.app.screenshot(`aggregate-live-${mode}`);
		}
	} catch (error) {
		evidence.error = String(error);
		evidence.streamsOnFailure = await readStreams();
		throw error;
	} finally {
		save();
	}
});
