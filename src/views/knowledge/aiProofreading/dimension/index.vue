<template>
	<div class="layout-padding">
		<div class="layout-padding-auto layout-padding-view">
			<!-- 查询表单区域 -->
			<el-row v-show="showSearch">
				<el-form :model="queryForm" ref="queryRef" :inline="true" @keyup.enter="getDataList">
					<el-form-item :label="t('aiProofreading.dimensionName')" prop="name">
						<el-input v-model="queryForm.name" :placeholder="t('aiProofreading.enterADimensionName2')" clearable style="width: 200px" />
					</el-form-item>
					<el-form-item :label="t('aiProofreading.dimensionCode')" prop="code">
						<el-input v-model="queryForm.code" :placeholder="t('aiProofreading.enterADimensionCode2')" clearable style="width: 200px" />
					</el-form-item>
					<el-form-item :label="t('aiProofreading.status')" prop="dimensionStatus">
						<el-select v-model="queryForm.dimensionStatus" :placeholder="t('aiProofreading.selectAStatus')" clearable style="width: 120px">
							<el-option :label="t('aiProofreading.enable')" value="1" />
							<el-option :label="t('aiProofreading.disable')" value="0" />
						</el-select>
					</el-form-item>
					<el-form-item>
						<el-button icon="Search" type="primary" @click="getDataList">{{ t('aiProofreading.search') }}</el-button>
						<el-button icon="Refresh" @click="resetQuery">{{ t('aiProofreading.reset') }}</el-button>
					</el-form-item>
				</el-form>
			</el-row>

			<!-- 操作按钮区域 -->
			<el-row>
				<div class="mb8" style="width: 100%">
					<el-button icon="FolderAdd" type="primary" class="ml10" @click="formDialogRef.openDialog()" v-auth="'knowledge_dimension_add'">{{
						t('aiProofreading.add')
					}}</el-button>
					<el-button
						plain
						:disabled="!selectObjs.length"
						icon="Delete"
						type="primary"
						v-auth="'knowledge_dimension_del'"
						@click="handleDelete(selectObjs)"
						>{{ t('aiProofreading.delete') }}</el-button
					>
					<el-button class="ml10" @click="toggleExpandAll">
						{{ isExpandAll ? t('aiProofreading.collapseAll') : t('aiProofreading.expandAll') }}
					</el-button>
					<right-toolbar v-model:showSearch="showSearch" class="ml10 mr20" style="float: right" @queryTable="getDataList" />
				</div>
			</el-row>

			<!-- 树形数据表格 -->
			<el-table
				ref="tableRef"
				:data="filteredTreeData"
				v-loading="loading"
				border
				row-key="id"
				:default-expand-all="isExpandAll"
				:tree-props="{ children: 'children', hasChildren: 'hasChildren' }"
				:cell-style="tableStyle?.cellStyle"
				:header-cell-style="tableStyle?.headerCellStyle"
				@selection-change="selectionChangeHandle"
			>
				<el-table-column type="selection" width="50" align="center" />
				<el-table-column prop="name" :label="t('aiProofreading.dimensionName')" min-width="200" show-overflow-tooltip />
				<el-table-column prop="code" :label="t('aiProofreading.dimensionCode')" width="200" show-overflow-tooltip />
				<el-table-column prop="description" :label="t('aiProofreading.description')" min-width="200" show-overflow-tooltip />
				<el-table-column prop="weight" :label="t('aiProofreading.weight')" width="80" align="center" />
				<el-table-column prop="defaultEnabled" :label="t('aiProofreading.enableByDefault')" width="100" align="center">
					<template #default="scope">
						<el-tag :type="scope.row.defaultEnabled === 1 ? 'success' : 'info'" size="small">
							{{ scope.row.defaultEnabled === 1 ? t('aiProofreading.yes') : t('aiProofreading.no') }}
						</el-tag>
					</template>
				</el-table-column>
				<el-table-column :label="t('aiProofreading.actions')" width="280" fixed="right" align="center">
					<template #default="scope">
						<el-button icon="Plus" text type="primary" v-auth="'knowledge_dimension_add'" @click="handleAddChild(scope.row)">{{
							t('aiProofreading.add')
						}}</el-button>
						<el-button
							icon="EditPen"
							text
							type="primary"
							v-auth="'knowledge_dimension_edit'"
							@click="formDialogRef.openDialog(scope.row.dimensionId)"
							>{{ t('aiProofreading.edit') }}</el-button
						>
						<el-button
							v-if="!scope.row.children || scope.row.children.length === 0"
							icon="Document"
							text
							type="primary"
							v-auth="'knowledge_dimension_edit'"
							@click="handleEditPrompt(scope.row)"
							>{{ t('aiProofreading.prompt') }}</el-button
						>
						<el-button icon="Delete" text type="primary" v-auth="'knowledge_dimension_del'" @click="handleDelete([scope.row.dimensionId])">{{
							t('aiProofreading.delete')
						}}</el-button>
					</template>
				</el-table-column>
			</el-table>
		</div>

		<!-- 编辑、新增弹窗 -->
		<form-dialog ref="formDialogRef" :tree-data="treeData" @refresh="getDataList" />

		<!-- 提示词编辑对话框 -->
		<prompt-dialog ref="promptDialogRef" @refresh="getDataList" />
	</div>
</template>

<script setup lang="ts" name="aiProofreadCheckDimension">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { useMessage, useMessageBox } from '/@/hooks/message';
import { fetchProofreadDimensionTree, deleteDimension, type AiProofreadingApi } from '/@/api/knowledge/aiProofreading';
import { useTable } from '/@/hooks/table';

// 异步加载表单弹窗组件
const FormDialog = defineAsyncComponent(() => import('./form.vue'));
const PromptDialog = defineAsyncComponent(() => import('./promptDialog.vue'));

// 组件引用
const formDialogRef = ref();
const promptDialogRef = ref();
const queryRef = ref();
const tableRef = ref();

// 响应式数据
const showSearch = ref(true);
const loading = ref(false);
const treeData = ref<AiProofreadingApi.DimensionNode[]>([]);
const selectObjs = ref<string[]>([]);
const isExpandAll = ref(true);

// 查询表单
const queryForm = reactive({
	name: '',
	code: '',
	dimensionStatus: '',
});

// 表格样式
const { tableStyle } = useTable({ queryForm: {}, pageList: () => Promise.resolve({ data: { records: [] } }) });

// 过滤后的树形数据
const filteredTreeData = computed(() => {
	if (!queryForm.name && !queryForm.code && !queryForm.dimensionStatus) {
		return treeData.value;
	}
	return filterTree(treeData.value);
});

// 递归过滤树形数据
const filterTree = (nodes: AiProofreadingApi.DimensionNode[]): AiProofreadingApi.DimensionNode[] => {
	return nodes
		.map((node) => {
			const children = node.children ? filterTree(node.children) : [];
			const matchName = !queryForm.name || node.name?.includes(queryForm.name);
			const matchCode = !queryForm.code || node.code?.includes(queryForm.code);
			const matchStatus = !queryForm.dimensionStatus || node.dimensionStatus === queryForm.dimensionStatus;

			if ((matchName && matchCode && matchStatus) || children.length > 0) {
				return { ...node, children: children.length > 0 ? children : node.children };
			}
			return null;
		})
		.filter(Boolean) as AiProofreadingApi.DimensionNode[];
};

// 获取数据列表
const getDataList = async () => {
	loading.value = true;
	try {
		const response = await fetchProofreadDimensionTree();
		treeData.value = response?.data ?? [];
	} catch (error: any) {
		useMessage().error(error?.msg || t('aiProofreading.failedToLoadData'));
	} finally {
		loading.value = false;
	}
};

// 重置查询
const resetQuery = () => {
	queryRef.value?.resetFields();
	selectObjs.value = [];
	getDataList();
};

// 表格多选事件
const selectionChangeHandle = (objs: AiProofreadingApi.DimensionNode[]) => {
	selectObjs.value = objs.map(({ dimensionId }) => dimensionId).filter(Boolean) as string[];
};

// 切换展开/收起
const toggleExpandAll = () => {
	isExpandAll.value = !isExpandAll.value;
	const table = tableRef.value;
	if (!table) return;

	// 递归切换所有节点的展开状态
	const toggleNode = (data: AiProofreadingApi.DimensionNode[]) => {
		data.forEach((row) => {
			table.toggleRowExpansion(row, isExpandAll.value);
			if (row.children && row.children.length > 0) {
				toggleNode(row.children);
			}
		});
	};

	toggleNode(treeData.value);
};

// 新增子级
const handleAddChild = (row: AiProofreadingApi.DimensionNode) => {
	// 传递父级的 code，而不是 dimensionId
	formDialogRef.value.openDialog(undefined, row.code);
};

// 删除数据
const handleDelete = async (ids: string[]) => {
	if (!ids.length) {
		useMessage().warning(t('aiProofreading.selectDataToDelete'));
		return;
	}

	try {
		await useMessageBox().confirm(t('aiProofreading.thisPermanentlyDeletesTheSelectedDimensionsAndAllTheir'));
	} catch {
		return;
	}

	try {
		await deleteDimension(ids);
		getDataList();
		useMessage().success(t('aiProofreading.deleted'));
	} catch (err: any) {
		useMessage().error(err?.msg || t('aiProofreading.deleteFailed'));
	}
};

// 编辑提示词
const handleEditPrompt = (row: AiProofreadingApi.DimensionNode) => {
	promptDialogRef.value.openDialog(row.code, row.name);
};

// 初始化
onMounted(() => {
	getDataList();
});
</script>
