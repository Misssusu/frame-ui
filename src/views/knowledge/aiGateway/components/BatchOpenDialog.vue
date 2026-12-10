<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { computed, shallowRef } from 'vue';
import { InfoFilled } from '@element-plus/icons-vue';
import { openGatewayUsers } from '/@/api/knowledge/aiGateway';
import { useMessage } from '/@/hooks/message';
import type { OrgItem } from '/@/components/OrgSelector/types';
import { errorMessage } from '../model';
import BatchGatewaySelectedUsers from './BatchGatewaySelectedUsers.vue';
import BatchGatewayUserPicker from './BatchGatewayUserPicker.vue';

const emit = defineEmits<{ saved: [] }>();
const message = useMessage();
const visible = shallowRef(false);
const saving = shallowRef(false);
const selectedUsers = shallowRef<OrgItem[]>([]);
const disabledUsernames = shallowRef<string[]>([]);
const canSubmit = computed(() => selectedUsers.value.length > 0 && !saving.value);

const open = (existingUsernames: string[] = []) => {
	disabledUsernames.value = existingUsernames;
	selectedUsers.value = [];
	visible.value = true;
};

const removeUser = (user: OrgItem) => {
	selectedUsers.value = selectedUsers.value.filter((item) => String(item.id) !== String(user.id));
};

const submit = async () => {
	if (!canSubmit.value) return;
	saving.value = true;
	try {
		const { data } = await openGatewayUsers(selectedUsers.value.map((item) => item.id));
		const skipped = data.skippedUserIds.length;
		message.success(
			t('aiGatewayUi.enabledAccounts', {
				count: data.created.length,
				skippedText: skipped ? t('aiGatewayUi.skippedExistingAccounts', { count: skipped }) : '',
			})
		);
		visible.value = false;
		emit('saved');
	} catch (error) {
		message.error(errorMessage(error));
	} finally {
		saving.value = false;
	}
};

defineExpose({ open });
</script>

<template>
	<el-dialog v-model="visible" class="gateway-batch-dialog" width="960px" destroy-on-close :close-on-click-modal="false">
		<template #header="{ titleId, titleClass }">
			<div class="flex items-center gap-6 max-[760px]:flex-col max-[760px]:items-start max-[760px]:gap-1.5">
				<h3 :id="titleId" :class="[titleClass, 'm-0 text-xl font-semibold text-gray-900 dark:text-gray-100']">
					{{ t('aiGatewayUi.enableGatewayAccountsInBulk') }}
				</h3>
				<div class="flex items-center gap-1.5 text-[13px] text-gray-500 dark:text-gray-400">
					<el-icon><InfoFilled /></el-icon>
					<span>{{ t('aiGatewayUi.enabledAccountsInheritTheTenantSDefaultQuotaAnd') }}</span>
				</div>
			</div>
		</template>

		<div class="flex h-[560px] min-h-[420px] max-[760px]:h-[700px] max-[760px]:flex-col">
			<div class="min-h-0 min-w-0 flex-[3]">
				<BatchGatewayUserPicker v-model="selectedUsers" :disabled-usernames="disabledUsernames" />
			</div>
			<div class="min-h-0 min-w-0 flex-[2] border-l border-gray-100 dark:border-gray-700 max-[760px]:border-l-0 max-[760px]:border-t">
				<BatchGatewaySelectedUsers :users="selectedUsers" @clear="selectedUsers = []" @remove="removeUser" />
			</div>
		</div>

		<template #footer>
			<div class="flex items-center justify-between text-sm text-gray-900 dark:text-gray-100">
				<div>
					{{ t('aiGatewayUi.selected') }} <strong class="font-semibold text-primary">{{ selectedUsers.length }}</strong>
					{{ t('aiGatewayUi.accounts') }}
				</div>
				<div>
					<el-button @click="visible = false">{{ t('aiGatewayUi.cancel') }}</el-button>
					<el-button type="primary" :disabled="!canSubmit" :loading="saving" @click="submit"
						>{{ t('aiGatewayUi.enable2') }} {{ selectedUsers.length }} {{ t('aiGatewayUi.accounts') }}</el-button
					>
				</div>
			</div>
		</template>
	</el-dialog>
</template>

<style scoped>
:global(.gateway-batch-dialog) {
	max-width: calc(100vw - 32px);
	margin-top: max(5vh, 32px);
	overflow: hidden;
}

:global(.gateway-batch-dialog .el-dialog__header) {
	margin-right: 0;
	padding: 20px 56px 18px 24px;
	border-bottom: 1px solid var(--el-border-color-lighter);
}

:global(.gateway-batch-dialog .el-dialog__body) {
	padding: 0;
}

:global(.gateway-batch-dialog .el-dialog__footer) {
	padding: 14px 24px;
	border-top: 1px solid var(--el-border-color-lighter);
}
</style>
