<script setup lang="ts">
import { ref, shallowRef, watch, type PropType } from 'vue';
import { ArrowDown, ArrowUp, CopyDocument, Delete, Plus } from '@element-plus/icons-vue';
import { ElMessage } from 'element-plus';
import type { DataTableColumn } from './types';

interface EditableDataTableColumn extends DataTableColumn {
	__editorKey?: string;
}

const props = defineProps({
	modelValue: { type: Array as PropType<DataTableColumn[]>, default: () => [] },
	disabled: { type: Boolean, default: false },
});
const emit = defineEmits<{
	'update:modelValue': [value: DataTableColumn[]];
	change: [value: DataTableColumn[]];
}>();

const visible = shallowRef(false);
const rows = ref<EditableDataTableColumn[]>([]);
const formatterArgs = [{ name: '$inject', info: '$inject.args 依次为 row、column、value、index' }];
let editorKeySequence = 0;

const createEditorKey = () => `column-${Date.now().toString(36)}-${(editorKeySequence += 1).toString(36)}`;
const cloneColumns = (columns: DataTableColumn[]) => columns.map((column) => ({ ...column, __editorKey: createEditorKey() }));
const load = () => {
	rows.value = cloneColumns(props.modelValue);
};
const open = () => {
	load();
	visible.value = true;
};
const add = () => {
	rows.value.push({
		__editorKey: createEditorKey(),
		prop: '',
		label: '',
		minWidth: 120,
		align: 'left',
		fixed: '',
		showOverflowTooltip: true,
		sortable: false,
		hidden: false,
	});
};
const copy = (index: number) => {
	rows.value.splice(index + 1, 0, { ...rows.value[index], __editorKey: createEditorKey(), prop: '' });
};
const remove = (index: number) => {
	rows.value.splice(index, 1);
};
const move = (index: number, offset: number) => {
	const target = index + offset;
	if (target < 0 || target >= rows.value.length) return;
	const [row] = rows.value.splice(index, 1);
	rows.value.splice(target, 0, row);
};
const save = () => {
	const normalized = rows.value.map((editableColumn) => {
		const column = { ...editableColumn };
		delete column.__editorKey;
		return {
			...column,
			prop: column.prop?.trim(),
			label: column.label?.trim(),
		};
	});
	if (normalized.some((column) => !column.prop || !column.label)) {
		ElMessage.warning('列字段和标题不能为空');
		return;
	}
	const fields = normalized.map((column) => column.prop);
	if (new Set(fields).size !== fields.length) {
		ElMessage.warning('列字段不能重复');
		return;
	}
	emit('update:modelValue', normalized);
	emit('change', normalized);
	visible.value = false;
};

watch(
	() => props.modelValue,
	() => {
		if (!visible.value) load();
	},
	{ deep: true, immediate: true }
);
</script>

<template>
	<div class="w-full">
		<el-badge class="w-full" type="warning" is-dot :hidden="modelValue.length === 0">
			<el-button class="w-full !border-primary !text-primary" size="small" :disabled="disabled" @click="open">
				列管理（{{ modelValue.length }}）
			</el-button>
		</el-badge>

		<el-dialog v-model="visible" title="列管理" width="1180px" append-to-body destroy-on-close :close-on-click-modal="false">
			<el-table :data="rows" border max-height="560" row-key="__editorKey">
				<el-table-column label="#" width="52" align="center">
					<template #default="{ $index }">{{ $index + 1 }}</template>
				</el-table-column>
				<el-table-column label="字段名称" min-width="150">
					<template #default="{ row }"><el-input v-model="row.prop" placeholder="例如：name" /></template>
				</el-table-column>
				<el-table-column label="标题" min-width="140">
					<template #default="{ row }"><el-input v-model="row.label" placeholder="请输入标题" /></template>
				</el-table-column>
				<el-table-column label="宽度" width="110">
					<template #default="{ row }"><el-input v-model="row.width" placeholder="自动" /></template>
				</el-table-column>
				<el-table-column label="最小宽度" width="120">
					<template #default="{ row }"><el-input v-model="row.minWidth" placeholder="120" /></template>
				</el-table-column>
				<el-table-column label="对齐" width="110">
					<template #default="{ row }">
						<el-select v-model="row.align">
							<el-option label="左" value="left" />
							<el-option label="居中" value="center" />
							<el-option label="右" value="right" />
						</el-select>
					</template>
				</el-table-column>
				<el-table-column label="固定" width="110">
					<template #default="{ row }">
						<el-select v-model="row.fixed">
							<el-option label="不固定" value="" />
							<el-option label="左侧" value="left" />
							<el-option label="右侧" value="right" />
						</el-select>
					</template>
				</el-table-column>
				<el-table-column label="排序" width="74" align="center">
					<template #default="{ row }"><el-switch v-model="row.sortable" /></template>
				</el-table-column>
				<el-table-column label="溢出" width="74" align="center">
					<template #default="{ row }"><el-switch v-model="row.showOverflowTooltip" /></template>
				</el-table-column>
				<el-table-column label="隐藏" width="74" align="center">
					<template #default="{ row }"><el-switch v-model="row.hidden" /></template>
				</el-table-column>
				<el-table-column label="格式化" width="104" align="center">
					<template #default="{ row }">
						<component
							:is="'FnInput'"
							v-model="row.formatter"
							name="formatter"
							:title="`${row.label || row.prop || '列'}格式化`"
							:args="formatterArgs"
							body
							fnx
						/>
					</template>
				</el-table-column>
				<el-table-column label="操作" width="168" fixed="right" align="center">
					<template #default="{ $index }">
						<el-button-group>
							<el-button :icon="ArrowUp" :disabled="$index === 0" title="上移" @click="move($index, -1)" />
							<el-button :icon="ArrowDown" :disabled="$index === rows.length - 1" title="下移" @click="move($index, 1)" />
							<el-button :icon="CopyDocument" title="复制" @click="copy($index)" />
							<el-button :icon="Delete" type="danger" title="删除" @click="remove($index)" />
						</el-button-group>
					</template>
				</el-table-column>
			</el-table>
			<el-button class="mt-2.5" type="primary" link :icon="Plus" @click="add">添加列</el-button>

			<template #footer>
				<el-button @click="visible = false">取消</el-button>
				<el-button type="primary" @click="save">确定</el-button>
			</template>
		</el-dialog>
	</div>
</template>
