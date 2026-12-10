<template>
	<div class="layout-padding">
		<div class="layout-padding-auto layout-padding-view">
			<el-row v-show="showSearch">
				<el-form :model="state.queryForm" ref="queryRef" :inline="true" @keyup.enter="getDataList">
					<el-form-item :label="t('knowledgeAiReport.title')" prop="reportTitle">
						<el-input :placeholder="t('knowledgeAiReport.enterATitle')" v-model="state.queryForm.reportTitle" />
					</el-form-item>
					<el-form-item :label="t('knowledgeAiReport.prompt')" prop="reportPrompt">
						<el-input :placeholder="t('knowledgeAiReport.enterAPrompt')" v-model="state.queryForm.reportPrompt" />
					</el-form-item>
					<el-form-item>
						<el-button icon="search" type="primary" @click="getDataList"> {{ t('knowledgeAiReport.search') }} </el-button>
						<el-button icon="Refresh" @click="resetQuery"> {{ t('knowledgeAiReport.reset') }} </el-button>
					</el-form-item>
				</el-form>
			</el-row>
			<el-row>
				<div class="mb8" style="width: 100%">
					<el-button icon="folder-add" type="primary" class="ml10" @click="formDialogRef.openDialog()" v-auth="'knowledge_aiReportConf_add'">
						{{ t('knowledgeAiReport.add2') }}
					</el-button>
					<el-button plain :disabled="multiple" icon="Delete" type="primary" v-auth="'knowledge_aiReportConf_del'" @click="handleDelete(selectObjs)">
						{{ t('knowledgeAiReport.delete') }}
					</el-button>
					<right-toolbar
						v-model:showSearch="showSearch"
						:export="'knowledge_aiReportConf_export'"
						@exportExcel="exportExcel"
						class="ml10 mr20"
						style="float: right"
						@queryTable="getDataList"
					></right-toolbar>
				</div>
			</el-row>

			<!-- 无数据显示 -->
			<el-empty v-if="!state.dataList || state.dataList.length === 0" :description="t('knowledgeAiReport.noData')"></el-empty>

			<el-scrollbar v-else class="h-[calc(100vh-280px)] mb-4">
				<div class="grid grid-cols-1 gap-6 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
					<div
						v-for="item in state.dataList"
						:key="item.id"
						class="group overflow-hidden bg-white rounded-lg shadow-sm border border-gray-100 transition-all duration-300 cursor-pointer dark:bg-[#1e2732] dark:border-[#38444d] hover:shadow-lg hover:border-primary-light-7 dark:hover:border-[#1d9bf0] hover:translate-y-[-2px]"
					>
						<div class="p-5">
							<div class="flex items-start" @click="item.reportMarked ? openGenerateDialog(item.id) : undefined">
								<div
									class="flex justify-center items-center text-lg font-medium text-white bg-indigo-600 rounded-lg transition-transform size-12 group-hover:scale-110"
								>
									{{ item.reportTitle ? item.reportTitle.substring(0, 1).toUpperCase() : '' }}
								</div>
								<div class="overflow-hidden flex-1 ml-3">
									<div class="text-base font-medium text-gray-900 truncate dark:text-white">
										{{ item.reportTitle }}
									</div>
								</div>
							</div>

							<!-- 描述区域 -->
							<div
								@click="item.reportMarked ? openGenerateDialog(item.id) : undefined"
								class="overflow-y-auto mt-4 h-16 text-sm text-gray-600 dark:text-gray-300 line-clamp-3"
							>
								{{ item.reportPrompt || t('knowledgeAiReport.noDescription') }}
							</div>

							<div class="flex justify-start items-center pt-3 mt-4 border-t border-gray-100 dark:border-[#38444d]">
								<el-button
									class="!p-2 text-gray-600 rounded-full transition-colors dark:text-[#8b98a5] hover:text-primary hover:bg-gray-100 dark:hover:bg-[#1d2a35] dark:hover:text-[#1d9bf0]"
									text
									type="primary"
									v-auth="'knowledge_aiReportConf_edit'"
									@click="go2marker(item)"
								>
									<el-icon><Document /></el-icon>
								</el-button>

								<el-button
									class="!p-2 text-gray-600 rounded-full transition-colors dark:text-[#8b98a5] hover:text-primary hover:bg-gray-100 dark:hover:bg-[#1d2a35] dark:hover:text-[#1d9bf0]"
									text
									type="primary"
									v-auth="'knowledge_aiReportConf_edit'"
									@click="item.reportMarked ? openGenerateDialog(item.id) : undefined"
									:disabled="!item.reportMarked"
									:title="item.reportMarked ? t('knowledgeAiReport.generateReport') : t('knowledgeAiReport.configureATemplateFirst')"
								>
									<el-icon><ChatLineRound /></el-icon>
								</el-button>

								<el-button
									class="!p-2 text-gray-600 rounded-full transition-colors dark:text-[#8b98a5] hover:text-primary hover:bg-gray-100 dark:hover:bg-[#1d2a35] dark:hover:text-[#1d9bf0]"
									text
									type="primary"
									v-auth="'knowledge_aiReportConf_edit'"
									@click="formDialogRef.openDialog(item.id)"
								>
									<el-icon><Edit /></el-icon>
								</el-button>

								<el-button
									class="!p-2 text-gray-600 rounded-full transition-colors dark:text-[#8b98a5] hover:text-primary hover:bg-gray-100 dark:hover:bg-[#1d2a35] dark:hover:text-[#1d9bf0]"
									text
									type="primary"
									v-auth="'knowledge_aiReportConf_del'"
									@click="handleDelete([item.id])"
								>
									<el-icon><Delete /></el-icon>
								</el-button>

								<div class="flex-grow"></div>
								<div class="flex items-center text-xs text-gray-500 dark:text-[#8b98a5]">
									<el-icon class="mr-1"><Clock /></el-icon>
									{{ parseDate(item.createTime) }}
								</div>
								<el-checkbox
									class="ml-4"
									:value="selectObjs.includes(item.id)"
									@change="(val: boolean) => handleCardSelect(val, item.id)"
								></el-checkbox>
							</div>
						</div>
					</div>
				</div>
			</el-scrollbar>

			<pagination @size-change="sizeChangeHandle" @current-change="currentChangeHandle" v-bind="state.pagination" />
		</div>

		<!-- 编辑、新增  -->
		<form-dialog ref="formDialogRef" @refresh="getDataList(false)" />

		<!-- 导入excel -->
		<upload-excel
			ref="excelUploadRef"
			:title="t('knowledgeAiReport.import')"
			url="/knowledge/aiReportConf/import"
			temp-url="/admin/sys-file/local/file/report.xlsx"
			@refreshDataList="getDataList"
		/>

		<!-- 生成报告对话框 -->
		<generate-dialog ref="generateDialogRef" />
	</div>
</template>

<script setup lang="ts" name="systemAireportConf">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { BasicTableProps, useTable } from '/@/hooks/table';
import { fetchList, delObjs } from '/@/api/knowledge/aiReportConf';
import { useMessage, useMessageBox } from '/@/hooks/message';
import { Document, Edit, Delete, Clock, ChatLineRound } from '@element-plus/icons-vue';
import { useRouter } from 'vue-router';
import { parseDate } from '/@/utils/formatTime';

// 引入组件
const FormDialog = defineAsyncComponent(() => import('./form.vue'));
const GenerateDialog = defineAsyncComponent(() => import('./components/GenerateDialog.vue'));

// 定义变量内容
const formDialogRef = ref();
const excelUploadRef = ref();
const generateDialogRef = ref();
// 搜索变量
const queryRef = ref();
const showSearch = ref(true);
// 多选变量
const selectObjs = ref<string[]>([]);
const multiple = ref(true);

const state: BasicTableProps = reactive<BasicTableProps>({
	queryForm: {},
	pageList: fetchList,
	dataList: [],
});

//  table hook
const { getDataList, currentChangeHandle, sizeChangeHandle, downBlobFile } = useTable(state);

// 清空搜索条件
const resetQuery = () => {
	// 清空搜索条件
	queryRef.value?.resetFields();
	// 清空多选
	selectObjs.value = [];
	getDataList();
};

// 导出excel
const exportExcel = () => {
	downBlobFile('/knowledge/aiReportConf/export', { ...state.queryForm, ids: selectObjs.value }, 'report.xlsx');
};

// 多选事件 - 为卡片视图添加的选择函数
const handleCardSelect = (selected: boolean, id: string) => {
	if (selected) {
		selectObjs.value.push(id);
	} else {
		selectObjs.value = selectObjs.value.filter((item: string) => item !== id);
	}
	multiple.value = selectObjs.value.length === 0;
};

// 删除操作
const handleDelete = async (ids: string[]) => {
	try {
		await useMessageBox().confirm(t('knowledgeAiReport.thisActionPermanentlyDeletesTheSelectedItems'));
	} catch {
		return;
	}

	try {
		await delObjs(ids);
		getDataList();
		useMessage().success(t('knowledgeAiReport.deleted'));
	} catch (err: any) {
		useMessage().error(err.msg);
	}
};

// 跳转到底图标注页面
const router = useRouter();
const go2marker = (row: { id: string; reportTitle: string }) => {
	router.push({ path: '/knowledge/aiReport/KonvaPage', query: { id: row.id, tagsViewName: row.reportTitle } });
};

// 生成报告
const openGenerateDialog = (id: string) => {
	generateDialogRef.value.openDialog(id);
};
</script>

<style lang="scss" scoped>
:deep(.el-scrollbar__wrap) {
	overflow-x: hidden !important;
}

:deep(.el-checkbox) {
	margin-right: 0;
}
</style>
