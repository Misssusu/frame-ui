<script setup lang="ts">
import { ref, watch } from 'vue';
import { Delete, Plus, QuestionFilled } from '@element-plus/icons-vue';
import isEqual from 'lodash/isEqual';

interface FormFieldOption {
	field: string;
	label: string;
	template: string;
}

interface RequestOptionRow {
	id: string;
	key: string;
	value: any;
}

const props = defineProps<{
	fieldOptions?: FormFieldOption[];
}>();
const model = defineModel<Record<string, any>>({ default: () => ({}) });
const emit = defineEmits<{
	change: [value: Record<string, any>];
}>();

const rows = ref<RequestOptionRow[]>([]);
let rowSequence = 0;

const createRowId = () => `request-option-${Date.now().toString(36)}-${(rowSequence += 1).toString(36)}`;
const toRows = (value: Record<string, any>) => Object.entries(value || {}).map(([key, itemValue]) => ({ id: createRowId(), key, value: itemValue }));
const toRecord = () =>
	rows.value.reduce<Record<string, any>>((value, row) => {
		const key = row.key.trim();
		if (key && row.value !== '' && row.value !== null && row.value !== undefined) value[key] = row.value;
		return value;
	}, {});

const updateValue = () => {
	const value = toRecord();
	model.value = value;
	emit('change', value);
};
const add = () => {
	rows.value.push({ id: createRowId(), key: '', value: '' });
};
const remove = (index: number) => {
	rows.value.splice(index, 1);
	updateValue();
};

watch(
	model,
	(value) => {
		if (isEqual(value || {}, toRecord())) return;
		rows.value = toRows(value || {});
	},
	{ deep: true, immediate: true }
);
</script>

<template>
	<div class="w-full">
		<el-table :data="rows" border size="small" row-key="id" empty-text="暂无数据">
			<el-table-column label="键名" min-width="220">
				<template #default="{ row }">
					<el-input v-model="row.key" placeholder="请输入键名" @change="updateValue" />
				</template>
			</el-table-column>
			<el-table-column min-width="320">
				<template #header>
					<span class="inline-flex items-center gap-[5px]">
						值
						<el-tooltip content="可输入静态值，或选择当前表单字段；选择字段后运行时会动态读取其值。" placement="top">
							<el-icon class="cursor-help text-[var(--el-text-color-secondary)]"><QuestionFilled /></el-icon>
						</el-tooltip>
					</span>
				</template>
				<template #default="{ row }">
					<el-select
						v-model="row.value"
						class="!w-full"
						filterable
						allow-create
						default-first-option
						clearable
						placeholder="输入静态值，或选择表单字段"
						@change="updateValue"
					>
						<el-option v-for="option in props.fieldOptions || []" :key="option.field" :label="option.template" :value="option.template">
							<span>{{ option.label }}</span>
						</el-option>
					</el-select>
				</template>
			</el-table-column>
			<el-table-column width="54" align="center">
				<template #default="{ $index }">
					<el-button :icon="Delete" link type="danger" title="删除" @click="remove($index)" />
				</template>
			</el-table-column>
		</el-table>
		<el-button class="mt-1.5" type="primary" link :icon="Plus" @click="add">添加</el-button>
	</div>
</template>
