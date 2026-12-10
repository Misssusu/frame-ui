<script setup lang="ts" name="RoleVisibilitySelector">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { watchImmediate } from '@vueuse/core';
import { computed, shallowRef } from 'vue';
import { Search } from '@element-plus/icons-vue';
import type { AiDocumentRoleId } from '/@/api/knowledge/aiDocument';
import type { DocumentVisibilityMode, DocumentVisibilityRole } from './roleVisibility';

interface Props {
	roles: DocumentVisibilityRole[];
	disabled?: boolean;
}

const props = withDefaults(defineProps<Props>(), {
	disabled: false,
});

const mode = defineModel<DocumentVisibilityMode>('mode', { required: true });
const selectedRoleIds = defineModel<AiDocumentRoleId[]>('selectedRoleIds', { required: true });

const searchKeyword = shallowRef('');

const filteredRoles = computed(() => {
	const keyword = searchKeyword.value.trim().toLocaleLowerCase();
	if (!keyword) return props.roles;
	return props.roles.filter((role) => role.name.toLocaleLowerCase().includes(keyword) || String(role.id).includes(keyword));
});

watchImmediate(mode, () => {
	searchKeyword.value = '';
});

const clearSelection = () => {
	selectedRoleIds.value = [];
};
</script>

<template>
	<div class="w-full">
		<el-radio-group v-model="mode" class="flex w-full flex-col gap-3" :disabled="disabled">
			<el-radio value="unrestricted" :class="['visibility-mode-card', { 'is-active': mode === 'unrestricted' }]">
				<span class="flex flex-col gap-1">
					<span class="text-base font-semibold leading-[22px] text-[var(--el-text-color-primary)]">
						{{ t('knowledgeAiDocument.unrestricted') }}
					</span>
					<span class="text-sm leading-5 text-[var(--el-text-color-secondary)]">
						{{ t('knowledgeAiDocument.allRolesCanRetrieveThisDocument') }}
					</span>
				</span>
			</el-radio>

			<el-radio value="restricted" :class="['visibility-mode-card', { 'is-active': mode === 'restricted' }]">
				<span class="flex flex-col gap-1">
					<span class="text-base font-semibold leading-[22px] text-[var(--el-text-color-primary)]">
						{{ t('knowledgeAiDocument.selectedRoles') }}
					</span>
					<span class="text-sm leading-5 text-[var(--el-text-color-secondary)]">
						{{ t('knowledgeAiDocument.onlyUsersWithAtLeastOneSelectedRoleCanRetrieveThisDocument') }}
					</span>
				</span>
			</el-radio>
		</el-radio-group>

		<div v-if="mode === 'restricted'" class="mt-4">
			<el-input
				v-model="searchKeyword"
				:prefix-icon="Search"
				clearable
				:placeholder="t('knowledgeAiDocument.searchRoles')"
				:disabled="disabled"
				class="mb-3"
			/>

			<el-checkbox-group
				v-if="filteredRoles.length"
				v-model="selectedRoleIds"
				class="max-h-[360px] overflow-y-auto border-t border-[var(--el-border-color-lighter)]"
				:disabled="disabled"
			>
				<el-checkbox v-for="role in filteredRoles" :key="String(role.id)" :value="role.id" class="role-option">
					<span class="flex items-center justify-between gap-3 text-[15px] leading-[22px] text-[var(--el-text-color-primary)]">
						<span class="min-w-0 truncate">{{ role.name }}</span>
						<el-tag v-if="role.deleted" type="warning" effect="plain" size="small"> {{ t('knowledgeAiDocument.deleted') }} </el-tag>
					</span>
				</el-checkbox>
			</el-checkbox-group>

			<el-empty v-else :image-size="72" :description="t('knowledgeAiDocument.noMatchingRoles')" class="py-7" />

			<div class="flex min-h-12 items-center justify-between text-sm text-[var(--el-text-color-regular)]">
				<i18n-t keypath="knowledgeAiDocument.selectedRoleCount" tag="span" scope="global"
					><template #count
						><strong class="font-semibold text-[var(--el-color-primary)]">{{ selectedRoleIds.length }}</strong></template
					></i18n-t
				>
				<el-button link type="danger" :disabled="disabled || selectedRoleIds.length === 0" @click="clearSelection">
					{{ t('knowledgeAiDocument.clear') }}
				</el-button>
			</div>
		</div>
	</div>
</template>

<style scoped>
/* Element Plus radio/checkbox 卡片布局：需覆盖组件默认 height/display，原子类不够 */
.visibility-mode-card.el-radio {
	box-sizing: border-box;
	width: 100%;
	height: auto;
	min-height: 78px;
	margin: 0;
	padding: 14px 18px;
	border: 1px solid var(--el-border-color);
	border-radius: var(--el-border-radius-base);
	background: var(--el-bg-color);
	transition: border-color 0.2s ease, background-color 0.2s ease;
}

.visibility-mode-card.el-radio:hover {
	border-color: var(--el-color-primary-light-5);
}

.visibility-mode-card.el-radio.is-active {
	border-color: var(--el-color-primary);
	background: var(--el-color-primary-light-9);
	box-shadow: 0 0 0 1px var(--el-color-primary) inset;
}

:deep(.visibility-mode-card .el-radio__label) {
	flex: 1;
	padding-left: 14px;
	white-space: normal;
}

.role-option.el-checkbox {
	display: flex;
	box-sizing: border-box;
	width: 100%;
	height: auto;
	min-height: 48px;
	margin: 0;
	padding: 10px 8px;
	border-bottom: 1px solid var(--el-border-color-lighter);
}

:deep(.role-option .el-checkbox__label) {
	flex: 1;
	min-width: 0;
	padding-left: 12px;
}

@media (max-width: 640px) {
	.visibility-mode-card.el-radio {
		padding: 16px;
	}
}
</style>
