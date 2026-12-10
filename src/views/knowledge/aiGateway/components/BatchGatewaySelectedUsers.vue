<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { Close, UserFilled } from '@element-plus/icons-vue';
import type { OrgItem } from '/@/components/OrgSelector/types';

defineProps<{ users: OrgItem[] }>();
const emit = defineEmits<{
	clear: [];
	remove: [user: OrgItem];
}>();
</script>

<template>
	<section class="flex h-full min-w-0 flex-col bg-white dark:bg-gray-900" :aria-label="t('aiGatewayUi.selectedUsers')">
		<header class="flex h-[58px] items-center justify-between border-b border-gray-100 px-5 dark:border-gray-700">
			<h4 class="m-0 text-[15px] font-semibold text-gray-900 dark:text-gray-100">
				{{ t('aiGatewayUi.selectedUsers') }} <strong class="ml-1 font-semibold">{{ users.length }}</strong>
			</h4>
			<el-button link type="primary" :disabled="users.length === 0" @click="emit('clear')">{{ t('aiGatewayUi.clear') }}</el-button>
		</header>

		<div v-if="users.length" class="mb-5 ml-5 mr-5 overflow-y-auto rounded-md border border-gray-100 dark:border-gray-700">
			<div
				v-for="item in users"
				:key="item.id"
				class="flex min-h-[58px] items-center gap-2.5 border-b border-gray-100 py-2 pl-3.5 pr-2.5 last:border-b-0 dark:border-gray-700"
			>
				<div class="min-w-0 flex-1">
					<div class="truncate text-sm text-gray-900 dark:text-gray-100" :title="item.name">{{ item.name }}</div>
					<small class="mt-0.5 block truncate text-xs text-gray-500 dark:text-gray-400" :title="item.departmentName || ''">{{
						item.departmentName || t('aiGatewayUi.departmentUnknown')
					}}</small>
				</div>
				<el-button text circle :icon="Close" :aria-label="t('aiGatewayUi.removeUser', { name: item.name })" @click="emit('remove', item)" />
			</div>
		</div>

		<div v-else class="flex flex-1 items-center justify-center gap-2 p-6 text-[13px] text-gray-400 dark:text-gray-500">
			<el-icon class="text-xl"><UserFilled /></el-icon>
			<span>{{ t('aiGatewayUi.selectUsersOnTheLeftToEnableTheirAccounts') }}</span>
		</div>
	</section>
</template>
