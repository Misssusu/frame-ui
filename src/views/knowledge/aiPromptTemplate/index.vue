<template>
	<div class="layout-padding">
		<div class="layout-padding-auto layout-padding-view">
			<!-- 搜索区域 -->
			<el-row class="ml10" v-show="showSearch">
				<el-form :model="state.queryForm" ref="queryRef" :inline="true" @keyup.enter="getDataList">
					<el-form-item :label="$t('aiPromptTemplateUi.code')" prop="code">
						<el-input v-model="state.queryForm.code" :placeholder="$t('aiPromptTemplateUi.enterACode')" clearable style="max-width: 180px" />
					</el-form-item>
					<el-form-item :label="$t('aiPromptTemplateUi.name')" prop="name">
						<el-input v-model="state.queryForm.name" :placeholder="$t('aiPromptTemplateUi.enterAName')" clearable style="max-width: 180px" />
					</el-form-item>
					<el-form-item :label="$t('aiPromptTemplateUi.category')" prop="category">
						<el-select v-model="state.queryForm.category" :placeholder="$t('aiPromptTemplateUi.selectCategory')" clearable style="max-width: 180px">
							<el-option label="RAG" value="RAG" />
							<el-option label="SQL" value="SQL" />
							<el-option label="OCR" value="OCR" />
							<el-option label="MCP" value="MCP" />
							<el-option label="PPT" value="PPT" />
							<el-option :label="$t('aiPromptTemplateUi.other')" value="OTHER" />
						</el-select>
					</el-form-item>
					<el-form-item :label="$t('aiPromptTemplateUi.status')" prop="status">
						<el-select v-model="state.queryForm.status" :placeholder="$t('aiPromptTemplateUi.selectStatus')" clearable style="max-width: 180px">
							<el-option :label="$t('aiPromptTemplateUi.enable')" value="1" />
							<el-option :label="$t('aiPromptTemplateUi.disable')" value="0" />
						</el-select>
					</el-form-item>
					<el-form-item :label="$t('aiPromptTemplateUi.builtIn')" prop="systemFlag">
						<el-select v-model="state.queryForm.systemFlag" :placeholder="$t('aiPromptTemplateUi.select')" clearable style="max-width: 180px">
							<el-option :label="$t('aiPromptTemplateUi.yes')" value="1" />
							<el-option :label="$t('aiPromptTemplateUi.no')" value="0" />
						</el-select>
					</el-form-item>
					<el-form-item>
						<el-button icon="Search" type="primary" @click="getDataList">{{ $t('aiPromptTemplateUi.search') }}</el-button>
						<el-button icon="Refresh" @click="resetQuery">{{ $t('aiPromptTemplateUi.reset') }}</el-button>
					</el-form-item>
				</el-form>
			</el-row>

			<!-- 操作栏 -->
			<el-row>
				<div class="mb8" style="width: 100%">
					<el-button class="ml10" icon="folder-add" type="primary" @click="formDialogRef.openDialog()" v-auth="'knowledge_aiPrompt_add'">{{
						$t('aiPromptTemplateUi.add')
					}}</el-button>
					<el-button plain class="ml10" icon="Delete" type="primary" :disabled="multiple" @click="handleDelete()" v-auth="'knowledge_aiPrompt_del'">{{
						$t('aiPromptTemplateUi.delete')
					}}</el-button>
					<el-button plain class="ml10" icon="RefreshRight" type="primary" @click="handleRefreshCache" v-auth="'knowledge_aiPrompt_del'">{{
						$t('aiPromptTemplateUi.refreshCache')
					}}</el-button>
					<right-toolbar
						v-model:showSearch="showSearch"
						:export="false"
						@exportExcel="exportExcel"
						@queryTable="getDataList"
						class="ml10"
						style="float: right; margin-right: 20px"
					/>
				</div>
			</el-row>

			<!-- 表格 -->
			<el-table
				:data="state.dataList"
				v-loading="state.loading"
				border
				row-key="id"
				@selection-change="selectionChangeHandle"
				style="width: 100%"
				:cell-style="tableStyle?.cellStyle"
				:header-cell-style="tableStyle?.headerCellStyle"
			>
				<el-table-column type="selection" width="40" align="center" :selectable="checkSelectable" />
				<el-table-column type="index" :label="$t('aiPromptTemplateUi.number')" width="60" />
				<el-table-column prop="code" :label="$t('aiPromptTemplateUi.code')" show-overflow-tooltip />
				<el-table-column prop="name" :label="$t('aiPromptTemplateUi.name')" show-overflow-tooltip />
				<el-table-column prop="category" :label="$t('aiPromptTemplateUi.category')" width="100" show-overflow-tooltip />
				<el-table-column prop="templateType" :label="$t('aiPromptTemplateUi.templateType')" width="150" show-overflow-tooltip>
					<template #default="scope">
						<el-tag v-if="scope.row.templateType === 'FREEMARKER'" type="primary">FreeMarker</el-tag>
						<el-tag v-else type="info">StringTemplate</el-tag>
					</template>
				</el-table-column>
				<el-table-column prop="version" :label="$t('aiPromptTemplateUi.version')" width="80" show-overflow-tooltip />
				<el-table-column prop="status" :label="$t('aiPromptTemplateUi.enable')" width="80" show-overflow-tooltip>
					<template #default="scope">
						<dict-tag :options="yes_no_type" :value="scope.row.status"></dict-tag>
					</template>
				</el-table-column>
				<el-table-column prop="systemFlag" :label="$t('aiPromptTemplateUi.builtIn')" width="100" show-overflow-tooltip>
					<template #default="scope">
						<dict-tag :options="yes_no_type" :value="scope.row.systemFlag"></dict-tag>
					</template>
				</el-table-column>
				<el-table-column prop="updateTime" :label="$t('aiPromptTemplateUi.updatedAt')" width="160" show-overflow-tooltip />
				<el-table-column :label="$t('aiPromptTemplateUi.actions')" width="320">
					<template #default="scope">
						<el-button
							text
							type="primary"
							icon="edit-pen"
							:disabled="isPreviewMode"
							@click="formDialogRef.openDialog(scope.row.id)"
							v-auth="'knowledge_aiPrompt_edit'"
							>{{ $t('aiPromptTemplateUi.edit') }}</el-button
						>
						<el-button
							text
							type="primary"
							icon="Clock"
							:disabled="isPreviewMode"
							@click="historyDialogRef.openDialog(scope.row)"
							v-auth="'knowledge_aiPrompt_view'"
							>{{ $t('aiPromptTemplateUi.history') }}</el-button
						>
						<el-button
							text
							type="primary"
							icon="magic-stick"
							:disabled="isPreviewMode"
							@click="optimizeDialogRef.openDialog(scope.row)"
							v-auth="'knowledge_aiPrompt_edit'"
							>{{ $t('aiPromptTemplateUi.optimize') }}</el-button
						>
						<el-button
							text
							type="primary"
							icon="View"
							:disabled="isPreviewMode"
							@click="previewDialogRef.openDialog(scope.row)"
							v-auth="'knowledge_aiPrompt_view'"
							>{{ $t('aiPromptTemplateUi.preview') }}</el-button
						>
						<el-button
							text
							type="primary"
							icon="delete"
							:disabled="scope.row.systemFlag === '1'"
							@click="handleDelete([scope.row.id])"
							v-auth="'knowledge_aiPrompt_del'"
							>{{ $t('aiPromptTemplateUi.delete') }}</el-button
						>
					</template>
				</el-table-column>
			</el-table>

			<pagination @size-change="sizeChangeHandle" @current-change="currentChangeHandle" v-bind="state.pagination" />
		</div>

		<!-- 子组件 -->
		<FormDialog ref="formDialogRef" @refresh="getDataList" />
		<HistoryDialog ref="historyDialogRef" />
		<PreviewDialog ref="previewDialogRef" />
		<OptimizeDialog ref="optimizeDialogRef" @refresh="getDataList" />
	</div>
</template>

<script setup lang="ts" name="AiPromptTemplate">
import { i18n } from '/@/i18n';

import { BasicTableProps, useTable } from '/@/hooks/table';
import { useDict } from '/@/hooks/dict';
import { useMessage, useMessageBox } from '/@/hooks/message';
import { fetchList, delObjs, refreshCache } from '/@/api/knowledge/aiPromptTemplate';

// 引入组件
const FormDialog = defineAsyncComponent(() => import('./form.vue'));
const HistoryDialog = defineAsyncComponent(() => import('./history.vue'));
const PreviewDialog = defineAsyncComponent(() => import('./preview.vue'));
const OptimizeDialog = defineAsyncComponent(() => import('./optimize.vue'));

const { yes_no_type } = useDict('yes_no_type');

// 定义变量
const queryRef = ref();
const formDialogRef = ref();
const historyDialogRef = ref();
const previewDialogRef = ref();
const optimizeDialogRef = ref();
const showSearch = ref(true);
const multiple = ref(true);
const selectObjs = ref([]) as any;

// 检测是否为演示环境
const isPreviewMode = import.meta.env.VITE_PREVIEW_MODEL === 'true';

// 表格状态
const state: BasicTableProps = reactive<BasicTableProps>({
	queryForm: {},
	pageList: fetchList,
	descs: ['update_time'],
});

// table hook
const { getDataList, currentChangeHandle, sizeChangeHandle, tableStyle } = useTable(state);

// 重置查询
const resetQuery = () => {
	queryRef.value?.resetFields();
	getDataList();
};

// 多选事件
const selectionChangeHandle = (objs: { id: string }[]) => {
	selectObjs.value = objs.map(({ id }) => id);
	multiple.value = !objs.length;
};

// 判断行是否可选（系统内置不可选）
const checkSelectable = (row: any) => {
	return row.systemFlag !== '1';
};

// 删除
const handleDelete = async (ids?: string[]) => {
	const _ids = ids || selectObjs.value;
	if (!_ids || _ids.length === 0) {
		useMessage().warning(i18n.global.t('aiPromptTemplateUi.selectDataToDelete'));
		return;
	}

	// 前端校验：检查是否包含系统内置记录
	if (!ids) {
		// 批量删除：从选中数据中检查
		const dataList = state.dataList?.filter((item: any) => _ids.includes(item.id)) || [];
		const hasSystem = dataList.some((item: any) => item.systemFlag === '1');
		if (hasSystem) {
			useMessage().warning(i18n.global.t('aiPromptTemplateUi.theSelectionContainsBuiltInTemplatesAndCannotBe'));
			return;
		}
	} else {
		// 单个删除：从当前行数据检查
		const record = state.dataList?.find((item: any) => item.id === ids[0]);
		if (record && record.systemFlag === '1') {
			useMessage().warning(i18n.global.t('aiPromptTemplateUi.builtInTemplatesCannotBeDeleted'));
			return;
		}
	}

	try {
		await useMessageBox().confirm(i18n.global.t('aiPromptTemplateUi.deleteTheSelectedData'));
	} catch {
		return;
	}

	try {
		await delObjs(_ids);
		getDataList();
		useMessage().success(i18n.global.t('aiPromptTemplateUi.deleted'));
	} catch (err: any) {
		useMessage().error(err.msg || i18n.global.t('aiPromptTemplateUi.cannotDelete'));
	}
};

// 刷新缓存
const handleRefreshCache = async () => {
	try {
		await refreshCache();
		useMessage().success(i18n.global.t('aiPromptTemplateUi.cacheRefreshed'));
	} catch (err: any) {
		useMessage().error(err.msg || i18n.global.t('aiPromptTemplateUi.cannotRefreshCache'));
	}
};

// 导出
const exportExcel = () => {
	useMessage().info(i18n.global.t('aiPromptTemplateUi.exportIsUnderDevelopment'));
};
</script>
