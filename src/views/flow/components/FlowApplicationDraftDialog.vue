<script setup lang="ts">
import { ref, onBeforeUnmount, onDeactivated } from 'vue';
import { Delete, Plus } from '@element-plus/icons-vue';
import { useMessage, useMessageBox } from '/@/hooks/message';
import { deleteDraft, getDraft, listDrafts, type FlowDraft } from '/@/api/flow/workspace';
import type { FlowVO } from '/@/api/flow/flow/types';
type StartFlow = FlowVO & { flowId: string };
const emit = defineEmits<{ start: [flow: StartFlow]; select: [draft: FlowDraft] }>();
const visible = ref(false);
const checking = ref(false);
const busy = ref(false);
const flow = ref<StartFlow>();
const rows = ref<FlowDraft[]>([]);
const page = ref(1);
const total = ref(0);
const size = 10;
let requestId = 0;
const close = () => {
	requestId++;
	visible.value = false;
	checking.value = false;
	busy.value = false;
};
onBeforeUnmount(close);
onDeactivated(close);
const open = async (selected: StartFlow) => {
	const request = ++requestId;
	flow.value = selected;
	visible.value = false;
	checking.value = true;
	busy.value = false;
	page.value = 1;
	total.value = 0;
	rows.value = [];
	try {
		const { data } = await listDrafts({ kind: 'APPLICATION', flowId: selected.flowId, current: 1, size });
		if (request !== requestId) return;
		rows.value = data.records;
		total.value = data.total;
		if (data.records.length) visible.value = true;
		else emit('start', selected);
	} catch (error) {
		if (request === requestId) useMessage().error((error as { msg?: string })?.msg || '草稿加载失败，请重新点击“立即发起”');
	} finally {
		if (request === requestId) checking.value = false;
	}
};
const startNew = () => {
	if (busy.value || !flow.value) return;
	const selected = flow.value;
	close();
	emit('start', selected);
};
const restore = async (row: FlowDraft) => {
	if (busy.value) return;
	const request = requestId;
	busy.value = true;
	try {
		const { data } = await getDraft(row.id);
		if (request !== requestId) return;
		close();
		emit('select', data);
	} catch (error) {
		if (request === requestId) useMessage().error((error as { msg?: string })?.msg || '草稿加载失败，请重试');
	} finally {
		if (request === requestId) busy.value = false;
	}
};
const changePage = async (nextPage: number) => {
	if (busy.value || !flow.value) return;
	const request = requestId;
	busy.value = true;
	try {
		const { data } = await listDrafts({ kind: 'APPLICATION', flowId: flow.value.flowId, current: nextPage, size });
		if (request !== requestId) return;
		rows.value = data.records;
		total.value = data.total;
		page.value = nextPage;
	} catch (error) {
		if (request === requestId) useMessage().error((error as { msg?: string })?.msg || '草稿加载失败，请重试');
	} finally {
		if (request === requestId) busy.value = false;
	}
};
const remove = async (row: FlowDraft) => {
	if (busy.value) return;
	const request = requestId;
	busy.value = true;
	try {
		try {
			await useMessageBox().confirm(`删除“${row.title}”在 ${row.updatedAt} 保存的草稿？删除后无法恢复。`);
		} catch {
			return;
		}
		if (request !== requestId) return;
		const { data } = await deleteDraft(row.id, row.revision);
		if (request !== requestId) return;
		if (data) {
			rows.value = rows.value.filter((draft) => draft.id !== row.id);
			useMessage().success('草稿已删除');
		} else useMessage().warning('草稿已被修改或删除，请刷新列表后重试');
		busy.value = false;
		await changePage(rows.value.length === 0 && page.value > 1 ? page.value - 1 : page.value);
	} catch (error) {
		if (request === requestId) useMessage().error((error as { msg?: string })?.msg || '草稿删除失败，请重试');
	} finally {
		if (request === requestId) busy.value = false;
	}
};
defineExpose({ open, checking });
</script>
<template>
	<el-dialog
		:model-value="visible"
		title="继续填写草稿"
		align-center
		width="640px"
		class="application-draft-dialog"
		:close-on-click-modal="false"
		@update:model-value="
			(value) => {
				if (!value) close();
			}
		"
	>
		<template #header="{ titleId }">
			<div class="pr-8">
				<h2 :id="titleId" class="m-0 text-xl font-semibold leading-7 text-[var(--el-text-color-primary)]">继续填写草稿</h2>
				<p class="mb-0 mt-2 text-sm leading-6 text-[var(--el-text-color-regular)]">
					以下是「{{ flow?.name || rows[0]?.title || '当前流程' }}」尚未提交的申请。
				</p>
			</div>
		</template>
		<div v-loading="busy" class="max-h-[50vh] overflow-y-auto">
			<div
				v-for="row in rows"
				:key="row.id"
				class="flex flex-col items-start gap-3 py-4 [&+&]:border-t [&+&]:border-solid [&+&]:border-[var(--el-border-color-lighter)] sm:flex-row sm:items-center sm:justify-between sm:gap-5"
			>
				<div class="min-w-0">
					<div class="text-base font-semibold text-[var(--el-text-color-primary)] [overflow-wrap:anywhere]">{{ row.title }}</div>
					<div class="mt-1 text-[13px] leading-5 text-[var(--el-text-color-regular)]">{{ row.updatedAt }} 保存</div>
				</div>
				<div class="flex shrink-0 items-center gap-5 [&_.el-button+.el-button]:ml-0">
					<el-button type="primary" link class="font-medium" :disabled="busy" @click="restore(row)">继续填写</el-button>
					<el-button type="danger" link :icon="Delete" :disabled="busy" @click="remove(row)">删除</el-button>
				</div>
			</div>
			<el-empty v-if="!rows.length" description="暂无草稿，可以新建申请" :image-size="64" />
		</div>
		<pagination v-if="total > size" :current="page" :size="size" :total="total" layout="total, prev, pager, next" @current-change="changePage" />
		<template #footer>
			<div
				class="flex flex-col items-start gap-4 border-t border-solid border-[var(--el-border-color-lighter)] pt-4 sm:flex-row sm:items-center sm:justify-between"
			>
				<span class="text-[13px] text-[var(--el-text-color-secondary)]">新建申请不会删除已有草稿</span>
				<el-button :icon="Plus" :disabled="busy" @click="startNew">新建申请</el-button>
			</div>
		</template>
	</el-dialog>
</template>
<style>
/* 原子类不够：el-dialog__body 由 Element Plus 渲染在组件外。 */
.el-overlay .el-overlay-dialog .el-dialog.application-draft-dialog .el-dialog__body {
	padding: 0 20px !important;
}
.application-draft-dialog {
	max-width: calc(100vw - 32px);
}
</style>
