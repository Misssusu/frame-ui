<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { computed, shallowRef } from 'vue';
import { initializeTenantGatewayPolicy } from '/@/api/knowledge/aiGateway';
import { useMessage } from '/@/hooks/message';
import type { GatewayAccount } from '/@/types/aiGateway';
import { gatewayIpRuleCount } from '../ipRules';
import { errorMessage, rateText } from '../model';
import QuotaSummary from './QuotaSummary.vue';

const props = defineProps<{
	policy: GatewayAccount | null;
	canEdit: boolean;
	canAdjust: boolean;
}>();
const emit = defineEmits<{
	initialized: [policy: GatewayAccount];
	configure: [policy: GatewayAccount];
	adjust: [policy: GatewayAccount];
}>();
const message = useMessage();
const initializing = shallowRef(false);
const statusText = computed(() => (props.policy?.status === '1' ? t('aiGatewayUi.enable') : t('aiGatewayUi.disable')));
const allowedIpText = computed(() => {
	const count = gatewayIpRuleCount(props.policy?.allowedIps);
	return count ? t('aiGatewayUi.restrictedToRules', { count: count }) : t('aiGatewayUi.allSources');
});

const initialize = async () => {
	initializing.value = true;
	try {
		const { data } = await initializeTenantGatewayPolicy();
		message.success(t('aiGatewayUi.defaultTenantPolicyInitialized'));
		emit('initialized', data);
	} catch (error) {
		message.error(errorMessage(error));
	} finally {
		initializing.value = false;
	}
};
</script>

<template>
	<el-card shadow="never" class="mb-4">
		<template #header>
			<div class="flex flex-wrap items-center justify-between gap-4">
				<div>
					<div class="text-base font-semibold text-gray-900 dark:text-gray-100">{{ t('aiGatewayUi.defaultTenantPolicy') }}</div>
					<div class="mt-1 text-[13px] text-gray-500 dark:text-gray-400">
						{{ t('aiGatewayUi.usersInheritTheseQuotasAndRateLimitsUnlessConfigured') }}
					</div>
				</div>
				<div v-if="policy" class="flex items-center gap-2">
					<el-tag :type="policy.status === '1' ? 'success' : 'danger'">{{ statusText }}</el-tag>
					<el-button v-if="canEdit" @click="emit('configure', policy)">{{ t('aiGatewayUi.configurePolicy') }}</el-button>
					<el-button v-if="canAdjust" type="primary" @click="emit('adjust', policy)">{{ t('aiGatewayUi.adjustQuota') }}</el-button>
				</div>
			</div>
		</template>

		<el-empty v-if="!policy" :description="t('aiGatewayUi.theDefaultGatewayPolicyIsNotInitializedForThis')" :image-size="80">
			<el-button v-if="canEdit" type="primary" :loading="initializing" @click="initialize">{{ t('aiGatewayUi.initializeDefaultPolicy') }}</el-button>
		</el-empty>
		<template v-else>
			<QuotaSummary :account="policy" :tenant="null" />
			<div class="mt-3 flex flex-col gap-3 md:flex-row">
				<div
					class="flex flex-1 items-center justify-between rounded-lg bg-gray-100 px-3.5 py-3 text-sm text-gray-500 dark:bg-gray-700 dark:text-gray-400"
				>
					<span>RPM</span><strong class="text-gray-900 dark:text-gray-100">{{ rateText(policy, null, 'rpmLimit') }}</strong>
				</div>
				<div
					class="flex flex-1 items-center justify-between rounded-lg bg-gray-100 px-3.5 py-3 text-sm text-gray-500 dark:bg-gray-700 dark:text-gray-400"
				>
					<span>TPM</span><strong class="text-gray-900 dark:text-gray-100">{{ rateText(policy, null, 'tpmLimit') }}</strong>
				</div>
				<div
					class="flex flex-1 items-center justify-between rounded-lg bg-gray-100 px-3.5 py-3 text-sm text-gray-500 dark:bg-gray-700 dark:text-gray-400"
				>
					<span>{{ t('aiGatewayUi.concurrency2') }}</span
					><strong class="text-gray-900 dark:text-gray-100">{{ rateText(policy, null, 'concurrencyLimit') }}</strong>
				</div>
				<div
					class="flex flex-1 items-center justify-between rounded-lg bg-gray-100 px-3.5 py-3 text-sm text-gray-500 dark:bg-gray-700 dark:text-gray-400"
				>
					<span>{{ t('aiGatewayUi.sourceIp') }}</span
					><strong class="text-gray-900 dark:text-gray-100">{{ allowedIpText }}</strong>
				</div>
			</div>
		</template>
	</el-card>
</template>
