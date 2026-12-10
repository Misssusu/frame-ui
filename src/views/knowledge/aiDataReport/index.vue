<template>
	<div class="layout-padding">
		<div class="layout-padding-auto layout-padding-view">
			<el-row v-show="showSearch">
				<el-form :model="state.queryForm" ref="queryRef" :inline="true" @keyup.enter="getDataList">
					<el-form-item :label="t('knowledgeAiDataReport.reportTitle')" prop="title">
						<el-input :placeholder="t('knowledgeAiDataReport.enterTheReportTitle')" v-model="state.queryForm.title" clearable />
					</el-form-item>
					<el-form-item :label="t('knowledgeAiDataReport.dataset')" prop="dataId">
						<el-select v-model="state.queryForm.dataId" clearable filterable :placeholder="t('knowledgeAiDataReport.allDatasets')" class="w-[220px]">
							<el-option v-for="item in datasets" :key="item.dataId" :label="item.datasetName" :value="String(item.dataId)" />
						</el-select>
					</el-form-item>
					<el-form-item>
						<el-button icon="search" type="primary" @click="getDataList"> {{ t('knowledgeAiDataReport.search') }} </el-button>
						<el-button icon="Refresh" @click="resetQuery"> {{ t('knowledgeAiDataReport.reset') }} </el-button>
					</el-form-item>
				</el-form>
			</el-row>
			<el-row>
				<div class="mb8 w-full">
					<el-button icon="ChatDotRound" type="primary" class="ml10" @click="goToAiData">
						{{ t('knowledgeAiDataReport.openAiDataAnalysis') }}
					</el-button>
					<el-button plain :disabled="multiple" icon="Delete" type="primary" v-auth="'knowledge_aiData_del'" @click="handleDelete(selectObjs)">
						{{ t('knowledgeAiDataReport.delete') }}
					</el-button>
					<right-toolbar v-model:showSearch="showSearch" class="float-right ml10 mr20" @queryTable="getDataList"></right-toolbar>
				</div>
			</el-row>

			<el-scrollbar class="h-[calc(100vh-280px)] mb-4">
				<!-- 最小宽度加大到 24rem，避免信息挤成一团 -->
				<div class="grid gap-6 [grid-template-columns:repeat(auto-fill,minmax(min(100%,24rem),1fr))]">
					<div
						v-for="item in state.dataList"
						:key="item.reportId"
						class="group flex h-full min-h-[16rem] overflow-hidden bg-white rounded-lg shadow-sm border border-gray-100 transition-all duration-300 dark:bg-gray-800 dark:border-gray-700 hover:shadow-lg hover:border-primary-100 hover:translate-y-[-2px]"
					>
						<div class="flex min-w-0 flex-1 flex-col p-5">
							<!-- 头图区：与 aiData 一致，右侧放数据集徽标 -->
							<div class="flex items-start">
								<div
									class="flex shrink-0 items-center justify-center text-lg font-medium text-white transition-transform bg-indigo-600 rounded-lg size-12 group-hover:scale-110"
								>
									{{ item.title ? item.title.substring(0, 1).toUpperCase() : t('knowledgeAiDataReport.report') }}
								</div>
								<div class="min-w-0 flex-1 ml-3 overflow-hidden">
									<div class="flex min-w-0 items-center gap-2">
										<div class="min-w-0 flex-1 text-base font-medium text-gray-900 truncate dark:text-white" :title="item.title">
											{{ item.title || t('knowledgeAiDataReport.untitledReport') }}
										</div>
										<el-tag :type="statusMeta(item).type" effect="light" round size="small" class="!m-0 shrink-0">
											{{ statusMeta(item).label }}
										</el-tag>
									</div>
									<div class="mt-1.5 flex min-w-0 items-center gap-2 text-xs text-gray-500 dark:text-gray-400">
										<span class="whitespace-nowrap">{{ t('knowledgeAiDataReport.sourceItemCount', { count: (item.recordIds || []).length }) }} </span>
										<span class="text-gray-300 dark:text-gray-600">·</span>
										<span class="inline-flex min-w-0 items-center gap-1">
											<el-icon class="shrink-0"><Clock /></el-icon>
											<span class="truncate">{{ parseDate(item.generatedTime || item.createTime) }}</span>
										</span>
									</div>
								</div>
								<div
									class="ml-3 flex max-w-[38%] shrink-0 items-center rounded-md bg-gray-50 px-2 py-1 text-xs font-medium text-gray-600 ring-1 ring-gray-200 dark:bg-gray-900 dark:text-gray-300 dark:ring-gray-700"
									:title="item.datasetName || t('knowledgeAiDataReport.noDataset')"
								>
									<el-icon class="mr-1 shrink-0 text-primary"><Collection /></el-icon>
									<span class="truncate">{{ item.datasetName || t('knowledgeAiDataReport.noDataset') }}</span>
								</div>
							</div>

							<!-- 描述 -->
							<div
								v-if="item.requirementText"
								class="mt-4 flex-1 text-sm leading-6 text-gray-600 dark:text-gray-300 line-clamp-3"
								:title="item.requirementText"
							>
								{{ item.requirementText }}
							</div>

							<div
								v-if="item.generationStatus === 'FAILED'"
								class="mt-3 flex items-center gap-2 rounded-md bg-red-50 px-3 py-2 text-xs text-red-500 dark:bg-red-950/30"
							>
								<el-icon class="shrink-0"><Warning /></el-icon>
								<span class="truncate">{{ item.errorMessage || t('knowledgeAiDataReport.generationFailedAdjustTheSourceItemsAndTryAgain') }}</span>
							</div>

							<!-- 底部操作：操作按钮 + 主题 + 多选同一行 -->
							<div class="mt-auto pt-4" @click.stop>
								<div class="flex items-center justify-between gap-2 border-t border-gray-100 pt-3 dark:border-gray-700">
									<div class="flex shrink-0 items-center">
										<el-tooltip :content="t('knowledgeAiDataReport.preview')">
											<el-button
												class="!p-2 text-gray-600 rounded-full transition-colors dark:text-gray-300 hover:text-primary hover:bg-gray-100 dark:hover:bg-gray-700"
												text
												type="primary"
												:aria-label="t('knowledgeAiDataReport.previewReport')"
												:disabled="!item.hasContent"
												@click="previewRef?.open(item)"
											>
												<el-icon><View /></el-icon>
											</el-button>
										</el-tooltip>

										<div class="w-px h-4 mx-2 bg-gray-200 dark:bg-gray-700"></div>

										<el-tooltip :content="t('knowledgeAiDataReport.exportHtml')">
											<el-button
												class="!p-2 text-gray-600 rounded-full transition-colors dark:text-gray-300 hover:text-primary hover:bg-gray-100 dark:hover:bg-gray-700"
												text
												type="primary"
												:aria-label="t('knowledgeAiDataReport.exportHtml')"
												:disabled="!item.hasContent"
												@click="download(item)"
											>
												<el-icon><Download /></el-icon>
											</el-button>
										</el-tooltip>

										<div class="w-px h-4 mx-2 bg-gray-200 dark:bg-gray-700"></div>

										<el-tooltip
											:content="item.shareEnabled === FLAG_YES ? t('knowledgeAiDataReport.copyShareLink') : t('knowledgeAiDataReport.share')"
										>
											<el-button
												v-auth="'knowledge_aiData_edit'"
												class="!p-2 text-gray-600 rounded-full transition-colors dark:text-gray-300 hover:text-primary hover:bg-gray-100 dark:hover:bg-gray-700"
												text
												type="primary"
												:aria-label="t('knowledgeAiDataReport.shareReport')"
												:disabled="!item.hasContent"
												@click="toggleShare(item)"
											>
												<el-icon><Share /></el-icon>
											</el-button>
										</el-tooltip>

										<div class="w-px h-4 mx-2 bg-gray-200 dark:bg-gray-700"></div>

										<el-dropdown trigger="click" @command="(command: string) => handleCommand(command, item)">
											<el-button
												class="!p-2 text-gray-600 rounded-full transition-colors dark:text-gray-300 hover:text-primary hover:bg-gray-100 dark:hover:bg-gray-700"
												text
											>
												<el-icon><MoreFilled /></el-icon>
											</el-button>
											<template #dropdown>
												<el-dropdown-menu>
													<el-dropdown-item v-if="item.shareEnabled === FLAG_YES" v-auth="'knowledge_aiData_edit'" command="close-share">
														{{ t('knowledgeAiDataReport.stopSharing') }}
													</el-dropdown-item>
													<el-dropdown-item command="delete" divided v-auth="'knowledge_aiData_del'">
														{{ t('knowledgeAiDataReport.delete') }}
													</el-dropdown-item>
												</el-dropdown-menu>
											</template>
										</el-dropdown>
									</div>

									<div class="flex shrink-0 items-center gap-2">
										<el-select
											v-auth="'knowledge_aiData_edit'"
											:model-value="item.themeCode"
											size="small"
											class="report-theme-select w-[100px]"
											:aria-label="t('knowledgeAiDataReport.reportTheme')"
											:title="t('knowledgeAiDataReport.changeReportTheme')"
											@change="(value: ReportTheme) => updateTheme(item, value)"
										>
											<el-option v-for="theme in themes" :key="theme.value" :label="theme.label" :value="theme.value">
												<div class="flex items-center gap-2">
													<span class="inline-block size-2.5 rounded-full" :class="theme.dotClass"></span>
													<span>{{ theme.label }}</span>
												</div>
											</el-option>
										</el-select>
										<el-checkbox
											class="shrink-0"
											:value="selectObjs.includes(item.reportId)"
											@change="(val: boolean) => handleCardSelect(val, item.reportId)"
										/>
									</div>
								</div>
							</div>
						</div>
					</div>
				</div>
			</el-scrollbar>

			<!-- 无数据显示 -->
			<el-empty v-if="!state.dataList || state.dataList.length === 0" :description="t('knowledgeAiDataReport.noDataReports')">
				<p class="mb-4 text-sm text-gray-500 dark:text-gray-400">
					{{ t('knowledgeAiDataReport.selectDataResultsInAiDataAnalysisToGenerateAReport') }}
				</p>
				<el-button type="primary" @click="goToAiData"> {{ t('knowledgeAiDataReport.openAiDataAnalysis') }} </el-button>
			</el-empty>

			<!-- 分页组件 -->
			<pagination @size-change="sizeChangeHandle" @current-change="currentChangeHandle" v-bind="state.pagination" />
		</div>

		<!-- 报告预览 -->
		<report-preview-dialog ref="previewRef" @saved="getDataList" />
	</div>
</template>

<script setup lang="ts" name="systemAiDataReport">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { saveAs } from 'file-saver';
import { useClipboard, useIntervalFn } from '@vueuse/core';
import { Clock, Collection, Download, MoreFilled, Share, View, Warning } from '@element-plus/icons-vue';
import { useRoute, useRouter } from 'vue-router';
import { BasicTableProps, useTable } from '/@/hooks/table';
import { fetchList as fetchDatasetList } from '/@/api/knowledge/aiData';
import {
	changeReportShare,
	changeReportTheme,
	deleteReport,
	exportReportHtml,
	fetchReportPage,
	type AiDataReport,
	type ReportTheme,
} from '/@/api/knowledge/aiDataReport';
import { useMessage, useMessageBox } from '/@/hooks/message';
import other from '/@/utils/other';

/** 与后端 YesNoEnum 对齐的开关值 */
const FLAG_YES = '1';
const FLAG_NO = '0';

const ReportPreviewDialog = defineAsyncComponent(() => import('./components/ReportPreviewDialog.vue'));

interface DatasetOption {
	dataId: string;
	datasetName: string;
}

const route = useRoute();
const router = useRouter();
const previewRef = ref();
const queryRef = ref();
const showSearch = ref(true);
const selectObjs = ref<string[]>([]);
const multiple = ref(true);
const datasets = ref<DatasetOption[]>([]);
const { copy, isSupported: clipboardSupported } = useClipboard({ legacy: true });

const themes = computed<Array<{ label: string; value: ReportTheme; dotClass: string }>>(() => [
	{ label: t('knowledgeAiDataReport.businessGray'), value: 'business-gray', dotClass: 'bg-slate-400' },
	{ label: t('knowledgeAiDataReport.technologyBlue'), value: 'tech-blue', dotClass: 'bg-blue-500' },
	{ label: t('knowledgeAiDataReport.freshGreen'), value: 'fresh-green', dotClass: 'bg-emerald-500' },
]);

const state: BasicTableProps = reactive<BasicTableProps>({
	queryForm: {
		title: '',
		dataId: String(route.query.dataId || ''),
	},
	pageList: fetchReportPage,
	dataList: [],
});

const { getDataList, currentChangeHandle, sizeChangeHandle } = useTable(state);

const hasGenerating = computed(() => (state.dataList || []).some((item: AiDataReport) => item.generationStatus === 'GENERATING'));

const statusMeta = (report: AiDataReport): { label: string; type: 'success' | 'warning' | 'danger' } => {
	if (report.generationStatus === 'SUCCESS') return { label: t('knowledgeAiDataReport.available'), type: 'success' };
	if (report.generationStatus === 'FAILED') return { label: t('knowledgeAiDataReport.generationFailed'), type: 'danger' };
	return { label: t('knowledgeAiDataReport.generating'), type: 'warning' };
};

const safeFilename = (title: string) => title.replace(/[\\/:*?"<>|]/g, '-');

const loadDatasets = async () => {
	try {
		const response: any = await fetchDatasetList({ current: 1, size: 200 });
		datasets.value = response.data?.records || [];
	} catch {
		datasets.value = [];
	}
};

const resetQuery = () => {
	queryRef.value?.resetFields();
	state.queryForm.dataId = '';
	selectObjs.value = [];
	multiple.value = true;
	getDataList();
};

const goToAiData = () => {
	router.push('/knowledge/aiData/index');
};

const handleCardSelect = (selected: boolean, reportId: string) => {
	if (selected) {
		selectObjs.value.push(reportId);
	} else {
		selectObjs.value = selectObjs.value.filter((id: string) => id !== reportId);
	}
	multiple.value = selectObjs.value.length === 0;
};

const handleDelete = async (ids: string[]) => {
	try {
		await useMessageBox().confirm(t('knowledgeAiDataReport.thisActionPermanentlyDeletesTheSelectedItems'));
	} catch {
		return;
	}

	try {
		await Promise.all(ids.map((id) => deleteReport(id)));
		selectObjs.value = [];
		multiple.value = true;
		getDataList();
		useMessage().success(t('knowledgeAiDataReport.deleted'));
	} catch (err: any) {
		useMessage().error(err.msg || t('knowledgeAiDataReport.cannotDelete'));
	}
};

const updateTheme = async (report: AiDataReport, theme: ReportTheme) => {
	try {
		await changeReportTheme(report.reportId, theme);
		report.themeCode = theme;
		useMessage().success(t('knowledgeAiDataReport.themeChanged'));
	} catch (error: any) {
		useMessage().error(error.msg || t('knowledgeAiDataReport.cannotChangeTheTheme'));
	}
};

const buildShareUrl = (path: string) => {
	const adaptedPath = other.adaptationUrl(path) || path;
	const apiBase = String(import.meta.env.VITE_API_URL || '').replace(/\/$/, '');
	return new URL(`${apiBase}${adaptedPath}`, window.location.origin).toString();
};

const toggleShare = async (report: AiDataReport) => {
	try {
		const response: any = report.shareEnabled === FLAG_YES ? { data: report } : await changeReportShare(report.reportId, true);
		const current = response.data || report;
		Object.assign(report, current);
		if (report.sharePath) {
			const shareUrl = buildShareUrl(report.sharePath);
			if (clipboardSupported.value) {
				await copy(shareUrl);
			} else {
				await navigator.clipboard.writeText(shareUrl);
			}
			useMessage().success(t('knowledgeAiDataReport.shareLinkCopied'));
		}
	} catch (error: any) {
		useMessage().error(error.msg || t('knowledgeAiDataReport.cannotShareTheReport'));
	}
};

const closeShare = async (report: AiDataReport) => {
	await changeReportShare(report.reportId, false);
	report.shareEnabled = FLAG_NO;
	report.sharePath = undefined;
	useMessage().success(t('knowledgeAiDataReport.sharingStoppedThePreviousLinkIsNowInvalid'));
};

const download = async (report: AiDataReport) => {
	try {
		const blob = await exportReportHtml(report.reportId);
		saveAs(blob, `${safeFilename(report.title)}.html`);
	} catch (error: any) {
		useMessage().error(error.msg || t('knowledgeAiDataReport.cannotExportTheReport'));
	}
};

const handleCommand = async (command: string, report: AiDataReport) => {
	try {
		if (command === 'close-share') await closeShare(report);
		if (command === 'delete') await handleDelete([report.reportId]);
	} catch (error: any) {
		if (error !== 'cancel' && error !== 'close') useMessage().error(error.msg || t('knowledgeAiDataReport.operationFailed'));
	}
};

useIntervalFn(() => {
	if (hasGenerating.value) getDataList(false);
}, 4000);

onMounted(() => {
	loadDatasets();
});
</script>

<style lang="scss" scoped>
:deep(.el-scrollbar__wrap) {
	overflow-x: hidden !important;
}

:deep(.el-checkbox) {
	margin-right: 0;
	height: auto;
}

:deep(.report-theme-select .el-select__wrapper) {
	min-height: 28px;
	box-shadow: 0 0 0 1px var(--el-border-color-lighter) inset;
	background: transparent;
}

:deep(.report-theme-select .el-select__wrapper:hover) {
	box-shadow: 0 0 0 1px var(--el-color-primary-light-5) inset;
}
</style>
