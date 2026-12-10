<template>
	<div class="layout-padding">
		<div class="layout-padding-auto layout-padding-view">
			<el-row v-show="showSearch">
				<el-form :model="state.queryForm" ref="queryRef" :inline="true" @keyup.enter="getDataList">
					<el-form-item :label="t('knowledgeAiData.datasetName')" prop="datasetName">
						<el-input :placeholder="t('knowledgeAiData.enterTheDatasetName')" v-model="state.queryForm.datasetName" />
					</el-form-item>
					<el-form-item>
						<el-button icon="search" type="primary" @click="getDataList"> {{ t('knowledgeAiData.search') }} </el-button>
						<el-button icon="Refresh" @click="resetQuery"> {{ t('knowledgeAiData.reset') }} </el-button>
					</el-form-item>
				</el-form>
			</el-row>
			<el-row>
				<div class="mb8" style="width: 100%">
					<el-button icon="folder-add" type="primary" class="ml10" @click="formDialogRef.openDialog()" v-auth="'knowledge_aiData_add'">
						{{ t('knowledgeAiData.add2') }}
					</el-button>
					<el-button plain :disabled="multiple" icon="Delete" type="primary" v-auth="'knowledge_aiData_del'" @click="handleDelete(selectObjs)">
						{{ t('knowledgeAiData.delete') }}
					</el-button>
					<right-toolbar
						v-model:showSearch="showSearch"
						:export="'knowledge_aiData_export'"
						@exportExcel="exportExcel"
						class="ml10 mr20"
						style="float: right"
						@queryTable="getDataList"
					></right-toolbar>
				</div>
			</el-row>

			<el-scrollbar class="h-[calc(100vh-280px)] mb-4">
				<div class="grid gap-6 [grid-template-columns:repeat(auto-fill,minmax(min(100%,18rem),1fr))]">
					<div
						v-for="item in state.dataList"
						:key="item.dataId"
						class="group flex h-full min-h-[15rem] overflow-hidden bg-white rounded-lg shadow-sm border border-gray-100 transition-all duration-300 cursor-pointer dark:bg-gray-800 dark:border-gray-700 hover:shadow-lg hover:border-primary-100 hover:translate-y-[-2px]"
						@click="handleNavigateToChat(item)"
					>
						<div class="flex min-w-0 flex-1 flex-col p-5">
							<div class="flex items-start">
								<div
									class="flex shrink-0 items-center justify-center text-lg font-medium text-white transition-transform bg-indigo-600 rounded-lg size-12 group-hover:scale-110"
								>
									{{ item.datasetName ? item.datasetName.substring(0, 1).toUpperCase() : '' }}
								</div>
								<div class="min-w-0 flex-1 ml-3 overflow-hidden">
									<div class="text-base font-medium text-gray-900 truncate dark:text-white">
										{{ item.datasetName }}
									</div>
								</div>
								<div
									class="ml-3 flex max-w-[45%] shrink-0 items-center rounded-md bg-gray-50 px-2 py-1 text-xs font-medium text-gray-600 ring-1 ring-gray-200 dark:bg-gray-900 dark:text-gray-300 dark:ring-gray-700"
									:title="item.dsName || t('knowledgeAiData.noDataSource')"
								>
									<img
										v-if="getDatasourceIcon(item.dsName)"
										:src="getDatasourceIcon(item.dsName)"
										:alt="item.dsName || t('knowledgeAiData.dataSource')"
										class="mr-1.5 size-4 shrink-0 object-contain"
									/>
									<el-icon v-else class="mr-1 shrink-0 text-primary"><Coin /></el-icon>
									<span class="truncate">{{ item.dsName || t('knowledgeAiData.noDataSource') }}</span>
								</div>
							</div>

							<div
								class="mt-4 text-sm leading-6 text-gray-600 dark:text-gray-300 line-clamp-3"
								:title="item.description || t('knowledgeAiData.noDescription')"
							>
								{{ item.description || t('knowledgeAiData.noDescription') }}
							</div>

							<div class="mt-auto pt-4" @click.stop>
								<div class="flex flex-wrap items-center justify-between gap-x-3 gap-y-2 border-t border-gray-100 pt-3 dark:border-gray-700">
									<div class="flex min-w-0 items-center">
										<el-button
											class="!p-2 text-gray-600 rounded-full transition-colors dark:text-gray-300 hover:text-primary hover:bg-gray-100 dark:hover:bg-gray-700"
											text
											type="primary"
											v-auth="'knowledge_aiData_edit'"
											@click="formDialogRef.openDialog(item.dataId)"
										>
											<el-icon><EditPen /></el-icon>
										</el-button>

										<div class="w-px h-4 mx-2 bg-gray-200 dark:bg-gray-700"></div>

										<el-button
											class="!p-2 text-gray-600 rounded-full transition-colors dark:text-gray-300 hover:text-primary hover:bg-gray-100 dark:hover:bg-gray-700"
											text
											type="primary"
											v-auth="'knowledge_aiData_del'"
											@click="handleDelete([item.dataId])"
										>
											<el-icon><Delete /></el-icon>
										</el-button>

										<div class="w-px h-4 mx-2 bg-gray-200 dark:bg-gray-700"></div>

										<el-button
											class="!p-2 text-gray-600 rounded-full transition-colors dark:text-gray-300 hover:text-primary hover:bg-gray-100 dark:hover:bg-gray-700"
											text
											type="primary"
											@click="handleFieldEvaluation(item)"
										>
											<el-icon><Menu /></el-icon>
										</el-button>

										<div class="w-px h-4 mx-2 bg-gray-200 dark:bg-gray-700"></div>

										<el-button
											class="!p-2 text-gray-600 rounded-full transition-colors dark:text-gray-300 hover:text-primary hover:bg-gray-100 dark:hover:bg-gray-700"
											text
											type="primary"
											@click="handleNavigateToChat(item)"
										>
											<el-icon><ChatDotRound /></el-icon>
										</el-button>
									</div>

									<el-checkbox
										class="shrink-0"
										:value="selectObjs.includes(item.dataId)"
										@change="(val: boolean) => handleCardSelect(val, item.dataId)"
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
			<el-empty v-if="!state.dataList || state.dataList.length === 0" :description="t('knowledgeAiData.noData')"></el-empty>

			<!-- 分页组件 -->
			<pagination @size-change="sizeChangeHandle" @current-change="currentChangeHandle" v-bind="state.pagination" />
		</div>

		<!-- 编辑、新增  -->
		<form-dialog ref="formDialogRef" @refresh="getDataList(false)" />

		<!-- 字段列表 -->
		<field-dialog ref="fieldDialogRef" @refresh="getDataList(false)" />
	</div>
</template>

<script setup lang="ts" name="systemAiData">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { BasicTableProps, useTable } from '/@/hooks/table';
import { fetchList, delObjs } from '/@/api/knowledge/aiData';
import { getDatasourceList } from '/@/api/knowledge/aiDatasource';
import { useMessage, useMessageBox } from '/@/hooks/message';
import { EditPen, Delete, Coin, ChatDotRound } from '@element-plus/icons-vue';
import { useRouter } from 'vue-router';
import mysqlIcon from '/@/assets/databases/mysql.svg?url';
import postgresqlIcon from '/@/assets/databases/postgresql.svg?url';
import oracleIcon from '/@/assets/databases/oracle.svg?url';
import dmIcon from '/@/assets/databases/dm.svg?url';
import kingbaseIcon from '/@/assets/databases/kingbase.svg?url';
import sqlserverIcon from '/@/assets/databases/sqlserver.svg?url';
import tdengineIcon from '/@/assets/databases/tdengine.svg?url';
import clickhouseIcon from '/@/assets/databases/clickhouse.svg?url';

// 引入组件
const FormDialog = defineAsyncComponent(() => import('./form.vue'));
const FieldDialog = defineAsyncComponent(() => import('/@/views/knowledge/aiDataTable/field.vue'));

// 定义变量内容
const formDialogRef = ref();
const fieldDialogRef = ref();
// 搜索变量
const queryRef = ref();
const showSearch = ref(true);
// 多选变量
const selectObjs = ref([]) as any;
const multiple = ref(true);
const datasourceTypeMap = ref<Record<string, string>>({});
// 路由实例
const router = useRouter();

const databaseIconMap: Record<string, string> = {
	mysql: mysqlIcon,
	postgresql: postgresqlIcon,
	oracle: oracleIcon,
	dm: dmIcon,
	kingbase: kingbaseIcon,
	sqlserver: sqlserverIcon,
	tdengine: tdengineIcon,
	clickhouse: clickhouseIcon,
};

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
	downBlobFile('/knowledge/aiData/export', { ...state.queryForm, ids: selectObjs.value }, 'aiData.xlsx');
};

const loadDatasourceTypeMap = async () => {
	try {
		const { data } = await getDatasourceList();
		datasourceTypeMap.value = (data || []).reduce((map: Record<string, string>, item: any) => {
			if (item.name && item.dsType) {
				map[item.name] = item.dsType;
			}
			return map;
		}, {});
	} catch {
		datasourceTypeMap.value = {};
	}
};

const getDatasourceIcon = (dsName?: string) => {
	const dsType = dsName ? datasourceTypeMap.value[dsName] : '';
	return dsType ? databaseIconMap[dsType.toLowerCase()] : '';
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
		await useMessageBox().confirm(t('knowledgeAiData.thisActionPermanentlyDeletesTheSelectedItems'));
	} catch {
		return;
	}

	try {
		await delObjs(ids);
		getDataList();
		useMessage().success(t('knowledgeAiData.deleted'));
	} catch (err: any) {
		useMessage().error(err.msg);
	}
};

// 字段评估事件
const handleFieldEvaluation = (item: any) => {
	if (item && item.dataId) {
		// 获取数据源名称，如果不存在则设为空字符串
		const dataSource = item.dsName || '';

		// 确保表名数组是有效的数组
		let tableNames = [];
		if (item.tableName && Array.isArray(item.tableName)) {
			tableNames = item.tableName;
		}

		// 打开字段评估对话框，传递数据源名称和表名数组
		fieldDialogRef.value?.openDialog(dataSource, tableNames, false);
	}
};

// 导航到聊天页面
const handleNavigateToChat = (item: any) => {
	// 将所需参数传递给路由，并导航到 AI 聊天页面
	router.push({
		path: '/knowledge/aiChat/index',
		query: {
			datasetId: '-2', // 固定使用 Chat2BI 知识库ID
			dataId: item.dataId,
		},
	});
};

onMounted(() => {
	loadDatasourceTypeMap();
});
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
