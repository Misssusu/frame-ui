<script setup lang="ts">
import { useTemplateRef } from 'vue';
import type { GatewayAccount } from '/@/types/aiGateway';
import { auth } from '/@/utils/authFunction';
import AccountConfigDrawer from './AccountConfigDrawer.vue';
import QuotaDialog from './QuotaDialog.vue';
import TenantPolicyCard from './TenantPolicyCard.vue';

const props = defineProps<{
	policy: GatewayAccount | null;
	loading: boolean;
}>();
const emit = defineEmits<{ updated: [policy: GatewayAccount] }>();
const configDrawer = useTemplateRef<InstanceType<typeof AccountConfigDrawer>>('configDrawer');
const quotaDialog = useTemplateRef<InstanceType<typeof QuotaDialog>>('quotaDialog');
const canEdit = auth('aigc_gateway_edit');
const canAdjust = auth('aigc_gateway_adjust');

const openConfig = (policy: GatewayAccount) => configDrawer.value?.open(policy);
const openQuota = (policy: GatewayAccount) => quotaDialog.value?.open(policy);
const updatePolicy = (policy: GatewayAccount) => emit('updated', policy);
</script>

<template>
	<div v-loading="props.loading">
		<TenantPolicyCard
			:policy="props.policy"
			:can-edit="canEdit"
			:can-adjust="canAdjust"
			@initialized="updatePolicy"
			@configure="openConfig"
			@adjust="openQuota"
		/>

		<AccountConfigDrawer ref="configDrawer" @saved="updatePolicy" />
		<QuotaDialog ref="quotaDialog" @saved="updatePolicy" />
	</div>
</template>
