<template>
	<div class="layout-padding">
		<div class="layout-padding-auto layout-padding-view">
			<!-- 操作按钮区域 -->
			<el-row>
				<div class="mb8" style="width: 100%">
					<el-button icon="folder-add" type="primary" class="ml10" @click="formDialogRef.openDialog()" v-auth="'knowledge_aiDatasource_add'">
						{{ t('knowledgeAiDatasource.add') }}
					</el-button>
					<el-button plain icon="upload-filled" type="primary" class="ml10" @click="excelUploadRef.show()" v-auth="'knowledge_aiDatasource_add'">
						{{ t('knowledgeAiDatasource.import') }}
					</el-button>
					<el-button plain :disabled="multiple" icon="Delete" type="primary" v-auth="'knowledge_aiDatasource_del'" @click="handleDelete(selectObjs)">
						{{ t('knowledgeAiDatasource.delete') }}
					</el-button>

					<!-- 视图切换按钮 -->
					<div class="view-toggle-buttons" style="float: right; margin-right: 10px">
						<el-button-group>
							<el-button :type="viewMode === 'card' ? 'primary' : ''" icon="Grid" @click="switchViewMode('card')" size="small" />
							<el-button :type="viewMode === 'table' ? 'primary' : ''" icon="List" @click="switchViewMode('table')" size="small" />
						</el-button-group>
					</div>

					<right-toolbar
						v-model:showSearch="showSearch"
						:export="'knowledge_aiDatasource_export'"
						@exportExcel="exportExcel"
						class="ml10 mr20"
						style="float: right"
						@queryTable="getDataList"
					/>
				</div>
			</el-row>

			<!-- 数据表格区域 -->
			<el-table
				v-if="viewMode === 'table'"
				:data="state.dataList"
				v-loading="state.loading"
				border
				:cell-style="tableStyle.cellStyle"
				:header-cell-style="tableStyle.headerCellStyle"
				@selection-change="selectionChangHandle"
				@sort-change="sortChangeHandle"
			>
				<el-table-column type="selection" width="40" align="center" />
				<el-table-column type="index" label="#" width="40" />
				<el-table-column prop="name" :label="t('knowledgeAiDatasource.alias')" show-overflow-tooltip />
				<el-table-column prop="dsType" :label="t('knowledgeAiDatasource.databaseType')" show-overflow-tooltip>
					<template #default="scope">
						<div class="flex items-center">
							<img
								:src="getDatabaseIcon(scope.row.dsType)"
								:alt="scope.row.dsType"
								class="object-contain w-5 h-5 mr-2"
								style="filter: drop-shadow(0 1px 2px rgba(0, 0, 0, 0.1))"
							/>
							<span>{{ scope.row.dsType }}</span>
						</div>
					</template>
				</el-table-column>
				<el-table-column prop="url" label="jdbcurl" show-overflow-tooltip />
				<el-table-column prop="username" :label="t('knowledgeAiDatasource.username')" show-overflow-tooltip />
				<el-table-column :label="t('knowledgeAiDatasource.actions')" width="150">
					<template #default="scope">
						<el-button icon="edit-pen" text type="primary" v-auth="'knowledge_aiDatasource_edit'" @click="formDialogRef.openDialog(scope.row.id)">
							{{ t('knowledgeAiDatasource.edit') }}
						</el-button>
						<el-button icon="delete" text type="primary" v-auth="'knowledge_aiDatasource_del'" @click="handleDelete([scope.row.id])">
							{{ t('knowledgeAiDatasource.delete') }}
						</el-button>
					</template>
				</el-table-column>
			</el-table>

			<!-- 卡片视图区域 -->
			<el-scrollbar v-if="viewMode === 'card'">
				<div class="mx-auto mt-4" v-loading="state.loading">
					<div class="px-4">
						<div class="grid sm:grid-cols-2 sm:gap-x-6 lg:grid-cols-3">
							<div
								class="p-6 mb-6 transition-shadow bg-gray-100 rounded-lg cursor-pointer dark:bg-gray-800 hover:shadow-lg"
								v-for="item in state.dataList"
								:key="item.id"
								@click="navigateToDataTable(item.name)"
								:class="{ 'ring-2 ring-blue-500': isSelected(item.id) }"
							>
								<div class="flex items-center justify-between">
									<div class="flex items-center">
										<el-checkbox :model-value="isSelected(item.id)" @change="toggleSelection(item)" @click.stop class="mr-6" />
										<h3 class="ml-4 text-base font-semibold text-gray-900 dark:text-gray-100">{{ item.name }}</h3>
									</div>
									<div class="flex items-end">
										<img
											:src="getDatabaseIcon(item.dsType)"
											:alt="item.dsType"
											class="object-contain w-8 h-8 mr-3"
											style="filter: drop-shadow(0 2px 4px rgba(0, 0, 0, 0.1))"
										/>
										<span class="text-sm font-medium text-gray-700 dark:text-gray-300">{{ item.dsType }}</span>
									</div>
								</div>
								<p class="my-3 text-sm font-normal text-gray-500 dark:text-gray-400">
									{{ t('knowledgeAiDatasource.username2') }} {{ item.username }}
								</p>
								<p class="my-3 text-sm font-normal text-gray-500 truncate dark:text-gray-400" :title="item.url">
									{{ t('knowledgeAiDatasource.connectionUrl') }} {{ item.url }}
								</p>
								<div class="flex items-center justify-end mt-6 text-sm font-semibold text-gray-900 dark:text-gray-100">
									<div class="flex items-center">
										<el-button
											class="!p-0"
											icon="edit-pen"
											@click.stop="formDialogRef.openDialog(item.id)"
											text
											type="primary"
											v-auth="'knowledge_aiDatasource_edit'"
										>
											{{ t('knowledgeAiDatasource.edit') }}
										</el-button>
										<el-button
											class="!p-0"
											icon="delete"
											@click.stop="handleDelete([item.id])"
											text
											type="primary"
											v-auth="'knowledge_aiDatasource_del'"
										>
											{{ t('knowledgeAiDatasource.delete') }}
										</el-button>
									</div>
								</div>
							</div>
						</div>
					</div>
				</div>
			</el-scrollbar>

			<!-- 分页组件 -->
			<pagination @size-change="sizeChangeHandle" @current-change="currentChangeHandle" v-bind="state.pagination" />
		</div>

		<!-- 编辑、新增弹窗 -->
		<form-dialog ref="formDialogRef" @refresh="getDataList(false)" />

		<!-- 导入excel弹窗 (需要在 upms-biz/resources/file 下维护模板) -->
		<upload-excel
			ref="excelUploadRef"
			:title="t('knowledgeAiDatasource.import')"
			url="/knowledge/aiDatasource/import"
			temp-url="/admin/sys-file/local/file/aiDatasource.xlsx"
			@refreshDataList="getDataList"
		/>
	</div>
</template>

<script setup lang="ts" name="systemAiDatasource">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

// ========== 导入声明 ==========
import { BasicTableProps, useTable } from '/@/hooks/table';
import { fetchList, delObjs } from '/@/api/knowledge/aiDatasource';
import { useMessage, useMessageBox } from '/@/hooks/message';
import { Local } from '/@/utils/storage';
// 导入数据库图标静态资源
import mysqlIcon from '/@/assets/databases/mysql.svg?url';
import postgresqlIcon from '/@/assets/databases/postgresql.svg?url';
import oracleIcon from '/@/assets/databases/oracle.svg?url';
import dmIcon from '/@/assets/databases/dm.svg?url';
import kingbaseIcon from '/@/assets/databases/kingbase.svg?url';
import sqlserverIcon from '/@/assets/databases/sqlserver.svg?url';
import tdengineIcon from '/@/assets/databases/tdengine.svg?url';
import clickhouseIcon from '/@/assets/databases/clickhouse.svg?url';
// ========== 组件声明 ==========
// 异步加载表单弹窗组件
const FormDialog = defineAsyncComponent(() => import('./form.vue'));

// ========== 字典数据 ==========

// ========== 组件引用 ==========
const formDialogRef = ref(); // 表单弹窗引用
const excelUploadRef = ref(); // Excel上传弹窗引用
const queryRef = ref(); // 查询表单引用

// ========== 路由 ==========
const router = useRouter();

// ========== 响应式数据 ==========
const showSearch = ref(true); // 是否显示搜索区域
const selectObjs = ref([]) as any; // 表格多选数据
const multiple = ref(true); // 是否多选
const viewMode = ref<'card' | 'table'>('card');

// ========== 表格状态 ==========
const state: BasicTableProps = reactive<BasicTableProps>({
	queryForm: {}, // 查询参数
	pageList: fetchList, // 分页查询方法
});

// ========== Hook引用 ==========
// 表格相关Hook
const { getDataList, currentChangeHandle, sizeChangeHandle, sortChangeHandle, downBlobFile, tableStyle } = useTable(state);

// ========== 方法定义 ==========

/**
 * 根据数据库类型获取对应的 SVG 图标组件
 * @param dsType 数据库类型
 */
const getDatabaseIcon = (dsType: string) => {
	// 使用导入的静态资源
	const iconMap: Record<string, string> = {
		mysql: mysqlIcon,
		postgresql: postgresqlIcon,
		oracle: oracleIcon,
		dm: dmIcon,
		kingbase: kingbaseIcon,
		sqlserver: sqlserverIcon,
		tdengine: tdengineIcon,
		clickhouse: clickhouseIcon,
	};

	return iconMap[dsType?.toLowerCase()] || iconMap['mysql'];
};
/**
 * 重置查询条件
 */
const resetQuery = () => {
	// 清空搜索条件
	queryRef.value?.resetFields();
	// 清空多选
	selectObjs.value = [];
	// 重新查询
	getDataList();
};

/**
 * 导出Excel文件
 */
const exportExcel = () => {
	downBlobFile('/knowledge/aiDatasource/export', { ...state.queryForm, ids: selectObjs.value }, 'aiDatasource.xlsx');
};

/**
 * 表格多选事件处理
 * @param objs 选中的数据行
 */
const selectionChangHandle = (objs: { id: string }[]) => {
	selectObjs.value = objs.map(({ id }) => id);
	multiple.value = !objs.length;
};

/**
 * 跳转到数据表页面
 * @param dsName 数据源名称
 */
const navigateToDataTable = (dsName: string) => {
	router.push({
		path: '/knowledge/aiDataTable/index',
		query: { dsName },
	});
};

/**
 * 删除数据处理
 * @param ids 要删除的数据ID数组
 */
const handleDelete = async (ids: string[]) => {
	try {
		await useMessageBox().confirm(t('knowledgeAiDatasource.thisActionPermanentlyDeletesTheSelectedItems'));
	} catch {
		return;
	}

	try {
		await delObjs(ids);
		getDataList();
		useMessage().success(t('knowledgeAiDatasource.deleted'));
	} catch (err: any) {
		useMessage().error(err.msg);
	}
};

/**
 * 切换视图模式
 * @param mode 视图模式
 */
const switchViewMode = (mode: 'card' | 'table') => {
	viewMode.value = mode;
	Local.set('aiDatasource_viewMode', mode);
	// 如果切换到卡片视图，需要重新计算分页大小
	if (mode === 'card') {
		if (state.pagination) {
			state.pagination.size = 9;
			state.pagination.pageSizes = [6, 9, 12, 18];
		}
	} else {
		if (state.pagination) {
			state.pagination.size = 10;
			state.pagination.pageSizes = [10, 20, 50, 100];
		}
	}
	getDataList();
};

/**
 * 判断项目是否被选中
 * @param id 项目ID
 */
const isSelected = (id: string): boolean => {
	return selectObjs.value.includes(id);
};

/**
 * 切换选择状态
 * @param item 数据项
 */
const toggleSelection = (item: any) => {
	const index = selectObjs.value.findIndex((id: string) => id === item.id);
	if (index > -1) {
		selectObjs.value.splice(index, 1);
	} else {
		selectObjs.value.push(item.id);
	}
	multiple.value = selectObjs.value.length === 0;
};

// 在组件挂载时恢复用户的视图偏好
onMounted(() => {
	const savedViewMode = Local.get('aiDatasource_viewMode') as 'card' | 'table';
	if (savedViewMode && ['card', 'table'].includes(savedViewMode)) {
		viewMode.value = savedViewMode;
		if (savedViewMode === 'card' && state.pagination) {
			state.pagination.size = 9;
			state.pagination.pageSizes = [6, 9, 12, 18];
		}
	}
});
</script>
