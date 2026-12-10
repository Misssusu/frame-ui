<template>
	<div class="layout-padding">
		<div class="layout-padding-auto layout-padding-view">
			<el-row v-show="showSearch">
				<el-form :model="state.queryForm" ref="queryRef" :inline="true" @keyup.enter="getDataList">
					<el-form-item :label="t('aiMcpConfigUi.serverName')" prop="name">
						<el-input :placeholder="t('aiMcpConfigUi.enterAServerName')" v-model="state.queryForm.name" />
					</el-form-item>
					<el-form-item :label="t('aiMcpConfigUi.type')" prop="mcpType">
						<el-radio-group v-model="state.queryForm.mcpType">
							<el-radio value="STEAMABLE" border>Streamable HTTP</el-radio>
							<el-radio value="STDIO" border>STDIO</el-radio>
						</el-radio-group>
					</el-form-item>
					<el-form-item :label="t('aiMcpConfigUi.enabled')" prop="mcpEnabled">
						<el-radio-group v-model="state.queryForm.mcpEnabled">
							<el-radio :value="item.value" v-for="(item, index) in yes_no_type" border :key="index">{{ item.label }}</el-radio>
						</el-radio-group>
					</el-form-item>
					<el-form-item>
						<el-button icon="search" type="primary" @click="getDataList"> {{ t('aiMcpConfigUi.search') }} </el-button>
						<el-button icon="Refresh" @click="resetQuery">{{ t('aiMcpConfigUi.reset') }}</el-button>
					</el-form-item>
				</el-form>
			</el-row>
			<el-row>
				<div class="mb8" style="width: 100%">
					<el-button icon="folder-add" type="primary" class="ml10" @click="formDialogRef.openDialog()" v-auth="'knowledge_aiMcpConfig_add'">
						{{ t('aiMcpConfigUi.add2') }}
					</el-button>
					<el-button plain :disabled="multiple" icon="Delete" type="primary" v-auth="'knowledge_aiMcpConfig_del'" @click="handleDelete(selectObjs)">
						{{ t('aiMcpConfigUi.delete') }}
					</el-button>
					<right-toolbar
						v-model:showSearch="showSearch"
						:export="'knowledge_aiMcpConfig_export'"
						@exportExcel="exportExcel"
						class="ml10 mr20"
						style="float: right"
						@queryTable="getDataList"
					></right-toolbar>
				</div>
			</el-row>

			<el-scrollbar class="h-[calc(100vh-280px)] mb-4">
				<div class="grid gap-6 [grid-template-columns:repeat(auto-fill,minmax(20rem,1fr))]">
					<div
						v-for="item in state.dataList"
						:key="item.mcpId"
						@click="handleNavigateToChat(item)"
						class="group flex h-full min-h-[17rem] overflow-hidden bg-white rounded-lg shadow-sm border border-gray-100 transition-all duration-300 dark:bg-gray-800 dark:border-gray-700 hover:shadow-lg hover:border-primary-100 hover:translate-y-[-2px] cursor-pointer"
					>
						<div class="flex min-w-0 flex-1 flex-col p-5">
							<div class="flex items-start">
								<div
									class="flex justify-center items-center text-lg font-medium text-white bg-indigo-600 rounded-lg transition-transform size-12 group-hover:scale-110"
								>
									{{ item.name ? item.name.substring(0, 1).toUpperCase() : '' }}
								</div>
								<div class="min-w-0 overflow-hidden flex-1 ml-3">
									<div class="text-base font-medium text-gray-900 truncate dark:text-white">
										{{ item.name }}
									</div>
									<div class="flex min-w-0 items-center mt-1 text-xs text-gray-500 dark:text-gray-400">
										<el-icon class="mr-1"><Monitor /></el-icon>
										<span class="truncate">{{ getMcpTypeLabel(item.mcpType) }}</span>
									</div>
								</div>
								<el-tag class="ml-3 shrink-0" size="small" :type="item.mcpEnabled === '1' ? 'success' : 'info'">
									{{ item.mcpEnabled === '1' ? t('aiMcpConfigUi.enabled2') : t('aiMcpConfigUi.disabled') }}
								</el-tag>
							</div>

							<div
								class="mt-4 text-sm leading-6 text-gray-600 transition-colors dark:text-gray-300 line-clamp-3 hover:text-primary-500"
								:title="item.description || t('aiMcpConfigUi.noDescription')"
							>
								{{ item.description || t('aiMcpConfigUi.noDescription') }}
							</div>

							<div class="mt-4 space-y-1 text-xs text-gray-500 dark:text-gray-400">
								<div class="flex min-w-0 items-center">
									<el-icon class="mr-1 shrink-0"><Platform /></el-icon>
									<span class="min-w-0 truncate">{{ t('aiMcpConfigUi.type2') }} {{ getMcpTypeLabel(item.mcpType) }}</span>
								</div>
								<div class="flex min-w-0 items-center">
									<el-icon class="mr-1 shrink-0"><Setting /></el-icon>
									<span class="min-w-0 truncate">{{ t('aiMcpConfigUi.arguments2') }} {{ item.parameters || t('aiMcpConfigUi.none') }}</span>
								</div>
							</div>

							<div class="mt-auto pt-4" @click.stop>
								<div class="flex items-center justify-between gap-3 border-t border-gray-100 pt-3 dark:border-gray-700">
									<div class="flex min-w-0 items-center">
										<el-button
											class="!p-2 text-gray-600 rounded-full transition-colors dark:text-gray-300 hover:text-primary hover:bg-gray-100 dark:hover:bg-gray-700"
											text
											type="primary"
											v-auth="'knowledge_aiMcpConfig_edit'"
											@click="formDialogRef.openDialog(item.mcpId)"
										>
											<el-icon><EditPen /></el-icon>
										</el-button>

										<div class="mx-2 w-px h-4 bg-gray-200 dark:bg-gray-700"></div>

										<el-button
											class="!p-2 text-gray-600 rounded-full transition-colors dark:text-gray-300 hover:text-primary hover:bg-gray-100 dark:hover:bg-gray-700"
											text
											type="primary"
											v-auth="'knowledge_aiMcpConfig_del'"
											@click="handleDelete([item.mcpId])"
										>
											<el-icon><Delete /></el-icon>
										</el-button>
										<!--工具能力-->
										<el-button
											class="!p-2 text-gray-600 rounded-full transition-colors dark:text-gray-300 hover:text-primary hover:bg-gray-100 dark:hover:bg-gray-700"
											text
											type="primary"
											@click="handleOpenToolsDrawer(item)"
											:title="t('aiMcpConfigUi.viewTools')"
										>
											<el-icon><Tools /></el-icon>
										</el-button>

										<div class="mx-2 w-px h-4 bg-gray-200 dark:bg-gray-700"></div>

										<el-button
											class="!p-2 text-gray-600 rounded-full transition-colors dark:text-gray-300 hover:text-primary hover:bg-gray-100 dark:hover:bg-gray-700"
											text
											type="primary"
											@click="handleNavigateToChat(item)"
											:title="t('aiMcpConfigUi.openChat')"
										>
											<el-icon><ChatDotRound /></el-icon>
										</el-button>
									</div>

									<el-checkbox
										class="shrink-0"
										:value="selectObjs.includes(item.mcpId)"
										@change="(val: boolean) => handleCardSelect(val, item.mcpId)"
									></el-checkbox>
								</div>
								<div class="mt-2 flex items-center text-xs text-gray-500 dark:text-gray-400 whitespace-nowrap">
									<el-icon class="mr-1 shrink-0"><Clock /></el-icon>
									<span>{{ parseDate(item.createTime) }}</span>
								</div>
							</div>
						</div>
					</div>
				</div>
			</el-scrollbar>

			<!-- 无数据显示 -->
			<el-empty v-if="!state.dataList || state.dataList.length === 0" :description="t('aiMcpConfigUi.noData')"></el-empty>

			<pagination @size-change="sizeChangeHandle" @current-change="currentChangeHandle" v-bind="state.pagination" />
		</div>

		<!-- 编辑、新增  -->
		<form-dialog ref="formDialogRef" @refresh="getDataList(false)" />

		<!-- 工具抽屉 -->
		<tools-drawer ref="toolsDrawerRef" />
	</div>
</template>

<script setup lang="ts" name="systemAiMcpConfig">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { BasicTableProps, useTable } from '/@/hooks/table';
import { fetchList, delObjs } from '/@/api/knowledge/aiMcpConfig';
import { useMessage, useMessageBox } from '/@/hooks/message';
import { useDict } from '/@/hooks/dict';
import { EditPen, Delete, Monitor, Platform, Setting, ChatDotRound, Tools } from '@element-plus/icons-vue';
import { useRouter } from 'vue-router';

// 引入组件
const FormDialog = defineAsyncComponent(() => import('./form.vue'));
const ToolsDrawer = defineAsyncComponent(() => import('./tools.vue'));
// 定义查询字典

const { yes_no_type } = useDict('yes_no_type');
// 定义变量内容
const formDialogRef = ref();
const toolsDrawerRef = ref();
// 搜索变量
const queryRef = ref();
const showSearch = ref(true);
// 多选变量
const selectObjs = ref([]) as any;
const multiple = ref(true);
// 路由实例
const router = useRouter();

const state: BasicTableProps = reactive<BasicTableProps>({
	queryForm: {
		mcpEnabled: '1',
	},
	pageList: fetchList,
	dataList: [],
});

//  table hook
const { getDataList, currentChangeHandle, sizeChangeHandle, downBlobFile } = useTable(state);

const getMcpTypeLabel = (mcpType?: string) => {
	const typeMap: Record<string, string> = {
		STEAMABLE: 'Streamable HTTP',
		STDIO: 'STDIO',
	};
	return mcpType ? typeMap[mcpType] || mcpType : t('aiMcpConfigUi.none');
};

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
	downBlobFile('/knowledge/aiMcpConfig/export', { ...state.queryForm, ids: selectObjs.value }, 'aiMcpConfig.xlsx');
};

// 多选事件 - 为卡片视图添加的选择函数
const handleCardSelect = (selected: boolean, mcpId: string) => {
	if (selected) {
		selectObjs.value.push(mcpId);
	} else {
		selectObjs.value = selectObjs.value.filter((id: string) => id !== mcpId);
	}
	multiple.value = selectObjs.value.length === 0;
};

// 删除操作
const handleDelete = async (ids: string[]) => {
	try {
		await useMessageBox().confirm(t('aiMcpConfigUi.thisActionPermanentlyDeletesTheSelectedRecords'));
	} catch {
		return;
	}

	try {
		await delObjs(ids);
		getDataList();
		useMessage().success(t('aiMcpConfigUi.deletedSuccessfully'));
	} catch (err: any) {
		useMessage().error(err.msg);
	}
};

// 导航到聊天页面
const handleNavigateToChat = (item: any) => {
	// 将所需参数传递给路由，并导航到 AI 聊天页面
	router.push({
		path: '/knowledge/aiChat/index',
		query: {
			datasetId: '-8', // 固定使用 Chat2BI 知识库ID
			mcpId: item.mcpId,
		},
	});
};

// 打开工具抽屉
const handleOpenToolsDrawer = (item: any) => {
	toolsDrawerRef.value?.openDrawer(item);
};
</script>

<style lang="scss" scoped>
:deep(.el-scrollbar__wrap) {
	overflow-x: hidden !important;
}

:deep(.el-checkbox) {
	margin-right: 0;
}

.bg-primary-100 {
	background-color: var(--el-color-primary-light-9);
}

.text-primary-500 {
	color: var(--el-color-primary);
}
</style>
