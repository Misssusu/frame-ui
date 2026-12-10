<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, useTemplateRef, watch } from 'vue';
import type { FormInstance, FormItemRule, FormRules } from 'element-plus';
import { Avatar, InfoFilled } from '@element-plus/icons-vue';
import { useRoute } from 'vue-router';
import SelectShow from '/@/components/OrgSelector/index.vue';
import { queryGroupList } from '/@/api/flow/group';
import type { GroupVO } from '/@/api/flow/group/types';
import { validateFlowId } from '/@/api/flow/flow';
import { BpmModelFormTypeOptions } from '../form/const/constants';
import { useFlowStore } from '../workflow/stores/flow';

interface ValidationError {
	message?: string;
}

type ValidationFields = Record<string, ValidationError[]>;

const props = defineProps<{
	groupId?: string;
}>();

const route = useRoute();
const flowStore = useFlowStore();
const ruleForm = useTemplateRef<FormInstance>('ruleForm');
const groupList = ref<GroupVO[]>([]);
const expandedSections = ref(['advanced']);

const form = computed(() => flowStore.step1);
const formTypeDescription = computed(
	() => BpmModelFormTypeOptions.find((option) => option.value === flowStore.step2.formType)?.description ?? ''
);

const isEditMode = computed(() => Boolean((route.params.flowId || route.query.flowId) && route.query.cp !== '1'));

const validateFlowIdAsync = async (_rule: FormItemRule, value: string): Promise<void> => {
	if (isEditMode.value || !value || !/^[a-zA-Z][a-zA-Z0-9]*$/.test(value)) {
		return;
	}

	const { data } = await validateFlowId(value);
	if (data !== true && data?.exists !== true) {
		throw new Error('流程ID不存在');
	}
};

const rules = reactive<FormRules>({
	name: [
		{ required: true, message: '请填写名称', trigger: 'blur' },
		{ min: 2, max: 10, message: '2-10个字符', trigger: 'blur' },
	],
	flowId: [
		{ required: false, trigger: 'blur' },
		{
			pattern: /^[a-zA-Z][a-zA-Z0-9]*$/,
			message: '流程ID只能包含英文字母和数字，且必须以字母开头',
			trigger: 'blur',
		},
		{ min: 1, max: 50, message: '1-50个字符', trigger: 'blur' },
		{ validator: validateFlowIdAsync, trigger: 'blur' },
	],
	remark: [
		{ required: false, message: '请填写描述', trigger: 'blur' },
		{ min: 2, max: 20, message: '2-20个字符', trigger: 'blur' },
	],
	groupId: [{ required: true, message: '请选择分组', trigger: 'change' }],
	logo: [{ required: true, message: '请上传图标', trigger: 'change' }],
	adminList: [{ required: true, message: '请选择管理员', trigger: 'change' }],
});

const validate = (): Promise<void> => {
	return new Promise((resolve, reject) => {
		if (!ruleForm.value) {
			reject(['基础信息表单尚未初始化']);
			return;
		}

		void ruleForm.value.validate((valid, fields) => {
			if (valid) {
				resolve();
				return;
			}

			const validationFields = fields as ValidationFields | undefined;
			if (validationFields?.flowId?.length) {
				if (!expandedSections.value.includes('advanced')) {
					expandedSections.value = [...expandedSections.value, 'advanced'];
				}
				void nextTick(() => ruleForm.value?.scrollToField('flowId'));
			}

			const messages = Object.values(validationFields ?? {}).flatMap((errors) => {
				const message = errors[0]?.message;
				return message ? [message] : [];
			});
			reject(messages);
		});
	});
};

defineExpose({ validate });

onMounted(async () => {
	const { data } = await queryGroupList();
	groupList.value = data.map((item) => ({ ...item, id: item.id === undefined ? undefined : String(item.id) }));
	const defaultGroupId = groupList.value[0]?.id;
	// 仅新建流程默认选中首个分组；导入草稿的分组为空串，需用户手动选择。
	if (form.value.groupId === undefined && typeof defaultGroupId === 'string') {
		form.value.groupId = defaultGroupId;
	}
});

watch(
	() => props.groupId,
	(value) => {
		if (value !== undefined) {
			form.value.groupId = value;
		}
	}
);
</script>

<template>
	<section class="flow-info-page" aria-label="流程基础信息">
		<el-card class="flow-info-card" shadow="never">
			<el-form ref="ruleForm" class="flow-info-form" :model="form" :rules="rules" label-position="top" status-icon scroll-to-error @submit.prevent>
				<el-row :gutter="32">
					<el-col :xs="24" :md="8" :lg="7">
						<el-form-item :label="$t('flow.logo')" prop="logo" class="logo-form-item">
							<div class="logo-control">
								<upload-img v-model:imageUrl="form.logo" class="logo-uploader" height="160px" width="160px" border-radius="10px">
									<template #empty>
										<div class="logo-placeholder">
											<el-icon><Avatar /></el-icon>
											<span>{{ $t('flow.logo') }}</span>
										</div>
									</template>
								</upload-img>
								<p class="field-help">支持 JPG、PNG 格式，建议 1:1，大小不超过 5MB</p>
							</div>
						</el-form-item>
					</el-col>

					<el-col :xs="24" :md="16" :lg="17">
						<el-row :gutter="20">
							<el-col :xs="24" :sm="12">
								<el-form-item :label="$t('flow.name')" prop="name">
									<el-input v-model="form.name" maxlength="10" show-word-limit placeholder="请输入流程名称" />
								</el-form-item>
							</el-col>
							<el-col :xs="24" :sm="12">
								<el-form-item :label="$t('flow.group')" prop="groupId">
									<el-select v-model="form.groupId" class="field-control" :placeholder="$t('flow.groupTips')">
										<el-option v-for="item in groupList" :key="item.id" :label="item.groupName" :value="item.id" />
									</el-select>
								</el-form-item>
							</el-col>
						</el-row>

						<el-form-item :label="$t('flow.remark')" prop="remark">
							<el-input
								v-model="form.remark"
								type="textarea"
								:rows="3"
								maxlength="20"
								show-word-limit
								resize="none"
								placeholder="请简要说明流程的适用场景"
							/>
						</el-form-item>

						<el-form-item prop="adminList" class="admin-form-item">
							<template #label>
								<span>{{ $t('flow.admin') }}</span>
								<el-tooltip content="管理员可维护并发布该流程" placement="top">
									<el-icon class="label-tip" aria-label="管理员说明" tabindex="0"><InfoFilled /></el-icon>
								</el-tooltip>
							</template>
							<div class="admin-selector">
								<SelectShow v-model:orgList="form.adminList" type="user" :multiple="false" />
							</div>
						</el-form-item>

						<el-form-item label="表单模式" class="form-mode-item">
							<div class="form-mode-control">
								<el-radio-group v-model="flowStore.step2.formType">
									<el-radio v-for="option in BpmModelFormTypeOptions" :key="option.value" :value="option.value">
										{{ option.label }}
									</el-radio>
								</el-radio-group>
								<p class="field-help form-mode-help">{{ formTypeDescription }}</p>
							</div>
						</el-form-item>

						<el-collapse v-model="expandedSections" class="advanced-settings">
							<el-collapse-item name="advanced">
								<template #title>
									<span class="advanced-title">高级设置 <span class="advanced-optional">（可选）</span></span>
								</template>
								<el-form-item prop="flowId" class="flow-id-form-item">
									<template #label>
										<span>{{ $t('flow.flowId') }}</span>
										<Tip :content="$t('flow.flowIdTip')" />
									</template>
									<el-input v-model="form.flowId" maxlength="50" :placeholder="$t('flow.flowIdTip')" :readonly="isEditMode" />
									<p class="field-help flow-id-help">不填写将自动生成，发布后不可修改</p>
								</el-form-item>
							</el-collapse-item>
						</el-collapse>
					</el-col>
				</el-row>
			</el-form>
		</el-card>
	</section>
</template>

<style scoped>
.flow-info-page {
	box-sizing: border-box;
	width: 100%;
	height: 100%;
	padding: 0;
	overflow: auto;
	background: var(--el-bg-color);
}

.flow-info-card {
	width: 100%;
	min-height: 100%;
	margin: 0;
}

.logo-form-item {
	margin-bottom: 24px;
}

.logo-control {
	display: grid;
	gap: 12px;
}

.logo-placeholder {
	display: flex;
	flex-direction: column;
	gap: 8px;
	align-items: center;
	justify-content: center;
	font-size: 13px;
	color: var(--el-text-color-secondary);
}

.logo-placeholder .el-icon {
	font-size: 28px;
	color: var(--el-color-primary);
}

.field-control {
	width: 100%;
}

.field-help {
	max-width: 240px;
	margin: 0;
	font-size: 12px;
	line-height: 20px;
	color: var(--el-text-color-secondary);
}

.label-tip {
	margin-left: 6px;
	font-size: 14px;
	color: var(--el-text-color-secondary);
	cursor: help;
}

.admin-form-item {
	margin-bottom: 22px;
}

.admin-selector {
	box-sizing: border-box;
	width: 100%;
	min-height: 54px;
	padding: 6px 10px;
	background: var(--el-fill-color-blank);
	border: 1px solid var(--el-border-color);
	border-radius: var(--el-border-radius-base);
}

.admin-selector :deep(> div) {
	display: flex;
	align-items: center;
	gap: 8px;
	min-height: 40px;
}

.admin-selector :deep(> div > div:first-child) {
	display: contents;
}

.admin-selector :deep(> div > div:last-child) {
	order: 1;
	flex: 1;
	width: auto !important;
	margin-top: 0 !important;
}

.admin-selector :deep(> div > .el-button) {
	order: 2;
}

.advanced-settings {
	margin-top: 4px;
}

.advanced-title {
	font-size: 15px;
	font-weight: 600;
	color: var(--el-text-color-primary);
}

.advanced-optional {
	font-size: 13px;
	font-weight: 400;
	color: var(--el-text-color-secondary);
}

.flow-id-form-item {
	width: min(100%, 560px);
	margin-bottom: 8px;
}

.flow-id-help {
	max-width: none;
	margin-top: 8px;
}

.form-mode-help {
	max-width: none;
	margin-top: 4px;
}

.form-mode-control {
	width: 100%;
}

.logo-uploader :deep(.el-upload--picture-card),
.logo-uploader :deep(.el-upload-list__item) {
	background: var(--el-fill-color-blank);
	border-color: var(--el-border-color);
}

.logo-uploader :deep(.el-upload--picture-card:hover) {
	background: var(--el-color-primary-light-9);
	border-color: var(--el-color-primary);
}

.admin-selector :deep(.el-button) {
	width: 38px;
	height: 38px;
	color: var(--el-color-primary);
	background: var(--el-color-primary-light-9);
	border-color: var(--el-color-primary-light-7);
}

.admin-selector :deep(.el-button:hover) {
	color: var(--el-color-white);
	background: var(--el-color-primary);
	border-color: var(--el-color-primary);
}

</style>
