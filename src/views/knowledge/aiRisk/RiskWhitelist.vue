<template>
	<div class="risk-whitelist">
		<p class="whitelist-description">{{ t('aiRiskUi.anyMatchSkipsAllChatRiskChecksDepartmentRules') }}</p>
		<section v-for="group in groups" :key="group.type" class="whitelist-group" :aria-label="t('aiRiskUi.groupAllowlist', { group: group.label })">
			<div class="whitelist-group-header">
				<span
					>{{ group.label }}<small>{{ itemsOf(group.type).length }}</small></span
				>
				<el-button text type="primary" :disabled="disabled" @click="openSelector(group.type)">{{ t('aiRiskUi.select') }}{{ group.label }}</el-button>
			</div>
			<div v-if="itemsOf(group.type).length" class="whitelist-tags">
				<el-tag v-for="item in itemsOf(group.type)" :key="item.id" :closable="!disabled" @close="remove(item)">
					{{ item.name }}
				</el-tag>
			</div>
			<p v-else class="whitelist-empty">{{ t('aiRiskUi.notSet') }}{{ group.label }}{{ t('aiRiskUi.allowlist') }}</p>
		</section>
		<EmployeesDialog
			v-model:visible="selectorOpen"
			:type="selectorType"
			:data="selectorItems"
			:multiple="true"
			:select-self="true"
			@change="acceptSelection"
		/>
	</div>
</template>

<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { computed, ref } from 'vue';
import EmployeesDialog from '/@/components/OrgSelector/employeesDialog.vue';
import type { OrgItem } from '/@/components/OrgSelector/types';
import type { RiskWhitelistEntry, RiskSubjectType } from '/@/types/knowledge/chatRisk';

const props = defineProps<{ modelValue: RiskWhitelistEntry[]; disabled?: boolean }>();
const emit = defineEmits<{ 'update:modelValue': [value: RiskWhitelistEntry[]] }>();
const groups: { type: RiskSubjectType; label: string }[] = [
	{
		type: 'user',
		get label() {
			return t('aiRiskUi.people');
		},
	},
	{
		type: 'dept',
		get label() {
			return t('aiRiskUi.departments');
		},
	},
	{
		type: 'post',
		get label() {
			return t('aiRiskUi.positions');
		},
	},
	{
		type: 'role',
		get label() {
			return t('aiRiskUi.roles');
		},
	},
];
const selectorOpen = ref(false);
const selectorType = ref<RiskSubjectType>('user');
const itemsOf = (type: RiskSubjectType) => props.modelValue.filter((item) => item.type === type);
const selectorItems = computed<OrgItem[]>(() => itemsOf(selectorType.value).map((item) => ({ ...item })));

function openSelector(type: RiskSubjectType) {
	selectorType.value = type;
	selectorOpen.value = true;
}

function acceptSelection(items: OrgItem[]) {
	const selected = new Map<string, RiskWhitelistEntry>();
	for (const item of items) {
		if (item.type !== selectorType.value) continue;
		const id = String(item.id);
		selected.set(id, { type: selectorType.value, id, name: item.name });
	}
	emit('update:modelValue', [...props.modelValue.filter((item) => item.type !== selectorType.value), ...selected.values()]);
	selectorOpen.value = false;
}

function remove(item: RiskWhitelistEntry) {
	emit(
		'update:modelValue',
		props.modelValue.filter((entry) => entry.type !== item.type || entry.id !== item.id)
	);
}
</script>

<style scoped lang="scss">
.whitelist-description {
	margin: 0 0 20px;
	color: var(--el-text-color-secondary);
	font-size: 13px;
	line-height: 1.7;
}
.whitelist-group {
	padding: 14px 0;
	border-top: 1px solid var(--el-border-color-lighter);
}
.whitelist-group-header {
	display: flex;
	align-items: center;
	justify-content: space-between;
	gap: 12px;
	font-weight: 600;
	small {
		margin-left: 8px;
		color: var(--el-text-color-secondary);
		font-weight: 400;
	}
}
.whitelist-tags {
	display: flex;
	flex-wrap: wrap;
	gap: 8px;
	margin-top: 10px;
	:deep(.el-tag__content) {
		max-width: 220px;
		overflow: hidden;
		text-overflow: ellipsis;
	}
}
.whitelist-empty {
	margin: 8px 0 0;
	color: var(--el-text-color-placeholder);
	font-size: 12px;
}
</style>
