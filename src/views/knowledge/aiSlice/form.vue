<template>
	<el-dialog :title="form.sliceId ? t('knowledgeAiSlice.edit') : t('knowledgeAiSlice.add')" v-model="visible" :close-on-click-modal="false" draggable>
		<el-form ref="dataFormRef" :model="form" :rules="dataRules" label-width="90px" v-loading="loading">
			<el-form-item :label="t('knowledgeAiSlice.content')" prop="content">
				<editor v-model:get-html="form.content" height="500" width="600" />
			</el-form-item>
		</el-form>
		<template #footer>
			<span class="dialog-footer">
				<el-button @click="visible = false"> {{ t('knowledgeAiSlice.cancel') }} </el-button>
				<el-button type="primary" @click="onSubmit" :disabled="loading"> {{ t('knowledgeAiSlice.confirm') }} </el-button>
			</span>
		</template>
	</el-dialog>
</template>

<script setup lang="ts" name="AiSliceDialog">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { useDict } from '/@/hooks/dict';
import { useMessage } from '/@/hooks/message';
import { getObj, addObj, putObj } from '/@/api/knowledge/aiSlice';
import { rule } from '/@/utils/validate';

const emit = defineEmits(['refresh']);

// 定义变量内容
const dataFormRef = ref();
const visible = ref(false);
const loading = ref(false);
// 定义字典

// 提交表单数据
const form = reactive({
	sliceId: '',
	name: '',
	units: '',
	fileSize: '',
	hitCount: '',
	charCount: '',
	content: '',
});

// 定义校验规则
const dataRules = computed(() => ({
	content: [
		{ required: true, message: t('knowledgeAiSlice.contentIsRequired'), trigger: 'blur' },
		{
			min: 100,
			max: 1500,
			message: t('knowledgeAiSlice.textLengthMustBeBetween100And1500Characters'),
			trigger: 'blur',
		},
	],
}));

// 打开弹窗
const openDialog = (sliceId: string) => {
	visible.value = true;
	form.sliceId = '';

	// 重置表单数据
	nextTick(() => {
		dataFormRef.value?.resetFields();
	});

	// 获取aiSlice信息
	if (sliceId) {
		form.sliceId = sliceId;
		getaiSliceData(sliceId);
	}
};

// 提交
const onSubmit = async () => {
	const valid = await dataFormRef.value.validate().catch(() => {});
	if (!valid) return false;

	try {
		loading.value = true;
		form.sliceId ? await putObj(form) : await addObj(form);
		useMessage().success(form.sliceId ? t('knowledgeAiSlice.changesSaved') : t('knowledgeAiSlice.added'));
		visible.value = false;
		emit('refresh');
	} catch (err: any) {
		useMessage().error(err.msg);
	} finally {
		loading.value = false;
	}
};

// 初始化表单数据
const getaiSliceData = (sliceId: string) => {
	// 获取数据
	loading.value = true;
	getObj(sliceId)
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
