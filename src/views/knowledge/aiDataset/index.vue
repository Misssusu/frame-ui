<template>
	<div class="layout-padding">
		<div class="layout-padding-auto layout-padding-view">
			<el-row>
				<div class="mb8" style="width: 100%">
					<el-button icon="folder-add" type="primary" class="ml10" @click="modeSelectRef.openDialog()" v-auth="'knowledge_aiDataset_add'">
						{{ t('knowledgeAiDataset.add') }}
					</el-button>
					<el-button plain :disabled="multiple" icon="Delete" type="primary" v-auth="'knowledge_aiDataset_del'" @click="handleDelete(selectObjs)">
						{{ t('knowledgeAiDataset.delete') }}
					</el-button>
					<right-toolbar
						v-model:showSearch="showSearch"
						:export="'knowledge_aiDataset_export'"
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
						v-for="dataset in state.dataList"
						:key="dataset.id"
						class="group flex h-full min-h-[15rem] overflow-hidden bg-white rounded-lg shadow-sm border border-gray-100 transition-all duration-300 cursor-pointer dark:bg-gray-800 dark:border-gray-700 hover:shadow-lg hover:border-primary-100 hover:translate-y-[-2px]"
						@dblclick="go2document(dataset)"
					>
						<div class="flex min-w-0 flex-1 flex-col p-5">
							<div class="flex items-start">
								<div class="flex shrink-0 overflow-hidden justify-center items-center rounded-lg border border-gray-200 size-12 dark:border-gray-700">
									<img :src="baseURL + dataset.avatarUrl" alt="Avatar" class="object-cover w-full h-full" />
								</div>
								<div class="min-w-0 overflow-hidden flex-1 ml-3">
									<div class="text-base font-medium text-gray-900 truncate dark:text-white">
										{{ dataset.name }}
									</div>
									<div class="flex min-w-0 items-center mt-1 text-xs text-gray-500 dark:text-gray-400">
										<el-icon class="mr-1 shrink-0"><Document /></el-icon>
										<span class="truncate"> {{ t('knowledgeAiDataset.documents') }} {{ dataset.units || 0 }}</span>
									</div>
								</div>
								<div v-if="dataset.publicFlag === '1'" class="ml-3 shrink-0">
									<el-tag size="small" type="success"> {{ t('knowledgeAiDataset.published') }} </el-tag>
								</div>
							</div>

							<div
								class="mt-4 text-sm leading-6 text-gray-600 dark:text-gray-300 line-clamp-3"
								:title="dataset.description || t('knowledgeAiDataset.noDescription')"
							>
								{{ dataset.description || t('knowledgeAiDataset.noDescription') }}
							</div>

							<div class="mt-auto pt-4">
								<div class="flex items-center justify-between gap-3 border-t border-gray-100 pt-3 dark:border-gray-700">
									<div class="flex min-w-0 items-center">
										<el-button
											v-if="dataset.publicFlag === '1'"
											class="!p-2 text-gray-600 rounded-full transition-colors dark:text-gray-300 hover:text-primary hover:bg-gray-100 dark:hover:bg-gray-700"
											text
											type="primary"
											v-auth="'knowledge_aiDataset_edit'"
											@click="mountDialogRef.openDialog(dataset.id)"
										>
											<el-icon><Link /></el-icon>
										</el-button>

										<el-button
											class="!p-2 text-gray-600 rounded-full transition-colors dark:text-gray-300 hover:text-primary hover:bg-gray-100 dark:hover:bg-gray-700"
											text
											type="primary"
											v-auth="'knowledge_aiDataset_edit'"
											@click="formDialogRef.openDialog(dataset.id)"
										>
											<el-icon><EditPen /></el-icon>
										</el-button>

										<el-button
											class="!p-2 text-gray-600 rounded-full transition-colors dark:text-gray-300 hover:text-primary hover:bg-gray-100 dark:hover:bg-gray-700"
											text
											type="primary"
											v-auth="'knowledge_aiDataset_del'"
											@click="handleDelete([dataset.id])"
										>
											<el-icon><Delete /></el-icon>
										</el-button>

										<div class="mx-2 w-px h-4 bg-gray-200 dark:bg-gray-700"></div>

										<el-button
											class="!p-2 text-gray-600 rounded-full transition-colors dark:text-gray-300 hover:text-primary hover:bg-gray-100 dark:hover:bg-gray-700"
											text
											type="primary"
											@click="recallDialogRef.openDialog(dataset)"
										>
											<el-icon><Connection /></el-icon>
										</el-button>

										<el-button
											class="!p-2 text-gray-600 rounded-full transition-colors dark:text-gray-300 hover:text-primary hover:bg-gray-100 dark:hover:bg-gray-700"
											text
											type="primary"
											@click="handleNavigateToChat(dataset)"
										>
											<el-icon><ChatDotRound /></el-icon>
										</el-button>
									</div>

									<el-checkbox
										class="shrink-0"
										:value="selectObjs.includes(dataset.id)"
										@change="(val: boolean) => handleCardSelect(val, dataset.id)"
									></el-checkbox>
								</div>
							</div>
						</div>
					</div>
				</div>
			</el-scrollbar>

			<!-- 无数据显示 -->
			<el-empty v-if="!state.dataList || state.dataList.length === 0" :description="t('knowledgeAiDataset.noData')"></el-empty>

			<pagination @size-change="sizeChangeHandle" @current-change="currentChangeHandle" v-bind="state.pagination" />
		</div>

		<!-- 编辑、新增  -->
		<form-dialog ref="formDialogRef" @refresh="getDataList(false)" />
		<mount-dialog ref="mountDialogRef" />
		<recall-dialog ref="recallDialogRef" />
		<!-- 模式选择对话框 -->
		<mode-select-dialog ref="modeSelectRef" @select="handleModeSelect" />
	</div>
</template>

<script setup lang="ts" name="systemAiDataset">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { BasicTableProps, useTable } from '/@/hooks/table';
import { fetchList, delObjs } from '/@/api/knowledge/aiDataset';
import { useMessage, useMessageBox } from '/@/hooks/message';
import { EditPen, Delete, Document, Link, ChatDotRound, Connection } from '@element-plus/icons-vue';

const router = useRouter();

// 引入组件
const FormDialog = defineAsyncComponent(() => import('./form.vue'));
const MountDialog = defineAsyncComponent(() => import('./mount.vue'));
const RecallDialog = defineAsyncComponent(() => import('./recall.vue'));
const ModeSelectDialog = defineAsyncComponent(() => import('./mode-select.vue'));

// 定义变量内容
const formDialogRef = ref();
const mountDialogRef = ref();
const recallDialogRef = ref();
const modeSelectRef = ref();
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

// 导出excel
const exportExcel = () => {
	downBlobFile('/knowledge/aiDataset/export', { ...state.queryForm, ids: selectObjs.value }, 'aiDataset.xlsx');
};

// 多选事件 - 为卡片视图添加的选择函数
const handleCardSelect = (selected: boolean, dataId: string) => {
	if (selected) {
		selectObjs.value.push(dataId);
	} else {
		selectObjs.value = selectObjs.value.filter((id: string) => id !== dataId);
	}
	multiple.value = selectObjs.value.length === 0;
};

// 删除操作
const handleDelete = async (ids: string[]) => {
	try {
		await useMessageBox().confirm(t('knowledgeAiDataset.thisActionPermanentlyDeletesTheSelectedItems'));
	} catch {
		return;
	}

	try {
		await delObjs(ids);
		getDataList();
		useMessage().success(t('knowledgeAiDataset.deleted'));
	} catch (err: any) {
		useMessage().error(err.msg);
	}
};

const go2document = (dataset: any) => {
	router.push({
		path: '/knowledge/aiDocument/index',
		query: {
			datasetId: dataset.id,
		},
	});
};

const handleNavigateToChat = (dataset: any) => {
	router.push({
		path: '/knowledge/aiChat/index',
		query: {
			datasetId: dataset.id,
		},
	});
};

// 模式选择回调
const handleModeSelect = (mode: string) => {
	formDialogRef.value.openDialog(undefined, mode);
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

.text-primary {
	color: var(--el-color-primary);
}
</style>
