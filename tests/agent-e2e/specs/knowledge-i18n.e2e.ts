import { test } from '@e2e-dev/web';
import { expect } from 'e2e';
import { act, assertPageText, englishMarkers, pages, setup, toggleLanguage } from '../support/knowledge-i18n';

for (const page of pages) {
	test(`I18N ${page}: 中文与英文切换后页面及控件文案完整`, async (context) => {
		const fixture = await setup(context, page);
		try {
			await assertPageText(context, 'zh-cn', page);
			await toggleLanguage(context, 'zh-cn');
			const englishText = await assertPageText(context, 'en', page);
			if (englishMarkers[page]) expect(englishText).toContain(englishMarkers[page]);
			await fixture.verify();
		} finally {
			fixture.save(page);
		}
	});
}

test('I18N aiEmbedStore: 英文表单校验与取消保持只读', async (context) => {
	const fixture = await setup(context, 'aiEmbedStore');
	try {
		await toggleLanguage(context, 'zh-cn');
		await act(context, '点击 Add 按钮打开新增向量库表单。保留所有字段为空，点击 Confirm 一次触发必填提示，立即停止，不填写或提交数据。', async () => {
			await context.screen.getByRole('button', { name: 'Add', exact: true }).tap();
			await context.browser.locator('.el-dialog:visible').getByRole('button', { name: 'Confirm', exact: true }).tap();
		});
		await expect(context.browser.locator('.el-dialog:visible .el-form-item__error').first()).toBeVisible();
		const errors = await context.browser.evaluate(() =>
			Array.from(document.querySelectorAll('.el-form-item__error'))
				.map((node) => node.textContent)
				.join('\n')
		);
		expect(errors).not.toMatch(/[\u3400-\u9fff]/);
		expect(errors).toMatch(/required|enter|select/i);
		await act(context, '点击当前表单 Cancel 按钮关闭弹窗。', async () => {
			await context.browser.locator('.el-dialog:visible').getByRole('button', { name: 'Cancel', exact: true }).tap();
		});
		await expect(context.browser.locator('.el-dialog:visible')).not.toBeVisible();
		await toggleLanguage(context, 'en');
		await assertPageText(context, 'zh-cn');
		await fixture.verify();
	} finally {
		fixture.save('embed-store-validation');
	}
});

for (const locale of ['zh-cn', 'en'] as const) {
	test(`I18N shared Upload ${locale}: 1 KB 和 10 MB 限制提示保留参数且不上传`, async (context) => {
		const fixture = await setup(context, 'aiDocument');
		const { mkdtempSync, writeFileSync, rmSync } = await import('node:fs');
		const { tmpdir } = await import('node:os');
		const { join } = await import('node:path');
		const filesDir = mkdtempSync(join(tmpdir(), 'knowledge-i18n-'));
		const smallFile = join(filesDir, 'too-small.txt');
		const largeFile = join(filesDir, 'too-large.txt');
		writeFileSync(smallFile, 'x');
		writeFileSync(largeFile, Buffer.alloc(10 * 1024 * 1024 + 1, 120));
		try {
			if (locale === 'en') await toggleLanguage(context, 'zh-cn');
			const addLabel = locale === 'en' ? 'Add' : '新 增';
			await act(context, `点击“${addLabel}”打开新增文档表单。不要提交。`, async () => {
				await context.screen.getByRole('button', { name: addLabel, exact: true }).tap();
			});
			const fileInput = context.browser.locator('.el-dialog:visible input[type="file"]');
			const minimum = locale === 'en' ? 'The file must be at least 1 KB. It may be damaged.' : '文件大小不能小于 1 KB，该文件可能已损坏';
			const maximum = locale === 'en' ? 'The file size must not exceed 10 MB.' : '文件大小不能超过 10 MB';
			// File injection and transient toast assertions use the deterministic driver in both modes.
			await Promise.all([
				expect(context.browser.locator('.el-message').getByText(minimum, { exact: true })).toBeVisible(),
				fileInput.setInputFiles(smallFile),
			]);
			await Promise.all([
				expect(context.browser.locator('.el-message').getByText(maximum, { exact: true })).toBeVisible(),
				fileInput.setInputFiles(largeFile),
			]);
			await act(context, `关闭新增文档弹窗，不保存。`, async () => {
				await context.browser.locator('.el-dialog:visible .el-dialog__headerbtn').tap();
			});
			await expect(context.browser.locator('.el-dialog:visible')).not.toBeVisible();
			await fixture.verify();
		} finally {
			fixture.save(`upload-${locale}`);
			rmSync(filesDir, { recursive: true, force: true });
		}
	});
}

test('I18N shared AiDocumentEditor: 切换中英工具栏后保留正文', async (context) => {
	const fixture = await setup(context, 'aiProofreading');
	const content = 'I18N draft content must remain unchanged.';
	const editor = () => context.browser.frameLocator('iframe.tox-edit-area__iframe').locator('body');
	try {
		await expect(editor()).toBeVisible();
		await act(context, `在左侧文档编辑器的空白正文中输入“${content}”。只输入这句话，不上传、不保存、不执行检查。`, async () => {
			await editor().fill(content);
		});
		await expect(editor()).toHaveText(content);
		await toggleLanguage(context, 'zh-cn');
		await expect(context.screen.getByRole('button', { name: 'Bold', exact: true })).toBeVisible();
		await expect(editor()).toHaveText(content);
		await toggleLanguage(context, 'en');
		await expect(context.screen.getByRole('button', { name: '粗体', exact: true })).toBeVisible();
		await expect(editor()).toHaveText(content);
		await fixture.verify();
	} finally {
		fixture.save('document-editor-language');
	}
});
