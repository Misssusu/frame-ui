import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { test } from '@e2e-dev/web';
import { expect, type JsonValue } from 'e2e';
import { act, setup, type Context } from '../support/flow-version';

const filename = 'purchase-list.txt';
const storageName = 'fixture-storage.txt';
const downloadUrl = '/admin/sys-file/fixture?fileName=' + storageName;
const url = downloadUrl + '&originalFileName=' + filename;
const content = 'attachment e2e fixture';
const upload = '/admin/sys-file/upload';
const embed = '/admin/aiDocument/embed';
const chat = '/admin/chat/create';

const imagePath = fileURLToPath(new URL('../../../src/assets/txt.png', import.meta.url));
const imageData = readFileSync(imagePath);
const imageDownload = '/admin/sys-file/fixture-image?fileName=stored.png';

async function fixture(c: Context) {
	const uploaded = [Promise.withResolvers<void>(), Promise.withResolvers<void>()];
	let uploadCount = 0;
	const parsed = [Promise.withResolvers<void>(), Promise.withResolvers<void>()];
	let parseCount = 0;
	let failParseLimit = 0;
	const f = await setup(
		c,
		false,
		async (route, call) => {
			const json = (data: JsonValue) => route.fulfill({ json: { code: 0, data, ok: true } });
			switch (call.path) {
				case '/admin/menu':
					await json([{ id: 'chat', name: 'chat', path: '/knowledge/aiChat/index', meta: { title: 'AI助手', isKeepAlive: false } }]);
					break;
				case '/admin/aiDataset/list':
				case '/admin/aiChatRecord/conversation/recent':
					await json([]);
					break;
				case '/admin/aiModel/list':
					await json([
						{
							id: 'fixture',
							name: 'fixture-chat',
							modelType: 'Chat',
							provider: 'OpenAI',
							enabled: '1',
							defaultModel: '1',
							extData: '{"vision":true}',
						},
					]);
					break;
				case upload:
					await uploaded[uploadCount++]?.promise;
					if (String(call.body).includes('filename="txt.png"')) await json({ url: imageDownload, fileName: 'stored.png' });
					else await json({ url: downloadUrl, fileName: storageName });
					break;
				case '/admin/sys-file/fixture-image':
					await route.fulfill({ contentType: 'image/png', body: imageData });
					break;
				case embed: {
					const attempt = parseCount++;
					await parsed[attempt]?.promise;
					if (attempt < failParseLimit) await route.fulfill({ json: { code: 1, ok: false, msg: '模拟解析失败' } });
					else await json(true);
					break;
				}
				case chat:
					await json('fixture-message');
					break;
				case '/admin/chat/msg/list':
					await route.fulfill({ contentType: 'text/event-stream', body: 'data: {"message":"[DONE]"}\n\n' });
					break;
				default:
					return false;
			}
			return true;
		},
		'/#/knowledge/aiChat/index'
	);
	await expect(c.browser.locator('textarea#chat')).toBeVisible();
	const calls = (path: string) => f.calls.filter((call) => call.path === path);
	const verifyFile = (count: number) => {
		const documents = calls(upload).filter((call) => String(call.body).includes('filename="' + filename + '"'));
		expect(documents).toHaveLength(count);
		for (const call of documents) {
			expect(call.method).toBe('POST');
			expect(String(call.body)).toContain('name="file"; filename="' + filename + '"');
			expect(String(call.body)).toContain(content);
		}
		expect(calls(embed).map(({ method, body }) => ({ method, body }))).toEqual(
			Array.from({ length: count }, () => ({ method: 'POST', body: { url, name: storageName } }))
		);
	};
	return { ...f, calls, verifyFile, uploaded, parsed, failFirst: (count = 1) => (failParseLimit = count) };
}

async function supply(c: Context, via: 'paste' | 'picker', name = filename) {
	await c.browser.evaluate(
		({ via, name, content }) => {
			const data = new DataTransfer();
			data.items.add(new File([content], name, { type: 'text/plain' }));
			if (via === 'paste') {
				document.querySelector('textarea#chat')!.dispatchEvent(new ClipboardEvent('paste', { bubbles: true, cancelable: true, clipboardData: data }));
			} else {
				const input = document.querySelector<HTMLInputElement>('.el-dialog input[type=file]')!;
				input.files = data.files;
				input.dispatchEvent(new Event('change', { bubbles: true }));
			}
			return true;
		},
		{ via, name, content }
	);
}

test('附件：弹窗上传、确认解析、携带原附件发送', async (c) => {
	const f = await fixture(c);
	const dialog = c.browser.locator('.el-dialog:visible');
	const row = c.browser.locator('[aria-live="polite"]').filter({ hasText: filename });
	try {
		await act(c, '点击聊天输入框旁的上传文件图标一次，弹出文件上传对话框即停止。', () => c.browser.locator('button[data-tip="上传文件"]').tap());
		await expect(dialog).toBeVisible();
		await supply(c, 'picker');
		await expect.poll(() => f.calls(upload).length).toBe(1);
		f.uploaded[0].resolve();
		await expect(dialog.getByText(filename, { exact: true }).first()).toBeVisible();
		expect(f.calls(embed)).toHaveLength(0);
		await act(c, '点击上传对话框右下角的“确 认”按钮一次，对话框关闭即停止。', () => dialog.getByRole('button', { name: /确\s*认/ }).tap());
		await expect(row.getByText('解析中', { exact: true })).toBeVisible();
		await expect(c.browser.locator('button[type=submit]:visible').last()).toBeDisabled();
		expect(f.calls(chat)).toHaveLength(0);
		await c.browser.locator('button[data-tip="上传图片"]').tap();
		await expect(dialog).toBeVisible();
		f.uploaded[1].resolve();
		await c.browser.locator('.el-dialog:visible input[type=file]').setInputFiles(imagePath);
		await expect(dialog.getByText('txt.png', { exact: true }).first()).toBeVisible();
		await dialog.getByRole('button', { name: /确\s*认/ }).tap();
		await expect(dialog).toHaveCount(0);
		await expect(c.browser.locator('[aria-live="polite"] img')).toBeVisible();
		await expect(row.getByText('解析中', { exact: true })).toBeVisible();
		await expect(c.browser.locator('button[type=submit]:visible').last()).toBeDisabled();
		expect(f.calls(upload)).toHaveLength(2);
		f.parsed[0].resolve();
		await expect(c.browser.locator('textarea#chat')).toBeEnabled();
		await expect(row.getByText('解析中')).toHaveCount(0);
		await c.browser.locator('textarea#chat').fill('请总结采购清单');
		await act(c, '点击聊天输入框最右侧纸飞机发送按钮一次，发出已输入的问题即停止。', () => c.browser.locator('textarea#chat').press('Enter'));
		await expect.poll(() => f.calls(chat).length).toBe(1);
		expect(f.calls(chat)[0].method).toBe('POST');
		expect(f.calls(chat)[0].body).toMatchObject({
			content: '请总结采购清单',
			extDetails: {
				files: [{ url, name: storageName, originalName: filename, type: 'txt', size: content.length }],
				images: [
					{ url: imageDownload + '&originalFileName=txt.png', name: 'stored.png', originalName: 'txt.png', type: 'png', size: imageData.length },
				],
			},
		});
		await expect(row).toHaveCount(0);
		f.verifyFile(1);
		f.verify();
	} finally {
		f.uploaded.forEach((g) => g.resolve());
		f.parsed.forEach((g) => g.resolve());
		f.save('picker');
	}
});

test('附件：粘贴校验、解析失败重试、解析中移除', async (c) => {
	const f = await fixture(c);
	const row = c.browser.locator('[aria-live="polite"]').filter({ hasText: filename });
	try {
		await supply(c, 'paste', 'rejected.zip');
		await expect(c.browser.locator('.el-message--error:visible')).toBeVisible();
		expect(f.calls(upload)).toHaveLength(0);
		f.failFirst();
		await supply(c, 'paste');
		await expect(row.getByText('上传中', { exact: true })).toBeVisible();
		expect(f.calls(embed)).toHaveLength(0);
		f.uploaded[0].resolve();
		await expect(row.getByText('解析中', { exact: true })).toBeVisible();
		await expect(row.getByText('上传中')).toHaveCount(0);
		f.parsed[0].resolve();
		await expect(row.getByText('文件解析失败，请重试', { exact: true })).toBeVisible();
		await supply(c, 'paste');
		await expect(row.getByText('上传中', { exact: true })).toBeVisible();
		await expect(row.getByText(filename, { exact: true })).toHaveCount(1);
		await expect(row.getByText('文件解析失败，请重试', { exact: true })).toHaveCount(0);
		f.uploaded[1].resolve();
		await expect(row.getByText('解析中', { exact: true })).toBeVisible();
		await act(c, '点击附件 purchase-list.txt 右侧的移除按钮一次，附件消失即停止。', () =>
			row.getByRole('button', { name: '移除 ' + filename }).tap()
		);
		await expect(row).toHaveCount(0);
		await expect(c.browser.locator('textarea#chat')).toBeEnabled();
		f.parsed[1].resolve();
		await c.browser.locator('textarea#chat').fill('只发送文字');
		await c.browser.locator('textarea#chat').press('Enter');
		await expect.poll(() => f.calls(chat).length).toBe(1);
		const message = f.calls(chat)[0].body as { content: string; extDetails: { files?: unknown } };
		expect(message.content).toBe('只发送文字');
		expect(message.extDetails.files).toBeUndefined();
		await expect(row).toHaveCount(0);
		expect(f.calls(upload)).toHaveLength(2);
		f.verifyFile(2);
		f.verify();
	} finally {
		f.uploaded.forEach((g) => g.resolve());
		f.parsed.forEach((g) => g.resolve());
		f.save('paste');
	}
});

test('附件：单文档解析失败后粘贴另一文档并发送清空失败行', async (c) => {
	const f = await fixture(c);
	const otherFilename = 'budget-plan.txt';
	const attachmentBar = c.browser.locator('[aria-live="polite"]');
	try {
		f.failFirst(2);
		await supply(c, 'paste', filename);
		f.uploaded[0].resolve();
		f.parsed[0].resolve();
		await expect(attachmentBar.getByText(filename, { exact: true })).toBeVisible();
		await expect(attachmentBar.getByText('文件解析失败，请重试', { exact: true })).toBeVisible();
		await supply(c, 'paste', otherFilename);
		await expect(attachmentBar.getByText(otherFilename, { exact: true })).toBeVisible();
		await expect(attachmentBar.getByText('上传中', { exact: true })).toBeVisible();
		await expect(attachmentBar.getByText(filename, { exact: true })).toHaveCount(0);
		await expect(attachmentBar.getByText('文件解析失败，请重试', { exact: true })).toHaveCount(0);
		f.uploaded[1].resolve();
		f.parsed[1].resolve();
		await expect(attachmentBar.getByText(otherFilename, { exact: true })).toBeVisible();
		await expect(attachmentBar.getByText('文件解析失败，请重试', { exact: true })).toBeVisible();
		await c.browser.locator('textarea#chat').fill('忽略失败附件继续提问');
		await c.browser.locator('textarea#chat').press('Enter');
		await expect.poll(() => f.calls(chat).length).toBe(1);
		await expect(attachmentBar.filter({ hasText: otherFilename })).toHaveCount(0);
		await expect(attachmentBar.getByText('文件解析失败，请重试', { exact: true })).toHaveCount(0);
		const message = f.calls(chat)[0].body as { content: string; extDetails: { files?: unknown } };
		expect(message.content).toBe('忽略失败附件继续提问');
		expect(message.extDetails.files).toBeUndefined();
		f.verify();
	} finally {
		f.uploaded.forEach((g) => g.resolve());
		f.parsed.forEach((g) => g.resolve());
		f.save('replace-failed');
	}
});
