<template>
	<div class="layout-padding">
		<div class="layout-padding-auto layout-padding-view">
			<el-row v-show="showSearch">
				<el-form :model="state.queryForm" ref="queryRef" :inline="true" @keyup.enter="getDataList">
					<el-form-item :label="t('knowledgeOcr.title')" prop="ocrTitle">
						<el-input :placeholder="t('knowledgeOcr.enterATitle')" v-model="state.queryForm.ocrTitle" />
					</el-form-item>
					<el-form-item :label="t('knowledgeOcr.prompt')" prop="ocrPrompt">
						<el-input :placeholder="t('knowledgeOcr.enterAPrompt')" v-model="state.queryForm.ocrPrompt" />
					</el-form-item>
					<el-form-item>
						<el-button icon="search" type="primary" @click="getDataList"> {{ t('knowledgeOcr.search') }} </el-button>
						<el-button icon="Refresh" @click="resetQuery"> {{ t('knowledgeOcr.reset') }} </el-button>
					</el-form-item>
				</el-form>
			</el-row>
			<el-row>
				<div class="mb8" style="width: 100%">
					<el-button icon="folder-add" type="primary" class="ml10" @click="formDialogRef.openDialog()" v-auth="'knowledge_ocr_add'">
						{{ t('knowledgeOcr.add2') }}
					</el-button>
					<el-button plain :disabled="multiple" icon="Delete" type="primary" v-auth="'knowledge_ocr_del'" @click="handleDelete(selectObjs)">
						{{ t('knowledgeOcr.delete') }}
					</el-button>
					<right-toolbar
						v-model:showSearch="showSearch"
						:export="'knowledge_ocr_export'"
						@exportExcel="exportExcel"
						class="ml10 mr20"
						style="float: right"
						@queryTable="getDataList"
					></right-toolbar>
				</div>
			</el-row>

			<el-scrollbar class="h-[calc(100vh-280px)] mb-4">
				<div class="grid gap-6 [grid-template-columns:repeat(auto-fill,minmax(20rem,1fr))]">
					<div
						v-for="item in state.dataList"
						:key="item.id"
						class="group flex h-full min-h-[15rem] overflow-hidden bg-white rounded-lg shadow-sm border border-gray-100 transition-all duration-300 cursor-pointer dark:bg-gray-800 dark:border-gray-700 hover:shadow-lg hover:border-primary-100 hover:translate-y-[-2px]"
					>
						<div class="flex min-w-0 flex-1 flex-col p-5">
							<div class="flex items-start" @click="go2marker(item, 1)">
								<div
									class="flex shrink-0 justify-center items-center text-lg font-medium text-white bg-indigo-600 rounded-lg transition-transform size-12 group-hover:scale-110"
								>
									{{ item.ocrTitle ? item.ocrTitle.substring(0, 1).toUpperCase() : '' }}
								</div>
								<div class="min-w-0 overflow-hidden flex-1 ml-3">
									<div class="text-base font-medium text-gray-900 truncate dark:text-white">
										{{ item.ocrTitle }}
									</div>
								</div>
							</div>

							<!-- 描述区域 -->
							<div
								@click="go2marker(item, 1)"
								class="mt-4 text-sm leading-6 text-gray-600 dark:text-gray-300 line-clamp-3"
								:title="item.ocrPrompt || t('knowledgeOcr.noDescription')"
							>
								{{ item.ocrPrompt || t('knowledgeOcr.noDescription') }}
							</div>

							<div class="mt-auto pt-4" @click.stop>
								<div class="flex items-center justify-between gap-3 border-t border-gray-100 pt-3 dark:border-gray-700">
									<div class="flex min-w-0 items-center">
										<el-button
											v-if="item.ocrMarked"
											class="!p-2 text-gray-600 rounded-full transition-colors dark:text-gray-300 hover:text-primary hover:bg-gray-100 dark:hover:bg-gray-700"
											text
											type="primary"
											v-auth="'knowledge_ocr_edit'"
											@click="go2marker(item, 1)"
										>
											<el-icon><Document /></el-icon>
										</el-button>

										<el-button
											class="!p-2 text-gray-600 rounded-full transition-colors dark:text-gray-300 hover:text-primary hover:bg-gray-100 dark:hover:bg-gray-700"
											text
											type="primary"
											v-auth="'knowledge_ocr_edit'"
											@click="go2marker(item)"
										>
											<el-icon><Picture /></el-icon>
										</el-button>

										<el-button
											class="!p-2 text-gray-600 rounded-full transition-colors dark:text-gray-300 hover:text-primary hover:bg-gray-100 dark:hover:bg-gray-700"
											text
											type="primary"
											v-auth="'knowledge_ocr_edit'"
											@click="formDialogRef.openDialog(item.id)"
										>
											<el-icon><Edit /></el-icon>
										</el-button>

										<el-button
											class="!p-2 text-gray-600 rounded-full transition-colors dark:text-gray-300 hover:text-primary hover:bg-gray-100 dark:hover:bg-gray-700"
											text
											type="primary"
											v-auth="'knowledge_ocr_del'"
											@click="handleDelete([item.id])"
										>
											<el-icon><Delete /></el-icon>
										</el-button>
									</div>

									<el-checkbox
										class="shrink-0"
										:value="selectObjs.includes(item.id)"
										@change="(val: boolean) => handleCardSelect(val, item.id)"
									></el-checkbox>
								</div>
								<div class="mt-2 flex items-center text-xs text-gray-500 dark:text-gray-400 whitespace-nowrap">
									<el-icon class="mr-1 shrink-0"><Clock /></el-icon>
									<span>{{ parseDate(item.createTime) }}</span>
								</div>
							</div>
						</div>
					</div>
				</div>
			</el-scrollbar>

			<!-- 无数据显示 -->
			<el-empty v-if="!state.dataList || state.dataList.length === 0" :description="t('knowledgeOcr.noData')"></el-empty>

			<pagination @size-change="sizeChangeHandle" @current-change="currentChangeHandle" v-bind="state.pagination" />
		</div>

		<!-- 编辑、新增  -->
		<form-dialog ref="formDialogRef" @refresh="getDataList(false)" />

		<!-- 导入excel -->
		<upload-excel
			ref="excelUploadRef"
			:title="t('knowledgeOcr.import')"
			url="/knowledge/ocr/import"
			temp-url="/admin/sys-file/local/file/ocr.xlsx"
			@refreshDataList="getDataList"
		/>
	</div>
</template>

<script setup lang="ts" name="systemAiOcrConf">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { BasicTableProps, useTable } from '/@/hooks/table';
import { fetchList, delObjs } from '/@/api/knowledge/ocr';
import { useMessage, useMessageBox } from '/@/hooks/message';
import { Document, Picture, Edit, Delete, Clock } from '@element-plus/icons-vue';
import { useRouter } from 'vue-router';
import { parseDate } from '/@/utils/formatTime';

// 引入组件
const FormDialog = defineAsyncComponent(() => import('./form.vue'));

// 定义变量内容
const formDialogRef = ref();
const excelUploadRef = ref();
// 搜索变量
const queryRef = ref();
const showSearch = ref(true);
// 多选变量
const selectObjs = ref([]) as any;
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
	downBlobFile('/knowledge/ocr/export', { ...state.queryForm, ids: selectObjs.value }, 'ocr.xlsx');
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
		await useMessageBox().confirm(t('knowledgeOcr.thisActionPermanentlyDeletesTheSelectedItems'));
	} catch {
		return;
	}

	try {
		await delObjs(ids);
		getDataList();
		useMessage().success(t('knowledgeOcr.deleted'));
	} catch (err: any) {
		useMessage().error(err.msg);
	}
};

// 跳转到底图标注页面
const router = useRouter();
const go2marker = (row: { id: string; ocrTitle: string }, preview?: number) => {
	router.push({ path: '/knowledge/ocr/KonvaPage', query: { id: row.id, preview, tagsViewName: row.ocrTitle } });
};
</script>

<style lang="scss" scoped>
:deep(.el-scrollbar__wrap) {
	overflow-x: hidden !important;
}

:deep(.el-checkbox) {
	margin-right: 0;
}

.bg-primary-100 {
	background-color: var(--el-color-primary-light-9);
}

.text-primary-500 {
	color: var(--el-color-primary);
}
</style>
