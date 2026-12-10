<template>
	<div class="layout-padding">
		<DefineServiceSelect>
			<el-form-item>
				<el-select
					v-model="service"
					:aria-label="t('scheduler.service')"
					:placeholder="t(services?.length === 0 ? 'scheduler.noServiceOptions' : 'scheduler.service')"
					:disabled="busy || !services?.length"
					class="w-[240px] max-w-full"
				>
					<el-option v-for="name in services" :key="name" :value="name" :label="name" />
				</el-select>
			</el-form-item>
		</DefineServiceSelect>
		<div class="layout-padding-auto layout-padding-view job-page">
			<div class="job-header">
				<el-tabs v-model="tab" @tab-change="onTabChange">
					<el-tab-pane name="tasks" :label="t('scheduler.tasks')" />
					<el-tab-pane name="logs" :label="t('scheduler.allLogs')" />
				</el-tabs>
			</div>
			<el-alert v-if="error && (tab === 'tasks' || !service)" :title="error" type="error" :closable="false" />
			<template v-if="tab === 'tasks'">
				<el-form :inline="true" @submit.prevent="search">
					<ServiceSelect />
					<el-form-item><el-input v-model="name" :aria-label="t('scheduler.name')" :placeholder="t('scheduler.name')" clearable /></el-form-item>
					<el-form-item>
						<el-select v-model="status" :aria-label="t('scheduler.status')" :placeholder="t('scheduler.status')" clearable class="status-select">
							<el-option :label="t('scheduler.enabled')" value="enabled" /><el-option :label="t('scheduler.paused')" value="paused" />
						</el-select>
					</el-form-item>
					<el-form-item>
						<el-button native-type="submit" icon="Search" type="primary" :disabled="!service">{{ t('scheduler.search') }}</el-button>
						<el-button icon="Refresh" @click="reset">{{ t('scheduler.reset') }}</el-button>
					</el-form-item>
				</el-form>
				<div class="job-actions">
					<el-button v-auth="'job_sys_job_add'" type="primary" icon="FolderAdd" :disabled="!service || busy" @click="edit(undefined)">{{
						t('scheduler.add')
					}}</el-button>
				</div>
				<el-table v-loading="loading" :data="rows" row-key="id" border>
					<el-table-column prop="name" :label="t('scheduler.name')" min-width="140" show-overflow-tooltip />
					<el-table-column prop="handler" :label="t('scheduler.handler')" min-width="130" show-overflow-tooltip />
					<el-table-column prop="cron" :label="t('scheduler.cron')" min-width="140" show-overflow-tooltip />
					<el-table-column :label="t('scheduler.status')" width="110">
						<template #default="{ row }"
							><el-tag :type="row.enabled ? 'success' : 'info'">{{ t(row.enabled ? 'scheduler.enabled' : 'scheduler.paused') }}</el-tag></template
						>
					</el-table-column>
					<el-table-column :label="t('scheduler.executionStatus')" width="110">
						<template #default="{ row }">{{ t(row.running ? 'scheduler.running' : 'scheduler.idle') }}</template>
					</el-table-column>
					<el-table-column :label="t('scheduler.nextExecution')" min-width="180"
						><template #default="{ row }">{{ parseTime(row.nextExecution) ?? '—' }}</template></el-table-column
					>
					<el-table-column :label="t('scheduler.actions')" fixed="right" width="480">
						<template #default="{ row }">
							<el-button
								v-auth="'job_sys_job_edit'"
								icon="EditPen"
								text
								type="primary"
								size="small"
								:disabled="busy || row.running"
								@click="edit(row)"
								>{{ t('scheduler.edit') }}</el-button
							>
							<el-button
								v-if="!row.enabled"
								v-auth="'job_sys_job_start_job'"
								icon="VideoPlay"
								text
								size="small"
								type="primary"
								:disabled="busy || row.running"
								@click="act(row, 'enable')"
								>{{ t('scheduler.enable') }}</el-button
							>
							<el-button
								v-else
								v-auth="'job_sys_job_shutdown_job'"
								icon="VideoPause"
								text
								type="primary"
								size="small"
								:disabled="busy || row.running"
								@click="act(row, 'pause')"
								>{{ t('scheduler.pause') }}</el-button
							>
							<el-button
								v-auth="'job_sys_job_run_job'"
								icon="CaretRight"
								text
								type="primary"
								size="small"
								:disabled="busy || row.running"
								@click="act(row, 'run')"
								>{{ t('scheduler.run') }}</el-button
							>
							<el-button icon="Document" text type="primary" size="small" @click="openLogs(row)">{{ t('scheduler.logs') }}</el-button>
							<el-button
								v-auth="'job_sys_job_del'"
								icon="Delete"
								text
								type="primary"
								size="small"
								:disabled="busy || row.running"
								@click="remove(row)"
								>{{ t('scheduler.delete') }}</el-button
							>
						</template>
					</el-table-column>
				</el-table>
				<el-pagination
					v-model:current-page="current"
					v-model:page-size="size"
					:page-sizes="[10, 20, 50, 100]"
					:total="total"
					layout="total, sizes, prev, pager, next"
					@current-change="load"
					@size-change="search"
				/>
			</template>
			<template v-else>
				<div v-if="logJob">
					<el-tag closable @close="logJob = undefined">{{ logJob.name }}</el-tag>
				</div>
				<JobLogs :key="service + '-' + (logJob?.id ?? 'all')" :service="service" :job-id="logJob?.id" @reset="logJob = undefined">
					<ServiceSelect />
				</JobLogs>
			</template>
		</div>
		<JobForm v-if="formOpen" :key="`${service}-${editing?.id ?? 'new'}`" :service="service" :job="editing" @close="formOpen = false" @saved="saved" />
	</div>
</template>

<script setup lang="ts">
import { onMounted, ref, watch } from 'vue';
import { createReusableTemplate } from '@vueuse/core';
import { useI18n } from 'vue-i18n';
import { parseTime } from '/@/utils/formatTime';
import { deleteJob, listJobs, listJobServices, operateJob } from '/@/api/daemon/job';
import { useMessage, useMessageBox } from '/@/hooks/message';
import type { Job } from '/@/types/job';
import JobForm from './JobForm.vue';
import JobLogs from './JobLogs.vue';

const [DefineServiceSelect, ServiceSelect] = createReusableTemplate();
const { t } = useI18n();
const services = ref<string[]>();
const service = ref('');
const name = ref('');
const status = ref('');
const current = ref(1);
const size = ref(20);
const total = ref(0);
const rows = ref<Job[]>([]);
const loading = ref(false);
const busy = ref(false);
const error = ref('');
const editing = ref<Job>();
const formOpen = ref(false);
const tab = ref('tasks');
const logJob = ref<Job>();
function openLogs(job: Job) {
	logJob.value = job;
	tab.value = 'logs';
}
function onTabChange(value: string | number) {
	if (value === 'tasks') logJob.value = undefined;
}
let sequence = 0;

watch(service, () => {
	formOpen.value = false;
	logJob.value = undefined;
	rows.value = [];
	search();
});
onMounted(refresh);
async function refresh() {
	try {
		services.value = (await listJobServices()).data;
		if (service.value && !services.value.includes(service.value)) services.value.push(service.value);
		if (!service.value) service.value = services.value[0] ?? '';
		else await load();
	} catch {
		error.value = t('scheduler.unavailable');
	}
}
async function load() {
	if (!service.value) return;
	const requestId = ++sequence;
	loading.value = true;
	error.value = '';
	try {
		const result = await listJobs(service.value, {
			name: name.value,
			enabled: status.value ? status.value === 'enabled' : undefined,
			current: current.value,
			size: size.value,
		});
		if (requestId !== sequence) return;
		rows.value = result.data.records;
		total.value = Number(result.data.total) || 0;
	} catch (failure) {
		if (requestId !== sequence) return;
		rows.value = [];
		total.value = 0;
		error.value = (failure as { msg?: string }).msg || t('scheduler.unavailable');
	} finally {
		if (requestId === sequence) loading.value = false;
	}
}
function search() {
	current.value = 1;
	void load();
}
function reset() {
	name.value = '';
	status.value = '';
	search();
}
function edit(job?: Job) {
	editing.value = job;
	formOpen.value = true;
}
function saved() {
	formOpen.value = false;
	useMessage().success(t('scheduler.saved'));
	void load();
}
async function perform(action: () => Promise<unknown>) {
	if (busy.value) return;
	busy.value = true;
	try {
		await action();
		useMessage().success(t('scheduler.done'));
		await load();
	} catch (failure) {
		useMessage().error((failure as { msg?: string }).msg || t('scheduler.failed'));
	} finally {
		busy.value = false;
	}
}
async function act(job: Job, action: 'enable' | 'pause' | 'run') {
	const target = service.value;
	if (
		!(await useMessageBox()
			.confirm(t(`scheduler.${action}Confirm`, { name: job.name }))
			.then(() => true)
			.catch(() => false))
	)
		return;
	await perform(() => operateJob(target, job.id, action));
}
async function remove(job: Job) {
	const target = service.value;
	if (
		!(await useMessageBox()
			.confirm(t('scheduler.deleteConfirm', { name: job.name }))
			.then(() => true)
			.catch(() => false))
	)
		return;
	await perform(() => deleteJob(target, job.id));
}
</script>

<style scoped>
.job-page {
	display: flex;
	flex-direction: column;
	gap: 16px;
	overflow: auto;
}
.job-header {
	display: flex;
	align-items: center;
	justify-content: space-between;
	flex-wrap: wrap;
	gap: 8px;
}
.job-header :deep(.el-tabs__header) {
	margin: 0;
}
.job-actions {
	display: flex;
	flex-wrap: wrap;
	gap: 8px;
}
.job-actions :deep(.el-button + .el-button) {
	margin-left: 0;
}
.status-select {
	width: 150px;
}
</style>
