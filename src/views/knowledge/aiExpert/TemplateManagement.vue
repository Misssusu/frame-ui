<script setup lang="ts">
import { i18n } from '/@/i18n';

import { reorderResourcePage, useResourceTableSort } from './useResourceTableSort';
import { auth } from '/@/utils/authFunction';
import { computed, onMounted, ref } from 'vue';
import { useAsyncState } from '@vueuse/core';
import type { TableInstance } from 'element-plus';
import { Rank } from '@element-plus/icons-vue';
import {
	sortDesignTemplates,
	deleteDesignTemplate,
	listDesignTemplates,
	templateError,
	type AiDesignTemplate,
} from '/@/api/knowledge/aiDesignTemplate';
import { useMessage, useMessageBox } from '/@/hooks/message';
import TemplateForm from './TemplateForm.vue';
const props = defineProps<{ kind: AiDesignTemplate['kind'] }>();
const search = ref('');
const query = ref('');
const current = ref(1);
const size = ref(10);
const sorting = ref(false);
const formRef = ref<InstanceType<typeof TemplateForm>>();
const {
	state: rows,
	isLoading: loading,
	isReady,
	execute,
} = useAsyncState(async () => (await listDesignTemplates()).data, [] as AiDesignTemplate[], {
	immediate: false,
	resetOnExecute: false,
	onSuccess() {
		current.value = Math.min(current.value, Math.max(1, Math.ceil(items.value.length / size.value)));
	},
	onError(error) {
		useMessage().error(templateError(error, i18n.global.t('aiExpertUi.cannotLoadTemplates')));
	},
});
const items = computed(() =>
	rows.value.filter((item) => item.kind === props.kind && `${item.name} ${item.category} ${item.style}`.includes(query.value))
);
const pageItems = computed(() => items.value.slice((current.value - 1) * size.value, current.value * size.value));
async function load() {
	if (sorting.value || loading.value) return;
	await execute(0);
}
const sortDisabled = computed(
	() => loading.value || sorting.value || !isReady.value || Boolean(query.value.trim()) || !auth('knowledge_aiExpert_edit')
);
async function saveSort(pageIds: string[]) {
	if (sortDisabled.value) return;
	const previous = rows.value;
	const resourceKind = props.kind;
	const category = previous.filter((item) => item.kind === resourceKind);
	let ordered: AiDesignTemplate[];
	try {
		ordered = reorderResourcePage(category, pageIds, (item) => item.id);
	} catch (error) {
		useMessage().error(templateError(error, i18n.global.t('aiExpertUi.cannotReorder')));
		return;
	}
	const ids = ordered.flatMap((item) => (item.id ? [item.id] : []));
	if (ids.length !== category.length) return;
	let position = 0;
	rows.value = previous.map((item) => (item.kind === resourceKind ? ordered[position++] : item));
	sorting.value = true;
	try {
		if ((await sortDesignTemplates(resourceKind, ids)).data !== true) throw new Error(i18n.global.t('aiExpertUi.cannotSaveOrder'));
		useMessage().success(i18n.global.t('aiExpertUi.orderSaved'));
	} catch (error) {
		rows.value = previous;
		useMessage().error(templateError(error, i18n.global.t('aiExpertUi.cannotSaveOrderOriginalOrderRestored')));
	} finally {
		sorting.value = false;
	}
}
function searchTemplates() {
	query.value = search.value.trim();
	current.value = 1;
	void load();
}
function reset() {
	search.value = '';
	searchTemplates();
}
async function remove(item: AiDesignTemplate) {
	if (!item.id) return;
	try {
		await useMessageBox().confirm(i18n.global.t('aiExpertUi.deleteP0ItWillNoLongerBeAvailableFor', { p0: item.name }));
	} catch {
		return;
	}
	try {
		if ((await deleteDesignTemplate(item.id)).data !== true) throw new Error(i18n.global.t('aiExpertUi.cannotDelete2'));
		await load();
	} catch (error) {
		useMessage().error(templateError(error, i18n.global.t('aiExpertUi.cannotDelete')));
	}
}
const tableRef = ref<TableInstance>();
useResourceTableSort(
	tableRef,
	() => pageItems.value.flatMap((item) => (item.id ? [item.id] : [])),
	() => sortDisabled.value,
	(ids) => void saveSort(ids)
);
onMounted(load);
</script>

<template>
	<div class="flex min-h-0 min-w-0 flex-1 flex-col">
		<el-form inline class="shrink-0" @submit.prevent="searchTemplates">
			<el-form-item :label="$t('aiExpertUi.nameStyle')"
				><el-input v-model="search" clearable :placeholder="$t('aiExpertUi.searchNameCategoryOrStyle')"
			/></el-form-item>
			<el-form-item
				><el-button type="primary" icon="Search" native-type="submit">{{ $t('aiExpertUi.search') }}</el-button
				><el-button icon="Refresh" @click="reset">{{ $t('aiExpertUi.reset') }}</el-button></el-form-item
			>
		</el-form>
		<div class="mb8 shrink-0">
			<el-button v-auth="'knowledge_aiExpert_add'" type="primary" icon="Plus" @click="formRef?.open(undefined, kind)">{{
				$t('aiExpertUi.addTemplateTitle', { kind: kind === 'ppt' ? 'PPT' : $t('aiExpertUi.poster') })
			}}</el-button>
			<el-button icon="Refresh" @click="load">{{ $t('aiExpertUi.refresh') }}</el-button>
		</div>
		<div class="min-h-0 flex-1 overflow-hidden">
			<el-table
				class="[&_.resource-sort-ghost]:bg-primary-light-9 [&_.resource-sort-ghost]:opacity-60"
				height="100%"
				scrollbar-always-on
				ref="tableRef"
				v-loading="loading || sorting"
				:data="pageItems"
				row-key="id"
				border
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
					<template #default="{ $index }">{{ (current - 1) * size + $index + 1 }}</template>
				</el-table-column>
				<el-table-column :label="$t('aiExpertUi.cover')" width="130">
					<template #default="{ row }"><el-image :src="row.cover" fit="contain" class="h-[65px] w-[100px]" /></template>
				</el-table-column>
				<el-table-column prop="name" :label="$t('aiExpertUi.name')" min-width="150" />
				<el-table-column prop="category" :label="$t('aiExpertUi.category')" width="120" />
				<el-table-column prop="style" :label="$t('aiExpertUi.styleDescription')" min-width="200" show-overflow-tooltip />
				<el-table-column :label="$t('aiExpertUi.status')" width="90"
					><template #default="{ row }"
						><el-tag :type="row.enabled ? 'primary' : 'info'">{{
							row.enabled ? $t('aiExpertUi.enabled') : $t('aiExpertUi.disabled')
						}}</el-tag></template
					></el-table-column
				>
				<el-table-column :label="$t('aiExpertUi.actions')" width="150"
					><template #default="{ row }">
						<el-button v-auth="'knowledge_aiExpert_edit'" text type="primary" @click="formRef?.open(row)">{{ $t('aiExpertUi.edit') }}</el-button>
						<el-button v-auth="'knowledge_aiExpert_del'" text type="primary" @click="remove(row)">{{ $t('aiExpertUi.delete') }}</el-button>
					</template></el-table-column
				>
			</el-table>
		</div>
		<pagination
			class="shrink-0"
			:current="current"
			:size="size"
			:total="items.length"
			@current-change="current = $event"
			@size-change="
				size = $event;
				current = 1;
			"
		/>
		<TemplateForm ref="formRef" @saved="load" />
	</div>
</template>
