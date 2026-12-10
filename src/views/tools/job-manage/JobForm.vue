<template>
	<el-dialog
		:model-value="true"
		:title="t(job ? 'scheduler.edit' : 'scheduler.add')"
		width="640px"
		:close-on-click-modal="false"
		:before-close="close"
	>
		<el-alert v-if="error" :title="error" type="error" :closable="false" class="mb15" />
		<el-form ref="formRef" :model="form" :rules="rules" label-width="110px" :disabled="busy">
			<el-form-item :label="t('scheduler.service')"
				><span>{{ service }}</span></el-form-item
			>
			<el-form-item :label="t('scheduler.name')" prop="name"><el-input v-model="form.name" maxlength="100" /></el-form-item>
			<el-form-item :label="t('scheduler.handler')" prop="handler">
				<el-select v-model="form.handler" filterable :placeholder="t('scheduler.searchHandler')" :loading="loading" class="w-full">
					<el-option v-for="handler in handlers" :key="handler.name" :value="handler.name" :label="`${handler.description} (${handler.name})`" />
				</el-select>
			</el-form-item>
			<el-form-item :label="t('scheduler.cron')" prop="cron"><Crontab v-model="form.cron" maxlength="100" placeholder="0 0 2 * * *" /></el-form-item>
			<el-form-item :label="t('scheduler.parameters')" prop="parameters"
				><el-input v-model="form.parameters" type="textarea" :rows="4" maxlength="10000" show-word-limit
			/></el-form-item>
		</el-form>
		<template #footer>
			<el-button :disabled="busy" @click="close">{{ t('scheduler.cancel') }}</el-button>
			<el-button type="primary" :loading="busy" :disabled="loading || handlerError" @click="save">{{ t('scheduler.save') }}</el-button>
		</template>
	</el-dialog>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { useI18n } from 'vue-i18n';
import type { FormInstance, FormRules } from 'element-plus';
import Crontab from '/@/components/Crontab/index.vue';
import { listJobHandlers, saveJob } from '/@/api/daemon/job';
import type { Job, JobHandler, JobRequest } from '/@/types/job';

const props = defineProps<{ service: string; job?: Job }>();
const emit = defineEmits<{ close: []; saved: [] }>();
const { t } = useI18n();
const formRef = ref<FormInstance>();
const form = reactive<Omit<JobRequest, 'zone'>>({
	name: props.job?.name ?? '',
	handler: props.job?.handler ?? '',
	parameters: props.job?.parameters ?? '',
	cron: props.job?.cron ?? '0 0 2 * * *',
});
const handlers = ref<JobHandler[]>([]);
const busy = ref(false);
const loading = ref(true);
const error = ref('');
const handlerError = ref(false);
const rules: FormRules = Object.fromEntries(
	(['name', 'handler', 'cron', 'parameters'] as const).map((field) => {
		const max = field === 'parameters' ? 10000 : 100;
		return [
			field,
			[
				...(field === 'parameters' ? [] : [{ required: true, whitespace: true, message: t('scheduler.required'), trigger: 'blur' }]),
				{
					type: 'number',
					// 与 React 和后端 @Size 一致，按 UTF-16 长度检查，包括组件回填的值。
					transform: (value: string) => value?.length ?? 0,
					max,
					message: t('scheduler.maxLength', { label: t(`scheduler.${field}`), max }),
					trigger: 'blur',
				},
			],
		];
	})
);

onMounted(async () => {
	try {
		handlers.value = (await listJobHandlers(props.service)).data;
	} catch {
		handlerError.value = true;
		error.value = t('scheduler.unavailable');
	} finally {
		loading.value = false;
	}
});
function close() {
	if (!busy.value) emit('close');
}
async function save() {
	if (busy.value || !(await formRef.value?.validate().catch(() => false))) return;
	busy.value = true;
	error.value = '';
	try {
		await saveJob(props.service, { ...form, zone: props.job?.zone ?? 'Asia/Shanghai' }, props.job?.id);
		emit('saved');
	} catch (failure) {
		error.value = (failure as { msg?: string }).msg || t('scheduler.failed');
	} finally {
		busy.value = false;
	}
}
</script>
