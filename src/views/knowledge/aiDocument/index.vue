<template>
	<div class="layout-padding">
		<div class="layout-padding-auto layout-padding-view">
			<el-row v-show="showSearch">
				<el-form :model="state.queryForm" ref="queryRef" :inline="true" @keyup.enter="getDataList">
					<el-form-item :label="t('knowledgeAiDocument.knowledgeBaseName')" prop="title">
						<el-select :placeholder="t('knowledgeAiDocument.selectAKnowledgeBase')" v-model="state.queryForm.datasetId">
							<el-option :key="index" :label="item.name" :value="item.id" v-for="(item, index) in datasetList">
								{{ item.name }}
							</el-option>
						</el-select>
					</el-form-item>
					<el-form-item :label="t('knowledgeAiDocument.chunkStatus')" prop="sliceStatus">
						<el-select :placeholder="t('knowledgeAiDocument.selectAStatus')" v-model="state.queryForm.sliceStatus">
							<el-option :key="item.value" :label="item.label" :value="item.value" v-for="item in slice_status">
								{{ item.label }}
							</el-option>
						</el-select>
					</el-form-item>
					<el-form-item :label="t('knowledgeAiDocument.summaryStatus')" prop="summaryStatus">
						<el-select :placeholder="t('knowledgeAiDocument.selectAStatus')" v-model="state.queryForm.summaryStatus">
							<el-option :key="item.value" :label="item.label" :value="item.value" v-for="item in summary_status">
								{{ item.label }}
							</el-option>
						</el-select>
					</el-form-item>
					<el-form-item :label="t('knowledgeAiDocument.fileName')" prop="name">
						<el-input :placeholder="t('knowledgeAiDocument.enterAFileName')" v-model="state.queryForm.name" />
					</el-form-item>
					<el-form-item :label="t('knowledgeAiDocument.fileSource')" prop="sourceType">
						<el-select :placeholder="t('knowledgeAiDocument.selectAStatus')" v-model="state.queryForm.sourceType">
							<el-option :key="item.value" :label="item.label" :value="item.value" v-for="item in source_type">
								{{ item.label }}
							</el-option>
						</el-select>
					</el-form-item>
					<el-form-item :label="t('knowledgeAiDocument.documentTags')" prop="tags" v-if="showTagFilter">
						<el-select
							:placeholder="t('knowledgeAiDocument.selectTags')"
							v-model="state.queryForm.tags"
							multiple
							clearable
							collapse-tags
							collapse-tags-tooltip
						>
							<el-option :key="tag" :label="tag" :value="tag" v-for="tag in availableTags">
								{{ tag }}
							</el-option>
						</el-select>
					</el-form-item>
					<el-form-item>
						<el-button icon="search" type="primary" @click="getDataList"> {{ t('knowledgeAiDocument.search') }} </el-button>
						<el-button icon="Refresh" @click="resetQuery"> {{ t('knowledgeAiDocument.reset') }} </el-button>
					</el-form-item>
				</el-form>
			</el-row>
			<el-row>
				<div class="mb8" style="width: 100%">
					<el-button icon="folder-add" type="primary" class="ml10" @click="formDialogRef.openDialog()" v-auth="'knowledge_aiDocument_add'">
						{{ t('knowledgeAiDocument.add2') }}
					</el-button>
					<el-button plain :disabled="multiple" icon="Delete" type="primary" v-auth="'knowledge_aiDocument_del'" @click="handleDelete(selectObjs)">
						{{ t('knowledgeAiDocument.delete') }}
					</el-button>
					<right-toolbar
						v-model:showSearch="showSearch"
						:export="'knowledge_aiDocument_export'"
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
				@row-dblclick="go2slice"
				:cell-style="getTableCellStyle"
				:header-cell-style="getTableHeaderCellStyle"
				@selection-change="selectionChangHandle"
				@sort-change="sortChangeHandle"
			>
				<el-table-column type="selection" width="40" align="center" />
				<el-table-column type="index" label="#" width="50" />
				<el-table-column prop="name" :label="t('knowledgeAiDocument.name')" width="320" align="left" header-align="left" show-overflow-tooltip />
				<el-table-column prop="sourceType" :label="t('knowledgeAiDocument.fileSource')" min-width="100" show-overflow-tooltip>
					<template #default="scope">
						<dict-tag :options="source_type" :value="scope.row.sourceType"></dict-tag>
					</template>
				</el-table-column>
				<el-table-column prop="sliceCount" :label="t('knowledgeAiDocument.chunkCount')" min-width="100" show-overflow-tooltip />
				<el-table-column prop="hitCount" :label="t('knowledgeAiDocument.hitCount')" min-width="100" show-overflow-tooltip />
				<el-table-column prop="fileStatus" min-width="120" show-overflow-tooltip>
					<template #header>
						{{ t('knowledgeAiDocument.chunkingResult') }} <tip :content="t('knowledgeAiDocument.selectTheFailedTagToViewTheFailureReason')" />
					</template>
					<template #default="scope">
						<template v-if="scope.row.sliceStatus === '9'">
							<el-tooltip placement="top">
								<template #content>{{ scope.row.sliceFailReason }}</template>
								<dict-tag :options="slice_status" :value="scope.row.sliceStatus" />
							</el-tooltip>
						</template>
						<template v-else>
							<dict-tag :options="slice_status" :value="scope.row.sliceStatus" />
						</template>
					</template>
				</el-table-column>
				<el-table-column prop="successSliceCount" min-width="140" show-overflow-tooltip>
					<template #header>
						{{ t('knowledgeAiDocument.overallProgress') }}
						<tip :content="t('knowledgeAiDocument.progressEqualsTheNumberOfEmbeddedChunksDividedByTheTotalNumber')" />
					</template>
					<template #default="scope">
						<div class="flex items-center justify-center gap-2">
							<!-- 进度显示 -->
							<template v-if="scope.row.sliceCount && scope.row.sliceCount > 0">
								<template v-if="scope.row.successSliceCount === scope.row.sliceCount"> {{ t('knowledgeAiDocument.completed') }} </template>
								<template v-else> {{ Math.round((scope.row.successSliceCount / scope.row.sliceCount) * 100) }}% </template>
							</template>
							<template v-else>0%</template>

							<!-- 历史记录图标 -->
							<el-popover v-if="scope.row.processStage" placement="left" :width="200" trigger="click">
								<template #reference>
									<el-button :icon="Clock" link type="primary" size="small" />
								</template>
								<div class="process-stage-timeline">
									<div class="flex items-center justify-between mb-3 text-sm font-medium">
										<span> {{ t('knowledgeAiDocument.processingStage') }} </span>
										<span class="text-xs text-gray-500">
											{{ t('knowledgeAiDocument.totalTime') }} {{ getTotalDuration(scope.row.processStage) }}</span
										>
									</div>
									<el-timeline>
										<el-timeline-item
											v-for="(stage, idx) in parseProcessStage(scope.row.processStage)"
											:key="idx"
											:type="stage.success ? 'success' : 'danger'"
											:hollow="true"
											:timestamp="stage.duration + 'ms'"
											placement="top"
										>
											{{ getStageLabel(stage.stage) }}
											<el-tag v-if="!stage.success" type="danger" size="small" class="ml-2"> {{ t('knowledgeAiDocument.failed') }} </el-tag>
										</el-timeline-item>
									</el-timeline>
								</div>
							</el-popover>
						</div>
					</template>
				</el-table-column>
				<el-table-column :label="t('knowledgeAiDocument.actions')" width="220">
					<template #default="scope">
						<document-row-actions
							:row="scope.row"
							@view-graph="viewKnowledgeGraph"
							@edit-qa="openManualQaEdit"
							@view-document="viewDocument"
							@retry="retry2slice"
							@view-slices="go2slice"
							@edit-tags="openTagDrawer"
							@edit-visibility="openRoleVisibility"
							@delete-row="handleRowDelete"
						/>
					</template>
				</el-table-column>
			</el-table>
			<pagination @size-change="sizeChangeHandle" @current-change="currentChangeHandle" v-bind="state.pagination" />
		</div>

		<!-- 编辑、新增  -->
		<form-dialog ref="formDialogRef" @refresh="getDataList(false)" />

		<!-- 文档查看抽屉 -->
		<document-drawer v-model="documentDrawerVisible" :document-id="selectedDocumentId" />

		<!-- 知识图谱抽屉 -->
		<graph-drawer v-model="graphDrawerVisible" :document-id="selectedGraphDocumentId" :document-name="selectedGraphDocumentName" />

		<!-- 标签编辑抽屉 -->
		<tag-drawer v-model="tagDrawerVisible" :document-id="selectedTagDocumentId" @refresh="getDataList" />

		<!-- 文档检索可见范围抽屉 -->
		<role-visibility-drawer v-model="roleVisibilityDrawerVisible" :document-id="selectedRoleVisibilityDocumentId" @saved="getDataList(false)" />

		<!-- 手动问答编辑弹窗 -->
		<manual-qa-edit-dialog ref="manualQaEditRef" @success="getDataList" />
	</div>
</template>

<script setup lang="ts" name="systemAiDocument">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { BasicTableProps, useTable } from '/@/hooks/table';
import { fetchList, delObjs, retrySlice } from '/@/api/knowledge/aiDocument';
import { useMessage, useMessageBox } from '/@/hooks/message';
import { useDict } from '/@/hooks/dict';
import { fetchDataList, getDetails as getDatasetDetails } from '/@/api/knowledge/aiDataset';
import DocumentDrawer from '../aiSlice/components/DocumentDrawer.vue';
import GraphDrawer from './sources/KnowledgeGraphDrawer.vue';
import TagDrawer from './tagDrawer.vue';
import DocumentRowActions from './DocumentRowActions.vue';
import RoleVisibilityDrawer from './RoleVisibilityDrawer.vue';
import ManualQaEditDialog from './sources/ManualQaEditDialog.vue';
import { Clock } from '@element-plus/icons-vue';

const route = useRoute();

// 引入组件
const FormDialog = defineAsyncComponent(() => import('./form.vue'));
// 定义查询字典
const { source_type, slice_status, summary_status } = useDict('yes_no_type', 'source_type', 'slice_status', 'summary_status');
const router = useRouter();

// 定义变量内容
const formDialogRef = ref();
const manualQaEditRef = ref();
// 搜索变量
const queryRef = ref();
const showSearch = ref(true);
// 多选变量
const selectObjs = ref([]) as any;
const multiple = ref(true);

// Dataset info for tag filtering
const selectedDatasetInfo = ref<any>(null);
const availableTags = computed(() => {
	return selectedDatasetInfo.value?.tags || [];
});
const showTagFilter = computed(() => {
	return selectedDatasetInfo.value?.aiTagFlag === '1' && availableTags.value.length > 0;
});

const state: BasicTableProps = reactive<BasicTableProps>({
	createdIsNeed: false,
	queryForm: {},
	pageList: fetchList,
});

//  table hook
const { getDataList, currentChangeHandle, sizeChangeHandle, sortChangeHandle, downBlobFile, tableStyle } = useTable(state);

const getTableCellStyle = ({ column }: { column: { property?: string } }) =>
	column.property === 'name' ? Object.assign({}, tableStyle.cellStyle, { textAlign: 'left' }) : tableStyle.cellStyle;

const getTableHeaderCellStyle = ({ column }: { column: { property?: string } }) =>
	column.property === 'name' ? Object.assign({}, tableStyle.headerCellStyle, { textAlign: 'left' }) : tableStyle.headerCellStyle;

// 清空搜索条件
const resetQuery = () => {
	// 清空搜索条件
	queryRef.value?.resetFields();
	state.queryForm = {};
	// 清空数据集信息
	selectedDatasetInfo.value = null;
	// 清空多选
	selectObjs.value = [];
	getDataList();
};

// 导出excel
const exportExcel = () => {
	downBlobFile('/knowledge/aiDocument/export', { ...state.queryForm, ids: selectObjs.value }, 'aiDocument.xlsx');
};

// 多选事件
const selectionChangHandle = (objs: { id: string }[]) => {
	selectObjs.value = objs.map(({ id }) => id);
	multiple.value = !objs.length;
};

// 删除操作
const handleDelete = async (ids: string[]) => {
	try {
		await useMessageBox().confirm(t('knowledgeAiDocument.thisActionPermanentlyDeletesTheSelectedItems'));
	} catch {
		return;
	}

	try {
		await delObjs(ids);
		getDataList();
		useMessage().success(t('knowledgeAiDocument.deleted2'));
	} catch (err: any) {
		useMessage().error(err.msg);
	}
};

const handleRowDelete = (document: { id: string }) => handleDelete([document.id]);

const datasetList = ref<Array<{ id: string; name: string }>>([]);
/**
 * 获取知识库列表数据
 * 通过API调用获取所有可用的知识库
 */
const getDatasetList = async () => {
	const { data } = await fetchDataList();
	datasetList.value = data;
};

// Watch dataset selection to load tag info
watch(
	() => state.queryForm.datasetId,
	async (newDatasetId) => {
		// Clear tags when dataset changes
		state.queryForm.tags = undefined;

		if (!newDatasetId) {
			selectedDatasetInfo.value = null;
			return;
		}

		try {
			const res = await getDatasetDetails({ id: newDatasetId });
			selectedDatasetInfo.value = res.data;
		} catch (error) {
			console.error('Failed to load dataset details:', error);
			selectedDatasetInfo.value = null;
		}
	},
	{ immediate: false }
);

onMounted(async () => {
	await getDatasetList();
	if (route.query.datasetId) {
		state.queryForm.datasetId = route.query.datasetId;

		// Load dataset details for tag filtering
		try {
			const res = await getDatasetDetails({ id: route.query.datasetId });
			selectedDatasetInfo.value = res.data;
		} catch (error) {
			console.error('Failed to load dataset details:', error);
		}
	}

	// 查询表格数据
	await getDataList();
});

/**
 * 重新执行文档切片
 * @param document 需要重新切片的文档对象
 */
const retry2slice = async (document: any) => {
	try {
		await useMessageBox().confirm(t('knowledgeAiDocument.ifTheKnowledgeBaseDoesNotExistThisDeletesTheDocumentAnd'));
	} catch {
		return;
	}

	try {
		const result = await retrySlice(document);
		if (result?.data === true) {
			useMessage().success(result.msg || t('knowledgeAiDocument.theKnowledgeBaseDoesNotExistTheDocumentAndItsChunksWere'));
			await getDataList();
			return;
		}
		useMessage().success(result?.msg || t('knowledgeAiDocument.chunkingSubmittedRefreshTheListLater'));
	} catch (err: any) {
		useMessage().error(err.msg);
	}
};

// 文档查看抽屉
const documentDrawerVisible = ref(false);
const selectedDocumentId = ref('');

// 知识图谱抽屉
const graphDrawerVisible = ref(false);
const selectedGraphDocumentId = ref('');
const selectedGraphDocumentName = ref('');

// 标签编辑抽屉
const tagDrawerVisible = ref(false);
const selectedTagDocumentId = ref('');

// 文档检索可见范围抽屉
const roleVisibilityDrawerVisible = shallowRef(false);
const selectedRoleVisibilityDocumentId = shallowRef<string | number>('');

/**
 * 跳转到文档切片页面
 * @param document 要查看/编辑切片的文档对象
 */
const go2slice = (document: any) => {
	router.push({
		path: '/knowledge/aiSlice/index',
		query: {
			documentId: document.id,
		},
	});
};

/**
 * 查看完整文档
 * @param document 要查看的文档对象
 */
const viewDocument = (document: any) => {
	// 只有切片成功的文档才能查看
	if (document.sliceStatus !== '1') {
		useMessage().warning(t('knowledgeAiDocument.onlyDocumentsWithSuccessfulChunkingCanBeViewed'));
		return;
	}

	selectedDocumentId.value = document.id;
	documentDrawerVisible.value = true;
};

/**
 * 查看知识图谱
 * @param document 要查看图谱的文档对象
 */
const viewKnowledgeGraph = (document: any) => {
	// 只有切片成功的文档才能查看图谱
	if (document.sliceStatus !== '1') {
		useMessage().warning(t('knowledgeAiDocument.onlyDocumentsWithSuccessfulChunkingHaveAViewableKnowledgeGraph'));
		return;
	}

	selectedGraphDocumentId.value = document.id;
	selectedGraphDocumentName.value = document.name;
	graphDrawerVisible.value = true;
};

/**
 * 打开标签编辑抽屉
 * @param document 要编辑标签的文档对象
 */
const openTagDrawer = (document: any) => {
	selectedTagDocumentId.value = document.id;
	tagDrawerVisible.value = true;
};

/**
 * 打开文档检索可见范围抽屉
 * @param document 要设置可见范围的文档对象
 */
const openRoleVisibility = (document: { id: string | number }) => {
	selectedRoleVisibilityDocumentId.value = document.id;
	roleVisibilityDrawerVisible.value = true;
};

/**
 * 打开手动问答编辑弹窗
 * @param document 要编辑的问答文档对象
 */
const openManualQaEdit = (document: any) => {
	manualQaEditRef.value?.open(document.id);
};

// ==================== 处理阶段时间线相关 ====================

/** 阶段名称中文映射 */
const stageLabels = computed<Record<string, string>>(() => ({
	ingest: t('knowledgeAiDocument.receivingFile'),
	parse: t('knowledgeAiDocument.parsingDocument'),
	applyResult: t('knowledgeAiDocument.applyingResults'),
	chunk: t('knowledgeAiDocument.chunkingDocument'),
	createQaSlices: t('knowledgeAiDocument.creatingQAChunks'),
	embed: t('knowledgeAiDocument.embedding'),
	summary: t('knowledgeAiDocument.generatingSummary'),
	tag: t('knowledgeAiDocument.generatingTags'),
	updateSlice: t('knowledgeAiDocument.updatingChunks'),
}));

/**
 * 解析处理阶段JSON
 * @param json JSON字符串
 */
const parseProcessStage = (json: string) => {
	if (!json) return [];
	try {
		return JSON.parse(json);
	} catch {
		return [];
	}
};

/**
 * 获取阶段中文标签
 * @param stage 阶段英文名
 */
const getStageLabel = (stage: string) => {
	return stageLabels.value[stage] || stage;
};

/**
 * 获取总耗时（格式化）
 * @param json JSON字符串
 */
const getTotalDuration = (json: string) => {
	const stages = parseProcessStage(json);
	if (!stages.length) return '0s';
	const total = stages.reduce((sum: number, s: any) => sum + (s.duration || 0), 0);
	return (total / 1000).toFixed(2) + 's';
};
</script>
