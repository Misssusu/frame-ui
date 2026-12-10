<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { Clock, Download, Loading } from '@element-plus/icons-vue';
import AiDocumentEditor from '/@/components/AiDocumentEditor/index.vue';
import reportEmptyState from '../assets/report-empty-state.png';
import type { ReportDocumentData } from '../types';

interface Props {
	documentData: ReportDocumentData | null;
	isGenerating: boolean;
	modelName: string;
	previewLoading: boolean;
}

defineProps<Props>();

const emit = defineEmits<{
	contentChange: [content: string];
	download: [];
	rendered: [];
}>();

const documentEditorRef = useTemplateRef<InstanceType<typeof AiDocumentEditor>>('documentEditorRef');

const getHtml = () => documentEditorRef.value?.getHtml() ?? '';

defineExpose({ getHtml });
</script>

<template>
	<section class="report-panel flex min-h-[560px] min-w-0 flex-col overflow-hidden rounded-xl border border-base-300/70 bg-base-100 lg:min-h-0">
		<header class="flex h-14 flex-none items-center justify-between border-b border-base-300/70 px-5 sm:px-6">
			<div class="flex min-w-0 items-center gap-3">
				<h2 class="truncate text-base font-semibold text-base-content">{{ t('knowledgeAiReport.documentPreview') }}</h2>
				<span class="inline-flex h-7 items-center gap-1.5 rounded-md border border-base-300/70 bg-base-200/60 px-2.5 text-xs text-base-content/55">
					<el-icon :class="{ 'is-loading': previewLoading }"><Loading v-if="previewLoading" /><Clock v-else /></el-icon>
					{{
						previewLoading
							? t('knowledgeAiReport.generating2')
							: documentData
							? t('knowledgeAiReport.generated')
							: t('knowledgeAiReport.waitingToGenerate')
					}}
				</span>
			</div>

			<button
				type="button"
				class="btn btn-outline h-10 min-h-10 gap-2 border-base-300/80 px-4 font-normal disabled:bg-base-200/50 disabled:text-base-content/25"
				:disabled="!documentData || isGenerating"
				@click="emit('download')"
			>
				<el-icon><Download /></el-icon> {{ t('knowledgeAiReport.downloadDocument') }}
			</button>
		</header>

		<div class="min-h-0 flex-1 p-4">
			<div v-if="previewLoading" class="flex h-full items-center justify-center rounded-lg border border-dashed border-base-300/70 bg-base-200/25">
				<div class="flex flex-col items-center gap-3 text-base-content/55">
					<el-icon class="is-loading text-3xl text-primary"><Loading /></el-icon>
					<p class="text-sm">{{ t('knowledgeAiReport.generatingTheReportPleaseWait') }}</p>
				</div>
			</div>

			<div v-else-if="documentData" class="h-full overflow-hidden rounded-lg border border-base-300/70 bg-base-200/30">
				<AiDocumentEditor
					ref="documentEditorRef"
					class="h-full overflow-hidden"
					:html="documentData.html"
					:enable-ai="true"
					:model-name="modelName"
					@init="emit('rendered')"
					@update:html="emit('contentChange', $event)"
				/>
			</div>

			<div v-else class="flex h-full items-center justify-center rounded-lg border border-dashed border-base-300/70 bg-base-200/20 px-6 text-center">
				<div class="flex -translate-y-10 flex-col items-center">
					<img :src="reportEmptyState" alt="" class="mb-6 h-32 w-32 object-contain" />
					<h3 class="text-xl font-semibold text-base-content">{{ t('knowledgeAiReport.theReportPreviewAppearsHereAfterGeneration') }}</h3>
					<p class="mt-2 text-sm text-base-content/50">{{ t('knowledgeAiReport.completeTheSettingsOnTheRightAndSelectGenerateReport') }}</p>

					<ol
						class="mt-8 flex flex-wrap items-center justify-center gap-x-3 gap-y-2 text-xs text-base-content/55"
						:aria-label="t('knowledgeAiReport.reportGenerationSteps')"
					>
						<li class="flex items-center gap-2"><span class="report-step">1</span> {{ t('knowledgeAiReport.selectAModel2') }}</li>
						<li class="text-base-content/25" aria-hidden="true">·</li>
						<li class="flex items-center gap-2"><span class="report-step">2</span> {{ t('knowledgeAiReport.enterRequirements') }}</li>
						<li class="text-base-content/25" aria-hidden="true">·</li>
						<li class="flex items-center gap-2"><span class="report-step">3</span> {{ t('knowledgeAiReport.generateAndEdit') }}</li>
					</ol>
				</div>
			</div>
		</div>
	</section>
</template>

<style scoped>
.report-panel {
	box-shadow: 0 1px 2px rgb(15 23 42 / 4%);
}

.report-step {
	display: inline-flex;
	height: 1.5rem;
	width: 1.5rem;
	align-items: center;
	justify-content: center;
	border: 1px solid var(--el-border-color-light);
	border-radius: 9999px;
	background: var(--el-bg-color);
	font-weight: 600;
}
</style>
