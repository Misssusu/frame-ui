<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { reactive, useTemplateRef } from 'vue';
import { closeGatewayAccount, fetchGatewayAccounts, updateGatewayAccount } from '/@/api/knowledge/aiGateway';
import { useMessage, useMessageBox } from '/@/hooks/message';
import { BasicTableProps, useTable } from '/@/hooks/table';
import type { GatewayAccount, GatewayPeriod } from '/@/types/aiGateway';
import { auth } from '/@/utils/authFunction';
import { effectiveLimit, errorMessage, formatTokens, gatewayPeriods, getPeriodValues, quotaPercent, rateText } from '../model';
import AccountConfigDrawer from './AccountConfigDrawer.vue';
import BatchOpenDialog from './BatchOpenDialog.vue';
import QuotaDialog from './QuotaDialog.vue';

const props = defineProps<{ tenant: GatewayAccount | null }>();
const configDrawer = useTemplateRef<InstanceType<typeof AccountConfigDrawer>>('configDrawer');
const batchDialog = useTemplateRef<InstanceType<typeof BatchOpenDialog>>('batchDialog');
const quotaDialog = useTemplateRef<InstanceType<typeof QuotaDialog>>('quotaDialog');
const message = useMessage();
const messageBox = useMessageBox();
const canEdit = auth('aigc_gateway_edit');
const canAdjust = auth('aigc_gateway_adjust');
const updatingStatusIds = reactive(new Set<string>());
const closingIds = reactive(new Set<string>());

const state = reactive<BasicTableProps>({
	queryForm: { accountType: 'USER', username: '', status: '' },
	pageList: fetchGatewayAccounts,
});
const { getDataList, currentChangeHandle, sizeChangeHandle, tableStyle } = useTable(state);

const quotaRows = (account: GatewayAccount) =>
	gatewayPeriods.map((period) => ({
		...period,
		...getPeriodValues(account, period.value),
		percent: quotaPercent(account, props.tenant, period.value),
	}));

const quotaLimitText = (account: GatewayAccount, period: GatewayPeriod) => {
	const own = getPeriodValues(account, period).limit;
	const value = formatTokens(effectiveLimit(account, props.tenant, period));
	return own === null ? t('aiGatewayUi.inherited', { value: value }) : value;
};

const progressStatus = (percent: number): '' | 'warning' | 'exception' => {
	if (percent >= 100) return 'exception';
	if (percent >= 80) return 'warning';
	return '';
};

const openBatch = () => batchDialog.value?.open((state.dataList as GatewayAccount[]).map((account) => account.username));
const openConfig = (account: GatewayAccount) => configDrawer.value?.open(account);
const openQuota = (account: GatewayAccount) => quotaDialog.value?.open(account);

const replaceAccount = (updated: GatewayAccount) => {
	state.dataList = (state.dataList as GatewayAccount[]).map((account) => (String(account.id) === String(updated.id) ? updated : account));
};

const changeStatus = async (account: GatewayAccount) => {
	const accountId = String(account.id);
	const previousStatus = account.status === '1' ? '0' : '1';
	updatingStatusIds.add(accountId);
	try {
		const { data } = await updateGatewayAccount(account.id, {
			status: account.status,
			rpmLimit: account.rpmLimit,
			tpmLimit: account.tpmLimit,
			concurrencyLimit: account.concurrencyLimit,
		});
		replaceAccount(data);
		message.success(t('aiGatewayUi.account', { status: data.status === '1' ? t('aiGatewayUi.enable') : t('aiGatewayUi.disable') }));
	} catch (error) {
		account.status = previousStatus;
		message.error(errorMessage(error));
	} finally {
		updatingStatusIds.delete(accountId);
	}
};

const closeAccount = async (account: GatewayAccount) => {
	const accountId = String(account.id);
	if (closingIds.has(accountId)) return;
	try {
		await messageBox.confirm(t('aiGatewayUi.closeTheAiGatewayAccountForThisDeletesThe', { username: account.username }));
	} catch {
		return;
	}
	closingIds.add(accountId);
	try {
		await closeGatewayAccount(account.id);
		message.success(t('aiGatewayUi.gatewayAccountClosed'));
		getDataList();
	} catch (error) {
		message.error(errorMessage(error));
	} finally {
		closingIds.delete(accountId);
	}
};

const reload = () => {
	getDataList();
};
</script>

<template>
	<div v-loading="state.loading">
		<el-card shadow="never">
			<el-form :inline="true" :model="state.queryForm" @submit.prevent>
				<el-form-item :label="t('aiGatewayUi.username')">
					<el-input v-model="state.queryForm.username" clearable :placeholder="t('aiGatewayUi.enterAUsername')" @keyup.enter="getDataList" />
				</el-form-item>
				<el-form-item :label="t('aiGatewayUi.status')">
					<el-select v-model="state.queryForm.status" clearable :placeholder="t('aiGatewayUi.all')" class="w-[120px]">
						<el-option :label="t('aiGatewayUi.enable')" value="1" />
						<el-option :label="t('aiGatewayUi.disable')" value="0" />
					</el-select>
				</el-form-item>
				<el-form-item>
					<el-button type="primary" icon="Search" @click="getDataList">{{ t('aiGatewayUi.search') }}</el-button>
					<el-button
						icon="Refresh"
						@click="
							state.queryForm.username = '';
							state.queryForm.status = '';
							getDataList();
						"
						>{{ t('aiGatewayUi.reset') }}</el-button
					>
				</el-form-item>
			</el-form>
			<el-row v-if="canEdit">
				<div class="mb8 w-full">
					<el-button type="primary" icon="Plus" class="ml10" @click="openBatch">{{ t('aiGatewayUi.enableAccountsInBulk') }}</el-button>
				</div>
			</el-row>

			<el-table :data="state.dataList" border :cell-style="tableStyle.cellStyle" :header-cell-style="tableStyle.headerCellStyle">
				<el-table-column prop="username" :label="t('aiGatewayUi.username')" min-width="130" show-overflow-tooltip />
				<el-table-column prop="status" :label="t('aiGatewayUi.status')" width="80" align="center">
					<template #default="{ row }">
						<el-switch
							v-model="row.status"
							active-value="1"
							inactive-value="0"
							:loading="updatingStatusIds.has(String(row.id))"
							:disabled="!canEdit || updatingStatusIds.has(String(row.id))"
							:aria-label="t('aiGatewayUi.userAccountStatus', { name: row.username })"
							@change="changeStatus(row)"
						/>
					</template>
				</el-table-column>
				<el-table-column :label="t('aiGatewayUi.tokenQuota')" min-width="310">
					<template #default="{ row }">
						<div class="grid gap-1.5">
							<div v-for="item in quotaRows(row)" :key="item.value" class="flex items-center gap-2 whitespace-nowrap">
								<span class="w-7 shrink-0">{{ item.shortLabel }}</span>
								<el-progress
									class="w-20 shrink-0"
									:percentage="item.percent"
									:status="progressStatus(item.percent)"
									:show-text="false"
									:stroke-width="6"
								/>
								<small class="min-w-0 flex-1 text-xs text-gray-500 dark:text-gray-400"
									>{{ formatTokens(item.used) }} / {{ quotaLimitText(row, item.value) }}</small
								>
							</div>
						</div>
					</template>
				</el-table-column>
				<el-table-column :label="t('aiGatewayUi.rpmTpmConcurrency')" min-width="220">
					<template #default="{ row }">
						<div class="flex flex-col gap-1 text-sm">
							<span>RPM：{{ rateText(row, props.tenant, 'rpmLimit') }}</span>
							<span>TPM：{{ rateText(row, props.tenant, 'tpmLimit') }}</span>
							<span>{{ t('aiGatewayUi.concurrency') }}{{ rateText(row, props.tenant, 'concurrencyLimit') }}</span>
						</div>
					</template>
				</el-table-column>
				<el-table-column prop="lastCallTime" :label="t('aiGatewayUi.lastCall')" width="170">
					<template #default="{ row }">{{ row.lastCallTime || '-' }}</template>
				</el-table-column>
				<el-table-column v-if="canEdit || canAdjust" :label="t('aiGatewayUi.actions')" width="220" fixed="right" align="center">
					<template #default="{ row }">
						<el-button v-if="canEdit" icon="Setting" link type="primary" @click="openConfig(row)">{{ t('aiGatewayUi.configuration') }}</el-button>
						<el-button v-if="canAdjust" icon="Coin" link type="primary" @click="openQuota(row)">{{ t('aiGatewayUi.quota') }}</el-button>
						<el-button v-if="canEdit" icon="CircleClose" link type="primary" :loading="closingIds.has(String(row.id))" @click="closeAccount(row)">{{
							t('aiGatewayUi.close')
						}}</el-button>
					</template>
				</el-table-column>
			</el-table>
			<pagination
				:current="state.pagination?.current"
				:size="state.pagination?.size"
				:total="state.pagination?.total"
				@current-change="currentChangeHandle"
				@size-change="sizeChangeHandle"
			/>
		</el-card>

		<AccountConfigDrawer ref="configDrawer" @saved="replaceAccount" />
		<QuotaDialog ref="quotaDialog" @saved="replaceAccount" />
		<BatchOpenDialog ref="batchDialog" @saved="reload" />
	</div>
</template>
