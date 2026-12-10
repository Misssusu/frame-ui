<template>
	<div class="layout-padding">
		<div class="layout-padding-auto layout-padding-view proofread-history">
			<header class="history-heading">
				<div>
					<h1>{{ t('aiProofreading.proofreadingHistory') }}</h1>
					<p>{{ t('aiProofreading.viewSearchAndManageProofreadingTasks') }}</p>
				</div>
			</header>

			<ProofreadHistorySummary
				:total="historyStats.total"
				:completed="historyStats.completed"
				:error="historyStats.error"
				:in-progress="historyStats.inProgress"
			/>

			<el-row class="history-search-row ml10">
				<el-form v-show="showSearch" ref="queryRef" :inline="true" :model="state.queryForm" @keyup.enter="getDataList">
					<el-form-item :label="t('aiProofreading.fileName')" prop="fileName">
						<el-input v-model="state.queryForm.fileName" :placeholder="t('aiProofreading.enterAFileName')" clearable style="max-width: 180px" />
					</el-form-item>
					<el-form-item :label="t('aiProofreading.taskStatus')" prop="jobStatus">
						<el-select v-model="state.queryForm.jobStatus" :placeholder="t('aiProofreading.selectAStatus')" clearable style="max-width: 150px">
							<el-option :label="t('aiProofreading.allStatuses')" value="" />
							<el-option :label="t('aiProofreading.inProgress')" value="1" />
							<el-option :label="t('aiProofreading.completed')" value="2" />
							<el-option :label="t('aiProofreading.taskError')" value="3" />
						</el-select>
					</el-form-item>
					<el-form-item>
						<el-button type="primary" icon="search" @click="getDataList">{{ t('aiProofreading.search') }}</el-button>
						<el-button icon="Refresh" @click="resetQuery">{{ t('aiProofreading.reset') }}</el-button>
					</el-form-item>
				</el-form>

				<right-toolbar
					v-model:showSearch="showSearch"
					:export="'sys_proofread_export'"
					class="history-right-toolbar ml10"
					@exportExcel="exportExcel"
					@queryTable="handleRefresh"
				></right-toolbar>
			</el-row>

			<section class="history-table-shell">
				<el-table
					:data="state.dataList"
					v-loading="state.loading"
					class="history-table"
					style="width: 100%"
					row-key="id"
					:cell-style="tableStyle?.cellStyle"
					:header-cell-style="tableStyle?.headerCellStyle"
				>
					<el-table-column :label="t('aiProofreading.number')" type="index" width="60" align="center" />
					<el-table-column :label="t('aiProofreading.taskId2')" prop="id" width="120" show-overflow-tooltip align="center" />
					<el-table-column :label="t('aiProofreading.fileName')" prop="fileName" min-width="200" show-overflow-tooltip>
						<template #default="scope">
							<span class="history-file-name">{{ scope.row.fileName }}</span>
						</template>
					</el-table-column>
					<el-table-column :label="t('aiProofreading.status')" prop="jobStatus" width="100" align="center">
						<template #default="scope">
							<el-tag :type="getStatusType(scope.row.jobStatus)" effect="plain" size="small">
								{{ getStatusLabel(scope.row.jobStatus) }}
							</el-tag>
						</template>
					</el-table-column>
					<el-table-column :label="t('aiProofreading.createdBy')" prop="createBy" width="120" show-overflow-tooltip />
					<el-table-column :label="t('aiProofreading.createdAt')" prop="createTime" width="160" show-overflow-tooltip>
						<template #default="scope">{{ parseTime(scope.row.createTime) }}</template>
					</el-table-column>
					<el-table-column :label="t('aiProofreading.completedAt')" prop="finishTime" width="160" show-overflow-tooltip>
						<template #default="scope">{{ parseTime(scope.row.finishTime) }}</template>
					</el-table-column>
					<el-table-column :label="t('aiProofreading.updatedAt')" prop="updateTime" width="160" show-overflow-tooltip>
						<template #default="scope">{{ parseTime(scope.row.updateTime) }}</template>
					</el-table-column>
					<el-table-column :label="t('aiProofreading.errorDetails')" prop="error" min-width="150" show-overflow-tooltip />
					<el-table-column :label="t('aiProofreading.actions')" width="160" fixed="right" align="center">
						<template #default="scope">
							<el-button
								icon="View"
								@click="handleView(scope.row)"
								text
								type="primary"
								:loading="viewingId === String(scope.row.id)"
								:disabled="String(scope.row.jobStatus) !== '2'"
								>{{ t('aiProofreading.view') }}</el-button
							>
							<el-button icon="Delete" @click="handleDelete([scope.row.id])" text type="primary" v-auth="'knowledge_proofreadJob_del'">{{
								t('aiProofreading.delete')
							}}</el-button>
						</template>
					</el-table-column>
				</el-table>
			</section>

			<!-- 分页组件 -->
			<pagination @current-change="currentChangeHandle" @size-change="sizeChangeHandle" v-bind="state.pagination" />
		</div>
	</div>
</template>

<script lang="ts" setup name="aiProofreadingHistory">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { BasicTableProps, useTable } from '/@/hooks/table';
import { fetchProofreadHistoryPage, deleteProofreadJob } from '/@/api/knowledge/aiProofreading';
import { useRouter } from 'vue-router';
import { useMessage, useMessageBox } from '/@/hooks/message';
import ProofreadHistorySummary from './components/ProofreadHistorySummary.vue';

// 定义变量
const router = useRouter();
const queryRef = ref();
const showSearch = ref(true);
const viewingId = ref('');

// 统计数据
const historyStats = reactive({
	total: 0,
	inProgress: 0,
	completed: 0,
	error: 0,
});

// 状态映射
const statusLabelMap: Record<string, string> = {
	get '1'() {
		return t('aiProofreading.inProgress');
	},
	get '2'() {
		return t('aiProofreading.completed');
	},
	get '3'() {
		return t('aiProofreading.taskError');
	},
};

// Table hook
const state: BasicTableProps = reactive<BasicTableProps>({
	queryForm: {
		fileName: '',
		jobStatus: '',
	},
	pageList: fetchProofreadHistoryPage,
});

const { getDataList, currentChangeHandle, sizeChangeHandle, downBlobFile, tableStyle } = useTable(state);

// 获取统计数据
const fetchStats = async () => {
	try {
		// 并行获取各状态的统计数据
		const [allRes, inProgressRes, completedRes, errorRes] = await Promise.all([
			fetchProofreadHistoryPage({ current: 1, size: 1 }),
			fetchProofreadHistoryPage({ current: 1, size: 1, jobStatus: '1' }),
			fetchProofreadHistoryPage({ current: 1, size: 1, jobStatus: '2' }),
			fetchProofreadHistoryPage({ current: 1, size: 1, jobStatus: '3' }),
		]);

		historyStats.total = Number(allRes.data?.total) || 0;
		historyStats.inProgress = Number(inProgressRes.data?.total) || 0;
		historyStats.completed = Number(completedRes.data?.total) || 0;
		historyStats.error = Number(errorRes.data?.total) || 0;
	} catch (error) {
		historyStats.total = 0;
		historyStats.inProgress = 0;
		historyStats.completed = 0;
		historyStats.error = 0;
	}
};

// 获取状态标签
const getStatusLabel = (status?: string | number) => {
	const key = String(status ?? '');
	return statusLabelMap[key] || t('aiProofreading.unknown');
};

// 获取状态类型（Element Plus Tag type）
const getStatusType = (status?: string | number) => {
	const key = String(status ?? '');
	if (key === '2' || key === '1') return 'primary';
	if (key === '3') return 'danger';
	return 'info';
};

// 重置查询
const resetQuery = () => {
	queryRef.value.resetFields();
	getDataList();
};

// 刷新列表
const handleRefresh = () => {
	getDataList();
	fetchStats();
	useMessage().success(t('aiProofreading.refreshed'));
};

// 导出Excel
const exportExcel = () => {
	downBlobFile('/admin/aiProofreadCheckJob/export', state.queryForm, 'proofread-history.xlsx');
};

// 查看详情（跳转到编辑页）
const handleView = async (record: any) => {
	try {
		// 验证并标准化 jobId
		const jobId = record.id;

		viewingId.value = jobId;

		// 跳转到校对页面，携带jobId参数
		await router.push({
			path: '/knowledge/aiProofreading',
			query: { jobId, fromHistory: '1' },
		});
	} catch (error: any) {
		useMessage().error(error?.message || t('aiProofreading.invalidTaskIdFormat'));
		viewingId.value = '';
	}
};

// 删除任务
const handleDelete = async (ids: (string | number)[]) => {
	try {
		await useMessageBox().confirm(t('aiProofreading.thisPermanentlyDeletesTheProofreadingTaskAndAllIts'));
	} catch {
		return;
	}

	try {
		await deleteProofreadJob(ids);
		getDataList();
		fetchStats();
		useMessage().success(t('aiProofreading.deleted'));
	} catch (err: any) {
		useMessage().error(err.msg || t('aiProofreading.deleteFailed'));
	}
};

// 初始化加载
onMounted(() => {
	getDataList();
	fetchStats();
});
</script>

<style scoped lang="scss">
.proofread-history {
	overflow: auto;
	padding: 20px;
	background: var(--el-bg-color);
}

.history-heading {
	display: flex;
	align-items: flex-start;
	justify-content: space-between;
	margin-bottom: 16px;

	h1 {
		margin: 0;
		font-size: 20px;
		font-weight: 600;
		line-height: 28px;
		color: var(--el-text-color-primary);
	}

	p {
		margin: 4px 0 0;
		font-size: 13px;
		line-height: 20px;
		color: var(--el-text-color-secondary);
	}
}

.history-search-row {
	display: flex;
	align-items: flex-start;
	justify-content: space-between;
	margin-top: 16px;
}

.history-right-toolbar {
	flex-shrink: 0;
	margin-right: 20px;
}

.history-table-shell {
	overflow: hidden;
	border: 1px solid var(--el-border-color-lighter);
	border-radius: 8px;
}

.history-file-name {
	font-weight: 500;
	color: var(--el-text-color-primary);
}

.history-table {
	:deep(.el-table__header th.el-table__cell) {
		height: 52px;
		font-weight: 600;
		color: var(--el-text-color-primary);
		background: var(--el-fill-color-light) !important;
	}

	:deep(.el-table__body td.el-table__cell) {
		height: 54px;
		border-bottom-color: var(--el-border-color-lighter);
	}

	&::before {
		display: none;
	}
}
</style>
