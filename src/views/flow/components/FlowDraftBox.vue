<script setup lang="ts">
import { useI18n } from 'vue-i18n';
import { deleteDraft, getDraft, listDrafts, type FlowDraft } from '/@/api/flow/workspace';
import { BasicTableProps, useTable } from '/@/hooks/table';
import { useMessage, useMessageBox } from '/@/hooks/message';
const { t } = useI18n();
const props = defineProps<{ kind: FlowDraft['kind'] }>();
const emit = defineEmits<{ select: [draft: FlowDraft] }>();
const visible = ref(false);
const state: BasicTableProps = reactive<BasicTableProps>({
	pageList: listDrafts,
	queryForm: { kind: props.kind },
	createdIsNeed: false,
});
const { getDataList, currentChangeHandle, sizeChangeHandle } = useTable(state);
const open = () => {
	visible.value = true;
	getDataList();
};
const restore = async (row: FlowDraft) => {
	try {
		const { data } = await getDraft(row.id);
		emit('select', data);
		visible.value = false;
	} catch (error) {
		useMessage().error((error as { msg?: string } | null)?.msg || t('flow.draftRestoreFailed'));
	}
};
const remove = async (row: FlowDraft) => {
	try {
		await useMessageBox().confirm(t('flow.confirmDeleteDraft', { name: row.title }));
	} catch {
		return;
	}
	try {
		const { data } = await deleteDraft(row.id, row.revision);
		if (!data) useMessage().warning(t('flow.draftChanged'));
		getDataList(false);
	} catch (error) {
		useMessage().error((error as { msg?: string } | null)?.msg || t('flow.draftDeleteFailed'));
	}
};
</script>
<template>
	<el-button @click="open">{{ $t(kind === 'DESIGN' ? 'flow.designDraftBox' : 'flow.applicationDraftBox') }}</el-button>
	<el-drawer v-model="visible" :title="$t(kind === 'DESIGN' ? 'flow.myDesignDrafts' : 'flow.myApplicationDrafts')" size="640px">
		<el-table v-loading="state.loading" :data="state.dataList">
			<el-table-column prop="title" :label="$t('flow.draftName')" />
			<el-table-column prop="updatedAt" :label="$t('flow.draftSavedAt')" width="190" />
			<el-table-column :label="$t('flow.draftActions')" width="130">
				<template #default="{ row }">
					<el-button link type="primary" @click="restore(row)">{{ $t('flow.restoreDraft') }}</el-button>
					<el-button link type="danger" @click="remove(row)">{{ $t('flow.deleteDraft') }}</el-button>
				</template>
			</el-table-column>
		</el-table>
		<pagination v-bind="state.pagination" @current-change="currentChangeHandle" @size-change="sizeChangeHandle" />
	</el-drawer>
</template>
