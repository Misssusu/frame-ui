<template>
	<el-dialog :title="dialogTitle" v-model="dialogVisible" :width="650" :close-on-click-modal="false" draggable>
		<el-form :ref="(ref: any) => formRef = ref" :model="formData" :rules="formRules" label-width="90px" label-position="top" v-loading="loading">
			<el-form-item :label="$t('aiFlowMessages.workflowName')" prop="name">
				<el-input v-model="formData.name" :placeholder="$t('aiFlowMessages.enterTheWorkflowName')"></el-input>
			</el-form-item>
			<el-form-item :label="$t('aiFlowMessages.workflowDescription')" prop="description">
				<el-input
					v-model="formData.description"
					type="textarea"
					:placeholder="$t('aiFlowMessages.describeTheWorkflowPurposeForExampleAnAssistantThatAnswersQuestionsAboutAProduct')"
				></el-input>
			</el-form-item>
			<el-form-item v-if="dialogType === 'add'" :label="$t('aiFlowMessages.workflowTemplate')">
				<el-radio-group v-model="templateKey" class="flex w-full gap-3 !items-stretch">
					<el-radio v-for="item in templateOptions" :key="item.value" :value="item.value" size="large" border class="!h-auto flex-1 m-0">
						<div class="py-2">
							<div class="leading-6 text-gray-500 text-md">{{ $t(item.label) }}</div>
							<div class="text-sm leading-5 text-gray-400 whitespace-normal">{{ $t(item.description) }}</div>
						</div>
					</el-radio>
				</el-radio-group>
			</el-form-item>
			<el-divider content-position="left"> {{ $t('aiFlowMessages.accessControl') }} </el-divider>
			<el-row :gutter="20">
				<el-col :span="12">
					<el-form-item prop="visibleUsers">
						<template #label>
							{{ $t('aiFlowMessages.visibleTo') }}
							<tip :content="$t('aiFlowMessages.selectUsersWhoCanAccessThisWorkflowIfYouSelectNoUsersAllUsersCanAccessIt')" />
						</template>
						<OrgSelector v-model="visibleUsersModel" :type="'user'" :multiple="true" :selectSelf="true" />
					</el-form-item>
				</el-col>
				<el-col :span="12">
					<el-form-item :label="$t('aiFlowMessages.accessPassword')" prop="publicPassword">
						<el-input v-model="formData.publicPassword" :placeholder="$t('aiFlowMessages.enterThePassword')" show-password></el-input>
					</el-form-item>
				</el-col>
			</el-row>
		</el-form>
		<template #footer>
			<span class="dialog-footer">
				<el-button @click="dialogVisible = false"> {{ $t('aiFlowMessages.cancel') }} </el-button>
				<el-button type="primary" @click="submitHandle" :disabled="loading">
					<template v-if="dialogType === 'copy'"> {{ $t('aiFlowMessages.copy') }} </template>
					<template v-else> {{ $t('aiFlowMessages.confirm') }} </template>
				</el-button>
			</span>
		</template>
	</el-dialog>
</template>
<script setup lang="ts">
import { i18n } from '/@/i18n';
import { IOrchestrationItem, EOrchestrationType, addObj, getObj, putObj, copyFlow } from '/@/api/knowledge/aiFlow';
import { useMessage, useMessageBox } from '/@/hooks/message';
import { FormRules } from 'element-plus';
import { rule } from '/@/utils/validate';
import OrgSelector from '/@/components/OrgSelector/index.vue';
import { useUserInfo } from '/@/stores/userInfo';
import { cloneFnJSON } from '@vueuse/core';
import { buildTextQaTemplate, fetchDefaultChatModel } from './utils/flowTemplates';

type IItem = IOrchestrationItem & { originId?: string } /* 用于复制时，存储原始id */;
interface State {
	dialogVisible: boolean;
	loading: boolean;
	dialogType: 'add' | 'edit' | 'copy';
	formData: IItem;
	formRules: FormRules<IOrchestrationItem>;
	formRef: any;
}

const getDefaultFormData = (obj?: Partial<IItem>): IItem => {
	return {
		id: undefined,
		name: '',
		description: '',
		type: EOrchestrationType.WORK_FLOW,
		publicPassword: '',
		visibleUsers: [],
		...obj,
	};
};

const emit = defineEmits(['refresh']);
const userInfoStore = useUserInfo();
const router = useRouter();

type TemplateKey = 'blank' | 'textQa';
const templateKey = ref<TemplateKey>('blank');
const templateOptions = [
	{ value: 'blank', label: 'aiFlowMessages.blankTemplate', description: 'aiFlowMessages.blankTemplateDescription' },
	{ value: 'textQa', label: 'aiFlowMessages.textQaTemplate', description: 'aiFlowMessages.textQaTemplateDescription' },
];

/** 模板通过新增接口的 dsl 字段一次写入；空白流程不传 dsl，由画布生成默认开始节点。 */
async function buildTemplateDsl(): Promise<string | undefined> {
	if (templateKey.value !== 'textQa') return undefined;
	const model = await fetchDefaultChatModel();
	return JSON.stringify({ ...buildTextQaTemplate(model), env: [], greeting: '', questions: [] });
}

const state = reactive<State>({
	dialogVisible: false,
	loading: false,
	formData: getDefaultFormData(),
	dialogType: 'add',
	formRules: {
		name: [
			{
				required: true,
				get message() {
					return i18n.global.t('aiFlowMessages.enterTheWorkflowName');
				},
				trigger: 'blur',
			},
			{ validator: rule.overLength, trigger: 'blur' },
		],
		description: [{ validator: rule.overLength, trigger: 'blur' }],
	},
	formRef: undefined,
});

const { dialogVisible, loading, formData, formRules, formRef, dialogType } = toRefs(state);

const dialogTitle = computed(() => {
	switch (state.dialogType) {
		case 'copy':
			return i18n.global.t('aiFlowMessages.copy');
		case 'edit':
			return i18n.global.t('aiFlowMessages.edit');
		default:
			return i18n.global.t('aiFlowMessages.addMessage');
	}
});

const getCurrentVisibleUser = () => {
	const currentUser = userInfoStore.userInfos?.user;
	const currentUserId = currentUser?.userId;
	if (currentUserId === undefined || currentUserId === null || currentUserId === '') {
		return undefined;
	}

	return {
		id: currentUserId,
		name: currentUser.username,
		avatar: currentUser.avatar,
		type: 'user',
	};
};

const normalizeVisibleUsers = (value?: Array<any>) => {
	const visibleUsers = Array.isArray(value) ? value : [];
	if (visibleUsers.length === 0) {
		return [];
	}

	const currentUser = getCurrentVisibleUser();
	if (!currentUser) {
		return visibleUsers;
	}

	const hasCurrentUser = visibleUsers.some((item) => String(item?.id) === String(currentUser.id));
	return hasCurrentUser ? visibleUsers : [...visibleUsers, currentUser];
};

const visibleUsersModel = computed({
	get: () => state.formData.visibleUsers || [],
	set: (value: Array<any>) => {
		state.formData.visibleUsers = normalizeVisibleUsers(value);
	},
});

/**
 * @description  : 初始化表单
 * @param         {any} id
 * @return        {any}
 */
async function init(id?: string) {
	state.loading = true;
	state.formData = getDefaultFormData({ id });
	templateKey.value = 'blank';
	state.formRef.resetFields();
	try {
		if (state.dialogType !== 'add' && id) {
			const res = await getObj(id);
			if (state.dialogType === 'copy') {
				state.formData = getDefaultFormData({
					name: res.data?.name,
					description: res.data?.description,
					originId: id,
				});
			} else {
				state.formData = getDefaultFormData(res.data);
			}
		}
	} catch (e: any) {
		useMessage().error(e.message || i18n.global.t('aiFlowMessages.aSystemErrorOccurredContactTheAdministrator'));
	}
	state.loading = false;
}

/**
 * @description  : 提交表单
 * @return        {any}
 */
async function submitHandle() {
	const valid = await state.formRef.validate().catch(() => false);
	if (!valid) return false;
	state.loading = true;
	if (state.dialogType !== 'copy') {
		state.formData.visibleUsers = normalizeVisibleUsers(state.formData.visibleUsers);
	}
	const form = cloneFnJSON(state.formData);
	try {
		if (state.dialogType === 'edit' && form.publicPassword?.includes('**')) {
			form.publicPassword = undefined;
		}
		let createdId: string | undefined;
		if (state.dialogType === 'add') {
			const dsl = await buildTemplateDsl();
			const res = await addObj(dsl ? { ...form, dsl } : form);
			createdId = res?.data ? String(res.data) : undefined;
		} else if (state.dialogType === 'copy') {
			await copyFlow(form.originId as string);
		} else {
			await putObj(form);
		}
		useMessage().success(dialogTitle.value + i18n.global.t('aiFlowMessages.success'));
		state.dialogVisible = false;
		emit('refresh');
		// 新建后直接进入画布
		if (createdId) router.push(`/aiFlow/process/${createdId}`);
	} catch (e: any) {
		useMessage().error(e.message || i18n.global.t('aiFlowMessages.aSystemErrorOccurredContactTheAdministrator'));
	}
	state.loading = false;
}

defineExpose({
	/**
	 * @description  : 打开 dialog 窗口，并初始化窗口
	 * @param         {string} id
	 * @param         {'add' | 'edit' | 'copy'} type  默认 add
	 * @return        {any}
	 */
	openDialog: async (id?: string, type: 'add' | 'edit' | 'copy' = 'add') => {
		if (!['add', 'edit', 'copy'].includes(type)) {
			useMessageBox().error(i18n.global.t('aiFlowMessages.invalidTypeParameter'));
			return false;
		}
		dialogVisible.value = true;
		state.dialogType = type;
		await nextTick();
		init(id);
	},
});
</script>
