<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { reactive, shallowRef } from 'vue';
import { fetchGatewayEvents } from '/@/api/knowledge/aiGateway';
import { useMessage } from '/@/hooks/message';
import { BasicTableProps, useTable } from '/@/hooks/table';
import type { GatewayEvent, GatewayEventQuery, GatewayLedgerType } from '/@/types/aiGateway';
import { callStatusLabel, callStatuses, errorMessage, formatInteger, formatTokens, gatewayEventLabel, periodLabel, usageSourceLabel } from '../model';

const props = defineProps<{
	ledgerType: GatewayLedgerType;
}>();

const message = useMessage();
const timeRange = shallowRef<[string, string]>();
const details = reactive<Record<string, GatewayEvent[]>>({});
const detailLoading = reactive<Record<string, boolean>>({});
const isCallLedger = props.ledgerType === 'CALL';
const state = reactive<BasicTableProps>({
	queryForm: { ledgerType: props.ledgerType, username: '', requestId: '', eventType: '', modelName: '', callStatus: '', errorCode: '' },
	pageList: (params: GatewayEventQuery) => {
		const query: GatewayEventQuery = { ...params };
		if (timeRange.value) [query.startTime, query.endTime] = timeRange.value;
		else {
			delete query.startTime;
			delete query.endTime;
		}
		return fetchGatewayEvents(query);
	},
});
const { getDataList, currentChangeHandle, sizeChangeHandle, tableStyle } = useTable(state);

const reset = () => {
	state.queryForm.username = '';
	state.queryForm.requestId = '';
	state.queryForm.eventType = '';
	state.queryForm.modelName = '';
	state.queryForm.callStatus = '';
	state.queryForm.errorCode = '';
	timeRange.value = undefined;
	getDataList();
};

const loadDetails = async (row: GatewayEvent, expandedRows: GatewayEvent[]) => {
	const expanded = expandedRows.some((item) => item.requestId === row.requestId);
	if (!expanded || details[row.requestId]) return;
	detailLoading[row.requestId] = true;
	try {
		const { data } = await fetchGatewayEvents({ current: 1, size: 20, requestId: row.requestId });
		details[row.requestId] = [...data.records].reverse();
	} catch (error) {
		message.error(errorMessage(error));
	} finally {
		detailLoading[row.requestId] = false;
	}
};

const eventTag = (eventType: string) => {
	if (eventType === 'ALERT' || eventType === 'REJECT') return 'danger';
	if (eventType === 'ADJUST' || eventType === 'QUOTA_MODE') return 'warning';
	if (eventType === 'SETTLE') return 'success';
	return 'info';
};

const eventToken = (value: number | null) => (value === null ? '-' : formatInteger(value));
</script>

<template>
	<div>
		<el-form :inline="true" :model="state.queryForm" @submit.prevent>
			<el-form-item :label="t('aiGatewayUi.username')">
				<el-input v-model="state.queryForm.username" clearable :placeholder="t('aiGatewayUi.username')" class="w-[150px]" />
			</el-form-item>
			<el-form-item :label="t('aiGatewayUi.requestId')">
				<el-input v-model="state.queryForm.requestId" clearable :placeholder="t('aiGatewayUi.exactMatch')" class="w-[190px]" />
			</el-form-item>
			<el-form-item v-if="isCallLedger" :label="t('aiGatewayUi.model')">
				<el-input v-model="state.queryForm.modelName" clearable :placeholder="t('aiGatewayUi.modelName')" class="w-[150px]" />
			</el-form-item>
			<el-form-item v-if="isCallLedger" :label="t('aiGatewayUi.status')">
				<el-select v-model="state.queryForm.callStatus" clearable :placeholder="t('aiGatewayUi.all')" class="w-[150px]">
					<el-option v-for="item in callStatuses" :key="item.value" :label="item.label" :value="item.value" />
				</el-select>
			</el-form-item>
			<el-form-item v-if="isCallLedger" :label="t('aiGatewayUi.errorCode')">
				<el-input v-model="state.queryForm.errorCode" clearable :placeholder="t('aiGatewayUi.errorCode')" class="w-[160px]" />
			</el-form-item>
			<el-form-item v-else :label="t('aiGatewayUi.event')">
				<el-select v-model="state.queryForm.eventType" clearable :placeholder="t('aiGatewayUi.all')" class="w-[150px]">
					<el-option :label="t('aiGatewayUi.quotaAdjustment')" value="ADJUST" />
					<el-option :label="t('aiGatewayUi.quotaMode')" value="QUOTA_MODE" />
					<el-option :label="t('aiGatewayUi.quotaAlert')" value="ALERT" />
				</el-select>
			</el-form-item>
			<el-form-item :label="t('aiGatewayUi.time')">
				<el-date-picker
					v-model="timeRange"
					type="datetimerange"
					value-format="YYYY-MM-DDTHH:mm:ss"
					:start-placeholder="t('aiGatewayUi.startTime')"
					:end-placeholder="t('aiGatewayUi.endTime')"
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
			@expand-change="loadDetails"
		>
			<el-table-column v-if="isCallLedger" type="expand" width="44">
				<template #default="{ row }">
					<div v-loading="detailLoading[row.requestId]" class="bg-gray-50 px-9 py-3 dark:bg-gray-800">
						<el-table
							:data="details[row.requestId] || []"
							size="small"
							:cell-style="tableStyle.cellStyle"
							:header-cell-style="tableStyle.headerCellStyle"
						>
							<el-table-column prop="eventType" :label="t('aiGatewayUi.rawEvent')" width="110">
								<template #default="{ row }">{{ gatewayEventLabel(row.eventType) }}</template>
							</el-table-column>
							<el-table-column prop="reservedTokens" :label="t('aiGatewayUi.reservedTokens')" width="135">
								<template #default="scope">{{ eventToken(scope.row.reservedTokens) }}</template>
							</el-table-column>
							<el-table-column prop="totalTokens" :label="t('aiGatewayUi.settledTokens')" width="135">
								<template #default="scope">{{ eventToken(scope.row.totalTokens) }}</template>
							</el-table-column>
							<el-table-column prop="usageSource" :label="t('aiGatewayUi.usageSource')" width="110">
								<template #default="{ row }">{{ usageSourceLabel(row.usageSource) }}</template>
							</el-table-column>
							<el-table-column prop="errorCode" :label="t('aiGatewayUi.errorCode')" min-width="150" show-overflow-tooltip />
							<el-table-column prop="createTime" :label="t('aiGatewayUi.eventTime')" width="170" />
						</el-table>
					</div>
				</template>
			</el-table-column>
			<el-table-column prop="eventType" :label="isCallLedger ? t('aiGatewayUi.result') : t('aiGatewayUi.event')" width="110">
				<template #default="{ row }"
					><el-tag :type="eventTag(row.eventType)">{{ gatewayEventLabel(row.eventType) }}</el-tag></template
				>
			</el-table-column>
			<el-table-column prop="username" :label="t('aiGatewayUi.username')" min-width="120" show-overflow-tooltip />
			<el-table-column v-if="isCallLedger" prop="requestId" :label="t('aiGatewayUi.requestId')" min-width="190" show-overflow-tooltip />
			<el-table-column v-if="isCallLedger" prop="modelName" :label="t('aiGatewayUi.model')" min-width="130" show-overflow-tooltip />
			<el-table-column v-if="isCallLedger" prop="callStatus" :label="t('aiGatewayUi.status')" width="130">
				<template #default="{ row }">{{ callStatusLabel(row.callStatus) }}</template>
			</el-table-column>
			<el-table-column v-if="isCallLedger" prop="promptTokens" :label="t('aiGatewayUi.inputTokens')" width="130">
				<template #default="{ row }">{{ eventToken(row.promptTokens) }}</template>
			</el-table-column>
			<el-table-column v-if="isCallLedger" prop="completionTokens" :label="t('aiGatewayUi.outputTokens')" width="130">
				<template #default="{ row }">{{ eventToken(row.completionTokens) }}</template>
			</el-table-column>
			<el-table-column v-if="isCallLedger" prop="totalTokens" :label="t('aiGatewayUi.totalTokens')" width="120">
				<template #default="{ row }">{{ eventToken(row.totalTokens) }}</template>
			</el-table-column>
			<el-table-column v-if="isCallLedger" prop="durationMs" :label="t('aiGatewayUi.duration')" width="100">
				<template #default="{ row }">{{ row.durationMs === null ? '-' : `${row.durationMs} ms` }}</template>
			</el-table-column>
			<el-table-column v-if="isCallLedger" prop="errorCode" :label="t('aiGatewayUi.errorCode')" min-width="150" show-overflow-tooltip />
			<el-table-column v-if="!isCallLedger" prop="periodType" :label="t('aiGatewayUi.period')" width="100">
				<template #default="{ row }">{{ periodLabel(row.periodType) }}</template>
			</el-table-column>
			<el-table-column v-if="!isCallLedger" prop="adjustmentTokens" :label="t('aiGatewayUi.adjustmentM')" width="120">
				<template #default="{ row }">{{ row.adjustmentTokens === null ? '-' : formatTokens(row.adjustmentTokens) }}</template>
			</el-table-column>
			<el-table-column v-if="!isCallLedger" prop="adjustedLimit" :label="t('aiGatewayUi.afterAdjustmentM')" width="120">
				<template #default="{ row }">{{
					row.eventType === 'QUOTA_MODE' && row.adjustedLimit === null ? t('aiGatewayUi.unlimitedInherited') : formatTokens(row.adjustedLimit)
				}}</template>
			</el-table-column>
			<el-table-column v-if="!isCallLedger" prop="alertThreshold" :label="t('aiGatewayUi.threshold')" width="90">
				<template #default="{ row }">{{ row.alertThreshold === null ? '-' : `${row.alertThreshold}%` }}</template>
			</el-table-column>
			<el-table-column v-if="!isCallLedger" prop="changeReason" :label="t('aiGatewayUi.reason')" min-width="180" show-overflow-tooltip />
			<el-table-column v-if="!isCallLedger" prop="createBy" :label="t('aiGatewayUi.operator')" width="120" />
			<el-table-column prop="createTime" :label="t('aiGatewayUi.time')" width="170" />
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
