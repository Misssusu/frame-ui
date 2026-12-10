<template>
	<el-collapse v-model="activeCollapse" class="confirm-card">
		<el-collapse-item name="confirmForm">
			<template #title>
				<span class="flex items-center gap-2 font-semibold">
					<el-icon class="confirm-icon" :size="16"><Document /></el-icon>
					{{ $t('aiChatUi.confirmForm') }}
					<el-tag v-if="isSubmitted" size="small" type="success">{{ $t('aiChatUi.submitted') }}</el-tag>
				</span>
			</template>
			<FormCreate v-if="rule.length" v-model="formData" v-model:api="fApi" :rule="rule" :option="options" />
			<p v-else class="text-sm text-[var(--el-text-color-secondary)]" role="status">{{ $t(loadingKey) }}</p>
		</el-collapse-item>
	</el-collapse>
</template>

<script lang="ts" setup>
import { computed, ref, shallowRef, watch } from 'vue';
import { Document } from '@element-plus/icons-vue';
import FcDesigner from '@form-create/designer';
import type { Api, Rule } from '@form-create/element-ui';
import { i18n } from '/@/i18n';
import { useMessage } from '/@/hooks/message';
import { submitAiFunc } from '/@/api/knowledge/aiGen';
import type { ChatMessage } from '/@/types/knowledge/chat';
import { Local } from '/@/utils/storage';

const props = defineProps<{ message: ChatMessage }>();
const emit = defineEmits<{ confirm: [result: { message: string; path?: string }] }>();

const FormCreate = FcDesigner.formCreate.$form();
const message = useMessage();
const fApi = shallowRef<Api>();
const formData = ref<Record<string, unknown>>({});
const rule = ref<Rule[]>([]);
const confirmLoading = ref(false);
const loadingKey = ref('aiChatUi.loadingForm');
const activeCollapse = ref<string[]>(['confirmForm']);
const isSubmitted = ref(false);
let rejectedField: { field: string; value: unknown; message: string } | undefined;

// 用户创建接口只返回本地化文案。仅将已知的字段错误交给表单项处理。
function userErrorField(text: string, values: Record<string, unknown>) {
	if (
		text === `${values.phone} 手机号已存在` ||
		text === `Phone number ${values.phone} already exists` ||
		text === '创建失败，用户手机号格式不正确'
	) {
		return 'phone';
	}
	if (
		text === `${values.username} 用户名已存在` ||
		text === `Username ${values.username} already exists` ||
		text === '创建失败，用户名格式为小写英文'
	) {
		return 'username';
	}
	if (text === '创建失败，用户密码格式不正确') return 'password';
}

function addServerValidation(rules: Rule[]) {
	for (const item of rules) {
		if (Array.isArray(item.children)) addServerValidation(item.children.filter((child): child is Rule => typeof child === 'object'));
		const field = item.field;
		if (!field) continue;
		item.validate = [
			...(item.validate || []),
			{
				asyncValidator: async (_rule: unknown, value: unknown) => {
					if (rejectedField?.field !== field) return;
					if (rejectedField.value === value) throw new Error(rejectedField.message);
					rejectedField = undefined;
				},
			},
		];
	}
}

async function submit(values: Record<string, unknown>, api: Api) {
	if (confirmLoading.value || isSubmitted.value) return;
	if (!props.message.functionName) {
		message.error(i18n.global.t('aiChatUi.cannotSubmitTheFormTryAgain'));
		return;
	}
	confirmLoading.value = true;
	try {
		const { data } = await submitAiFunc({ ...values, funcName: props.message.functionName });
		isSubmitted.value = true;
		activeCollapse.value = [];
		Local.set('isSubmitted' + props.message.messageKey, true);
		emit('confirm', data);
		message.success(i18n.global.t('aiChatUi.formSubmitted'));
	} catch (error) {
		const response = error as { data?: { message?: string }; msg?: string };
		const text = response?.data?.message || response?.msg || i18n.global.t('aiChatUi.cannotSubmitTheFormTryAgain');
		const field = props.message.functionName === 'SysUserFunctionCalling' && userErrorField(text, values);
		if (field && api.getRule(field)) {
			rejectedField = { field, value: values[field], message: text };
			// validateField 会在输入框下显示错误，同时返回 rejected Promise。
			await api.validateField(field).catch(() => {});
		} else {
			message.error(text);
		}
	} finally {
		confirmLoading.value = false;
	}
}

const options = computed(() => ({
	form: { labelPosition: 'top', disabled: isSubmitted.value || confirmLoading.value },
	onSubmit: submit,
	submitBtn: {
		loading: confirmLoading.value,
		innerText: i18n.global.t('aiChatUi.confirmSubmission'),
		show: !isSubmitted.value,
	},
}));

watch(
	[() => props.message.messageKey, () => props.message.confirmForm, () => props.message.functionName],
	() => {
		formData.value = {};
		rejectedField = undefined;
		isSubmitted.value = !!Local.get('isSubmitted' + props.message.messageKey);
		activeCollapse.value = isSubmitted.value ? [] : ['confirmForm'];
		try {
			const parsed = props.message.confirmForm ? (FcDesigner.formCreate.parseJson(props.message.confirmForm) as Rule[]) : [];
			if (props.message.functionName === 'SysUserFunctionCalling') addServerValidation(parsed);
			rule.value = parsed;
			loadingKey.value = 'aiChatUi.noFormData';
		} catch {
			rule.value = [];
			loadingKey.value = 'aiChatUi.cannotLoadForm';
			message.error(i18n.global.t('aiChatUi.invalidFormDataFormat'));
		}
	},
	{ immediate: true }
);

defineExpose({
	getFormData: () => formData.value,
	validate: () => fApi.value?.validate(),
	submit: () => fApi.value?.submit(),
	setRule: (newRule: Rule[]) => {
		rule.value = newRule;
	},
	resetFields: () => {
		rejectedField = undefined;
		fApi.value?.resetFields();
	},
});
</script>

<style scoped>
.confirm-card {
	container-type: inline-size;
	width: 100%;
	max-width: 44rem;
	box-sizing: border-box;
	overflow: hidden;
	border: 1px solid var(--el-border-color-light);
	border-radius: 12px;
	background: var(--el-bg-color);
}

.confirm-card :deep(.el-collapse-item__header) {
	padding: 0 16px;
	background: var(--el-fill-color-lighter);
}

.confirm-icon {
	color: var(--el-color-primary);
}

.confirm-card :deep(.el-collapse-item__wrap) {
	border-bottom: 0;
}

.confirm-card :deep(.el-collapse-item__content) {
	padding: 16px;
}

.confirm-card :deep(.fc-form-row > .el-col > .el-row) {
	width: auto;
	margin-inline: -8px;
}

.confirm-card :deep(.fc-form-row > .el-col > .el-row > .el-col) {
	padding-inline: 8px;
}

.confirm-card :deep(.fc-form-footer .el-form-item) {
	margin-bottom: 0;
}

.confirm-card :deep(.fc-form-footer .el-form-item__content) {
	justify-content: flex-end;
}

@container (max-width: 480px) {
	.confirm-card :deep(.fc-form-row > .el-col > .el-row > .el-col-12) {
		flex-basis: 100%;
		max-width: 100%;
	}
}
</style>
