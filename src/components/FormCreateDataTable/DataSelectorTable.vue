<script setup lang="ts">
import { computed, useTemplateRef } from 'vue';
import { ElMessageBox, type TableInstance } from 'element-plus';
import Pagination from '/@/components/Pagination/index.vue';
import { tableStyle } from '/@/hooks/table';
import type { DataTableAction, DataTableRow, DataTableValue } from './types';
import { dataTableProps } from './props';
import { useDataSelectorTable } from './useDataSelectorTable';

const props = defineProps(dataTableProps);

const emit = defineEmits<{
	'update:modelValue': [value: DataTableValue];
	change: [value: DataTableValue];
	selectionChange: [value: DataTableValue, rows: DataTableRow[]];
	action: [action: string, row: DataTableRow, index: number, config: DataTableAction];
	load: [rows: DataTableRow[], total: number, response: unknown];
	loadError: [error: unknown];
}>();

const tableRef = useTemplateRef<TableInstance>('table');
const {
	rows,
	total,
	loading,
	currentPage,
	currentPageSize,
	selectedKeys,
	selectedCount,
	visibleColumns,
	visibleActions,
	getRowKey,
	formatCell,
	reload,
	clearSelection,
	handleMultipleSelectionChange,
	handleSingleSelection,
	handleRowClick,
	handleCurrentChange,
	handleSizeChange,
	handleSortChange,
} = useDataSelectorTable({ props, emit, tableRef });

const showOperationColumn = computed(() => props.operationHidden !== true && visibleActions.value.length > 0);
const normalizedPageSizes = computed(() => {
	const sizes = (props.pageSizes || []).map(Number).filter((size) => Number.isInteger(size) && size > 0);
	return sizes.length > 0 ? Array.from(new Set(sizes)) : [1, 10, 20, 50, 100, 200];
});

const tableRowKey = (row: DataTableRow) => getRowKey(row) ?? '';
const isSingleSelected = (row: DataTableRow) => {
	const key = getRowKey(row);
	return key !== undefined && selectedKeys.value.has(key);
};
const indexMethod = (index: number) => (currentPage.value - 1) * currentPageSize.value + index + 1;

const handleAction = async (action: DataTableAction, row: DataTableRow, index: number) => {
	if (props.disabled) return;
	if (action.confirmText) {
		try {
			await ElMessageBox.confirm(action.confirmText, '提示', {
				type: 'warning',
				confirmButtonText: '确定',
				cancelButtonText: '取消',
			});
		} catch {
			return;
		}
	}
	emit('action', action.action, row, index, action);
};

defineExpose({ reload, clearSelection });
</script>

<template>
	<div class="w-full min-w-0">
		<div v-if="selectionMode !== 'none'" class="flex min-h-8 items-center justify-end gap-2 text-[13px] text-[var(--el-text-color-secondary)]">
			<span>已选择 {{ selectedCount }} 项</span>
			<el-button v-if="selectedCount > 0 && !disabled" link type="primary" @click="clearSelection">清空</el-button>
		</div>

		<el-table
			ref="table"
			v-loading="loading"
			:data="rows"
			:row-key="tableRowKey"
			:height="height"
			:size="size"
			:empty-text="emptyText"
			:stripe="stripe"
			:border="border"
			:cell-style="tableStyle.cellStyle"
			:header-cell-style="tableStyle.headerCellStyle"
			@selection-change="handleMultipleSelectionChange"
			@row-click="handleRowClick"
			@sort-change="handleSortChange"
		>
			<el-table-column v-if="selectionMode === 'multiple'" type="selection" width="50" reserve-selection :selectable="() => !disabled" />
			<el-table-column v-else-if="selectionMode === 'single'" label="选择" width="56" align="center">
				<template #default="{ row }">
					<el-radio
						:model-value="isSingleSelected(row) ? getRowKey(row) : null"
						:value="getRowKey(row)"
						:disabled="disabled"
						aria-label="选择当前行"
						@change="handleSingleSelection(row)"
					>
						<span class="hidden" />
					</el-radio>
				</template>
			</el-table-column>

			<el-table-column v-if="showIndex" type="index" :label="indexTitle" :width="indexWidth" :index="indexMethod" align="center" />

			<el-table-column
				v-for="column in visibleColumns"
				:key="column.prop"
				:prop="column.prop"
				:label="column.label"
				:width="column.width"
				:min-width="column.minWidth"
				:align="column.align || 'left'"
				:fixed="column.fixed || false"
				:show-overflow-tooltip="column.showOverflowTooltip !== false"
				:sortable="column.sortable ? 'custom' : false"
			>
				<template #default="{ row, $index }">
					{{ formatCell(row, column, $index) }}
				</template>
			</el-table-column>

			<el-table-column v-if="showOperationColumn" :label="operationTitle" :width="operationWidth" :fixed="operationFixed || false" align="center">
				<template #default="{ row, $index }">
					<div class="frame-data-table__actions flex flex-wrap items-center justify-center gap-1" @click.stop>
						<el-button
							v-for="action in visibleActions"
							:key="action.action"
							:size="size"
							:type="action.type || 'primary'"
							:plain="action.plain"
							:link="action.link !== false"
							:disabled="disabled"
							@click="handleAction(action, row, $index)"
						>
							<el-icon v-if="action.icon"><component :is="action.icon" /></el-icon>
							{{ action.label }}
						</el-button>
					</div>
				</template>
			</el-table-column>
		</el-table>

		<Pagination
			v-if="paginationEnabled"
			:current="currentPage"
			:size="currentPageSize"
			:page-sizes="normalizedPageSizes"
			:total="total"
			:layout="paginationLayout"
			:background="paginationBackground"
			:hide-on-single-page="hideOnSinglePage"
			@current-change="handleCurrentChange"
			@size-change="handleSizeChange"
		/>
	</div>
</template>

<style scoped lang="scss">
.frame-data-table__actions :deep(.el-button + .el-button) {
	margin-left: 0;
}
</style>
