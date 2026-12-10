<template>
	<div class="layout-padding">
		<div class="layout-padding-auto layout-padding-view">
			<!-- 主内容区域：左右分栏 -->
			<div
				class="flex max-md:flex-col h-[calc(100vh-120px)] max-md:h-auto border border-gray-200 dark:border-gray-600 rounded overflow-hidden shadow-sm"
			>
				<!-- 左侧面板：搜索、操作按钮和数据表树 -->
				<div
					class="w-72 min-w-[260px] max-md:w-full max-md:h-[320px] max-md:border-r-0 max-md:border-b border-r border-gray-200 dark:border-gray-600 flex flex-col bg-white dark:bg-gray-900 max-md:flex-none"
				>
					<!-- 左侧标题栏 -->
					<div class="px-3 py-2 border-b border-gray-200 dark:border-gray-600">
						<div class="flex items-center justify-between gap-2">
							<h3 class="flex items-center m-0 text-sm font-semibold text-gray-900 dark:text-white whitespace-nowrap">
								<el-icon class="mr-1.5">
									<Coin />
								</el-icon>
								{{ t('knowledgeAiDataTable.manageDataTables') }}
							</h3>
							<el-select
								v-model="selectedDatasource"
								:placeholder="t('knowledgeAiDataTable.dataSource')"
								size="small"
								@change="handleDatasourceChange"
								clearable
								class="!w-24"
							>
								<el-option v-for="ds in datasourceOptions" :key="ds.value" :label="ds.label" :value="ds.value" />
							</el-select>
						</div>
					</div>

					<!-- 名称搜索与对象类型筛选 -->
					<div class="px-3 py-2 flex gap-2 border-b border-gray-200 dark:border-gray-600">
						<el-input
							:placeholder="t('knowledgeAiDataTable.searchByName')"
							v-model="searchForm.keyword"
							@input="filterTableData"
							clearable
							prefix-icon="Search"
							size="small"
							class="min-w-0 flex-1"
						/>
						<el-select
							v-model="searchForm.objectType"
							:aria-label="t('knowledgeAiDataTable.objectType')"
							size="small"
							class="!w-24 shrink-0"
							@change="handleObjectTypeChange"
						>
							<el-option :label="t('knowledgeAiDataTable.all')" value="ALL" />
							<el-option :label="t('knowledgeAiDataTable.table')" value="TABLE" />
							<el-option :label="t('knowledgeAiDataTable.view')" value="VIEW" />
						</el-select>
					</div>

					<!-- 操作按钮区域 -->
					<div class="px-3 py-2 border-b border-gray-200 dark:border-gray-600">
						<div class="flex gap-1.5">
							<el-button
								plain
								icon="Refresh"
								:loading="state.loading"
								type="primary"
								v-auth="'knowledge_aiDataTable_add'"
								@click="handleSync"
								size="small"
								class="flex-1"
							>
								<span v-if="!state.loading"> {{ t('knowledgeAiDataTable.syncTablesAndViews') }} </span>
								<span v-else> {{ t('knowledgeAiDataTable.syncing') }} </span>
							</el-button>
							<el-button
								:disabled="!selectedTable"
								icon="Delete"
								type="primary"
								v-auth="'knowledge_aiDataTable_del'"
								@click="handleDeleteSelected"
								size="small"
								class="flex-1"
								plain
							>
								{{ t('knowledgeAiDataTable.deleteSelectedItems') }}
							</el-button>
						</div>
					</div>

					<!-- 数据表树 -->
					<el-scrollbar
						ref="tableScrollbarRef"
						class="flex-1 px-2 py-1.5"
						v-loading="state.loading"
						:distance="120"
						@scroll="handleTreeScroll"
						@end-reached="handleTreeEndReached"
					>
						<div v-if="treeData.length === 0 && !state.loading" class="py-6 text-center text-gray-500 dark:text-gray-400">
							<el-icon class="mb-1.5 text-3xl text-gray-400">
								<FolderOpened />
							</el-icon>
							<p class="text-xs mb-1.5">
								{{ t('knowledgeAiDataTable.none') }}
								{{
									searchForm.objectType === 'VIEW'
										? t('knowledgeAiDataTable.view')
										: searchForm.objectType === 'TABLE'
										? t('knowledgeAiDataTable.table')
										: t('knowledgeAiDataTable.tablesAndViews')
								}}
							</p>
							<el-button type="primary" size="small" @click="handleSync"> {{ t('knowledgeAiDataTable.syncNow') }} </el-button>
						</div>
						<el-tree
							v-else
							ref="tableTreeRef"
							:data="treeData"
							:props="treeProps"
							node-key="id"
							:expand-on-click-node="false"
							:highlight-current="true"
							@node-click="handleNodeClick"
							class="bg-transparent compact-tree"
						>
							<template #default="{ data }">
								<div
									class="flex items-center w-full px-1.5 py-0.5 overflow-hidden transition-colors rounded hover:bg-gray-100 dark:hover:bg-gray-700"
								>
									<el-icon v-if="data.type === 'datasource'" class="mr-1.5 text-sm">
										<Folder />
									</el-icon>
									<el-icon v-else class="mr-1.5 text-sm">
										<View v-if="data.tableData?.objectType === 'VIEW'" />
										<Files v-else />
									</el-icon>
									<span class="flex-1 mr-1 overflow-hidden text-xs text-ellipsis whitespace-nowrap" :title="data.label">{{ data.label }}</span>
									<el-badge v-if="data.type === 'table' && data.fieldCount" :value="data.fieldCount" class="ml-auto" type="info" />
								</div>
							</template>
						</el-tree>
						<div v-if="loadingMore" class="py-3 text-center text-xs text-gray-400">{{ t('knowledgeAiDataTable.loading') }}</div>
						<div v-if="noMoreData && treeData.length > 0" class="py-3 text-center text-xs text-gray-400">
							{{ t('knowledgeAiDataTable.noMoreData') }}
						</div>
					</el-scrollbar>
				</div>

				<!-- 右侧字段详情组件 -->
				<TableFieldDetailPanel
					:selected-table="selectedTable"
					:table-style="tableStyle"
					:show-sync-button="treeData.length === 0"
					@sync="handleSync"
					@table-updated="handleTableUpdated"
					ref="fieldDetailRef"
				/>
			</div>
		</div>
	</div>
</template>

<script setup lang="ts" name="systemAiDataTable">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { type BasicTableProps, useTable } from '/@/hooks/table';
import { fetchList, delObjs, syncObj } from '/@/api/knowledge/aiDataTable';
import { useMessage, useMessageBox } from '/@/hooks/message';
import { getDatasourceList } from '/@/api/knowledge/aiDatasource';
import { useDebounceFn } from '@vueuse/core';
import type { ScrollbarDirection, ScrollbarInstance } from 'element-plus';
import { Folder, Files, View, FolderOpened } from '@element-plus/icons-vue';
import TableFieldDetailPanel from './tableFieldDetail.vue';

// 定义变量内容
const tableTreeRef = ref();
const fieldDetailRef = ref();
const tableScrollbarRef = ref<ScrollbarInstance>();
// 树形数据和选中状态
const treeData = ref<any[]>([]);
const selectedTable = ref<any>(null);
// 搜索表单
const searchForm = reactive({
	keyword: '',
	objectType: 'ALL' as 'ALL' | 'TABLE' | 'VIEW',
});
// 原始数据
const originalTableData = ref<any[]>([]);
const datasourceList = ref<any[]>([]);
// 数据源选择
const selectedDatasource = ref<string>('');
const datasourceOptions = ref<any[]>([]);
const loadingMore = ref(false);
const noMoreData = ref(false);
const tablePagination = reactive({
	current: 1,
	size: 200,
	total: 0,
});

// 树形结构配置
const treeProps = {
	children: 'children',
	label: 'label',
	disabled: 'disabled',
};

const state: BasicTableProps = reactive<BasicTableProps>({
	createdIsNeed: false,
	queryForm: {
		tableName: '',
		dsName: '',
	},
	pageList: fetchList,
});

// 加载数据源列表
const loadDatasourceList = async () => {
	try {
		const { data } = await getDatasourceList();
		datasourceList.value = data?.map((item: any) => item.name) || [];

		// 构建数据源选项
		datasourceOptions.value = [
			...datasourceList.value.map((name: string) => ({
				get label() {
					return name === 'master' ? t('knowledgeAiDataTable.defaultDataSourceMaster') : name;
				},
				value: name,
			})),
		];

		// 默认选中第一个数据源（不是"全部数据源"）
		if (datasourceList.value.length > 0) {
			selectedDatasource.value = datasourceList.value[0];
		}
	} catch {
		// Error handling
	}
};

//  table hook
const { tableStyle } = useTable(state);

const getTableQueryParams = (current = tablePagination.current) => {
	const tableName = searchForm.keyword.trim();
	return {
		current,
		size: tablePagination.size,
		...(selectedDatasource.value ? { dsName: selectedDatasource.value } : {}),
		...(tableName ? { tableName } : {}),
		...(searchForm.objectType !== 'ALL' ? { objectType: searchForm.objectType } : {}),
	};
};

// 获取数据表列表并构建树形结构
let tableRequestId = 0;
const buildTreeData = async (append = false) => {
	if (append) {
		if (loadingMore.value || noMoreData.value || state.loading) return;
		loadingMore.value = true;
	} else {
		state.loading = true;
	}

	const requestId = ++tableRequestId;
	try {
		const response = await fetchList({
			...getTableQueryParams(append ? tablePagination.current + 1 : 1),
		});

		if (requestId !== tableRequestId) return;
		const records = response.data?.records || [];
		tablePagination.current = Number(response.data?.current || (append ? tablePagination.current + 1 : 1));
		tablePagination.total = Number(response.data?.total) || 0;
		originalTableData.value = append ? [...originalTableData.value, ...records] : records;
		noMoreData.value = originalTableData.value.length >= tablePagination.total || records.length === 0;
		updateTreeData();
	} catch (err: any) {
		if (requestId !== tableRequestId) return;
		useMessage().error(err.msg || t('knowledgeAiDataTable.cannotLoadTablesAndViews'));
		if (!append) {
			originalTableData.value = [];
			treeData.value = [];
			tablePagination.current = 1;
			tablePagination.total = 0;
			noMoreData.value = true;
		}
	} finally {
		if (requestId === tableRequestId) {
			if (append) {
				loadingMore.value = false;
			} else {
				state.loading = false;
			}
		}
	}
};

// 更新树形数据结构
const updateTreeData = () => {
	const datasourceMap = new Map();

	// 将表添加到对应的数据源下
	originalTableData.value.forEach((table: any) => {
		const dsName = table.dsName || 'master';

		if (!datasourceMap.has(dsName)) {
			datasourceMap.set(dsName, {
				id: `ds_${dsName}`,
				get label() {
					return dsName === 'master' ? t('knowledgeAiDataTable.defaultDataSourceMaster') : dsName;
				},
				type: 'datasource',
				children: [],
			});
		}

		const tableNode = {
			id: `table_${table.tableId}`,
			label: `${table.tableName}${table.tableComment ? ` (${table.tableComment})` : ''}`,
			type: 'table',
			tableData: table,
			fieldCount: 0, // 字段数量，后续可以通过API获取
		};

		datasourceMap.get(dsName).children.push(tableNode);
	});

	// 如果选择了特定数据源，则只显示表，不显示数据源节点
	if (selectedDatasource.value) {
		const selectedDs = datasourceMap.get(selectedDatasource.value);
		treeData.value = selectedDs ? selectedDs.children : [];
	} else {
		treeData.value = Array.from(datasourceMap.values()).filter((ds) => ds.children.length > 0);
	}
};

// 树节点点击事件
const handleNodeClick = (data: any) => {
	if (data.type === 'table') {
		selectedTable.value = data.tableData;
	}
};

// 处理表更新事件（从子组件传来）
const handleTableUpdated = (table: any) => {
	// 更新原始数据中的对应表信息
	const tableIndex = originalTableData.value.findIndex((t) => t.tableId === table.tableId);
	if (tableIndex !== -1) {
		originalTableData.value[tableIndex].virtualComment = table.virtualComment;
	}
};

// 删除选中的表
const handleDeleteSelected = async () => {
	if (!selectedTable.value) return;

	try {
		await useMessageBox().confirm(t('knowledgeAiDataTable.removeTheSelectedAnalysisConfigurationsThisDoesNotDeleteTablesOrViews'));
		await delObjs([selectedTable.value.tableId]);
		useMessage().success(t('knowledgeAiDataTable.deleted'));
		selectedTable.value = null;
		await reloadTableData();
	} catch (err: any) {
		if (err !== 'cancel') {
			useMessage().error(err.msg || t('knowledgeAiDataTable.cannotDelete'));
		}
	}
};

// 同步数据表
const handleSync = async () => {
	// 验证是否选择了数据源
	if (!selectedDatasource.value) {
		useMessage().warning(t('knowledgeAiDataTable.selectADataSourceToSyncFirst'));
		return;
	}

	try {
		state.loading = true;
		await syncObj(selectedDatasource.value);
		await reloadTableData();
		useMessage().success(t('knowledgeAiDataTable.tablesAndViewsSynced'));
	} catch (err: any) {
		useMessage().error(err.msg || t('knowledgeAiDataTable.cannotSyncTablesAndViews'));
	} finally {
		state.loading = false;
	}
};

// 数据源选择变化处理
const handleDatasourceChange = () => {
	// 清空当前选中的表
	selectedTable.value = null;
	reloadTableData();
};

const handleObjectTypeChange = () => {
	selectedTable.value = null;
	void reloadTableData();
};

// 搜索过滤
const filterTableData = useDebounceFn(() => {
	selectedTable.value = null;
	reloadTableData();
}, 300);

const reloadTableData = async () => {
	originalTableData.value = [];
	treeData.value = [];
	tableScrollbarRef.value?.setScrollTop(0);
	tablePagination.current = 1;
	tablePagination.total = 0;
	noMoreData.value = false;
	loadingMore.value = false;
	await buildTreeData();
};

const loadNextPage = () => {
	void buildTreeData(true);
};

const handleTreeScroll = ({ scrollTop }: { scrollTop: number }) => {
	const wrapper = tableScrollbarRef.value?.wrapRef;
	if (!wrapper) return;

	if (wrapper.scrollHeight - scrollTop - wrapper.clientHeight < 120) {
		loadNextPage();
	}
};

const handleTreeEndReached = (direction: ScrollbarDirection) => {
	if (direction === 'bottom') {
		loadNextPage();
	}
};

// 刷新数据
const refreshData = async () => {
	await reloadTableData();
	// 如果有选中的表，通知子组件刷新字段信息
	if (selectedTable.value && fieldDetailRef.value) {
		await fieldDetailRef.value.refreshFieldList();
	}
};

// 页面加载时初始化数据
onMounted(async () => {
	const route = useRoute();
	await loadDatasourceList();

	// 如果 URL 带有数据源参数，则自动选中
	const dsNameFromQuery = route.query.dsName as string;
	if (dsNameFromQuery && datasourceList.value.includes(dsNameFromQuery)) {
		selectedDatasource.value = dsNameFromQuery;
	}

	await reloadTableData();
});

// 暴露方法给父组件
defineExpose({
	refreshData,
});
</script>
