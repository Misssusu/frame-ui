<script setup lang="ts" name="AiGatewayManagement">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { useAsyncState } from '@vueuse/core';
import { shallowRef } from 'vue';
import { fetchTenantGatewayPolicy } from '/@/api/knowledge/aiGateway';
import { useMessage } from '/@/hooks/message';
import type { GatewayAccount } from '/@/types/aiGateway';
import { errorMessage } from './model';
import AccountTab from './components/AccountTab.vue';
import GatewayDailyTable from './components/GatewayDailyTable.vue';
import GatewayEventTable from './components/GatewayEventTable.vue';
import TenantPolicyTab from './components/TenantPolicyTab.vue';

const message = useMessage();
const activeTab = shallowRef('accounts');
const { state: tenant, isLoading: tenantLoading } = useAsyncState(
	async () => {
		const { data } = await fetchTenantGatewayPolicy();
		return data ?? null;
	},
	null as GatewayAccount | null,
	{
		immediate: true,
		resetOnExecute: false,
		onError: (error) => message.error(errorMessage(error)),
	}
);

const updateTenant = (policy: GatewayAccount) => {
	tenant.value = policy;
};
</script>

<template>
	<div class="layout-padding">
		<div class="layout-padding-auto layout-padding-view !overflow-x-hidden !overflow-y-auto p-5">
			<div class="mb-3">
				<h2 class="m-0 text-[22px] font-semibold text-gray-900 dark:text-gray-100">{{ t('aiGatewayUi.aiGateway') }}</h2>
				<p class="mt-1.5 text-sm text-gray-500 dark:text-gray-400">{{ t('aiGatewayUi.manageModelAccountsTokenQuotasCallRecordsAndDaily') }}</p>
			</div>
			<el-tabs v-model="activeTab">
				<el-tab-pane :label="t('aiGatewayUi.defaultPolicy')" name="tenant" lazy>
					<TenantPolicyTab :policy="tenant" :loading="tenantLoading" @updated="updateTenant" />
				</el-tab-pane>
				<el-tab-pane :label="t('aiGatewayUi.accounts2')" name="accounts" lazy><AccountTab :tenant="tenant" /></el-tab-pane>
				<el-tab-pane :label="t('aiGatewayUi.quotaAudit')" name="quota" lazy><GatewayEventTable ledger-type="QUOTA" /></el-tab-pane>
				<el-tab-pane :label="t('aiGatewayUi.callRecords')" name="calls" lazy><GatewayEventTable ledger-type="CALL" /></el-tab-pane>
				<el-tab-pane :label="t('aiGatewayUi.dailyStatistics')" name="daily" lazy><GatewayDailyTable /></el-tab-pane>
			</el-tabs>
		</div>
	</div>
</template>
