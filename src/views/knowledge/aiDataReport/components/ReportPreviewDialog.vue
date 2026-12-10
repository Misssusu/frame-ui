<template>
	<el-dialog
		v-model="visible"
		:width="dialogWidth"
		top="16px"
		append-to-body
		destroy-on-close
		:before-close="handleBeforeClose"
		:close-on-click-modal="false"
		class="report-preview-dialog"
		modal-class="report-preview-overlay"
		body-class="report-preview-dialog__body"
		@closed="handleClosed"
	>
		<template #header="{ titleId, titleClass }">
			<div class="flex items-center justify-between gap-4 pr-9">
				<span :id="titleId" :class="titleClass">{{ title || t('knowledgeAiDataReport.dataReportPreview') }}</span>
				<div class="flex shrink-0 items-center gap-2">
					<el-button v-if="mode === 'preview'" v-auth="'knowledge_aiData_edit'" type="primary" :disabled="loading || !html" @click="enterEdit">
						{{ t('knowledgeAiDataReport.edit') }}
					</el-button>
					<template v-else>
						<el-button :disabled="saving" @click="cancelEdit"> {{ t('knowledgeAiDataReport.cancelEditing') }} </el-button>
						<el-button v-auth="'knowledge_aiData_edit'" type="primary" :loading="saving" @click="save">
							{{ t('knowledgeAiDataReport.save') }}
						</el-button>
					</template>
				</div>
			</div>
		</template>

		<div
			v-loading="loading || preparing"
			class="h-full min-h-0 overflow-hidden rounded-xl bg-[var(--el-bg-color-page)]"
			:class="{ 'border border-[var(--el-border-color-lighter)]': mode === 'edit' }"
		>
			<iframe
				v-if="mode === 'preview' && html"
				:srcdoc="html"
				class="block h-full w-full rounded-xl border-0 bg-[var(--el-bg-color)]"
				sandbox="allow-scripts"
				:title="t('knowledgeAiDataReport.dataReportPreview')"
			></iframe>
			<AiDocumentEditor
				v-else-if="mode === 'edit'"
				ref="editorRef"
				v-model:html="editorHtml"
				class="report-editor h-full w-full overflow-hidden"
				body-class=""
				:content-style="editorContentStyle"
				:enable-ai="false"
				fluid-page
				preserve-all-html
				@init="handleEditorInit"
			/>
		</div>
	</el-dialog>
</template>

<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { computed, nextTick, shallowRef, useTemplateRef } from 'vue';
import AiDocumentEditor from '/@/components/AiDocumentEditor/index.vue';
import { fetchReportBody, fetchReportPreview, saveReportBody, type AiDataReport } from '/@/api/knowledge/aiDataReport';
import { useMessage, useMessageBox } from '/@/hooks/message';

type DialogMode = 'preview' | 'edit';
type EditorExpose = {
	getHtml: () => string;
};

const emit = defineEmits<{
	saved: [];
}>();

const visible = shallowRef(false);
const loading = shallowRef(false);
const preparing = shallowRef(false);
const saving = shallowRef(false);
const html = shallowRef('');
const title = shallowRef('');
const mode = shallowRef<DialogMode>('preview');
const currentReport = shallowRef<AiDataReport | null>(null);
const editorRef = useTemplateRef<EditorExpose>('editorRef');
const editorHtml = shallowRef('');
const savedEditorHtml = shallowRef('');
const editorContentStyle = shallowRef('');

const isDirty = computed(() => mode.value === 'edit' && editorHtml.value !== savedEditorHtml.value);
const dialogWidth = computed(() => (mode.value === 'preview' ? 'min(calc(210mm + 168px), calc(100vw - 32px))' : '94vw'));

const open = async (report: AiDataReport) => {
	visible.value = true;
	loading.value = true;
	html.value = '';
	title.value = report.title;
	currentReport.value = report;
	mode.value = 'preview';
	try {
		html.value = await fetchReportPreview(report.reportId);
	} catch (error: any) {
		useMessage().error(error.msg || t('knowledgeAiDataReport.cannotPreviewTheReport'));
	} finally {
		loading.value = false;
	}
};

const enterEdit = async () => {
	if (!html.value) return;
	preparing.value = true;
	try {
		const report = currentReport.value;
		if (!report) return;
		const bodyHtml = await fetchReportBody(report.reportId);
		const documentNode = new DOMParser().parseFromString(html.value, 'text/html');
		const styles = Array.from(documentNode.head.querySelectorAll('style'))
			.map((style) => style.textContent || '')
			.join('\n');

		editorContentStyle.value = `${styles}
.report-chart-placeholder{
	display:grid;
	min-height:180px;
	place-items:center;
	margin:18px 0;
	border:1px dashed var(--line,#cbd5e1);
	border-radius:12px;
	background:var(--panel-2,#f8fafc);
	color:var(--muted,#64748b);
	cursor:grab;
}
.report-chart-placeholder::before{content:"${t('knowledgeAiDataReport.dataChart')} · " attr(data-chart-title);font-weight:600}`;
		editorHtml.value = bodyHtml;
		savedEditorHtml.value = editorHtml.value;
		mode.value = 'edit';
	} catch (error: any) {
		useMessage().error(error.msg || error.message || t('knowledgeAiDataReport.cannotInitializeTheReportEditor'));
	} finally {
		preparing.value = false;
	}
};

const handleEditorInit = async () => {
	await nextTick();
	const normalizedHtml = editorRef.value?.getHtml() || editorHtml.value;
	editorHtml.value = normalizedHtml;
	savedEditorHtml.value = normalizedHtml;
};

const confirmDiscard = async (): Promise<boolean> => {
	if (!isDirty.value) return true;
	try {
		await useMessageBox().confirm(t('knowledgeAiDataReport.discardUnsavedChanges'));
		return true;
	} catch {
		return false;
	}
};

const cancelEdit = async () => {
	if (!(await confirmDiscard())) return;
	mode.value = 'preview';
	editorHtml.value = '';
	savedEditorHtml.value = '';
};

const save = async () => {
	if (!currentReport.value) return;
	const reportId = currentReport.value.reportId;
	const bodyHtml = editorRef.value?.getHtml() || editorHtml.value;
	saving.value = true;
	try {
		await saveReportBody(reportId, bodyHtml);
		editorHtml.value = bodyHtml;
		savedEditorHtml.value = bodyHtml;
		emit('saved');
		try {
			html.value = await fetchReportPreview(reportId);
			mode.value = 'preview';
			useMessage().success(t('knowledgeAiDataReport.reportSaved'));
		} catch (error: any) {
			useMessage().warning(error.msg || t('knowledgeAiDataReport.reportSavedCannotRefreshThePreviewTryAgainLater'));
		}
	} catch (error: any) {
		useMessage().error(error.msg || t('knowledgeAiDataReport.cannotSaveTheReport'));
	} finally {
		saving.value = false;
	}
};

const handleBeforeClose = async (done: () => void) => {
	if (await confirmDiscard()) done();
};

const handleClosed = () => {
	html.value = '';
	editorHtml.value = '';
	savedEditorHtml.value = '';
	editorContentStyle.value = '';
	currentReport.value = null;
	mode.value = 'preview';
	loading.value = false;
	preparing.value = false;
	saving.value = false;
};

defineExpose({ open });
</script>

<style lang="scss">
/* 弹框壳不参与滚动，预览和编辑都只保留内容区内部滚动。 */
.report-preview-overlay .el-overlay-dialog {
	overflow: hidden;
}

.report-preview-dialog.el-dialog {
	display: flex;
	flex-direction: column;
	height: calc(100vh - 32px);
	margin-bottom: 0;
	overflow: hidden;
}

.report-preview-dialog .el-dialog__header {
	flex-shrink: 0;
	padding: 12px 16px;
	margin-right: 0;
	border-bottom: 1px solid var(--el-border-color-lighter);
}

.report-preview-overlay .el-overlay-dialog .report-preview-dialog.el-dialog .report-preview-dialog__body {
	flex: 1;
	min-height: 0;
	max-height: none !important;
	padding: 12px !important;
	overflow: hidden !important;
}

.report-preview-dialog .report-editor .tox-editor-header {
	width: 100% !important;
	margin-left: 0;
}

.report-preview-dialog .report-editor .tox-edit-area,
.report-preview-dialog .report-editor .tox-sidebar-wrap {
	width: 100%;
	max-width: none;
	margin: 0;
	padding-top: 0;
}
</style>
