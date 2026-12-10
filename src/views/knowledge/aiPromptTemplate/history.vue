<template>
	<el-dialog :title="$t('aiPromptTemplateUi.versionHistory')" v-model="visible" width="80%" draggable>
		<div class="mb-4">
			<el-tag type="info">{{ $t('aiPromptTemplateUi.currentTemplateLabel', { value: currentTemplate.name }) }}</el-tag>
			<el-tag type="success" class="ml-2">{{ $t('aiPromptTemplateUi.currentVersionLabel', { value: currentTemplate.version }) }}</el-tag>
		</div>

		<el-table
			:data="historyList"
			v-loading="loading"
			border
			row-key="version"
			style="width: 100%"
			:cell-style="tableStyle?.cellStyle"
			:header-cell-style="tableStyle?.headerCellStyle"
		>
			<el-table-column type="index" :label="$t('aiPromptTemplateUi.number')" width="60" />
			<el-table-column prop="version" :label="$t('aiPromptTemplateUi.versionNumber')" width="100" align="center">
				<template #default="scope">
					<el-tag type="primary">v{{ scope.row.version }}</el-tag>
				</template>
			</el-table-column>
			<el-table-column prop="changeType" :label="$t('aiPromptTemplateUi.changeType')" width="120" align="center">
				<template #default="scope">
					<el-tag v-if="scope.row.changeType === 'CREATE'" type="success">{{ $t('aiPromptTemplateUi.create') }}</el-tag>
					<el-tag v-else-if="scope.row.changeType === 'UPDATE'" type="primary">{{ $t('aiPromptTemplateUi.update') }}</el-tag>
					<el-tag v-else type="warning">{{ $t('aiPromptTemplateUi.rollBack') }}</el-tag>
				</template>
			</el-table-column>
			<el-table-column prop="changeDescription" :label="$t('aiPromptTemplateUi.changeDescription')" show-overflow-tooltip />
			<el-table-column prop="createBy" :label="$t('aiPromptTemplateUi.changedBy')" width="120" />
			<el-table-column prop="createTime" :label="$t('aiPromptTemplateUi.changedAt')" width="160" />
			<el-table-column :label="$t('aiPromptTemplateUi.actions')" width="240" align="center">
				<template #default="scope">
					<el-button link type="primary" icon="Sort" @click="openDiff(scope.row)">{{ $t('aiPromptTemplateUi.versionComparison') }}</el-button>
					<el-button
						link
						type="warning"
						icon="RefreshLeft"
						@click="handleRollback(scope.row)"
						:disabled="scope.row.version === currentTemplate.version"
						>{{ $t('aiPromptTemplateUi.rollBack') }}</el-button
					>
				</template>
			</el-table-column>
		</el-table>

		<!-- 版本对比组件 -->
		<DiffDialog ref="diffDialogRef" :current-template="currentTemplate" :history-list="historyList" />
	</el-dialog>
</template>

<script setup lang="ts" name="AiPromptTemplateHistory">
import { i18n } from '/@/i18n';

import { useMessage, useMessageBox } from '/@/hooks/message';
import { fetchHistory, rollback } from '/@/api/knowledge/aiPromptTemplate';
import { useTable } from '/@/hooks/table';
import DiffDialog from './diff.vue';

// 定义变量
const visible = ref(false);
const loading = ref(false);
const historyList = ref([]) as any;
const currentTemplate = ref({}) as any;
const diffDialogRef = ref();

// 获取表格样式
const { tableStyle } = useTable({});

// 打开对话框
const openDialog = (row: any) => {
	visible.value = true;
	currentTemplate.value = row;
	loadHistory(row.code);
};

// 加载历史
const loadHistory = async (code: string) => {
	loading.value = true;
	try {
		const { data } = await fetchHistory(code);
		historyList.value = data || [];
	} catch (err: any) {
		useMessage().error(err.msg || i18n.global.t('aiPromptTemplateUi.cannotLoadHistory'));
	} finally {
		loading.value = false;
	}
};

// 打开版本对比
const openDiff = (row: any) => {
	diffDialogRef.value.openDialog(row.version);
};

// 回滚
const handleRollback = async (row: any) => {
	try {
		await useMessageBox().confirm(i18n.global.t('aiPromptTemplateUi.rollBackToVersionVP0', { p0: row.version }));
		const changeDescription = await useMessageBox().prompt(i18n.global.t('aiPromptTemplateUi.enterARollbackDescription'));

		await rollback({
			templateId: currentTemplate.value.id,
			targetVersion: row.version,
			changeDescription: changeDescription || i18n.global.t('aiPromptTemplateUi.rollBackToVersionVP02', { p0: row.version }),
		});

		useMessage().success(i18n.global.t('aiPromptTemplateUi.rolledBack'));
		visible.value = false;
	} catch (err: any) {
		if (err !== 'cancel') {
			useMessage().error(err.msg || i18n.global.t('aiPromptTemplateUi.cannotRollBack'));
		}
	}
};

// 暴露方法
defineExpose({
	openDialog,
});
</script>
