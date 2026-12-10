<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { useDateFormat } from '@vueuse/core';
import { reactive, shallowRef } from 'vue';
import { fetchGatewayDaily } from '/@/api/knowledge/aiGateway';
import { BasicTableProps, useTable } from '/@/hooks/table';
import type { GatewayDailyQuery } from '/@/types/aiGateway';
import { formatTokens } from '../model';

const toDateText = (date: Date) => useDateFormat(date, 'YYYY-MM-DD').value;
const defaultRange = (): [string, string] => {
	const today = new Date();
	const start = new Date(today);
	start.setDate(today.getDate() - 6);
	return [toDateText(start), toDateText(today)];
};
const dateRange = shallowRef<[string, string]>(defaultRange());
const state = reactive<BasicTableProps>({
	queryForm: { username: '', modelName: '' },
	pageList: (params: GatewayDailyQuery) =>
		fetchGatewayDaily({
			...params,
			startDate: dateRange.value[0],
			endDate: dateRange.value[1],
		}),
});
const { getDataList, currentChangeHandle, sizeChangeHandle, tableStyle } = useTable(state);

const reset = () => {
	state.queryForm.username = '';
	state.queryForm.modelName = '';
	dateRange.value = defaultRange();
	getDataList();
};
</script>

<template>
	<div>
		<el-form :inline="true" :model="state.queryForm" @submit.prevent>
			<el-form-item :label="t('aiGatewayUi.username')">
				<el-input v-model="state.queryForm.username" clearable :placeholder="t('aiGatewayUi.username')" class="w-[150px]" />
			</el-form-item>
			<el-form-item :label="t('aiGatewayUi.model')">
				<el-input v-model="state.queryForm.modelName" clearable :placeholder="t('aiGatewayUi.modelName')" class="w-[170px]" />
			</el-form-item>
			<el-form-item :label="t('aiGatewayUi.date')">
				<el-date-picker
					v-model="dateRange"
					type="daterange"
					value-format="YYYY-MM-DD"
					:start-placeholder="t('aiGatewayUi.startDate')"
					:end-placeholder="t('aiGatewayUi.endDate')"
				/>
			</el-form-item>
			<el-form-item>
				<el-button type="primary" icon="Search" @click="getDataList">{{ t('aiGatewayUi.search') }}</el-button>
				<el-button icon="Refresh" @click="reset">{{ t('aiGatewayUi.reset') }}</el-button>
			</el-form-item>
		</el-form>

		<el-table
			:data="state.dataList"
			v-loading="state.loading"
			border
			:cell-style="tableStyle.cellStyle"
			:header-cell-style="tableStyle.headerCellStyle"
		>
			<el-table-column prop="statDate" :label="t('aiGatewayUi.date')" width="120" />
			<el-table-column prop="username" :label="t('aiGatewayUi.username')" min-width="120" show-overflow-tooltip />
			<el-table-column prop="modelName" :label="t('aiGatewayUi.model')" min-width="150" show-overflow-tooltip />
			<el-table-column prop="successCount" :label="t('aiGatewayUi.successful')" width="90" />
			<el-table-column prop="rejectCount" :label="t('aiGatewayUi.rejected')" width="90" />
			<el-table-column prop="errorCount" :label="t('aiGatewayUi.failed')" width="90" />
			<el-table-column prop="promptTokens" :label="t('aiGatewayUi.inputTokensM')" width="130">
				<template #default="{ row }">{{ formatTokens(row.promptTokens) }}</template>
			</el-table-column>
			<el-table-column prop="completionTokens" :label="t('aiGatewayUi.outputTokensM')" width="130">
				<template #default="{ row }">{{ formatTokens(row.completionTokens) }}</template>
			</el-table-column>
			<el-table-column prop="totalTokens" :label="t('aiGatewayUi.totalTokensM')" width="120">
				<template #default="{ row }">{{ formatTokens(row.totalTokens) }}</template>
			</el-table-column>
			<el-table-column prop="cachedTokens" :label="t('aiGatewayUi.cachedTokensM')" width="130">
				<template #default="{ row }">{{ formatTokens(row.cachedTokens) }}</template>
			</el-table-column>
			<el-table-column prop="reasoningTokens" :label="t('aiGatewayUi.reasoningTokensM')" width="130">
				<template #default="{ row }">{{ formatTokens(row.reasoningTokens) }}</template>
			</el-table-column>
		</el-table>
		<pagination
			:current="state.pagination?.current"
			:size="state.pagination?.size"
			:total="state.pagination?.total"
			@current-change="currentChangeHandle"
			@size-change="sizeChangeHandle"
		/>
	</div>
</template>
