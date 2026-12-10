<template>
	<el-dialog :title="form.id ? t('aiBillUi.edit') : t('aiBillUi.add')" v-model="visible" :close-on-click-modal="false" draggable>
		<el-form ref="dataFormRef" :model="form" :rules="dataRules" label-width="90px" v-loading="loading">
			<el-row :gutter="24">
				<el-col :span="12" class="mb20">
					<el-form-item :label="t('aiBillUi.userId')" prop="userId">
						<el-input v-model="form.userId" :placeholder="t('aiBillUi.enterAUserId')" />
					</el-form-item>
				</el-col>

				<el-col :span="12" class="mb20">
					<el-form-item :label="t('aiBillUi.promptTokens')" prop="promptTokens">
						<el-input v-model="form.promptTokens" :placeholder="t('aiBillUi.enterThePromptTokenCount')" />
					</el-form-item>
				</el-col>

				<el-col :span="12" class="mb20">
					<el-form-item :label="t('aiBillUi.completionTokens')" prop="completionTokens">
						<el-input v-model="form.completionTokens" :placeholder="t('aiBillUi.enterTheCompletionTokenCount')" />
					</el-form-item>
				</el-col>

				<el-col :span="12" class="mb20">
					<el-form-item :label="t('aiBillUi.modelName')" prop="model">
						<el-input v-model="form.model" :placeholder="t('aiBillUi.enterAModelName')" />
					</el-form-item>
				</el-col>

				<el-col :span="12" class="mb20">
					<el-form-item :label="t('aiBillUi.requestId')" prop="reqid">
						<el-input v-model="form.reqid" :placeholder="t('aiBillUi.enterARequestId')" />
					</el-form-item>
				</el-col>

				<el-col :span="12" class="mb20">
					<el-form-item :label="t('aiBillUi.ipAddress')" prop="ip">
						<el-input v-model="form.ip" :placeholder="t('aiBillUi.enterAnIpAddress')" />
					</el-form-item>
				</el-col>

				<el-col :span="12" class="mb20">
					<el-form-item :label="t('aiBillUi.notes')" prop="note">
						<el-input v-model="form.note" :placeholder="t('aiBillUi.enterNotes')" />
					</el-form-item>
				</el-col>

				<el-col :span="12" class="mb20">
					<el-form-item :label="t('aiBillUi.tokenId')" prop="tokenId">
						<el-input v-model="form.tokenId" :placeholder="t('aiBillUi.enterATokenId')" />
					</el-form-item>
				</el-col>

				<el-col :span="12" class="mb20">
					<el-form-item :label="t('aiBillUi.tokenCount')" prop="tokens">
						<el-input v-model="form.tokens" :placeholder="t('aiBillUi.enterTheTokenCount')" />
					</el-form-item>
				</el-col>

				<el-col :span="12" class="mb20">
					<el-form-item :label="t('aiBillUi.tokenType0System1User')" prop="tokenType">
						<el-input v-model="form.tokenType" :placeholder="t('aiBillUi.enterTheTokenType0System1User')" />
					</el-form-item>
				</el-col>
			</el-row>
		</el-form>
		<template #footer>
			<span class="dialog-footer">
				<el-button @click="visible = false">{{ t('aiBillUi.cancel') }}</el-button>
				<el-button type="primary" @click="onSubmit" :disabled="loading">{{ t('aiBillUi.confirm') }}</el-button>
			</span>
		</template>
	</el-dialog>
</template>

<script setup lang="ts" name="AiBillDialog">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { useDict } from '/@/hooks/dict';
import { useMessage } from '/@/hooks/message';
import { getObj, addObj, putObj } from '/@/api/knowledge/aiBill';
import { rule } from '/@/utils/validate';
const emit = defineEmits(['refresh']);

// 定义变量内容
const dataFormRef = ref();
const visible = ref(false);
const loading = ref(false);
// 定义字典
const { yes_no_type } = useDict('yes_no_type');

// 提交表单数据
const form = reactive({
	id: '',
	userId: '',
	promptTokens: '',
	completionTokens: '',
	model: '',
	reqid: '',
	ip: '',
	note: '',
	tokenId: '',
	tokens: '',
	tokenType: '',
});

// 定义校验规则
const dataRules = ref({});

// 打开弹窗
const openDialog = (id: string) => {
	visible.value = true;
	form.id = '';

	// 重置表单数据
	nextTick(() => {
		dataFormRef.value?.resetFields();
	});

	// 获取aiBill信息
	if (id) {
		form.id = id;
		getaiBillData(id);
	}
};

// 提交
const onSubmit = async () => {
	const valid = await dataFormRef.value.validate().catch(() => {});
	if (!valid) return false;

	try {
		loading.value = true;
		form.id ? await putObj(form) : await addObj(form);
		useMessage().success(form.id ? t('aiBillUi.changesSaved') : t('aiBillUi.addedSuccessfully'));
		visible.value = false;
		emit('refresh');
	} catch (err: any) {
		useMessage().error(err.msg);
	} finally {
		loading.value = false;
	}
};

// 初始化表单数据
const getaiBillData = (id: string) => {
	// 获取数据
	loading.value = true;
	getObj(id)
		.then((res: any) => {
			Object.assign(form, res.data);
		})
		.finally(() => {
			loading.value = false;
		});
};

// 暴露变量
defineExpose({
	openDialog,
});
</script>
