<template>
	<div class="layout-padding">
		<div class="layout-padding-auto layout-padding-view">
			<el-row v-show="showSearch">
				<el-form :model="state.queryForm" ref="queryRef" :inline="true" @keyup.enter="getDataList">
					<el-form-item :label="t('knowledgeAiEmbedStore.name')" prop="name">
						<el-input :placeholder="t('knowledgeAiEmbedStore.enterAName')" v-model="state.queryForm.name" />
					</el-form-item>
					<el-form-item :label="t('knowledgeAiEmbedStore.type')" prop="storeType">
						<el-select v-model="state.queryForm.storeType" :placeholder="t('knowledgeAiEmbedStore.selectAType')">
							<el-option :label="item.label" :value="item.value" v-for="(item, index) in supportedStoreTypes" :key="index"></el-option>
						</el-select>
					</el-form-item>
					<el-form-item>
						<el-button icon="search" type="primary" @click="getDataList"> {{ t('knowledgeAiEmbedStore.search') }} </el-button>
						<el-button icon="Refresh" @click="resetQuery"> {{ t('knowledgeAiEmbedStore.reset') }} </el-button>
					</el-form-item>
				</el-form>
			</el-row>
			<el-row>
				<div class="mb8" style="width: 100%">
					<el-button icon="folder-add" type="primary" class="ml10" @click="formDialogRef.openDialog()" v-auth="'knowledge_aiEmbedStore_add'">
						{{ t('knowledgeAiEmbedStore.add2') }}
					</el-button>
					<el-button plain :disabled="multiple" icon="Delete" type="primary" v-auth="'knowledge_aiEmbedStore_del'" @click="handleDelete(selectObjs)">
						{{ t('knowledgeAiEmbedStore.delete') }}
					</el-button>
					<right-toolbar
						v-model:showSearch="showSearch"
						:export="'knowledge_aiEmbedStore_export'"
						@exportExcel="exportExcel"
						class="ml10 mr20"
						style="float: right"
						@queryTable="getDataList"
					></right-toolbar>
				</div>
			</el-row>
			<el-table
				:data="state.dataList"
				v-loading="state.loading"
				border
				:cell-style="tableStyle.cellStyle"
				:header-cell-style="tableStyle.headerCellStyle"
				@selection-change="selectionChangHandle"
				@sort-change="sortChangeHandle"
			>
				<el-table-column type="selection" width="40" align="center" />
				<el-table-column type="index" label="#" width="40" align="center" />
				<el-table-column prop="name" :label="t('knowledgeAiEmbedStore.name')" show-overflow-tooltip align="center" />
				<el-table-column prop="storeType" :label="t('knowledgeAiEmbedStore.type')" show-overflow-tooltip align="center">
					<template #default="scope">
						<dict-tag :options="embed_store_type" :value="scope.row.storeType"></dict-tag>
					</template>
				</el-table-column>
				<el-table-column prop="createTime" :label="t('knowledgeAiEmbedStore.createdAt')" show-overflow-tooltip align="center" />
				<el-table-column prop="defaultStore" :label="t('knowledgeAiEmbedStore.defaultVectorStore')" align="center">
					<template #default="scope">
						<el-switch v-model="scope.row.defaultStore" @change="changeSwitch(scope.row)" active-value="1" inactive-value="0"></el-switch>
					</template>
				</el-table-column>
				<el-table-column :label="t('knowledgeAiEmbedStore.actions')" width="150" align="center">
					<template #default="scope">
						<el-button
							icon="edit-pen"
							text
							type="primary"
							v-auth="'knowledge_aiEmbedStore_edit'"
							@click="formDialogRef.openDialog(scope.row.storeId)"
						>
							{{ t('knowledgeAiEmbedStore.edit') }}
						</el-button>
						<el-button icon="delete" text type="primary" v-auth="'knowledge_aiEmbedStore_del'" @click="handleDelete([scope.row.storeId])">
							{{ t('knowledgeAiEmbedStore.delete') }}
						</el-button>
					</template>
				</el-table-column>
			</el-table>
			<pagination @size-change="sizeChangeHandle" @current-change="currentChangeHandle" v-bind="state.pagination" />
		</div>

		<!-- 编辑、新增  -->
		<form-dialog ref="formDialogRef" @refresh="getDataList(false)" />
	</div>
</template>

<script setup lang="ts" name="systemAiEmbedStore">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { BasicTableProps, useTable } from '/@/hooks/table';
import { fetchList, delObjs, putObj } from '/@/api/knowledge/aiEmbedStore';
import { useMessage, useMessageBox } from '/@/hooks/message';
import { useDict } from '/@/hooks/dict';

// 定义AiEmbedStore接口
interface AiEmbedStore {
	storeId: string;
	name: string;
	storeType: string;
	defaultStore: string;
}

// 引入组件
const FormDialog = defineAsyncComponent(() => import('./form.vue'));
// 定义查询字典

const { embed_store_type } = useDict('embed_store_type');
const supportedStoreTypes = computed(() => embed_store_type.value.filter((item) => item.value !== 'seekdb'));
// 定义变量内容
const formDialogRef = ref();
// 搜索变量
const queryRef = ref();
const showSearch = ref(true);
// 多选变量
const selectObjs = ref([]) as any;
const multiple = ref(true);

const state: BasicTableProps = reactive<BasicTableProps>({
	queryForm: {},
	pageList: fetchList,
});

//  table hook
const { getDataList, currentChangeHandle, sizeChangeHandle, sortChangeHandle, downBlobFile, tableStyle } = useTable(state);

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
	downBlobFile('/knowledge/aiEmbedStore/export', { ...state.queryForm, ids: selectObjs.value }, 'aiEmbedStore.xlsx');
};

// 多选事件
const selectionChangHandle = (objs: { storeId: string }[]) => {
	selectObjs.value = objs.map(({ storeId }) => storeId);
	multiple.value = !objs.length;
};

// 删除操作
const handleDelete = async (ids: string[]) => {
	try {
		await useMessageBox().confirm(t('knowledgeAiEmbedStore.thisActionPermanentlyDeletesTheSelectedItems'));
	} catch {
		return;
	}

	try {
		await delObjs(ids);
		getDataList();
		useMessage().success(t('knowledgeAiEmbedStore.deleted'));
	} catch (err: any) {
		useMessage().error(err.msg);
	}
};

// 切换默认向量库
const changeSwitch = async (row: AiEmbedStore) => {
	try {
		await putObj({
			storeId: row.storeId,
			defaultStore: row.defaultStore,
		});
		useMessage().success(t('knowledgeAiEmbedStore.updated'));
		await getDataList();
	} catch (error) {
		useMessage().error(t('knowledgeAiEmbedStore.cannotUpdate'));
	}
};
</script>
