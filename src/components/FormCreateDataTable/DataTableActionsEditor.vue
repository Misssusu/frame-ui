<script setup lang="ts">
import { ref, shallowRef, watch, type PropType } from 'vue';
import { ArrowDown, ArrowUp, CopyDocument, Delete, Plus } from '@element-plus/icons-vue';
import { ElMessage } from 'element-plus';
import type { DataTableAction } from './types';

interface EditableDataTableAction extends DataTableAction {
	__editorKey?: string;
}

const props = defineProps({
	modelValue: { type: Array as PropType<DataTableAction[]>, default: () => [] },
	disabled: { type: Boolean, default: false },
});
const emit = defineEmits<{
	'update:modelValue': [value: DataTableAction[]];
	change: [value: DataTableAction[]];
}>();

const visible = shallowRef(false);
const rows = ref<EditableDataTableAction[]>([]);
let editorKeySequence = 0;

const createEditorKey = () => `action-${Date.now().toString(36)}-${(editorKeySequence += 1).toString(36)}`;
const cloneActions = (actions: DataTableAction[]) => actions.map((action) => ({ ...action, __editorKey: createEditorKey() }));
const load = () => {
	rows.value = cloneActions(props.modelValue);
};
const open = () => {
	load();
	visible.value = true;
};
const add = () => {
	rows.value.push({ __editorKey: createEditorKey(), action: '', label: '', type: 'primary', link: true, plain: false, hidden: false });
};
const copy = (index: number) => {
	rows.value.splice(index + 1, 0, { ...rows.value[index], __editorKey: createEditorKey(), action: '' });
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
	const normalized = rows.value.map((editableAction) => {
		const action = { ...editableAction };
		delete action.__editorKey;
		return {
			...action,
			action: action.action?.trim(),
			label: action.label?.trim(),
		};
	});
	if (normalized.some((action) => !action.action || !action.label)) {
		ElMessage.warning('动作标识和按钮文字不能为空');
		return;
	}
	const keys = normalized.map((action) => action.action);
	if (new Set(keys).size !== keys.length) {
		ElMessage.warning('动作标识不能重复');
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
				操作按钮（{{ modelValue.length }}）
			</el-button>
		</el-badge>

		<el-dialog v-model="visible" title="操作按钮" width="1080px" append-to-body destroy-on-close :close-on-click-modal="false">
			<el-table :data="rows" border max-height="520" row-key="__editorKey">
				<el-table-column label="#" width="52" align="center">
					<template #default="{ $index }">{{ $index + 1 }}</template>
				</el-table-column>
				<el-table-column label="动作标识" min-width="140">
					<template #default="{ row }"><el-input v-model="row.action" placeholder="例如：view" /></template>
				</el-table-column>
				<el-table-column label="按钮文字" min-width="130">
					<template #default="{ row }"><el-input v-model="row.label" placeholder="例如：查看" /></template>
				</el-table-column>
				<el-table-column label="类型" width="120">
					<template #default="{ row }">
						<el-select v-model="row.type">
							<el-option label="默认" value="" />
							<el-option label="主要" value="primary" />
							<el-option label="成功" value="success" />
							<el-option label="警告" value="warning" />
							<el-option label="危险" value="danger" />
							<el-option label="信息" value="info" />
						</el-select>
					</template>
				</el-table-column>
				<el-table-column label="图标" min-width="130">
					<template #default="{ row }"><el-input v-model="row.icon" placeholder="如：View" /></template>
				</el-table-column>
				<el-table-column label="确认提示" min-width="180">
					<template #default="{ row }"><el-input v-model="row.confirmText" placeholder="留空则不确认" /></template>
				</el-table-column>
				<el-table-column label="链接" width="70" align="center">
					<template #default="{ row }"><el-switch v-model="row.link" /></template>
				</el-table-column>
				<el-table-column label="朴素" width="70" align="center">
					<template #default="{ row }"><el-switch v-model="row.plain" /></template>
				</el-table-column>
				<el-table-column label="隐藏" width="70" align="center">
					<template #default="{ row }"><el-switch v-model="row.hidden" /></template>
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
			<el-button class="mt-2.5" type="primary" link :icon="Plus" @click="add">添加按钮</el-button>

			<el-alert
				class="mt-2.5"
				type="info"
				show-icon
				:closable="false"
				title="按钮统一触发表格 action 事件，可在事件面板中通过 $inject.args 获取动作标识、行数据、行号和按钮配置。"
			/>

			<template #footer>
				<el-button @click="visible = false">取消</el-button>
				<el-button type="primary" @click="save">确定</el-button>
			</template>
		</el-dialog>
	</div>
</template>
