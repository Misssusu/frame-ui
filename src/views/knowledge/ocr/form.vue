<template>
	<el-dialog :title="form.id ? t('knowledgeOcr.edit') : t('knowledgeOcr.add')" v-model="visible" :close-on-click-modal="false" draggable>
		<el-form ref="dataFormRef" :model="form" :rules="dataRules" label-width="90px" v-loading="loading">
			<el-form-item :label="t('knowledgeOcr.title')" prop="ocrTitle">
				<el-input v-model="form.ocrTitle" :placeholder="t('knowledgeOcr.enterATitle')" />
			</el-form-item>

			<el-form-item :label="t('knowledgeOcr.description')" prop="ocrPrompt">
				<el-input type="textarea" :rows="5" v-model="form.ocrPrompt" :placeholder="t('knowledgeOcr.enterADescriptionPrompt')" />
			</el-form-item>
		</el-form>
		<template #footer>
			<span class="dialog-footer">
				<el-button @click="visible = false"> {{ t('knowledgeOcr.cancel2') }} </el-button>
				<el-button type="primary" @click="onSubmit" :disabled="loading"> {{ t('knowledgeOcr.confirm3') }} </el-button>
			</span>
		</template>
	</el-dialog>
</template>

<script setup lang="ts" name="AiOcrConfDialog">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { useDict } from '/@/hooks/dict';
import { useMessage } from '/@/hooks/message';
import { getObj, addObj, putObj, validateExist } from '/@/api/knowledge/ocr';
import { rule } from '/@/utils/validate';

const emit = defineEmits(['refresh']);

// 定义变量内容
const dataFormRef = ref();
const visible = ref(false);
const loading = ref(false);
// 定义字典

// 提交表单数据
const form = reactive({
	id: '',
	ocrTitle: '',
	ocrPrompt: '',
	imageResource: '',
	ocrMarked: '',
});

// 定义校验规则
const dataRules = computed(() => ({
	ocrTitle: [
		{ required: true, message: t('knowledgeOcr.enterAFunctionName'), trigger: 'blur' },
		{ validator: rule.overLength, trigger: 'blur' },
	],
	ocrPrompt: [
		{ required: true, message: t('knowledgeOcr.enterAPromptDescription'), trigger: 'blur' },
		{ validator: rule.overLength, trigger: 'blur' },
	],
}));

// 打开弹窗
const openDialog = (id: string) => {
	visible.value = true;
	form.id = '';

	// 重置表单数据
	nextTick(() => {
		dataFormRef.value?.resetFields();
	});

	// 获取aiOcrConf信息
	if (id) {
		form.id = id;
		getAiOcrConfData(id);
	}
};

// 提交
const onSubmit = async () => {
	const valid = await dataFormRef.value.validate().catch(() => {});
	if (!valid) return false;

	try {
		loading.value = true;
		form.id ? await putObj(form) : await addObj(form);
		useMessage().success(form.id ? t('knowledgeOcr.changesSaved2') : t('knowledgeOcr.added'));
		visible.value = false;
		emit('refresh');
	} catch (err: any) {
		useMessage().error(err.msg);
	} finally {
		loading.value = false;
	}
};

// 初始化表单数据
const getAiOcrConfData = (id: string) => {
	// 获取数据
	loading.value = true;
	getObj({ id: id })
		.then((res: any) => {
			Object.assign(form, res.data[0]);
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
