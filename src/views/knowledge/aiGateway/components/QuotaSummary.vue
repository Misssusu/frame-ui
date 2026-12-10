<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { computed } from 'vue';
import type { GatewayAccount, GatewayPeriod } from '/@/types/aiGateway';
import { effectiveLimit, formatTokens, gatewayPeriods, getPeriodValues, quotaPercent } from '../model';

const props = defineProps<{
	account: GatewayAccount;
	tenant: GatewayAccount | null;
}>();

const items = computed(() =>
	gatewayPeriods.map((period) => {
		const values = getPeriodValues(props.account, period.value);
		const limit = effectiveLimit(props.account, props.tenant, period.value);
		const inherited = props.account.accountType === 'USER' && values.limit === null;
		return {
			...period,
			...values,
			limit,
			inherited,
			percent: quotaPercent(props.account, props.tenant, period.value),
		};
	})
);

const progressStatus = (percent: number): '' | 'warning' | 'exception' => {
	if (percent >= 100) return 'exception';
	if (percent >= 80) return 'warning';
	return '';
};

const limitText = (period: GatewayPeriod, inherited: boolean) => {
	const value = effectiveLimit(props.account, props.tenant, period);
	return inherited ? t('aiGatewayUi.inheritedFromTenant', { value: formatTokens(value) }) : formatTokens(value);
};
</script>

<template>
	<div class="grid grid-cols-1 gap-3 md:grid-cols-2 xl:grid-cols-4">
		<div v-for="item in items" :key="item.value" class="rounded-lg border border-gray-100 bg-gray-50 p-3.5 dark:border-gray-700 dark:bg-gray-800">
			<div class="flex items-center justify-between text-sm text-gray-500 dark:text-gray-400">
				<span>{{ item.label }}</span>
				<el-tag v-if="item.inherited" size="small" effect="plain">{{ t('aiGatewayUi.inherit') }}</el-tag>
			</div>
			<div class="my-2.5 text-base font-semibold text-gray-900 dark:text-gray-100">
				{{ formatTokens(item.used) }} / {{ limitText(item.value, item.inherited) }}
			</div>
			<el-progress :percentage="item.percent" :status="progressStatus(item.percent)" :stroke-width="8" />
			<div class="mt-2 text-xs text-gray-500 dark:text-gray-400">{{ t('aiGatewayUi.reserved') }} {{ formatTokens(item.reserved) }}</div>
		</div>
	</div>
</template>
