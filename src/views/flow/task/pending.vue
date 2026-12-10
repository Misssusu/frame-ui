<template>
	<div class="layout-padding">
		<div class="layout-padding-auto layout-padding-view">
			<el-row v-show="showSearch" class="ml-2.5">
				<el-form :model="state.queryForm" ref="queryRef" :inline="true" @keyup.enter="getDataList">
					<el-form-item label="流程" prop="processName">
						<el-input placeholder="请输入流程名称" v-model="state.queryForm.processName" />
					</el-form-item>
					<el-form-item label="发起时间" prop="taskTime">
						<el-date-picker
							type="datetimerange"
							value-format="YYYY-MM-DD HH:mm:ss"
							v-model="state.queryForm.taskTime"
							is-range
							range-separator="To"
						/>
					</el-form-item>
					<el-form-item>
						<el-button icon="search" type="primary" @click="getDataList">
							{{ $t('common.queryBtn') }}
						</el-button>
						<el-button icon="Refresh" @click="resetQuery">{{ $t('common.resetBtn') }}</el-button>
					</el-form-item>
				</el-form>
			</el-row>

			<el-row>
				<div class="mb-2 w-full">
					<right-toolbar v-model:showSearch="showSearch" class="ml-2.5 float-right mr-5" @queryTable="getDataList"></right-toolbar>
				</div>
			</el-row>

			<el-table
				ref="dataTableRef"
				v-loading="loading"
				:data="state.dataList"
				highlight-current-row
				border
				:cell-style="tableStyle.cellStyle"
				:header-cell-style="tableStyle.headerCellStyle"
			>
				<el-table-column label="分组" prop="groupName" width="100" />
				<el-table-column label="流程" prop="processName" />
				<el-table-column label="发起人" prop="rootUserName" />
				<el-table-column label="发起时间" prop="startTime" />
				<el-table-column label="当前节点" prop="taskName" />
				<el-table-column label="任务时间" prop="taskCreateTime" />
				<el-table-column fixed="right" label="操作" width="200">
					<template #default="scope">
						<el-button type="primary" size="small" link icon="VideoPlay" :disabled="scope.row.taskName?.includes('发起人')" @click="deal(scope.row)">
							开始处理
						</el-button>
					</template>
				</el-table-column>
			</el-table>

			<pagination @current-change="currentChangeHandle" @size-change="sizeChangeHandle" v-bind="state.pagination"></pagination>

			<!--			右侧抽屉-->
			<el-drawer v-model="rightDrawerVisible" v-if="rightDrawerVisible" direction="rtl" :size="isFullscreen ? '100%' : '70%'" destroy-on-close>
				<template #header>
					<div class="flex items-center justify-between w-full">
						<h3>{{ currentData?.processName }}</h3>
						<el-button :icon="isFullscreen ? 'ScaleToOriginal' : 'FullScreen'" text @click="isFullscreen = !isFullscreen" />
					</div>
				</template>
				<template #default>
					<el-row>
						<el-col :span="16">
							<el-form label-position="top">
								<!-- 情况一：动态表单 -->
								<div v-if="!dynamicFormComponent">
									<FormCreate :rule="rule" v-model="formData" v-model:api="fApi" :option="option" />
								</div>
								<!-- 情况二：自定义业务表单 -->
								<div v-else>
									<component :is="dynamicFormComponent.component" v-bind="dynamicFormComponent.props" />
								</div>
							</el-form>
						</el-col>
						<el-col :span="8">
							<flow-node-format
								:disableSelect="true"
								:task-id="currentData.taskId"
								:processInstanceId="currentData.processInstanceId"
								:flow-id="currentData.flowId"
								ref="flowNodeFormatRef"
							/>
						</el-col>
					</el-row>
				</template>
				<template #footer>
					<div style="flex: auto">
						<!-- 发起人节点（驳回后重新提交场景）：显示重新提交按钮 -->
						<template v-if="currentData?.nodeId === 'root'">
							<el-button size="large" type="primary" icon="Check" :loading="resubmitLoading" @click="handleResubmit">重新提交</el-button>
						</template>
						<!-- 普通审批节点：显示审批按钮 -->
						<template v-else>
							<el-button size="large" type="danger" icon="Close" @click="refuseTask">拒绝</el-button>
							<el-button size="large" type="primary" icon="Check" @click="submitTask">提交</el-button>
							<el-button size="large" type="info" icon="Share" @click="transferTask">转办</el-button>
							<el-button v-if="currentData?.canAddSign" size="large" type="warning" plain icon="UserFilled" @click="openAddSign">加签</el-button>
						</template>
					</div>
				</template>
			</el-drawer>

			<!--同意提交处理-->
			<agree-handle @taskSubmitEvent="taskSubmitEvent" ref="agreeHandler"></agree-handle>

			<!--拒绝审核处理-->
			<refuse-handle @taskSubmitEvent="taskSubmitEvent" ref="refuseHandler"></refuse-handle>

			<!--转办处理-->
			<transfer-handle @taskSubmitEvent="taskSubmitEvent" ref="transferHandler"></transfer-handle>

			<AddSign
				v-model="addSignVisible"
				:task-id="currentData?.taskId || ''"
				:participant-user-ids="currentData?.participantUserIds || []"
				@success="handleAddSignSuccess"
			/>
		</div>
	</div>
</template>
<script setup lang="ts">
import mittBus from '/@/utils/mitt';
import AgreeHandle from './handler/agree.vue';
import AddSign from './handler/AddSign.vue';
import RefuseHandle from './handler/refuse.vue';
import TransferHandle from './handler/transfer.vue';
import { useTemplateRef } from 'vue';
import FlowNodeFormat from '/@/views/flow/form/tools/FlowNodeFormatData.vue';
import { queryMineTask, queryTask, resubmitTask } from '/@/api/flow/task';
import type { TaskDetail } from '/@/types/flow-task';
import { useMessage } from '/@/hooks/message';
import { BasicTableProps, useTable } from '/@/hooks/table';
import FormCreate from '/@/components/FormCreate/index.vue';
import { type DynamicFormComponent } from '/@/views/flow/workflow/utils/dynamicComponent';
import { useTaskFormLoader } from './composables/useTaskForm';
import { flowTaskRequest } from '/@/stores/flowTaskNavigation';

const route = useRoute();
const pageActive = ref(false);
onMounted(() => {
	pageActive.value = true;
});
onActivated(() => {
	pageActive.value = true;
});
onDeactivated(() => {
	pageActive.value = false;
	++taskRequest;
});
let taskRequest = 0;
const rightDrawerVisible = ref(false);
const addSignVisible = ref(false);
const isFullscreen = ref(false);
const showSearch = ref(true);
const loading = ref(false);
const queryRef = ref();

const fApi = ref();
const formData = ref({});
const option = ref<any>({});

const rule = ref<any[]>([]);
const dynamicFormComponent = shallowRef<DynamicFormComponent | null>(null); // 动态表单组件

const currentData = ref<TaskDetail>({});
const resubmitLoading = ref(false);
const flowNodeFormatRef = useTemplateRef<InstanceType<typeof FlowNodeFormat>>('flowNodeFormatRef');
const state: BasicTableProps = reactive<BasicTableProps>({
	pageList: queryMineTask,
	queryForm: {
		processName: '',
		taskTime: undefined,
	},
});

const { tableStyle, getDataList, currentChangeHandle, sizeChangeHandle } = useTable(state);

// 使用通用表单加载器
const currentOpenFlowForm = ref();
const { loadForm } = useTaskFormLoader({
	rule,
	formData,
	option,
	dynamicFormComponent,
	currentOpenFlowForm,
});

function validateCurrentTask(requireNodeId = true) {
	if (!currentData.value?.taskId) {
		useMessage().warning('审批信息不完整，请重新打开');
		return false;
	}
	if (requireNodeId && !currentData.value?.nodeId) {
		useMessage().warning('当前审批环节的信息不完整，请重新打开');
		return false;
	}
	return true;
}

/**
 * 点击开始处理
 * @param row
 */
const deal = (row: any) => {
	if (!row?.taskId) {
		useMessage().warning('审批信息不完整，请重新打开');
		return;
	}
	const request = ++taskRequest;
	rightDrawerVisible.value = false;
	currentData.value = row;
	loadForm(
		async () => {
			const response = await queryTask(row.taskId, false);
			if (request !== taskRequest) throw new Error('任务请求已失效');
			return response;
		},
		{
			parseFormData: false,
			onSuccess: (detail) => {
				currentData.value = { ...row, ...(detail as TaskDetail) };
				rightDrawerVisible.value = true;
			},
			onError: (error: any) => {
				if (request !== taskRequest) return;
				useMessage().error(error?.msg || error?.message || '任务详情加载失败');
			},
		}
	);
};

watch(
	() => [route.path, pageActive.value, flowTaskRequest.value],
	() => {
		if (route.path !== '/flow/task/pending') {
			++taskRequest;
			rightDrawerVisible.value = false;
			return;
		}
		if (!pageActive.value || !flowTaskRequest.value) return;
		const request = flowTaskRequest.value;
		flowTaskRequest.value = null;
		deal(request);
	},
	{ immediate: true, flush: 'post' }
);
onBeforeUnmount(() => {
	++taskRequest;
});

const agreeHandler = ref();
const refuseHandler = ref();
const transferHandler = ref();

// 清空搜索条件
const resetQuery = () => {
	queryRef.value.resetFields();
	getDataList();
};

const taskSubmitEvent = () => {
	mittBus.emit('refreshFlowNotices');
	rightDrawerVisible.value = false;
	getDataList();
};

/**
 * 提交任务
 */
const submitTask = () => {
	if (!validateCurrentTask()) return;
	agreeHandler.value.handle(currentData.value, formData.value);
};
/**
 * 拒绝任务
 */
const refuseTask = () => {
	if (!validateCurrentTask()) return;
	refuseHandler.value.handle(currentData.value, formData.value);
};

/**
 * 转办任务
 */
const transferTask = () => {
	if (!validateCurrentTask()) return;
	transferHandler.value.handle(currentData.value, formData.value);
};

const openAddSign = () => {
	if (!validateCurrentTask(false)) return;
	addSignVisible.value = true;
};

const handleAddSignSuccess = async () => {
	const taskId = currentData.value.taskId;
	if (!taskId) return;
	// 只刷新任务元数据和流程进度，不重建表单，避免覆盖审批人未提交的表单草稿
	const { data } = await queryTask(taskId, true);
	currentData.value = { ...currentData.value, ...(data as TaskDetail) };
	flowNodeFormatRef.value?.refresh(formData.value);
	getDataList();
};

/**
 * 重新提交任务（驳回到发起人后）
 * 当流程被驳回到发起人时，发起人使用此方法重新编辑表单并提交
 */
const handleResubmit = async () => {
	if (!validateCurrentTask(false)) return;
	resubmitLoading.value = true;
	try {
		await resubmitTask({
			taskId: currentData.value.taskId,
			formData: formData.value,
		});
		taskSubmitEvent();
	} catch {
		useMessage().error('重新提交失败，请重试');
	} finally {
		resubmitLoading.value = false;
	}
};

onMounted(() => {
	getDataList();
});
</script>
