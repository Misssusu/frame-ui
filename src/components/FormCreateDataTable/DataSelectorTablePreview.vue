<script setup lang="ts">
import { computed } from 'vue';
import Pagination from '/@/components/Pagination/index.vue';
import { tableStyle } from '/@/hooks/table';
import type { DataTableRow } from './types';
import { dataTableProps } from './props';
import { getByPath } from './utils';

const props = defineProps(dataTableProps);
const PREVIEW_ROW_KEY = Symbol('frame-data-table-preview-row-key');

type DataTablePreviewRow = DataTableRow & {
	[PREVIEW_ROW_KEY]: string;
};

const withPreviewRowKey = (row: DataTableRow, index: number): DataTablePreviewRow => Object.assign(row, { [PREVIEW_ROW_KEY]: `preview-${index}` });
const getPreviewRowKey = (row: DataTablePreviewRow) => row[PREVIEW_ROW_KEY];

const visibleColumns = computed(() => props.columns.filter((column) => column && column.hidden !== true && column.prop));
const visibleActions = computed(() => props.actions.filter((action) => action && action.hidden !== true && action.action));
const previewRows = computed<DataTablePreviewRow[]>(() => {
	if (props.dataMode === 'static') {
		return props.data.slice(0, Math.max(1, props.pageSize)).map((row, index) => withPreviewRowKey({ ...row }, index));
	}
	if (visibleColumns.value.length === 0) return [];
	return Array.from({ length: 3 }, (_, index) =>
		withPreviewRowKey(
			visibleColumns.value.reduce<DataTableRow>((row, column) => {
				row[column.prop] = index === 0 ? '远程数据预览' : '—';
				return row;
			}, {}),
			index
		)
	);
});
const showOperationColumn = computed(() => props.operationHidden !== true && visibleActions.value.length > 0);
</script>

<template>
	<div class="w-full min-w-0">
		<div v-if="dataMode === 'remote'" class="border border-b-0 border-primary-light-7 bg-primary-light-9 px-2.5 py-1.5 text-xs text-primary">
			设计画布不请求远程接口，运行时按配置加载数据
		</div>
		<el-table
			:data="previewRows"
			:row-key="getPreviewRowKey"
			:height="height"
			:size="size"
			:empty-text="emptyText"
			:stripe="stripe"
			:border="border"
			:cell-style="tableStyle.cellStyle"
			:header-cell-style="tableStyle.headerCellStyle"
		>
			<el-table-column v-if="selectionMode === 'multiple'" type="selection" width="50" :selectable="() => false" />
			<el-table-column v-else-if="selectionMode === 'single'" label="选择" width="56" align="center">
				<template #default><el-radio :model-value="null" :value="1" disabled /></template>
			</el-table-column>
			<el-table-column v-if="showIndex" type="index" :label="indexTitle" :width="indexWidth" align="center" />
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
			>
				<template #default="{ row }">{{ getByPath(row, column.prop) ?? '' }}</template>
			</el-table-column>
			<el-table-column v-if="showOperationColumn" :label="operationTitle" :width="operationWidth" :fixed="operationFixed || false" align="center">
				<template #default>
					<el-button v-for="action in visibleActions" :key="action.action" :type="action.type || 'primary'" link disabled>
						{{ action.label }}
					</el-button>
				</template>
			</el-table-column>
		</el-table>
		<Pagination
			v-if="paginationEnabled"
			:current="1"
			:size="pageSize"
			:total="dataMode === 'static' ? data.length : 0"
			layout="total, prev, pager, next"
			:background="paginationBackground"
			:hide-on-single-page="hideOnSinglePage"
			disabled
		/>
	</div>
</template>
