<template>
	<el-drawer v-model="visible" :title="drawerTitle" size="60%" :close-on-click-modal="true" destroy-on-close>
		<div class="grid h-full gap-6 lg:grid-cols-[minmax(280px,360px)_minmax(0,1fr)] grid-cols-1">
			<section
				class="flex flex-col min-h-0 p-6 overflow-y-auto bg-white border border-gray-100 shadow-sm dark:bg-gray-800 rounded-xl dark:border-gray-700"
			>
				<div class="flex items-baseline gap-3 pb-4 mb-5 border-b border-gray-100 dark:border-gray-700">
					<h3 class="m-0 text-lg font-semibold text-gray-900 dark:text-gray-100 whitespace-nowrap">{{ t('aiSkillsUi.basicInformation') }}</h3>
					<p class="m-0 text-sm leading-relaxed text-gray-500 dark:text-gray-400">{{ t('aiSkillsUi.maintainTheBasicSkillConfiguration') }}</p>
				</div>

				<el-form ref="formRef" :model="form" :rules="rules" label-position="top">
					<el-form-item :label="t('aiSkillsUi.skillName')" prop="name">
						<el-input v-model="form.name" :placeholder="t('aiSkillsUi.forExampleHumanizerZh')" :disabled="!!form.skillId" />
					</el-form-item>

					<el-form-item :label="t('aiSkillsUi.version')" prop="version">
						<el-input v-model="form.version" :placeholder="t('aiSkillsUi.forExample100')" />
					</el-form-item>

					<el-form-item :label="t('aiSkillsUi.description')" prop="description">
						<el-input v-model="form.description" type="textarea" :rows="12" :placeholder="t('aiSkillsUi.enterASkillDescription')" />
					</el-form-item>

					<el-form-item :label="t('aiSkillsUi.enabled')" prop="skillEnabled">
						<el-radio-group v-model="form.skillEnabled">
							<el-radio :value="item.value" v-for="(item, index) in yes_no_type" :key="index">
								{{ item.label }}
							</el-radio>
						</el-radio-group>
					</el-form-item>

					<el-form-item label="Shell Mode" prop="shellModel">
						<el-switch v-model="form.shellModel" active-value="1" inactive-value="0" />
						<span class="ml-2 text-sm text-gray-500 dark:text-gray-400">{{ t('aiSkillsUi.enablingUsesShellskillsExecutionMode') }}</span>
					</el-form-item>
				</el-form>
			</section>

			<section
				class="flex flex-col min-w-0 min-h-0 p-6 overflow-hidden bg-white border border-gray-100 shadow-sm dark:bg-gray-800 rounded-xl dark:border-gray-700"
			>
				<div class="flex items-baseline gap-3 pb-4 mb-5 border-b border-gray-100 dark:border-gray-700">
					<h3 class="m-0 text-lg font-semibold text-gray-900 dark:text-gray-100 whitespace-nowrap">{{ t('aiSkillsUi.skillContent') }}</h3>
					<p class="m-0 text-sm leading-relaxed text-gray-500 dark:text-gray-400">
						{{ t('aiSkillsUi.enterTheSkillContentSavingSubmitsTheContentUnchanged') }}
					</p>
				</div>

				<el-input
					v-model="form.skillContent"
					type="textarea"
					resize="none"
					:placeholder="t('aiSkillsUi.enterTheSkillContent')"
					class="flex-1 font-mono text-sm skill-content-textarea"
				/>
			</section>
		</div>

		<template #footer>
			<div>
				<risk-alert v-if="riskInfo" class="mb-3 text-left" :reason="riskInfo.reason" :matched-segments="riskInfo.matchedSegments" />
				<div class="flex justify-end gap-3">
					<el-button @click="visible = false">{{ t('aiSkillsUi.cancel') }}</el-button>
					<el-button type="primary" :loading="loading" @click="handleSubmit">{{ t('aiSkillsUi.save') }}</el-button>
				</div>
			</div>
		</template>
	</el-drawer>
</template>

<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { addObj, getObj, putObj, validateName } from '/@/api/knowledge/aiSkills';
import { useDict } from '/@/hooks/dict';
import { useMessage } from '/@/hooks/message';
import { rule } from '/@/utils/validate';
import RiskAlert from './riskAlert.vue';

interface SkillFormState {
	skillId: number | null;
	name: string;
	displayName: string;
	description: string;
	version: string;
	model: string;
	allowedTools: string;
	agentType: string;
	contextType: string;
	argumentHint: string;
	userInvocable: string;
	disableModelInvocation: string;
	skillEnabled: string;
	skillContent: string;
	skillScope: string;
	shellModel: string;
}

const emit = defineEmits(['refresh']);
const { yes_no_type } = useDict('yes_no_type');

const visible = ref(false);
const loading = ref(false);
const formRef = ref();
const originalName = ref('');
/** 风控拦截详情，非空时在抽屉 footer 上方内联展示 */
const riskInfo = ref<{ reason: string; matchedSegments: string[] } | null>(null);

const form = reactive<SkillFormState>({
	skillId: null,
	name: '',
	displayName: '',
	description: '',
	version: '1.0.0',
	model: '',
	allowedTools: '',
	agentType: '',
	contextType: '',
	argumentHint: '',
	userInvocable: '1',
	disableModelInvocation: '0',
	skillEnabled: '1',
	skillContent: '',
	skillScope: 'project',
	shellModel: '0',
});

const rules = {
	name: [
		{
			required: true,
			get message() {
				return t('aiSkillsUi.enterASkillName');
			},
			trigger: 'blur',
		},
		{ validator: rule.overLength, trigger: 'blur' },
		{ validator: rule.validatorLowerHyphen, trigger: 'blur' },
		{
			trigger: 'blur',
			validator: (rule: any, value: string, callback: (error?: Error) => void) =>
				validateName(rule, value?.trim(), callback, !!form.skillId, originalName.value),
		},
	],
	version: [
		{
			required: true,
			get message() {
				return t('aiSkillsUi.enterAVersion');
			},
			trigger: 'blur',
		},
		{
			trigger: 'blur',
			validator: (_rule: any, value: string, callback: (error?: Error) => void) => {
				const version = value?.trim();
				const versionPattern = /^[0-9]+(\.[0-9]+)*$/;
				if (!version) {
					callback();
					return;
				}
				if (!versionPattern.test(version)) {
					callback(new Error(t('aiSkillsUi.useNumbersSeparatedByDotsForTheVersionFor')));
					return;
				}
				callback();
			},
		},
	],
	description: [
		{
			required: true,
			get message() {
				return t('aiSkillsUi.enterADescription');
			},
			trigger: 'blur',
		},
	],
	skillEnabled: [
		{
			required: true,
			get message() {
				return t('aiSkillsUi.selectEnabledStatus');
			},
			trigger: 'change',
		},
	],
};

const drawerTitle = computed(() => (form.skillId ? t('aiSkillsUi.editSkill') : t('aiSkillsUi.addSkill')));

const resetForm = () => {
	form.skillId = null;
	form.name = '';
	form.displayName = '';
	form.description = '';
	form.version = '1.0.0';
	form.model = '';
	form.allowedTools = '';
	form.agentType = '';
	form.contextType = '';
	form.argumentHint = '';
	form.userInvocable = '1';
	form.disableModelInvocation = '0';
	form.skillEnabled = '1';
	form.skillContent = '';
	form.skillScope = 'project';
	form.shellModel = '0';
	originalName.value = '';
	riskInfo.value = null;
};

const buildPayload = () => {
	return {
		...form,
		displayName: form.name.trim(),
		version: form.version.trim(),
		allowedTools: '',
		argumentHint: '',
		userInvocable: '1',
		disableModelInvocation: '0',
		skillScope: 'project',
	};
};

const openDialog = async (skillId?: number) => {
	resetForm();
	visible.value = true;

	if (!skillId) {
		return;
	}

	try {
		const { data } = await getObj(String(skillId));
		Object.assign(form, data);
		form.name = data?.name || '';
		originalName.value = form.name;
		form.description = data?.description || '';
		form.allowedTools = '';
		form.argumentHint = '';
	} catch (err: any) {
		useMessage().error(err.msg || t('aiSkillsUi.failedToLoadData'));
	}
};

const handleSubmit = async () => {
	const valid = await formRef.value?.validate().catch(() => false);
	if (!valid) return;

	if (!form.skillContent.trim()) {
		useMessage().warning(t('aiSkillsUi.enterTheSkillContent'));
		return;
	}

	riskInfo.value = null;
	loading.value = true;
	try {
		const payload = buildPayload();
		if (form.skillId) {
			await putObj(payload);
		} else {
			await addObj(payload);
		}
		useMessage().success(t('aiSkillsUi.savedSuccessfully'));
		visible.value = false;
		emit('refresh');
	} catch (err: any) {
		if (err?.data?.risky === true) {
			riskInfo.value = { reason: err.data.reason, matchedSegments: err.data.matchedSegments || [] };
		} else {
			useMessage().error(err.msg || t('aiSkillsUi.failedToSave'));
		}
	} finally {
		loading.value = false;
	}
};

defineExpose({
	openDialog,
});
</script>

<style scoped>
.skill-content-textarea :deep(.el-textarea__inner) {
	height: 100% !important;
}
</style>
