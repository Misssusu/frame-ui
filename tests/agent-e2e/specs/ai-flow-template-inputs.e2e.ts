import { test } from '@e2e-dev/web';
import { expect } from 'e2e';
import { mkdirSync, writeFileSync } from 'node:fs';
import { act, setup, type Context } from '../support/knowledge-i18n';

const options = { timeout: process.env.E2E_AGENT === '1' ? 480000 : 60000 };
const panel = '.ai-flow-node-panel:visible';
const section = panel + ' .panel-content > .panel-section:first-child';

async function setupTemplate(context: Context, type: 'llm' | 'imageGen') {
	const fixture = await setup(context, 'aiFlow');
	const { screen, browser, app } = context;
	await expect(screen.getByRole('textbox', { name: '业务名称', exact: true })).toBeVisible();
	let state = await browser.evaluate(async (kind) => {
		const modulePath = '/src/views/knowledge/aiFlow/nodes/nodeTypes.ts';
		const { getNodeConfig } = await import(modulePath);
		const make = (type: string, id: string, x: number) => ({ ...getNodeConfig(type), id, name: id, x, y: 150 });
		const target = make(kind, 'target', 500);
		target.inputParams =
			kind === 'llm'
				? []
				: [
						{ name: 'prompt', type: 'source.query' },
						{ name: 'image', type: 'source.photo' },
				  ];
		if (kind === 'llm') target.llmParams = { messages: [{ role: 'USER', content: '' }], modelConfig: { model: 'fixture-model' } };
		else target.imageGenParams = { model: 'fixture-image', prompt: '', negativePrompt: '' };
		return {
			nodes: [
				{
					...make('start', 'source', 100),
					outputParams: [
						{ name: 'query', type: 'String' },
						{ name: 'profile', type: 'Object' },
						{ name: 'photo', type: 'String', inputType: 'image' },
					],
				},
				target,
				make('end', 'finish', 900),
			],
			connections: [
				{ sourceId: 'source', targetId: 'target' },
				{ sourceId: 'target', targetId: 'finish' },
			],
			env: [],
			greeting: '',
			questions: [],
		};
	}, type);
	const saves: { id: string; dsl: string; enabled?: string }[] = [];
	const unknown: string[] = [];
	const origin = new URL(process.env.E2E_BASE_URL || 'http://127.0.0.1:8888').origin;
	await browser.route(`${origin}/api/admin/aiFlow**`, async (route) => {
		const { method, url, postData } = route.request;
		const path = new URL(url).pathname;
		if (method === 'GET' && path === '/api/admin/aiFlow/details')
			return route.fulfill({ json: { code: 0, data: { id: 'fixture-template-inputs', name: '模板变量验收', dsl: JSON.stringify(state) } } });
		if (method === 'PUT' && path === '/api/admin/aiFlow') {
			const save = JSON.parse(postData || '{}');
			saves.push(save);
			state = JSON.parse(save.dsl);
			return route.fulfill({ json: { code: 0, data: true } });
		}
		unknown.push(`${method} ${path}`);
		return route.fulfill({ status: 501, json: { code: 1 } });
	});
	const open = async () => {
		await app.open('/#/aiFlow/process/fixture-template-inputs');
		await expect(browser.locator('#target')).toBeVisible();
		await act(context, '双击画布上的 target 节点，打开右侧节点设置，停止。', () => browser.locator('#target .node-header').doubleTap());
		await expect(browser.locator(panel)).toBeVisible();
	};
	await open();
	const save = async () => {
		await screen.getByRole('button', { name: '关闭节点设置' }).tap();
		const before = saves.length;
		await act(context, '点击顶部“保存”一次保存草稿，不要点击保存并发布。', () => screen.getByRole('button', { name: '保存', exact: true }).tap());
		await expect.poll(() => saves.length).toBe(before + 1);
	};
	return {
		...fixture,
		saves,
		save,
		open,
		state: () => state,
		target: () => state.nodes.find((n: { id: string }) => n.id === 'target'),
		reopen: async () => {
			await browser.reload();
			await expect(browser.locator('#target')).toBeVisible();
			await act(context, '双击画布上的 target 节点打开设置，停止。', () => browser.locator('#target .node-header').doubleTap());
		},
		verifyAll: async () => {
			expect(unknown).toEqual([]);
			await fixture.verify();
		},
		evidence: () => {
			const dir = process.env.E2E_EVIDENCE_DIR || '.e2e/template-inputs-evidence';
			mkdirSync(dir, { recursive: true });
			writeFileSync(`${dir}/${type}.json`, JSON.stringify({ calls: fixture.calls, unknown, saves, state }, null, 2));
		},
	};
}

async function edit(context: Context, content: string, label: string) {
	await act(
		context,
		`将右侧${label}的代码编辑区内容全部替换为：${content}。不要点击变量输入的添加，不要修改其他编辑区；输入完成即停止。`,
		async () => {
			await context.browser
				.locator(panel + ' .CodeMirror')
				.first()
				.tap();
			await context.browser.keyboard.press('ControlOrMeta+a');
			await context.browser.keyboard.type(content);
		}
	);
	await expect
		.poll(() =>
			context.browser.evaluate(() =>
				(document.querySelector('.ai-flow-node-panel .CodeMirror') as HTMLElement & { CodeMirror: { getValue(): string } }).CodeMirror.getValue()
			)
		)
		.toBe(content);
}

async function choose(context: Context, index: number, name: string, source: string) {
	await act(context, `在右侧变量输入的 ${name} 行打开变量值下拉框，选择 source 分组下的 ${source}，停止。`, async () => {
		await context.browser
			.locator(section + ' .el-select')
			.nth(index)
			.tap();
		const listId = await context.browser.evaluate(
			({ selector, index }) => document.querySelectorAll(selector + ' .el-select [role="combobox"]')[index].getAttribute('aria-controls'),
			{ selector: section.replace(':visible', ''), index }
		);
		const option = context.browser.locator(`[id="${listId}"]`).getByRole('option', { name: source, exact: true });
		await expect(option).toBeVisible();
		await option.tap();
	});
	await expect(context.browser.locator(section + ' .el-select').nth(index)).toContainText(source);
}

test('模板输入：消息自动补齐、属性去重、来源绑定、移除引用后保存重开', options, async (context) => {
	const fixture = await setupTemplate(context, 'llm');
	const names = context.browser.locator(section + ' input[placeholder="变量名"]');
	try {
		await expect(names).toHaveCount(0);
		await edit(context, '${arg1} ${profile.name} ${profile.age} ${arg1}', '对话消息');
		await expect(names).toHaveCount(2);
		await expect(names.nth(0)).toHaveValue('arg1');
		await expect(names.nth(1)).toHaveValue('profile');
		await choose(context, 0, 'arg1', 'query');
		await choose(context, 1, 'profile', 'profile');
		await expect(context.browser.locator(section + ' .params-list .el-button').first()).toBeDisabled();
		await edit(context, '${profile.name}', '对话消息');
		await expect(context.screen.getByText('当前模板未引用，已保留配置', { exact: true })).toHaveCount(1);
		await fixture.save();
		expect(fixture.saves).toHaveLength(1);
		expect(fixture.saves[0].enabled).toBeUndefined();
		expect(fixture.target().inputParams).toEqual([
			{ name: 'arg1', type: 'source.query' },
			{ name: 'profile', type: 'source.profile' },
		]);
		await fixture.reopen();
		await expect(names).toHaveCount(2);
		await expect(context.browser.locator(section + ' .el-select').first()).toContainText('query');
		await act(context, '删除变量输入第一行未被模板引用的 arg1：点击该行最右侧垃圾桶一次，保留 profile 行。', () =>
			context.browser
				.locator(section + ' .params-list .el-button')
				.first()
				.tap()
		);
		await expect(names).toHaveCount(1);
		await expect(names.first()).toHaveValue('profile');
		await fixture.save();
		expect(fixture.target().inputParams).toEqual([{ name: 'profile', type: 'source.profile' }]);
		await fixture.verifyAll();
		await context.app.screenshot('template-inputs-saved');
	} finally {
		fixture.evidence();
	}
});

test('模板输入：复杂表达式不推断，图片固定输入保持且补齐新变量', options, async (context) => {
	const fixture = await setupTemplate(context, 'imageGen');
	const names = context.browser.locator(section + ' input[placeholder="变量名"]');
	try {
		await edit(context, '${manual!"fallback"}', '正向提示词');
		await expect(names).toHaveCount(2);
		await edit(context, '${subject} ${subject}', '正向提示词');
		await expect(names).toHaveCount(3);
		await expect(names.nth(2)).toHaveValue('subject');
		await expect(context.browser.locator(section + ' .el-select').nth(1)).toContainText('photo');
		await expect(context.screen.getByText('当前模板未引用，已保留配置', { exact: true })).toHaveCount(0);
		await choose(context, 2, 'subject', 'query');
		await fixture.save();
		expect(fixture.target().inputParams).toEqual([
			{ name: 'prompt', type: 'source.query' },
			{ name: 'image', type: 'source.photo' },
			{ name: 'subject', type: 'source.query' },
		]);
		await fixture.reopen();
		await expect(names).toHaveCount(3);
		await fixture.verifyAll();
		await context.app.screenshot('template-inputs-fixed-image');
		// Timing-sensitive regression: close while variable completion may still be queued.
		await context.browser
			.locator(panel + ' .CodeMirror')
			.first()
			.tap();
		await context.browser.keyboard.press('ControlOrMeta+a');
		await context.browser.keyboard.type('${subject} ${subject} ${subject}');
		await context.browser.keyboard.press('Escape');
		await expect(context.browser.locator(panel)).toHaveCount(0);
		await fixture.verifyAll();
	} finally {
		fixture.evidence();
	}
});
