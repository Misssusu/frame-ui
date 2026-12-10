<template>
	<div>
		<el-form :inline="true" @submit.prevent="search">
			<slot />
			<el-form-item><el-input v-model="name" :placeholder="t('scheduler.name')" :aria-label="t('scheduler.name')" clearable /></el-form-item>
			<el-form-item>
				<el-select
					v-model="status"
					:placeholder="t('scheduler.executionStatus')"
					:aria-label="t('scheduler.executionStatus')"
					clearable
					style="width: 160px"
				>
					<el-option v-for="value in ['RUNNING', 'SUCCESS', 'FAILED']" :key="value" :value="value" :label="t(`scheduler.${value}`)" />
				</el-select>
			</el-form-item>
			<el-form-item
				><el-button native-type="submit" :disabled="!service" icon="Search" type="primary">{{ t('scheduler.search') }}</el-button
				><el-button icon="Refresh" @click="reset">{{ t('scheduler.reset') }}</el-button
				><el-button icon="Refresh" :loading="loading" :disabled="!service" @click="load">{{ t('scheduler.refresh') }}</el-button></el-form-item
			>
		</el-form>
		<el-alert v-if="error" :title="error" type="error" :closable="false" class="mb15" />
		<el-table v-loading="loading" :data="rows" border row-key="id">
			<el-table-column prop="jobName" :label="t('scheduler.name')" min-width="150" show-overflow-tooltip />
			<el-table-column prop="handler" :label="t('scheduler.handler')" min-width="130" show-overflow-tooltip />
			<el-table-column :label="t('scheduler.executionStatus')" width="110"
				><template #default="{ row }"
					><el-tag :type="row.status === 'FAILED' ? 'danger' : row.status === 'SUCCESS' ? 'success' : 'info'">{{
						t(`scheduler.${row.status}`)
					}}</el-tag></template
				></el-table-column
			>
			<el-table-column :label="t('scheduler.startedAt')" min-width="180"
				><template #default="{ row }">{{ parseTime(row.startedAt) ?? '—' }}</template></el-table-column
			>
			<el-table-column :label="t('scheduler.duration')" width="110"
				><template #default="{ row }">{{ row.durationMs == null ? '—' : `${row.durationMs} ms` }}</template></el-table-column
			>
			<el-table-column prop="node" :label="t('scheduler.node')" min-width="150" show-overflow-tooltip />
			<el-table-column :label="t('scheduler.actions')" width="190" fixed="right"
				><template #default="{ row }">
					<el-button icon="View" text type="primary" size="small" @click="detail = row">{{ t('scheduler.detail') }}</el-button>
					<el-button
						v-auth="'job_sys_job_del'"
						icon="Delete"
						text
						type="primary"
						size="small"
						:disabled="busy || row.status === 'RUNNING'"
						@click="remove(row)"
						>{{ t('scheduler.delete') }}</el-button
					>
				</template></el-table-column
			>
		</el-table>
		<el-pagination
			v-model:current-page="current"
			v-model:page-size="size"
			:page-sizes="[10, 20, 50, 100]"
			:total="total"
			layout="total, sizes, prev, pager, next"
			class="mt15"
			@current-change="load"
			@size-change="search"
		/>
		<el-dialog :model-value="!!detail" :title="t('scheduler.detail')" append-to-body width="min(800px, 94vw)" @close="detail = undefined">
			<el-descriptions v-if="detail" :column="1" border>
				<el-descriptions-item :label="t('scheduler.name')">{{ detail.jobName }}</el-descriptions-item>
				<el-descriptions-item :label="t('scheduler.handler')">{{ detail.handler }}</el-descriptions-item>
				<el-descriptions-item :label="t('scheduler.trigger')">{{ t(`scheduler.${detail.triggerType}`) }}</el-descriptions-item>
				<el-descriptions-item :label="t('scheduler.scheduledAt')">{{ parseTime(detail.scheduledAt) ?? '—' }}</el-descriptions-item>
				<el-descriptions-item :label="t('scheduler.finishedAt')">{{ parseTime(detail.finishedAt) ?? '—' }}</el-descriptions-item>
				<el-descriptions-item :label="t('scheduler.parameters')">
					<pre>{{ detail.parameters || '—' }}</pre>
				</el-descriptions-item>
				<el-descriptions-item :label="t('scheduler.messages')">
					<pre>{{ detail.messages || '—' }}</pre>
				</el-descriptions-item>
				<el-descriptions-item :label="t('scheduler.result')">
					<pre>{{ detail.resultJson || '—' }}</pre>
				</el-descriptions-item>
				<el-descriptions-item :label="t('scheduler.exception')">
					<pre>{{ detail.exception || '—' }}</pre>
				</el-descriptions-item>
			</el-descriptions>
		</el-dialog>
	</div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { useI18n } from 'vue-i18n';
import { parseTime } from '/@/utils/formatTime';
import { deleteJobLog, listJobLogs } from '/@/api/daemon/job';
import { useMessage, useMessageBox } from '/@/hooks/message';
import type { JobLog } from '/@/types/job';
const props = defineProps<{ service: string; jobId?: string }>();
const emit = defineEmits<{ reset: [] }>();
const { t } = useI18n();
const name = ref('');
const status = ref('');
const current = ref(1);
const size = ref(20);
const total = ref(0);
const rows = ref<JobLog[]>([]);
const detail = ref<JobLog>();
const loading = ref(false);
const busy = ref(false);
const error = ref('');
let sequence = 0;
onMounted(load);
async function load() {
	if (!props.service) return;
	const id = ++sequence;
	loading.value = true;
	error.value = '';
	try {
		const result = await listJobLogs(props.service, {
			jobId: props.jobId,
			name: name.value,
			status: status.value,
			current: current.value,
			size: size.value,
		});
		if (id !== sequence) return;
		rows.value = result.data.records;
		total.value = Number(result.data.total) || 0;
	} catch (failure) {
		if (id !== sequence) return;
		rows.value = [];
		total.value = 0;
		error.value = (failure as { msg?: string }).msg || t('scheduler.unavailable');
	} finally {
		if (id === sequence) loading.value = false;
	}
}
function search() {
	current.value = 1;
	void load();
}
function reset() {
	name.value = '';
	status.value = '';
	if (props.jobId) emit('reset');
	else search();
}
async function remove(log: JobLog) {
	if (
		busy.value ||
		!(await useMessageBox()
			.confirm(t('scheduler.deleteLogConfirm'))
			.then(() => true)
			.catch(() => false))
	)
		return;
	busy.value = true;
	try {
		await deleteJobLog(props.service, log.id);
		await load();
	} catch (failure) {
		useMessage().error((failure as { msg?: string }).msg || t('scheduler.failed'));
	} finally {
		busy.value = false;
	}
}
</script>

<style scoped>
pre {
	white-space: pre-wrap;
	overflow-wrap: anywhere;
	max-height: 320px;
	overflow: auto;
	margin: 0;
}
</style>
