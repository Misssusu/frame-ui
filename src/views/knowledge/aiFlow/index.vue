<template>
	<div class="layout-padding">
		<div class="layout-padding-auto layout-padding-view">
			<el-row v-if="showSearch && tableState.queryForm">
				<el-form :model="tableState.queryForm" ref="queryRef" :inline="true" @keyup.enter="getDataList">
					<el-form-item :label="$t('aiFlowMessages.businessName')" prop="name">
						<el-input v-model="tableState.queryForm.name" :placeholder="$t('aiFlowMessages.searchByName')" />
					</el-form-item>
					<el-form-item>
						<el-button icon="search" type="primary" @click="getDataList"> {{ $t('aiFlowMessages.search') }} </el-button>
						<el-button icon="Refresh" @click="resetQuery"> {{ $t('aiFlowMessages.reset') }} </el-button>
					</el-form-item>
				</el-form>
			</el-row>

			<el-row>
				<div class="mb8" style="width: 100%">
					<el-button icon="folder-add" type="primary" class="ml10" @click="formRef.openDialog()"> {{ $t('aiFlowMessages.create') }} </el-button>
					<el-button icon="upload" type="default" class="ml10" @click="uploadDialogVisible = true"> {{ $t('aiFlowMessages.import') }} </el-button>
					<right-toolbar
						v-model:showSearch="showSearch"
						:export="false"
						class="ml10 mr20"
						style="float: right"
						@queryTable="getDataList"
					></right-toolbar>
				</div>
			</el-row>

			<el-scrollbar class="h-[calc(100vh-280px)] mb-4">
				<div class="grid grid-cols-1 gap-6 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
					<div
						v-for="dataset in tableState.dataList"
						:key="dataset.id"
						class="group overflow-hidden bg-white rounded-lg shadow-sm border border-gray-100 transition-all duration-300 cursor-pointer dark:bg-gray-800 dark:border-gray-700 hover:shadow-lg hover:border-primary-100 hover:translate-y-[-2px]"
						@click="openSettingDialog(dataset)"
					>
						<div class="p-5">
							<div class="flex items-start">
								<div
									class="flex items-center justify-center text-lg font-medium text-white transition-transform rounded-lg size-12 group-hover:scale-110"
									:class="dataset.type === EOrchestrationType.WORK_FLOW ? 'bg-amber-500' : 'bg-indigo-600'"
								>
									{{ dataset.name ? dataset.name.substring(0, 1).toUpperCase() : '' }}
								</div>
								<div class="flex-1 ml-3 overflow-hidden">
									<div class="text-base font-medium text-gray-900 truncate dark:text-white">
										{{ dataset.name }}
									</div>
									<div class="flex items-center mt-1 text-xs text-gray-500 dark:text-gray-400">
										<el-icon class="mr-1"><User /></el-icon>
										{{ dataset.createBy }}
									</div>
								</div>
								<div>
									<el-tag type="primary" size="small" class="ml-2" effect="light"> {{ $t('aiFlowMessages.advancedWorkflow') }} </el-tag>
								</div>
							</div>

							<div class="h-16 mt-4 overflow-y-auto text-sm text-gray-600 dark:text-gray-300 line-clamp-3">
								{{ dataset.description || $t('aiFlowMessages.noDescription') }}
							</div>

							<div class="flex items-center justify-start pt-3 mt-4 border-t border-gray-100 dark:border-gray-700">
								<el-button
									class="!px-3 !py-1.5 text-sm rounded-md transition-colors"
									type="primary"
									size="small"
									@click.stop="router.push(`/aiFlow/process/${dataset.id}`)"
								>
									<el-icon class="mr-1"><DataLine /></el-icon> {{ $t('aiFlowMessages.orchestrate') }}
								</el-button>

								<div class="w-px h-4 mx-2 bg-gray-200 dark:bg-gray-700"></div>

								<el-button
									class="!p-1.5 text-gray-400 transition-colors dark:text-gray-500 hover:text-gray-600 dark:hover:text-gray-300"
									text
									@click.stop="mountDialogRef.openDialog(`${dataset.id}`)"
									:title="$t('aiFlowMessages.mount')"
								>
									<el-icon><Link /></el-icon>
								</el-button>

								<el-button
									class="!p-1.5 text-gray-400 transition-colors dark:text-gray-500 hover:text-gray-600 dark:hover:text-gray-300"
									text
									@click.stop="formRef.openDialog(`${dataset.id}`, 'edit')"
									:title="$t('aiFlowMessages.settings')"
								>
									<el-icon><Setting /></el-icon>
								</el-button>

								<el-button
									class="!p-1.5 text-gray-400 transition-colors dark:text-gray-500 hover:text-gray-600 dark:hover:text-gray-300"
									text
									v-if="dataset.enabled === '1'"
									@click.stop="router.push(`/knowledge/aiChat/index?datasetId=-9&flowId=${dataset.id}`)"
									:title="$t('aiFlowMessages.chat')"
								>
									<el-icon><ChatDotRound /></el-icon>
								</el-button>

								<el-dropdown trigger="click" @command="(command: string) => itemDropdownHandle(dataset, command)">
									<el-button
										class="!p-1.5 text-gray-400 transition-colors dark:text-gray-500 hover:text-gray-600 dark:hover:text-gray-300"
										text
										@click.stop
										:title="$t('aiFlowMessages.more')"
									>
										<el-icon><More /></el-icon>
									</el-button>
									<template #dropdown>
										<el-dropdown-menu>
											<el-dropdown-item command="copy"> {{ $t('aiFlowMessages.copy') }} </el-dropdown-item>
											<el-dropdown-item command="export"> {{ $t('aiFlowMessages.export') }} </el-dropdown-item>
											<el-dropdown-item command="remove"> {{ $t('aiFlowMessages.delete') }} </el-dropdown-item>
										</el-dropdown-menu>
									</template>
								</el-dropdown>

								<div class="flex-grow"></div>
								<div class="flex items-center text-xs text-gray-500 dark:text-gray-400">
									<el-icon class="mr-1"><Clock /></el-icon>
									{{ parseDate(dataset.createTime) }}
								</div>
							</div>
						</div>
					</div>
				</div>
			</el-scrollbar>

			<!-- 无数据显示 -->
			<el-empty v-if="!tableState.dataList || tableState.dataList.length === 0" :description="$t('aiFlowMessages.noData')"></el-empty>

			<pagination @size-change="sizeChangeHandle" @current-change="currentChangeHandle" v-bind="tableState.pagination" />
		</div>
		<Form ref="formRef" @refresh="getDataList" />
		<Mount ref="mountDialogRef" />

		<!-- 上传对话框 -->
		<el-dialog v-model="uploadDialogVisible" :title="$t('aiFlowMessages.importFile')" width="500px" destroy-on-close>
			<upload-file
				ref="elUploadRef"
				:file-list="[]"
				:auto-upload="false"
				:limit="1"
				:file-type="['dsl']"
				uploadFileUrl="/knowledge/aiFlow/import"
				@change="importHandle"
			/>
			<template #footer>
				<span class="dialog-footer">
					<el-button @click="uploadDialogVisible = false"> {{ $t('aiFlowMessages.cancel') }} </el-button>
					<el-button type="primary" @click="submitUpload"> {{ $t('aiFlowMessages.confirmButton') }} </el-button>
				</span>
			</template>
		</el-dialog>
	</div>
</template>
<script setup lang="ts">
import { i18n } from '/@/i18n';
import { DataLine, More, Setting, User, ChatDotRound, Link } from '@element-plus/icons-vue';
import { delObjs, fetchList, EOrchestrationType, exportFlow, copyFlow } from '/@/api/knowledge/aiFlow';
import type { IOrchestrationItem } from '/@/api/knowledge/aiFlow';
import { useMessage, useMessageBox } from '/@/hooks/message';
import { useTable } from '/@/hooks/table';
import type { BasicTableProps } from '/@/hooks/table';
import { parseDate } from '/@/utils/formatTime';
import type { FormInstance } from 'element-plus';
import Form from './form.vue';
import Mount from './mount.vue';

interface UploadFileExpose {
	submit(): void;
}

function getErrorMessage(error: unknown, fallback = i18n.global.t('aiFlowMessages.operationFailed')) {
	if (typeof error !== 'object' || error === null) return fallback;
	const candidate = error as { msg?: unknown; message?: unknown };
	if (typeof candidate.msg === 'string') return candidate.msg;
	if (typeof candidate.message === 'string') return candidate.message;
	return fallback;
}

const router = useRouter();

const queryRef = useTemplateRef<FormInstance>('queryRef');
const formRef = useTemplateRef<InstanceType<typeof Form>>('formRef');
const mountDialogRef = useTemplateRef<InstanceType<typeof Mount>>('mountDialogRef');
const elUploadRef = useTemplateRef<UploadFileExpose>('elUploadRef');
const showSearch = shallowRef(true);
const uploadDialogVisible = shallowRef(false);

const tableState = reactive<BasicTableProps>({
	queryForm: {},
	pageList: fetchList,
	dataList: [],
	pagination: {},
});

//  table hook
const { getDataList, currentChangeHandle, sizeChangeHandle /* , sortChangeHandle, downBlobFile, tableStyle */ } = useTable(tableState);

// 清空搜索条件
const resetQuery = () => {
	// 清空搜索条件
	queryRef.value?.resetFields();
	tableState.queryForm = {};
	getDataList();
};

function openSettingDialog(dataset: IOrchestrationItem) {
	router.push({
		path: `/aiFlow/process/${dataset.id}`,
	});
}

async function itemDropdownHandle(dataset: IOrchestrationItem, command: string) {
	if (!dataset.id) {
		useMessage().error(i18n.global.t('aiFlowMessages.theWorkflowIdIsRequired'));
		return;
	}

	switch (command) {
		case 'copy':
			copyHandle(dataset.id);
			break;
		case 'remove':
			deleteHandle(dataset.id);
			break;
		case 'export':
			exportHandle(dataset);
			break;
	}
}

/** 导出工作流 DSL。 */
async function exportHandle(dataset: IOrchestrationItem) {
	try {
		if (!dataset.id || !dataset.name) {
			throw new Error(i18n.global.t('aiFlowMessages.theWorkflowIdAndNameAreRequired'));
		}
		await exportFlow(dataset.id, dataset.name);
	} catch (error: unknown) {
		useMessage().error(getErrorMessage(error, i18n.global.t('aiFlowMessages.exportFailed')));
	}
}

async function copyHandle(id: string) {
	try {
		await copyFlow(id);
		getDataList();
		useMessage().success(i18n.global.t('aiFlowMessages.copied'));
	} catch (error: unknown) {
		useMessage().error(getErrorMessage(error, i18n.global.t('aiFlowMessages.copyFailed')));
	}
}

/** 删除一个或多个工作流。 */
async function deleteHandle(idOrIds: string | string[]) {
	try {
		await useMessageBox().confirm(i18n.global.t('aiFlowMessages.thisActionPermanentlyDeletesTheItem'));
	} catch {
		return;
	}

	try {
		await delObjs(Array.isArray(idOrIds) ? idOrIds : [idOrIds]);
		getDataList();
		useMessage().success(i18n.global.t('aiFlowMessages.deleted'));
	} catch (error: unknown) {
		useMessage().error(getErrorMessage(error, i18n.global.t('aiFlowMessages.deleteFailed')));
	}
}

/** 上传组件完成导入后刷新列表。 */
async function importHandle() {
	try {
		useMessage().success(i18n.global.t('aiFlowMessages.imported'));
		getDataList();
		uploadDialogVisible.value = false;
	} catch (error: unknown) {
		useMessage().error(getErrorMessage(error, i18n.global.t('aiFlowMessages.importFailed')));
	}
}

/**
 * 提交上传
 */
function submitUpload() {
	if (elUploadRef.value) {
		elUploadRef.value.submit();
	}
	uploadDialogVisible.value = false;
}
</script>
<style lang="scss" scoped>
:deep(.el-scrollbar__wrap) {
	overflow-x: hidden !important;
}

.bg-primary-100 {
	background-color: var(--el-color-primary-light-9);
}
</style>
