<template>
	<div class="layout-padding">
		<div class="layout-padding-auto layout-padding-view">
			<el-row v-show="showSearch">
				<el-form :model="state.queryForm" ref="queryRef" :inline="true" @keyup.enter="getDataList">
					<el-form-item :label="t('aiSkillsUi.skillName')" prop="name">
						<el-input :placeholder="t('aiSkillsUi.enterASkillName')" v-model="state.queryForm.name" />
					</el-form-item>
					<el-form-item :label="t('aiSkillsUi.enabled')" prop="skillEnabled">
						<el-radio-group v-model="state.queryForm.skillEnabled">
							<el-radio :value="item.value" v-for="(item, index) in yes_no_type" border :key="index">{{ item.label }}</el-radio>
						</el-radio-group>
					</el-form-item>
					<el-form-item>
						<el-button icon="search" type="primary" @click="getDataList"> {{ t('aiSkillsUi.search') }} </el-button>
						<el-button icon="Refresh" @click="resetQuery">{{ t('aiSkillsUi.reset') }}</el-button>
					</el-form-item>
				</el-form>
			</el-row>
			<el-row>
				<div class="mb8" style="width: 100%">
					<el-button :icon="Plus" type="primary" class="ml10" @click="formDialogRef.openDialog()" v-auth="'knowledge_aiSkills_add'">
						{{ t('aiSkillsUi.addSkill') }}
					</el-button>
					<el-button icon="Upload" type="primary" class="ml10" @click="uploadDialogRef.openDialog()" v-auth="'knowledge_aiSkills_add'">
						{{ t('aiSkillsUi.uploadSkill') }}
					</el-button>
					<el-button plain :disabled="multiple" icon="Delete" type="primary" v-auth="'knowledge_aiSkills_del'" @click="handleDelete(selectObjs)">
						{{ t('aiSkillsUi.delete') }}
					</el-button>
					<right-toolbar v-model:showSearch="showSearch" class="ml10 mr20" style="float: right" @queryTable="getDataList"></right-toolbar>
				</div>
			</el-row>

			<el-scrollbar class="h-[calc(100vh-280px)] mb-4">
				<div class="grid gap-6 [grid-template-columns:repeat(auto-fill,minmax(20rem,1fr))]">
					<div
						v-for="item in state.dataList"
						:key="item.skillId"
						@click="handleNavigateToChat(item)"
						class="group flex h-full min-h-[17rem] overflow-hidden bg-white rounded-lg shadow-sm border border-gray-100 transition-all duration-300 dark:bg-gray-800 dark:border-gray-700 hover:shadow-lg hover:border-primary-light-7 hover:translate-y-[-2px] cursor-pointer"
					>
						<div class="flex min-w-0 flex-1 flex-col p-5">
							<div class="flex items-start">
								<div
									class="flex shrink-0 items-center justify-center text-lg font-medium text-white transition-transform bg-purple-600 rounded-lg size-12 group-hover:scale-110"
								>
									{{ item.name ? item.name.substring(0, 1).toUpperCase() : '' }}
								</div>
								<div class="min-w-0 flex-1 ml-3 overflow-hidden">
									<div class="text-base font-medium text-gray-900 truncate dark:text-white">
										{{ item.displayName || item.name }}
									</div>
									<div class="flex min-w-0 items-center mt-1 text-xs text-gray-500 dark:text-gray-400">
										<el-icon class="mr-1 shrink-0"><MagicStick /></el-icon>
										<span class="truncate">{{ item.version || '1.0.0' }}</span>
									</div>
								</div>
								<el-tag class="ml-3 shrink-0" size="small" :type="item.skillEnabled === '1' ? 'success' : 'info'">
									{{ item.skillEnabled === '1' ? t('aiSkillsUi.enabled2') : t('aiSkillsUi.disabled') }}
								</el-tag>
							</div>

							<div
								class="mt-4 text-sm leading-6 text-gray-600 transition-colors dark:text-gray-300 line-clamp-3"
								:title="item.description || t('aiSkillsUi.noDescription')"
							>
								{{ item.description || t('aiSkillsUi.noDescription') }}
							</div>

							<div class="mt-4 space-y-1 text-xs text-gray-500 dark:text-gray-400">
								<div class="flex min-w-0 items-center" v-if="item.model">
									<el-icon class="mr-1 shrink-0"><Cpu /></el-icon>
									<span class="min-w-0 truncate">{{ t('aiSkillsUi.model') }} {{ item.model }}</span>
								</div>
								<div class="flex min-w-0 items-center" v-if="item.agentType">
									<el-icon class="mr-1 shrink-0"><Connection /></el-icon>
									<span class="min-w-0 truncate">{{ t('aiSkillsUi.agent') }} {{ item.agentType }}</span>
								</div>
								<div class="flex min-w-0 items-center" v-if="item.userInvocable === '1'">
									<el-icon class="mr-1 shrink-0"><User /></el-icon>
									<span class="min-w-0 truncate">{{ t('aiSkillsUi.userInvocable') }}{{ item.name }}</span>
								</div>
							</div>

							<div class="mt-auto pt-4" @click.stop>
								<div class="flex items-center justify-between gap-3 border-t border-gray-100 pt-3 dark:border-gray-700">
									<div class="flex min-w-0 items-center">
										<el-button
											class="!p-2 text-gray-600 rounded-full transition-colors dark:text-gray-300 hover:text-primary hover:bg-gray-100 dark:hover:bg-gray-700"
											text
											type="primary"
											v-auth="'knowledge_aiSkills_edit'"
											@click="formDialogRef.openDialog(item.skillId)"
										>
											<el-icon><EditPen /></el-icon>
										</el-button>

										<div class="w-px h-4 mx-2 bg-gray-200 dark:bg-gray-700"></div>

										<el-button
											class="!p-2 text-gray-600 rounded-full transition-colors dark:text-gray-300 hover:text-primary hover:bg-gray-100 dark:hover:bg-gray-700"
											text
											type="primary"
											v-auth="'knowledge_aiSkills_del'"
											@click="handleDelete([item.skillId])"
										>
											<el-icon><Delete /></el-icon>
										</el-button>

										<el-button
											class="!p-2 text-gray-600 rounded-full transition-colors dark:text-gray-300 hover:text-primary hover:bg-gray-100 dark:hover:bg-gray-700"
											text
											type="primary"
											v-auth="'knowledge_aiSkills_view'"
											@click="handleOpenFilesDrawer(item)"
											:title="t('aiSkillsUi.viewSupportFiles')"
										>
											<el-icon><Document /></el-icon>
										</el-button>

										<div class="w-px h-4 mx-2 bg-gray-200 dark:bg-gray-700"></div>

										<el-button
											class="!p-2 text-gray-600 rounded-full transition-colors dark:text-gray-300 hover:text-primary hover:bg-gray-100 dark:hover:bg-gray-700"
											text
											type="primary"
											@click="handleNavigateToChat(item)"
											:title="t('aiSkillsUi.openChat')"
										>
											<el-icon><ChatDotRound /></el-icon>
										</el-button>
									</div>

									<el-checkbox
										class="shrink-0"
										:value="selectObjs.includes(item.skillId)"
										@change="(val: boolean) => handleCardSelect(val, item.skillId)"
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
			<el-empty v-if="!state.dataList || state.dataList.length === 0" :description="t('aiSkillsUi.noData')"></el-empty>

			<pagination @size-change="sizeChangeHandle" @current-change="currentChangeHandle" v-bind="state.pagination" />
		</div>

		<!-- 编辑  -->
		<form-dialog ref="formDialogRef" @refresh="getDataList(false)" />

		<!-- 上传对话框 -->
		<upload-dialog ref="uploadDialogRef" @refresh="getDataList(false)" />

		<!-- 文件列表抽屉 -->
		<files-drawer ref="filesDrawerRef" />
	</div>
</template>

<script setup lang="ts" name="systemAiSkills">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { BasicTableProps, useTable } from '/@/hooks/table';
import { fetchList, delObjs } from '/@/api/knowledge/aiSkills';
import { useMessage, useMessageBox } from '/@/hooks/message';
import { useDict } from '/@/hooks/dict';
import { EditPen, Delete, MagicStick, Cpu, Connection, User, Document, ChatDotRound, Plus } from '@element-plus/icons-vue';
import { useRouter } from 'vue-router';

// 引入组件
const FormDialog = defineAsyncComponent(() => import('./form.vue'));
const UploadDialog = defineAsyncComponent(() => import('./upload.vue'));
const FilesDrawer = defineAsyncComponent(() => import('./files.vue'));

// 定义查询字典
const { yes_no_type } = useDict('yes_no_type');

// 定义变量内容
const formDialogRef = ref();
const uploadDialogRef = ref();
const filesDrawerRef = ref();

// 路由实例
const router = useRouter();

// 搜索变量
const queryRef = ref();
const showSearch = ref(true);

// 多选变量
const selectObjs = ref([]) as any;
const multiple = ref(true);

const state: BasicTableProps = reactive<BasicTableProps>({
	queryForm: {
		skillEnabled: '1',
	},
	pageList: fetchList,
	dataList: [],
});

//  table hook
const { getDataList, currentChangeHandle, sizeChangeHandle } = useTable(state);

// 清空搜索条件
const resetQuery = () => {
	queryRef.value?.resetFields();
	selectObjs.value = [];
	getDataList();
};

// 多选事件
const handleCardSelect = (selected: boolean, skillId: string) => {
	if (selected) {
		selectObjs.value.push(skillId);
	} else {
		selectObjs.value = selectObjs.value.filter((id: string) => id !== skillId);
	}
	multiple.value = selectObjs.value.length === 0;
};

// 删除操作
const handleDelete = async (ids: string[]) => {
	try {
		await useMessageBox().confirm(t('aiSkillsUi.thisActionPermanentlyDeletesTheSelectedRecords'));
	} catch {
		return;
	}

	try {
		await delObjs(ids);
		getDataList();
		useMessage().success(t('aiSkillsUi.deletedSuccessfully'));
	} catch (err: any) {
		useMessage().error(err.msg);
	}
};

// 打开文件列表抽屉
const handleOpenFilesDrawer = (item: any) => {
	filesDrawerRef.value?.openDrawer(item);
};

// 导航到聊天页面
const handleNavigateToChat = (item: any) => {
	router.push({
		path: '/knowledge/aiChat/index',
		query: {
			datasetId: '-10', // 固定使用 Skill 聊天模式ID
			skillId: item.skillId,
		},
	});
};
</script>

<style lang="scss" scoped>
:deep(.el-scrollbar__wrap) {
	overflow-x: hidden !important;
}

:deep(.el-checkbox) {
	margin-right: 0;
}
</style>
