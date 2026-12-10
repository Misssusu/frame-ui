<script setup lang="ts">
import { i18n } from '/@/i18n';

import { computed, reactive, ref, shallowRef } from 'vue';
import type { FormInstance, FormRules } from 'element-plus';
import type { AiExpert, ExpertSkillOption } from '/@/api/knowledge/aiExpert';
import { saveExpert } from '/@/api/knowledge/aiExpert';
import { useMessage } from '/@/hooks/message';

const props = defineProps<{ experts: AiExpert[]; skills: ExpertSkillOption[] }>();
const emit = defineEmits<{ saved: [] }>();
const visible = shallowRef(false);
const saving = shallowRef(false);
const formRef = ref<FormInstance>();
const defaults = (): AiExpert => ({
	kind: 'agent',
	name: '',
	description: '',
	prompt: '',
	avatar: '',
	enabled: true,
	skillIds: [],
	leadExpertId: '',
	memberIds: [],
});
const form = reactive<AiExpert>(defaults());
const agents = computed(() => props.experts.filter((item) => item.kind === 'agent' && item.expertId));
const members = computed(() => agents.value.filter((item) => item.expertId !== form.leadExpertId));
const rules: FormRules = {
	name: [
		{
			required: true,
			whitespace: true,
			get message() {
				return i18n.global.t('aiExpertUi.enterAName');
			},
			trigger: 'blur',
		},
	],
	description: [
		{
			required: true,
			whitespace: true,
			get message() {
				return i18n.global.t('aiExpertUi.enterAnIntroduction');
			},
			trigger: 'blur',
		},
	],
	prompt: [
		{
			required: true,
			whitespace: true,
			get message() {
				return i18n.global.t('aiExpertUi.enterAPrompt');
			},
			trigger: 'blur',
		},
	],
	leadExpertId: [
		{
			required: true,
			get message() {
				return i18n.global.t('aiExpertUi.selectALeadExpert');
			},
			trigger: 'change',
		},
	],
	memberIds: [
		{
			type: 'array',
			required: true,
			min: 1,
			get message() {
				return i18n.global.t('aiExpertUi.selectAtLeastOneMember');
			},
			trigger: 'change',
		},
	],
};
function open(expert?: AiExpert, kind: AiExpert['kind'] = 'agent') {
	Object.assign(
		form,
		defaults(),
		{ expertId: undefined, kind },
		expert ? { ...expert, skillIds: [...expert.skillIds], memberIds: [...expert.memberIds] } : {}
	);
	visible.value = true;
	formRef.value?.clearValidate();
}
function changeLead() {
	form.memberIds = form.memberIds.filter((id) => id !== form.leadExpertId);
}
async function submit() {
	if (!(await formRef.value?.validate().catch(() => false))) return;
	if (saving.value) return;
	saving.value = true;
	try {
		const result = await saveExpert({
			...form,
			skillIds: form.kind === 'team' ? [] : form.skillIds,
			memberIds: form.kind === 'team' ? form.memberIds : [],
		});
		if (result.data !== true) throw new Error(i18n.global.t('aiExpertUi.cannotSaveRefreshAndTryAgain'));
		useMessage().success(i18n.global.t('aiExpertUi.savedChangesApplyAfterTheNextPigWorkSync'));
		visible.value = false;
		emit('saved');
	} catch (error: unknown) {
		const message =
			error && typeof error === 'object' && 'msg' in error && error.msg
				? String(error.msg)
				: error instanceof Error
				? error.message
				: i18n.global.t('aiExpertUi.cannotSave');
		useMessage().error(message);
	} finally {
		saving.value = false;
	}
}
defineExpose({ open });
</script>

<template>
	<el-dialog
		v-model="visible"
		:title="
			$t(form.expertId ? 'aiExpertUi.editExpertTitle' : 'aiExpertUi.addExpertTitle', {
				kind: form.kind === 'team' ? $t('aiExpertUi.expertTeam') : $t('aiExpertUi.expert'),
			})
		"
		width="720px"
		:close-on-click-modal="false"
		:show-close="!saving"
		:close-on-press-escape="!saving"
	>
		<el-form ref="formRef" :model="form" :rules="rules" label-width="100px" :disabled="saving">
			<el-form-item :label="$t('aiExpertUi.name')" prop="name"><el-input v-model="form.name" maxlength="60" show-word-limit /></el-form-item>
			<el-form-item :label="$t('aiExpertUi.introduction')" prop="description"
				><el-input v-model="form.description" type="textarea" maxlength="600" :rows="2"
			/></el-form-item>
			<el-form-item :label="$t('aiExpertUi.avatar')" prop="avatar">
				<upload-img v-model="form.avatar" :limit="1" :disabled="saving" :drag="false" border-radius="0" />
			</el-form-item>
			<template v-if="form.kind === 'team'">
				<el-form-item :label="$t('aiExpertUi.leadExpert')" prop="leadExpertId">
					<el-select v-model="form.leadExpertId" filterable class="w-full" @change="changeLead">
						<el-option v-for="item in agents" :key="item.expertId" :value="item.expertId!" :label="item.name" :disabled="!item.enabled" />
					</el-select>
				</el-form-item>
				<el-form-item :label="$t('aiExpertUi.members')" prop="memberIds">
					<el-select v-model="form.memberIds" multiple filterable class="w-full">
						<el-option v-for="item in members" :key="item.expertId" :value="item.expertId!" :label="item.name" :disabled="!item.enabled" />
					</el-select>
				</el-form-item>
			</template>
			<el-form-item :label="form.kind === 'team' ? $t('aiExpertUi.collaborationRequirements') : $t('aiExpertUi.prompt')" prop="prompt">
				<el-input
					v-model="form.prompt"
					type="textarea"
					:rows="10"
					maxlength="30000"
					:placeholder="$t('aiExpertUi.defineResponsibilitiesRulesAndDeliveryRequirements')"
				/>
			</el-form-item>
			<el-form-item v-if="form.kind === 'agent'" :label="$t('aiExpertUi.linkedSkill')" prop="skillIds">
				<el-select v-model="form.skillIds" multiple filterable class="w-full">
					<el-option v-for="skill in skills" :key="skill.skillId" :value="String(skill.skillId)" :label="skill.displayName || skill.name" />
				</el-select>
			</el-form-item>
			<el-form-item :label="$t('aiExpertUi.enable')"><el-switch v-model="form.enabled" /></el-form-item>
		</el-form>
		<template #footer
			><el-button :disabled="saving" @click="visible = false">{{ $t('aiExpertUi.cancel') }}</el-button
			><el-button type="primary" :loading="saving" @click="submit">{{ $t('aiExpertUi.save') }}</el-button></template
		>
	</el-dialog>
</template>
