<script setup lang="ts">
import { ref } from 'vue';
import type { TableInstance } from 'element-plus';
import { Rank } from '@element-plus/icons-vue';
import { useResourceTableSort } from './useResourceTableSort';
import type { AiExpert } from '/@/api/knowledge/aiExpert';
import { tableStyle } from '/@/hooks/table';
const props = defineProps<{ items: AiExpert[]; loading: boolean; sortDisabled: boolean; offset: number }>();
const emit = defineEmits<{ edit: [item: AiExpert]; remove: [item: AiExpert]; sort: [ids: string[]] }>();
const tableRef = ref<TableInstance>();
useResourceTableSort(
	tableRef,
	() => props.items.flatMap((item) => (item.expertId ? [item.expertId] : [])),
	() => props.sortDisabled,
	(ids) => emit('sort', ids)
);
</script>

<template>
	<el-table
		class="[&_.resource-sort-ghost]:bg-primary-light-9 [&_.resource-sort-ghost]:opacity-60"
		ref="tableRef"
		height="100%"
		scrollbar-always-on
		border
		v-loading="loading"
		:data="items"
		row-key="expertId"
		:cell-style="tableStyle.cellStyle"
		:header-cell-style="tableStyle.headerCellStyle"
	>
		<el-table-column width="60" align="center">
			<template #default="{ row }"
				><span
					class="resource-sort-handle inline-flex touch-none items-center justify-center gap-1.5 text-[var(--el-text-color-secondary)]"
					:class="sortDisabled ? 'cursor-not-allowed opacity-50' : 'cursor-grab'"
					:aria-disabled="sortDisabled"
					:aria-label="$t('aiExpertUi.dragSort', { name: row.name })"
					:title="$t('aiExpertUi.dragToReorderSortingIsDisabledDuringSearch')"
					><el-icon><Rank /></el-icon></span
			></template>
		</el-table-column>
		<el-table-column label="#" width="60" align="center">
			<template #default="{ $index }">{{ offset + $index + 1 }}</template>
		</el-table-column>
		<el-table-column prop="name" :label="$t('aiExpertUi.name')" min-width="160" />
		<el-table-column prop="description" :label="$t('aiExpertUi.introduction')" min-width="240" show-overflow-tooltip />
		<el-table-column :label="$t('aiExpertUi.status')" width="100"
			><template #default="{ row }"
				><el-tag :type="row.enabled ? 'primary' : 'info'">{{ row.enabled ? $t('aiExpertUi.enabled') : $t('aiExpertUi.disabled') }}</el-tag></template
			></el-table-column
		>
		<el-table-column :label="$t('aiExpertUi.actions')" width="180" fixed="right">
			<template #default="{ row }">
				<el-button v-auth="'knowledge_aiExpert_edit'" text type="primary" icon="EditPen" @click="$emit('edit', row)">{{
					$t('aiExpertUi.edit')
				}}</el-button>
				<el-button v-auth="'knowledge_aiExpert_del'" text type="primary" icon="Delete" @click="$emit('remove', row)">{{
					$t('aiExpertUi.delete')
				}}</el-button>
			</template>
		</el-table-column>
	</el-table>
</template>
