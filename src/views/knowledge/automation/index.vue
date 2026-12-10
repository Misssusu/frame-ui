<template>
	<div class="layout-padding">
		<div class="layout-padding-auto layout-padding-view">
			<el-tabs :model-value="tab" @update:model-value="changeTab">
				<el-tab-pane :label="label('tasks')" name="tasks" />
				<el-tab-pane :label="label('history')" name="history" />
			</el-tabs>
			<el-form v-show="showSearch" inline @submit.prevent="search">
				<el-form-item :label="label('name')">
					<el-input v-model="name" class="w-50" clearable :placeholder="label('name')" />
				</el-form-item>
				<el-form-item v-if="history" :label="label('status')">
					<el-select v-model="status" clearable :placeholder="label('status')" class="w-36">
						<el-option v-for="s in statuses" :key="s" :label="label(s)" :value="s" />
					</el-select>
				</el-form-item>
				<el-form-item>
					<el-button native-type="submit" type="primary" icon="Search">{{ label('search') }}</el-button>
					<el-button icon="Refresh" @click="reset">{{ label('reset') }}</el-button>
				</el-form-item>
			</el-form>
			<div class="mb-2 flex items-center gap-3">
				<el-button v-if="!history && canAdd" icon="Plus" type="primary" @click="openForm()">{{ label('create') }}</el-button>
				<el-tag v-if="history && task" closable @close="reset">{{ task.name }}</el-tag>
				<right-toolbar v-model:showSearch="showSearch" class="ml-auto" @queryTable="load" />
			</div>
			<el-table v-loading="loading" :data="rows" row-key="id" border>
				<el-table-column prop="name" :label="label('name')" min-width="160" show-overflow-tooltip />
				<el-table-column prop="executor" :label="label('executor')" min-width="100" />
				<template v-if="history">
					<el-table-column :label="label('trigger')">
						<template #default="{ row }">{{ label(row.trigger_type) }}</template>
					</el-table-column>
					<el-table-column v-for="field in ['planned', 'started', 'finished']" :key="field" :label="label(field)" min-width="165">
						<template #default="{ row }">{{ date(row[field]) }}</template>
					</el-table-column>
					<el-table-column prop="model" :label="label('model')" show-overflow-tooltip />
				</template>
				<template v-else>
					<el-table-column prop="cron" :label="label('schedule')" min-width="150" show-overflow-tooltip>
						<template #default="{ row }">{{ formatCron(row.cron, locale) }}</template>
					</el-table-column>
					<el-table-column :label="label('next')" min-width="165">
						<template #default="{ row }">{{ date(row.nextExecution) }}</template>
					</el-table-column>
				</template>
				<el-table-column :label="label('status')" min-width="100" align="center">
					<template #default="{ row }">
						<el-tag size="small" :type="history ? historyTag(row.status) : row.enabled ? 'success' : 'info'">
							{{ label(history ? row.status : row.enabled ? 'enabled' : 'paused') }}
						</el-tag>
					</template>
				</el-table-column>
				<el-table-column fixed="right" :label="label('actions')" align="center" :width="history ? 170 : 400">
					<template #default="{ row }">
						<div class="flex items-center justify-center gap-x-2">
							<template v-if="!history">
								<el-button v-if="canEdit" link icon="EditPen" type="primary" @click="openForm(row)">{{ label('edit') }}</el-button>
								<el-button
									v-if="canEdit && (row.enabled || canRun)"
									:disabled="busy"
									link
									:icon="row.enabled ? 'VideoPause' : 'VideoPlay'"
									type="primary"
									@click="toggle(row)"
									>{{ label(row.enabled ? 'pause' : 'enable') }}</el-button
								>
							</template>
							<el-button
								v-if="canRun && history && ['WAITING', 'RUNNING'].includes(row.status)"
								:disabled="busy"
								link
								icon="CircleClose"
								type="danger"
								@click="cancel(row)"
								>{{ label('cancelRun') }}</el-button
							>
							<el-button
								v-if="canRun && (!history || ['SUCCESS', 'FAILED', 'UNKNOWN', 'CANCELLED'].includes(row.status))"
								:disabled="busy"
								link
								:icon="history ? 'RefreshRight' : 'CaretRight'"
								type="primary"
								@click="run(row)"
								>{{ label(history ? 'rerun' : 'run') }}</el-button
							>
							<el-button link :icon="history ? 'View' : 'Clock'" type="primary" @click="inspect(row)">{{
								label(history ? 'view' : 'historyAction')
							}}</el-button>
							<el-button v-if="!history && canDelete" :disabled="busy" link icon="Delete" type="primary" @click="remove(row)">
								{{ label('delete') }}
							</el-button>
						</div>
					</template>
				</el-table-column>
			</el-table>
			<pagination :current="page" :size="20" :total="total" layout="total,prev,pager,next" @current-change="changePage" />
			<el-dialog v-model="editing" :title="label(form.id ? 'edit' : 'create')" width="min(580px,95vw)">
				<el-form label-position="top" @submit.prevent="save(false)">
					<el-form-item :label="label('name')" required>
						<el-input v-model="form.name" maxlength="100" />
					</el-form-item>
					<el-form-item :label="label('prompt')" required>
						<el-mention
							v-model="form.prompt"
							type="textarea"
							:rows="5"
							maxlength="16000"
							prefix="/"
							:options="skills.map((s) => ({ value: s.name }))"
						/>
					</el-form-item>
					<el-form-item :label="label('cron')" required>
						<Crontab v-model="form.cron" placeholder="0 0 9 * * MON-FRI" />
					</el-form-item>
					<el-form-item :label="label('skills')">
						<el-select v-model="form.skillIds" multiple filterable clearable>
							<el-option v-for="s in skills" :key="s.id" :value="s.id" :label="s.name" />
						</el-select>
					</el-form-item>
				</el-form>
				<template #footer>
					<el-button @click="editing = false">{{ label('cancel') }}</el-button>
					<el-button :loading="busy" type="primary" @click="save(false)">{{ label('save') }}</el-button>
					<el-button v-if="!form.id && canRun" :disabled="busy" @click="save(true)">{{ label('saveEnable') }}</el-button>
				</template>
			</el-dialog>
			<el-drawer v-model="showDetail" :title="label('view')">
				<template v-if="detail">
					<h3>{{ label('prompt') }}</h3>
					<p class="whitespace-pre-wrap break-words">{{ detail.prompt }}</p>
					<h3 class="mt-4">{{ label('result') }}</h3>
					<pre class="whitespace-pre-wrap break-words">{{ detail.result || '—' }}</pre>
					<el-button v-for="f in detail.files" :key="f.id" link type="primary" @click="download(detail.id, f)">{{ f.name }}</el-button>
				</template>
			</el-drawer>
		</div>
	</div>
</template>

<script setup lang="ts" name="knowledgeAutomation">
import { computed, onMounted, ref } from 'vue';
import { useI18n } from 'vue-i18n';
import { ElMessage } from 'element-plus';
import { useMessage, useMessageBox } from '/@/hooks/message';
import { auth } from '/@/utils/authFunction';
import { saveAs } from 'file-saver';
import { formatCron } from '/@/components/Crontab/presets.mjs';
import Crontab from '/@/components/Crontab/index.vue';
import {
	getPage,
	getSkills,
	saveTask,
	deleteTask,
	toggleTask,
	getRun,
	triggerRun,
	cancelRun,
	downloadFile,
	type AutomationRow,
	type TaskForm,
	type TaskRow,
	type RunDetail,
} from '/@/api/knowledge/automation';
const { t, locale } = useI18n();
const canAdd = computed(() => auth('knowledge_automation_add'));
const canEdit = computed(() => auth('knowledge_automation_edit'));
const canDelete = computed(() => auth('knowledge_automation_del'));
const canRun = computed(() => auth('knowledge_automation_run'));
const label = (key: string) => (key ? t('automation.' + key) : '—');
const date = (value?: number) => (value ? new Date(Number(value)).toLocaleString() : '—');
const statuses = ['WAITING', 'RUNNING', 'SUCCESS', 'FAILED', 'UNKNOWN', 'CANCELLED'];
const showSearch = ref(true);
function historyTag(status: string) {
	const types = { WAITING: 'warning', RUNNING: 'primary', SUCCESS: 'success', FAILED: 'danger' } as const;
	return types[status as keyof typeof types] ?? 'info';
}
function changePage(value: number) {
	page.value = value;
	return load();
}
const tab = ref('tasks'),
	history = computed(() => tab.value === 'history');
const page = ref(1),
	total = ref(0),
	loading = ref(false),
	busy = ref(false),
	editing = ref(false),
	showDetail = ref(false);
const name = ref(''),
	status = ref(''),
	task = ref<AutomationRow>(),
	detail = ref<RunDetail>(),
	rows = ref<AutomationRow[]>([]);
const blank = (): TaskForm => ({ name: '', prompt: '', cron: '', skillIds: [] });
const form = ref<TaskForm>(blank()),
	skills = ref<{ id: string; name: string }[]>([]);
let version = 0;
function showError(error: unknown) {
	const message = error && typeof error === 'object' && 'msg' in error ? String(error.msg) : error instanceof Error ? error.message : label('failed');
	ElMessage.error(message);
}
async function load() {
	const pending = ++version;
	loading.value = true;
	try {
		const { data } = await getPage(history.value, { name: name.value, status: status.value, taskId: task.value?.id, current: page.value, size: 20 });
		if (pending === version) {
			rows.value = data.records;
			total.value = Number(data.total);
		}
	} catch (error) {
		if (pending === version) showError(error);
	} finally {
		if (pending === version) loading.value = false;
	}
}
function search() {
	page.value = 1;
	return load();
}
function reset() {
	task.value = undefined;
	name.value = '';
	status.value = '';
	return search();
}
function changeTab(value: string | number) {
	rows.value = [];
	tab.value = String(value);
	return reset();
}
async function openForm(row?: TaskRow) {
	try {
		skills.value = (await getSkills()).data;
	} catch (error) {
		showError(error);
		return;
	}
	form.value = row ? { id: row.id, name: row.name, cron: row.cron, prompt: row.prompt, skillIds: [...row.skillIds] } : blank();
	editing.value = true;
}
async function operate(action: () => Promise<void>) {
	if (busy.value) return;
	busy.value = true;
	try {
		await action();
		await load();
	} catch (error) {
		showError(error);
	} finally {
		busy.value = false;
	}
}
async function save(enable: boolean) {
	if (!form.value.name.trim() || !form.value.cron.trim() || !form.value.prompt.trim()) {
		ElMessage.warning(label('required'));
		return;
	}
	await operate(async () => {
		await saveTask(form.value, enable);
		editing.value = false;
	});
}
function toggle(row: TaskRow) {
	return operate(async () => {
		const { data } = await toggleTask(row.id, !row.enabled);
		if (row.enabled) ElMessage.info(label('remaining') + ' ' + data);
	});
}
function run(row: AutomationRow) {
	return operate(async () => {
		await triggerRun(row.id, history.value);
		ElMessage.success(label('queued'));
	});
}
async function remove(row: TaskRow) {
	try {
		await useMessageBox().confirm(t('automation.deleteConfirm', { name: row.name }));
	} catch {
		return;
	}
	await operate(async () => {
		await deleteTask(row.id);
		useMessage().success(label('deleted'));
		if (!history.value && page.value > 1 && rows.value.length === 1 && rows.value[0].id === row.id) page.value--;
	});
}
async function cancel(row: AutomationRow) {
	try {
		await useMessageBox().confirm(label('cancelConfirm'));
	} catch {
		return;
	}
	await operate(async () => {
		await cancelRun(row.id);
		useMessage().success(label('cancelled'));
	});
}
async function inspect(row: AutomationRow) {
	if (history.value) {
		try {
			detail.value = (await getRun(row.id)).data;
		} catch (error) {
			showError(error);
			return;
		}
		showDetail.value = true;
		return;
	}
	rows.value = [];
	tab.value = 'history';
	task.value = row;
	name.value = '';
	status.value = '';
	await search();
}
async function download(id: string, file: { id: string; name: string }) {
	try {
		saveAs(await downloadFile(id, file.id), file.name);
	} catch (error) {
		showError(error);
	}
}
onMounted(load);
</script>
