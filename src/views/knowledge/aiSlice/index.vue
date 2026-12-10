<template>
	<div class="layout-padding">
		<div class="layout-padding-auto layout-padding-view">
			<el-row v-show="showSearch">
				<el-form :model="state.queryForm" ref="queryRef" :inline="true" @keyup.enter="getDataList">
					<el-form-item :label="t('knowledgeAiSlice.knowledgeBaseName')" prop="title">
						<el-select :placeholder="t('knowledgeAiSlice.selectAKnowledgeBase')" v-model="state.queryForm.datasetId">
							<el-option :key="index" :label="item.name" :value="item.id" v-for="(item, index) in datasetList">
								{{ item.name }}
							</el-option>
						</el-select>
					</el-form-item>

					<el-form-item :label="t('knowledgeAiSlice.fileName')" prop="name">
						<el-input :placeholder="t('knowledgeAiSlice.enterAFileName')" v-model="state.queryForm.name" />
					</el-form-item>
					<el-form-item :label="t('knowledgeAiSlice.content')" prop="content">
						<el-input :placeholder="t('knowledgeAiSlice.enterFileContent')" v-model="state.queryForm.content" />
					</el-form-item>
					<el-form-item :label="t('knowledgeAiSlice.trained')" prop="fileStatus">
						<el-radio-group v-model="state.queryForm.sliceStatus">
							<el-radio :key="index" :value="item.value" border v-for="(item, index) in yes_no_type">{{ item.label }} </el-radio>
						</el-radio-group>
					</el-form-item>
					<el-form-item>
						<el-button icon="search" type="primary" @click="getDataList"> {{ t('knowledgeAiSlice.search') }} </el-button>
						<el-button icon="Refresh" @click="resetQuery"> {{ t('knowledgeAiSlice.reset') }} </el-button>
					</el-form-item>
				</el-form>
			</el-row>

			<el-row>
				<div class="mb8" style="width: 100%">
					<right-toolbar
						v-model:showSearch="showSearch"
						:export="'knowledge_aiSlice_export'"
						@exportExcel="exportExcel"
						class="ml10 mr20"
						style="float: right"
						@queryTable="getDataList"
					></right-toolbar>
				</div>
			</el-row>

			<el-scrollbar>
				<div class="mx-4 grid grid-cols-1 gap-4 py-1 xl:grid-cols-2">
					<SliceCard
						v-for="slice in state.dataList"
						:key="slice.sliceId"
						:slice="slice"
						@open="openSliceDrawer(slice)"
						@retrain="handleRetrain(slice)"
						@delete="handleDelete([slice.sliceId])"
					/>
				</div>
			</el-scrollbar>

			<pagination @size-change="sizeChangeHandle" @current-change="currentChangeHandle" v-bind="state.pagination" />
		</div>

		<!-- 编辑、新增  -->
		<form-dialog ref="formDialogRef" @refresh="getDataList(false)" />
		<SliceMarkdownDrawer v-model="sliceDrawerVisible" :slice="selectedSlice" @saved="handleSliceSaved" />
	</div>
</template>

<script setup lang="ts" name="systemAiSlice">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { BasicTableProps, useTable } from '/@/hooks/table';
import { fetchList, delObjs, putObj, type SliceItem } from '/@/api/knowledge/aiSlice';
import { useMessage, useMessageBox } from '/@/hooks/message';
import { useDict } from '/@/hooks/dict';
import { fetchDataList } from '/@/api/knowledge/aiDataset';
import SliceCard from './components/SliceCard.vue';
import SliceMarkdownDrawer from './components/SliceMarkdownDrawer.vue';

// 引入组件
const FormDialog = defineAsyncComponent(() => import('./form.vue'));
// 定义查询字典
const { yes_no_type } = useDict('yes_no_type');
const route = useRoute();

// 定义变量内容
const formDialogRef = ref();
const selectedSlice = ref<SliceItem | null>(null);
const sliceDrawerVisible = ref(false);
// 搜索变量
const queryRef = ref();
const showSearch = ref(true);
// 多选变量
const selectObjs = ref([]) as any;

const datasetList = ref([]);
const getDatasetList = async () => {
	const { data } = await fetchDataList();
	datasetList.value = data;
};

const state: BasicTableProps = reactive<BasicTableProps>({
	queryForm: {},
	createdIsNeed: false,
	pageList: fetchList,
	pagination: {
		size: 8,
		pageSizes: [4, 8, 12, 16],
	},
});

//  table hook
const { getDataList, currentChangeHandle, sizeChangeHandle, downBlobFile } = useTable(state);

// 清空搜索条件
const resetQuery = () => {
	// 清空搜索条件
	queryRef.value?.resetFields();
	state.queryForm = {};
	// 清空多选
	selectObjs.value = [];
	getDataList();
};

// 导出excel
const exportExcel = () => {
	downBlobFile('/knowledge/aiSlice/export', { ...state.queryForm, ids: selectObjs.value }, 'aiSlice.xlsx');
};

const openSliceDrawer = (slice: SliceItem) => {
	selectedSlice.value = slice;
	sliceDrawerVisible.value = true;
};

const handleSliceSaved = () => {
	getDataList(false);
};

// 删除操作
const handleDelete = async (ids: string[]) => {
	try {
		await useMessageBox().confirm(t('knowledgeAiSlice.thisActionPermanentlyDeletesTheSelectedItems'));
	} catch {
		return;
	}

	try {
		await delObjs(ids);
		getDataList();
		useMessage().success(t('knowledgeAiSlice.deleted'));
	} catch (err: any) {
		useMessage().error(err.msg);
	}
};

// 重新训练操作
const handleRetrain = async (slice: any) => {
	try {
		await useMessageBox().confirm(t('knowledgeAiSlice.retrainThisChunk'));
	} catch {
		return;
	}

	try {
		await putObj({ ...slice, sliceStatus: '0' });
		useMessage().success(t('knowledgeAiSlice.retrainingSubmitted'));
		getDataList();
	} catch (err: any) {
		useMessage().error(err.msg);
	}
};

onMounted(async () => {
	if (route.query.documentId) {
		state.queryForm.documentId = route.query.documentId;
	}

	// 查询表格数据
	await getDataList();
	//  查询知识库列表
	getDatasetList();
});
</script>
