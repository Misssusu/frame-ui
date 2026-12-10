<script setup lang="ts" name="WritingDrawer">
import { i18n } from '/@/i18n';

import { computed, onBeforeUnmount, reactive, ref, useTemplateRef, watch } from 'vue';
import { Close, Download, Loading, Lock, MagicStick, RefreshRight } from '@element-plus/icons-vue';
import { ElMessage, type FormInstance, type FormRules } from 'element-plus';
import AiDocumentEditor from '/@/components/AiDocumentEditor/index.vue';
import AiEditor from '/@/components/AiEditor/index.vue';
import ModelList from '/@/components/ModelList/index.vue';
import { AiModelType } from '/@/utils/aiModel';
import { downloadDocxFromHtml } from '/@/api/knowledge/html2Docx';
import other from '/@/utils/other';
import { Local } from '/@/utils/storage';

const visible = ref(false);
const documentContent = ref('');
const isWriting = ref(false);
const startLoading = ref(false);
const receivedChars = ref(0);
const editorRef = ref<InstanceType<typeof AiDocumentEditor>>();
const formRef = useTemplateRef<FormInstance>('formRef');

interface WritingTemplate {
	id: string;
	name: string;
}

const form = reactive({
	title: '',
	abstractContent: '',
	docTemplateId: '',
});

const rules: FormRules = {
	title: [
		{
			required: true,
			get message() {
				return i18n.global.t('aiWritterUi.enterATitle');
			},
			trigger: 'blur',
		},
	],
};

const isGenerating = computed(() => startLoading.value || isWriting.value);

function onCancel() {
	if (isWriting.value) {
		ElMessage.warning(i18n.global.t('aiWritterUi.generationIsInProgressStopItFirst'));
		return;
	}
	visible.value = false;
}

let abortFn: null | (() => void) = null;

function toError(error: unknown): Error {
	return error instanceof Error ? error : new Error(String(error));
}

async function onStart() {
	const valid = await formRef.value?.validate().catch(() => false);
	if (!valid || !editorRef.value) return;

	startLoading.value = true;

	try {
		await editorRef.value.waitForReady?.();
		if (!editorRef.value.generateDoc) {
			ElMessage.error(i18n.global.t('aiWritterUi.theDocumentPreviewComponentIsNotReady'));
			return;
		}

		editorRef.value.setHtml('');
		receivedChars.value = 0;
		isWriting.value = true;

		const task = editorRef.value.generateDoc({
			title: form.title,
			abstractContent: form.abstractContent,
			modelName: Local.get(`selectedAiModel:${AiModelType.Chat}`)?.name,
			docTemplateId: form.docTemplateId || undefined,
			htmlStream: true,
			onProgress: (_chunk: string, buffer: string) => {
				receivedChars.value = buffer.length;
			},
		});

		abortFn = task.abort;

		task.done
			.then(() => {
				ElMessage.success(i18n.global.t('aiWritterUi.generationComplete'));
				isWriting.value = false;
				abortFn = null;
			})
			.catch((error: unknown) => {
				const err = toError(error);
				if (err.name === 'AbortError') ElMessage.info(i18n.global.t('aiWritterUi.generationStopped'));
				else ElMessage.error(i18n.global.t('aiWritterUi.generationFailedP0', { p0: err.message }));
				isWriting.value = false;
				abortFn = null;
			});
	} catch (error: unknown) {
		ElMessage.error(toError(error).message || i18n.global.t('aiWritterUi.cannotStartGeneration'));
		isWriting.value = false;
	} finally {
		startLoading.value = false;
	}
}

function onStop() {
	if (!abortFn) {
		ElMessage.warning(i18n.global.t('aiWritterUi.theCurrentTaskCannotBeStoppedOrHasNot'));
		return;
	}

	abortFn();
	abortFn = null;
	ElMessage.info(i18n.global.t('aiWritterUi.stopRequested'));
	isWriting.value = false;
}

function handleReset() {
	form.abstractContent = '';
	documentContent.value = '';
	receivedChars.value = 0;
	formRef.value?.clearValidate();
}

async function onExport() {
	const html = editorRef.value?.getHtml?.() || '';
	await downloadDocxFromHtml(html, '', other.adaptationUrl('/knowledge/ai-writer/convert/html-to-docx'));
}

const drawerBodyClass = 'ai-writer-drawer-open';

watch(visible, (value) => {
	document.body.classList.toggle(drawerBodyClass, value);
});

onBeforeUnmount(() => {
	document.body.classList.remove(drawerBodyClass);
});

function openWritingDrawer(template: WritingTemplate) {
	visible.value = true;
	form.title = template.name;
	form.docTemplateId = template.id;
}

defineExpose({ openWritingDrawer });
</script>

<template>
	<el-drawer :model-value="visible" direction="rtl" size="100%" :with-header="false" :before-close="onCancel" class="writing-drawer">
		<div class="writer-shell">
			<header class="writer-topbar">
				<div class="min-w-0">
					<div class="text-lg font-semibold text-base-content">{{ $t('aiWritterUi.aiWriting') }}</div>
					<div class="mt-0.5 truncate text-xs text-base-content/45">{{ $t('aiWritterUi.generateFromTheSelectedDocumentTemplate') }}</div>
				</div>
				<el-button circle text :aria-label="$t('aiWritterUi.closeWritingWorkspace')" @click="onCancel">
					<el-icon class="text-lg"><Close /></el-icon>
				</el-button>
			</header>

			<main class="writer-workspace">
				<section class="document-preview-panel" :aria-label="$t('aiWritterUi.readOnlyDocumentPreview')">
					<div class="preview-floating-actions">
						<span class="readonly-badge"
							><el-icon><Lock /></el-icon>{{ $t('aiWritterUi.readOnlyPreview') }}</span
						>
						<el-button v-if="documentContent && !isGenerating" plain type="primary" @click="onExport">
							<el-icon><Download /></el-icon>{{ $t('aiWritterUi.downloadDocument') }}</el-button
						>
					</div>

					<div v-if="isWriting" class="generation-progress">
						<div class="flex min-w-0 flex-1 items-center gap-2">
							<el-icon class="is-loading shrink-0 text-primary"><Loading /></el-icon>
							<span class="truncate">{{ $t('aiWritterUi.receivedCharacters', { count: receivedChars }) }}</span>
						</div>
						<el-button link type="danger" @click="onStop">{{ $t('aiWritterUi.stop') }}</el-button>
					</div>

					<AiDocumentEditor
						ref="editorRef"
						v-model:html="documentContent"
						class="document-editor h-full overflow-hidden"
						fluid-page
						readonly
						:enable-ai="false"
					/>
				</section>

				<aside class="writing-config-panel">
					<header class="config-header">
						<h2 class="text-base font-semibold text-base-content">{{ $t('aiWritterUi.writingConfiguration') }}</h2>
						<p class="mt-1 text-xs text-base-content/45">{{ $t('aiWritterUi.enterATopicAndReferencesToGenerateADocument') }}</p>
					</header>

					<el-form ref="formRef" class="config-form" :model="form" :rules="rules" label-position="top" @submit.prevent>
						<div class="config-scroll-area">
							<div class="config-primary-fields">
								<div class="config-field">
									<label class="config-label">{{ $t('aiWritterUi.aiModel') }}</label>
									<ModelList class="w-full" :model-type="[AiModelType.Chat]" />
								</div>

								<el-form-item :label="$t('aiWritterUi.topicTitle')" prop="title" class="config-field">
									<el-input v-model="form.title" :placeholder="$t('aiWritterUi.forExampleImplementationPlanForRenovatingOldResidentialAreas')" />
								</el-form-item>
							</div>

							<el-form-item prop="abstractContent" class="reference-field">
								<AiEditor v-model="form.abstractContent" :min-height="390" output="text" class="w-full" :disabled="isGenerating" />
							</el-form-item>
						</div>

						<footer class="config-actions">
							<el-button class="min-w-28" :disabled="isGenerating" @click="handleReset">
								<el-icon><RefreshRight /></el-icon>{{ $t('aiWritterUi.reset') }}</el-button
							>
							<div class="min-w-0 flex-1">
								<el-button class="w-full" type="primary" :loading="isGenerating" :disabled="isGenerating" @click="onStart">
									<el-icon v-if="!isGenerating"><MagicStick /></el-icon>
									{{ isGenerating ? $t('aiWritterUi.generating') : $t('aiWritterUi.generateArticle') }}
								</el-button>
								<p class="mt-2 text-center text-xs text-base-content/35">{{ $t('aiWritterUi.generationTakesAbout1020Seconds') }}</p>
							</div>
						</footer>
					</el-form>
				</aside>
			</main>
		</div>
	</el-drawer>
</template>

<style>
body.ai-writer-drawer-open [data-reka-popper-content-wrapper] {
	z-index: calc(var(--el-index-popper) + 1000) !important;
}

.writing-drawer .el-drawer__body {
	overflow: hidden;
	padding: 0;
}
</style>

<style scoped>
.writer-shell {
	display: flex;
	height: 100%;
	min-height: 0;
	flex-direction: column;
	background: var(--el-bg-color-page);
}

.writer-topbar {
	display: flex;
	min-height: 60px;
	align-items: center;
	justify-content: space-between;
	border-bottom: 1px solid var(--el-border-color-lighter);
	background: var(--el-bg-color);
	padding: 0 24px;
}

.writer-workspace {
	display: grid;
	min-height: 0;
	flex: 1;
	grid-template-columns: minmax(0, 3fr) minmax(380px, 2fr);
	gap: 16px;
	overflow: hidden;
	padding: 16px;
}

.document-preview-panel,
.writing-config-panel {
	min-height: 0;
	overflow: hidden;
	border: 1px solid var(--el-border-color-lighter);
	border-radius: 12px;
	background: var(--el-bg-color);
	box-shadow: 0 1px 2px rgb(15 23 42 / 4%);
}

.document-preview-panel {
	position: relative;
}

.document-preview-panel :deep(.tox-editor-header) {
	display: none !important;
}

.document-preview-panel :deep(.tox-sidebar-wrap) {
	width: 100%;
	margin: 0;
	padding-top: 0;
}

.document-preview-panel :deep(.tox-edit-area) {
	max-width: none;
	margin: 0;
}

.preview-floating-actions {
	pointer-events: none;
	position: absolute;
	top: 16px;
	right: 16px;
	left: 16px;
	z-index: 4;
	display: flex;
	align-items: center;
	justify-content: space-between;
}

.preview-floating-actions > * {
	pointer-events: auto;
}

.readonly-badge {
	display: inline-flex;
	height: 30px;
	align-items: center;
	gap: 6px;
	border: 1px solid var(--el-border-color-lighter);
	border-radius: 8px;
	background: var(--el-color-primary-light-9);
	padding: 0 10px;
	color: var(--el-color-primary);
	font-size: 12px;
	backdrop-filter: blur(8px);
}

.generation-progress {
	position: absolute;
	top: 58px;
	right: 16px;
	left: 16px;
	z-index: 4;
	display: flex;
	align-items: center;
	gap: 12px;
	border: 1px solid var(--el-border-color-lighter);
	border-radius: 8px;
	background: var(--el-bg-color-overlay);
	padding: 8px 12px;
	font-size: 12px;
	color: var(--el-text-color-regular);
	box-shadow: 0 6px 20px rgb(15 23 42 / 8%);
	backdrop-filter: blur(8px);
}

.writing-config-panel {
	display: flex;
	flex-direction: column;
}

.config-header {
	flex: none;
	border-bottom: 1px solid var(--el-border-color-lighter);
	padding: 18px 22px 16px;
}

.config-form {
	display: flex;
	min-height: 0;
	flex: 1;
	flex-direction: column;
}

.config-scroll-area {
	min-height: 0;
	flex: 1;
	overflow-y: auto;
	padding-top: 20px;
}

.config-primary-fields {
	padding: 0 22px 16px;
}

.config-field {
	margin-bottom: 20px;
}

.config-label {
	display: block;
	margin-bottom: 8px;
	font-size: 14px;
	font-weight: 500;
	color: var(--el-text-color-regular);
}

.reference-field {
	margin-bottom: 0;
}

.config-actions {
	display: flex;
	flex: none;
	align-items: flex-start;
	gap: 12px;
	border-top: 1px solid var(--el-border-color-lighter);
	background: var(--el-bg-color);
	padding: 16px 22px 12px;
}

.config-actions :deep(.el-button) {
	height: 42px;
}

.reference-field :deep(.el-form-item__content) {
	display: block;
	width: 100%;
}

@media (max-width: 1080px) {
	.writer-workspace {
		grid-template-columns: minmax(0, 1fr);
		grid-template-rows: minmax(440px, 56vh) minmax(540px, auto);
		overflow-y: auto;
	}

	.writing-config-panel {
		min-height: 540px;
	}
}

@media (max-width: 640px) {
	.writer-topbar {
		min-height: 54px;
		padding: 0 14px;
	}

	.writer-workspace {
		gap: 10px;
		grid-template-rows: minmax(380px, 52vh) minmax(520px, auto);
		padding: 10px;
	}

	.preview-floating-actions {
		top: 10px;
		right: 10px;
		left: 10px;
	}

	.config-primary-fields,
	.config-header {
		padding-right: 16px;
		padding-left: 16px;
	}

	.config-actions {
		padding-right: 16px;
		padding-left: 16px;
	}
}
</style>
