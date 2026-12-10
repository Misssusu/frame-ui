<template>
	<!-- 右侧字段详情 -->
	<div class="flex flex-col flex-1 min-w-0 bg-white dark:bg-gray-900">
		<!-- 右侧标题栏 -->
		<div class="px-4 py-2.5 border-b border-gray-200 dark:border-gray-600">
			<div class="flex items-center justify-between">
				<div class="flex items-center">
					<el-icon class="mr-1.5" v-if="selectedTable">
						<Grid />
					</el-icon>
					<el-icon class="mr-1.5" v-else>
						<Document />
					</el-icon>
					<h3 v-if="selectedTable" class="m-0 text-sm font-semibold text-gray-900 dark:text-white">
						{{ selectedTable.tableName }}
						<el-tag class="ml-2" size="small" :type="selectedTable.objectType === 'VIEW' ? 'primary' : 'info'">
							{{ selectedTable.objectType === 'VIEW' ? t('knowledgeAiDataTable.view') : t('knowledgeAiDataTable.table') }}
						</el-tag>
					</h3>
					<h3 v-else class="m-0 text-sm font-medium text-gray-500 dark:text-gray-400">
						{{ t('knowledgeAiDataTable.selectATableOrViewToInspectItsFields') }}
					</h3>
				</div>
				<div class="flex gap-1.5" v-if="selectedTable">
					<el-button size="small" icon="Refresh" @click="handleSyncFields" :loading="syncLoading" type="primary" plain>
						{{ t('knowledgeAiDataTable.syncFields') }}
					</el-button>
					<el-button size="small" icon="Connection" type="primary" plain @click="handleAssessFields" :loading="assessLoading">
						{{ t('knowledgeAiDataTable.evaluateFields') }}
					</el-button>
				</div>
			</div>
		</div>

		<!-- 右侧内容区域 -->
		<div class="flex-1 overflow-auto" v-if="selectedTable">
			<!-- 表基本信息卡片 -->
			<div class="p-3">
				<div class="mb-4 space-y-3">
					<div class="flex gap-4 items-start text-xs">
						<span class="w-16 shrink-0 text-gray-500 dark:text-gray-400"> {{ t('knowledgeAiDataTable.databaseComment') }} </span>
						<span class="text-gray-900 dark:text-white break-words">{{ selectedTable.tableComment || t('knowledgeAiDataTable.none') }}</span>
					</div>
					<div class="flex gap-4 items-start text-xs">
						<label class="w-16 shrink-0 text-gray-500 dark:text-gray-400 pt-1" for="table-virtual-comment">
							{{ t('knowledgeAiDataTable.businessDescription') }}
						</label>
						<el-input
							id="table-virtual-comment"
							v-model="selectedTable.virtualComment"
							:placeholder="t('knowledgeAiDataTable.enterTheBusinessMeaningRowGranularityAndCalculationRules')"
							type="textarea"
							:autosize="{ minRows: 1, maxRows: 4 }"
							@blur="handleTableVirtualCommentUpdate"
							size="small"
						/>
					</div>
				</div>

				<!-- 字段列表区域 -->
				<div class="border border-gray-200 rounded-lg dark:border-gray-600" v-loading="fieldLoading">
					<div class="px-3 py-2 border-b border-gray-200 dark:border-gray-600">
						<div class="flex items-center justify-between">
							<div class="flex items-center">
								<el-icon class="mr-1.5 text-sm">
									<List />
								</el-icon>
								<h4 class="m-0 text-sm font-semibold text-gray-900 dark:text-white">
									{{ t('knowledgeAiDataTable.fields') }} <el-badge :value="fieldList.length" class="ml-1.5" type="primary" />
								</h4>
							</div>
							<div class="text-xs text-gray-500 dark:text-gray-400">{{ t('knowledgeAiDataTable.fieldCount', { count: fieldList.length }) }}</div>
						</div>
					</div>
					<div class="p-0">
						<el-table
							:data="fieldList"
							:cell-style="tableStyle.cellStyle"
							:header-cell-style="tableStyle.headerCellStyle"
							class="w-full"
							max-height="400"
							stripe
							size="small"
						>
							<el-table-column :label="t('knowledgeAiDataTable.primaryKey')" prop="primaryPk" width="60" align="center">
								<template #default="{ row }">
									<el-icon v-if="row.primaryPk === '1'" color="#409EFF" size="14">
										<Key />
									</el-icon>
									<span v-else class="text-gray-300">-</span>
								</template>
							</el-table-column>
							<el-table-column :label="t('knowledgeAiDataTable.fieldName')" prop="fieldName" width="130" show-overflow-tooltip>
								<template #default="{ row }">
									<div class="font-mono text-xs">{{ row.fieldName }}</div>
								</template>
							</el-table-column>
							<el-table-column :label="t('knowledgeAiDataTable.fieldType')" prop="fieldType" width="100" show-overflow-tooltip>
								<template #default="{ row }">
									<el-tag size="small" type="info">{{ row.fieldType }}</el-tag>
								</template>
							</el-table-column>
							<el-table-column :label="t('knowledgeAiDataTable.fieldComment')" prop="fieldComment" show-overflow-tooltip>
								<template #default="{ row }">
									<span class="text-xs text-gray-600 dark:text-gray-300">{{ row.fieldComment || '-' }}</span>
								</template>
							</el-table-column>
							<el-table-column :label="t('knowledgeAiDataTable.customComment')" prop="virtualComment" show-overflow-tooltip>
								<template #default="{ row }">
									<el-input
										v-model="row.virtualComment"
										:placeholder="t('knowledgeAiDataTable.enterACustomComment')"
										@blur="handleFieldUpdate(row)"
										@change="handleFieldUpdate(row)"
										size="small"
										clearable
									/>
								</template>
							</el-table-column>
							<el-table-column :label="t('knowledgeAiDataTable.correctionStatus')" width="80" prop="modifyStatus" align="center">
								<template #default="{ row }">
									<dict-tag :options="yes_no_type" :value="row.modifyStatus"></dict-tag>
								</template>
							</el-table-column>
						</el-table>
					</div>
				</div>
			</div>
		</div>

		<!-- 空状态显示 -->
		<div class="flex items-center justify-center flex-1 p-3 overflow-auto" v-else>
			<div class="text-center">
				<el-icon class="mb-3 text-5xl text-gray-400">
					<DocumentCopy />
				</el-icon>
				<h3 class="mb-1.5 text-sm font-medium text-gray-500 dark:text-gray-400">{{ t('knowledgeAiDataTable.noTableOrViewSelected') }}</h3>
				<p class="mb-3 text-xs text-gray-400 dark:text-gray-500">{{ t('knowledgeAiDataTable.selectATableOrViewOnTheLeftToInspectFieldsAnd') }}</p>
				<el-button type="primary" size="small" @click="$emit('sync')" v-if="showSyncButton">
					{{ t('knowledgeAiDataTable.syncTablesAndViews') }}
				</el-button>
			</div>
		</div>
	</div>
</template>

<script setup lang="ts" name="TableFieldDetailPanel">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { fetchByTableId, syncByTableId, batchUpdateObj, assessByTableId } from '/@/api/knowledge/aiDataField';
import { putObj } from '/@/api/knowledge/aiDataTable';
import { useMessage } from '/@/hooks/message';
import { useDict } from '/@/hooks/dict';
import { ElMessage } from 'element-plus';
import { onBeforeUnmount } from 'vue';
import { Key, Grid, Document, List, DocumentCopy } from '@element-plus/icons-vue';

// 定义 Props
interface Props {
	selectedTable?: any;
	tableStyle: any;
	showSyncButton?: boolean;
}

const props = withDefaults(defineProps<Props>(), {
	selectedTable: null,
	showSyncButton: false,
});

// 定义 Emits
const emit = defineEmits<{
	sync: [];
	tableUpdated: [table: any];
	fieldCountUpdated: [dsName: string, tableName: string, count: number];
}>();

// 响应式数据
const fieldList = ref<any[]>([]);
const fieldLoading = ref(false);
const syncLoading = ref(false);
const assessLoading = ref(false);

// 字典
const { yes_no_type } = useDict('yes_no_type');

// 防抖字典，用于存储每个字段的防抖计时器
const fieldUpdateTimers = ref<{ [key: string]: number }>({});

let fieldRequestId = 0;

// 监听选中表的变化
watch(
	() => props.selectedTable,
	async (newTable) => {
		if (newTable) {
			await loadFieldList(newTable.dsName, newTable.tableName);
		} else {
			fieldRequestId++;
			fieldLoading.value = false;
			fieldList.value = [];
		}
	},
	{ immediate: true }
);

// 加载字段列表
const loadFieldList = async (dsName: string, tableName: string) => {
	const requestId = ++fieldRequestId;
	try {
		fieldLoading.value = true;
		const response = await fetchByTableId(dsName, tableName);
		if (requestId !== fieldRequestId) return;
		fieldList.value = response.data || [];

		// 通知父组件更新字段数量
		emit('fieldCountUpdated', dsName, tableName, fieldList.value.length);
	} catch (err: any) {
		if (requestId !== fieldRequestId) return;
		useMessage().error(err.msg || t('knowledgeAiDataTable.cannotLoadFields'));
		fieldList.value = [];
	} finally {
		if (requestId === fieldRequestId) fieldLoading.value = false;
	}
};

// 同步字段
const handleSyncFields = async () => {
	if (!props.selectedTable) return;

	try {
		syncLoading.value = true;
		await syncByTableId(props.selectedTable.dsName, props.selectedTable.tableName);
		await loadFieldList(props.selectedTable.dsName, props.selectedTable.tableName);
		useMessage().success(t('knowledgeAiDataTable.fieldsSynced'));
	} catch (err: any) {
		useMessage().error(err.msg || t('knowledgeAiDataTable.cannotSyncFields'));
	} finally {
		syncLoading.value = false;
	}
};

// 评估字段
const handleAssessFields = async () => {
	if (!props.selectedTable) return;

	try {
		assessLoading.value = true;
		await assessByTableId(props.selectedTable.dsName, props.selectedTable.tableName);
		useMessage().success(t('knowledgeAiDataTable.fieldEvaluationStartedRefreshLaterToViewTheResults'));
		// 延迟刷新字段列表
		setTimeout(() => {
			loadFieldList(props.selectedTable.dsName, props.selectedTable.tableName);
		}, 2000);
	} catch (err: any) {
		useMessage().error(err.msg || t('knowledgeAiDataTable.cannotEvaluateFields'));
	} finally {
		assessLoading.value = false;
	}
};

// 字段更新 - 添加防抖和用户反馈
const handleFieldUpdate = async (field: any) => {
	const fieldKey = `${field.dsName}_${field.tableName}_${field.fieldName}`;

	// 清除之前的计时器
	if (fieldUpdateTimers.value[fieldKey]) {
		clearTimeout(fieldUpdateTimers.value[fieldKey]);
	}

	// 设置新的防抖计时器（500ms）
	fieldUpdateTimers.value[fieldKey] = setTimeout(async () => {
		try {
			await batchUpdateObj([field]);
			// 显示简短的保存成功提示
			ElMessage({
				message: t('knowledgeAiDataTable.fieldSaved'),
				type: 'success',
				duration: 1500,
				showClose: false,
				grouping: true,
			});
		} catch (err: any) {
			useMessage().error(err.msg || t('knowledgeAiDataTable.cannotUpdateTheField'));
			// 恢复原值 - 重新获取字段列表
			await loadFieldList(props.selectedTable.dsName, props.selectedTable.tableName);
		} finally {
			// 清理计时器
			delete fieldUpdateTimers.value[fieldKey];
		}
	}, 500);
};

// 表逻辑注释更新
const handleTableVirtualCommentUpdate = async () => {
	if (!props.selectedTable) return;

	try {
		await putObj(props.selectedTable);
		// 通知父组件表已更新
		emit('tableUpdated', props.selectedTable);
		useMessage().success(t('knowledgeAiDataTable.businessDescriptionUpdated'));
	} catch (err: any) {
		useMessage().error(err.msg || t('knowledgeAiDataTable.cannotUpdateTheBusinessDescription'));
	}
};

// 刷新字段列表
const refreshFieldList = async () => {
	if (props.selectedTable) {
		await loadFieldList(props.selectedTable.dsName, props.selectedTable.tableName);
	}
};

// 组件卸载时清理所有防抖计时器
onBeforeUnmount(() => {
	Object.values(fieldUpdateTimers.value).forEach((timer) => {
		if (timer) clearTimeout(timer);
	});
	fieldUpdateTimers.value = {};
});

// 暴露方法给父组件
defineExpose({
	refreshFieldList,
	loadFieldList,
});
</script>
