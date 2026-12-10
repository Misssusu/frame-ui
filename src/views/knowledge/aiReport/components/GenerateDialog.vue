<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { Close } from '@element-plus/icons-vue';
import { computed, nextTick, ref, shallowRef, useTemplateRef } from 'vue';
import { generateReport, getObj } from '/@/api/knowledge/aiReportConf';
import { downloadDocxFromHtml } from '/@/api/knowledge/html2Docx';
import { useDict } from '/@/hooks/dict';
import { useMessage } from '/@/hooks/message';
import other from '/@/utils/other';
import ReportConfigPanel from './ReportConfigPanel.vue';
import ReportPreviewPanel from './ReportPreviewPanel.vue';
import type { ReportDictOption, ReportDocumentData, ReportGenerateForm } from '../types';

const { yes_no_type } = useDict('yes_no_type');

const visible = shallowRef(false);
const loading = shallowRef(false);
const formLoading = shallowRef(false);
const previewLoading = shallowRef(false);
const promptPlaceholder = shallowRef('');
const promptLoaded = shallowRef(false);
const documentData = shallowRef<ReportDocumentData | null>(null);
const reportTitle = shallowRef('');

const form = ref<ReportGenerateForm>({
	reportId: '',
	model: '',
	prompt: '',
	polish: '1',
});

const configPanelRef = useTemplateRef<InstanceType<typeof ReportConfigPanel>>('configPanelRef');
const previewPanelRef = useTemplateRef<InstanceType<typeof ReportPreviewPanel>>('previewPanelRef');

const isGenerating = computed(() => loading.value || previewLoading.value);
const yesNoOptions = computed<ReportDictOption[]>(() => yes_no_type.value as ReportDictOption[]);

const closeDialog = () => {
	if (!isGenerating.value) visible.value = false;
};

const openDialog = async (id: string) => {
	visible.value = true;
	form.value = {
		reportId: id,
		model: '',
		prompt: '',
		polish: '1',
	};
	formLoading.value = true;
	promptLoaded.value = false;
	documentData.value = null;

	await nextTick();
	configPanelRef.value?.resetFields();

	try {
		const { data } = await getObj(id);
		if (data) {
			promptPlaceholder.value = data.reportPrompt || '';
			reportTitle.value = data.reportTitle || '';
		}
	} catch {
		useMessage().error(t('knowledgeAiReport.cannotLoadReportDetails'));
	} finally {
		promptLoaded.value = true;
		formLoading.value = false;
	}
};

const handleDocRendered = () => {
	useMessage().success(t('knowledgeAiReport.documentLoaded'));
};

const handleContentChange = (content: string) => {
	if (!documentData.value) return;
	documentData.value = { ...documentData.value, html: content };
};

const onSubmit = async () => {
	try {
		if (!configPanelRef.value) return;
		const valid = await configPanelRef.value.validate();
		if (!valid) return;

		loading.value = true;
		previewLoading.value = true;
		const response = await generateReport(form.value);

		if (!response?.data) throw new Error(t('knowledgeAiReport.invalidResponseFormat'));

		documentData.value = {
			html: response.data,
			type: 'html',
			timestamp: Date.now(),
		};
		useMessage().success(t('knowledgeAiReport.reportGenerated'));
	} catch (error: any) {
		useMessage().error(error?.msg || error?.message || t('knowledgeAiReport.generationFailed'));
		documentData.value = null;
	} finally {
		loading.value = false;
		previewLoading.value = false;
	}
};

const downloadDocument = async () => {
	const htmlContent = previewPanelRef.value?.getHtml() || documentData.value?.html || '';
	if (!htmlContent) {
		useMessage().error(t('knowledgeAiReport.documentDataDoesNotExistGenerateTheReportAgain'));
		return;
	}

	try {
		await downloadDocxFromHtml(htmlContent, '', other.adaptationUrl('/knowledge/ai-writer/convert/html-to-docx'));
	} catch {
		useMessage().error(t('knowledgeAiReport.cannotExportTheDocument'));
	}
};

defineExpose({ openDialog });
</script>

<template>
	<el-drawer
		v-model="visible"
		class="report-generator-drawer"
		direction="rtl"
		size="100%"
		:close-on-click-modal="false"
		:destroy-on-close="false"
		:show-close="false"
		:with-header="false"
	>
		<div class="flex h-dvh min-h-0 flex-col bg-base-200/30">
			<header class="flex h-16 flex-none items-center border-b border-base-300/70 bg-base-100 px-5 sm:px-7">
				<h1 class="max-w-md truncate text-xl font-semibold text-base-content">{{ reportTitle || t('knowledgeAiReport.generateReport') }}</h1>
				<span class="ml-5 text-sm text-base-content/50"> {{ t('knowledgeAiReport.aiReportGeneration') }} </span>
				<button
					type="button"
					:aria-label="t('knowledgeAiReport.closeReportGeneration')"
					class="btn btn-ghost btn-sm btn-square ml-auto text-lg text-base-content/65"
					:disabled="isGenerating"
					@click="closeDialog"
				>
					<el-icon><Close /></el-icon>
				</button>
			</header>

			<main class="grid min-h-0 flex-1 grid-cols-1 gap-4 overflow-y-auto p-4 lg:grid-cols-2 lg:overflow-hidden xl:gap-6 xl:px-6 xl:pb-10 xl:pt-6">
				<ReportPreviewPanel
					ref="previewPanelRef"
					:document-data="documentData"
					:is-generating="isGenerating"
					:model-name="form.model"
					:preview-loading="previewLoading"
					@content-change="handleContentChange"
					@download="downloadDocument"
					@rendered="handleDocRendered"
				/>

				<ReportConfigPanel
					ref="configPanelRef"
					v-model="form"
					:form-loading="formLoading"
					:is-generating="isGenerating"
					:prompt-loaded="promptLoaded"
					:prompt-placeholder="promptPlaceholder || t('knowledgeAiReport.enterTheReportTopicStructureFocusAndOutputRequirements')"
					:yes-no-options="yesNoOptions"
					@cancel="closeDialog"
					@submit="onSubmit"
				/>
			</main>
		</div>
	</el-drawer>
</template>

<style scoped>
:global(.report-generator-drawer .el-drawer__body) {
	overflow: hidden;
	padding: 0;
}
</style>
