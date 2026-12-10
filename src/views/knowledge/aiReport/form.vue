<template>
	<el-dialog :title="form.id ? t('knowledgeAiReport.edit') : t('knowledgeAiReport.add')" v-model="visible" :close-on-click-modal="false" draggable>
		<el-form ref="dataFormRef" :model="form" :rules="dataRules" label-width="90px" v-loading="loading">
			<el-form-item :label="t('knowledgeAiReport.title')" prop="reportTitle">
				<el-input v-model="form.reportTitle" :placeholder="t('knowledgeAiReport.enterATitle')" />
			</el-form-item>

			<el-form-item :label="t('knowledgeAiReport.description')" prop="reportPrompt">
				<el-input type="textarea" :rows="10" v-model="form.reportPrompt" :placeholder="t('knowledgeAiReport.enterADescriptionPrompt')" />
			</el-form-item>
		</el-form>
		<template #footer>
			<span class="dialog-footer">
				<el-button @click="visible = false"> {{ t('knowledgeAiReport.cancel2') }} </el-button>
				<el-button type="primary" @click="onSubmit" :disabled="loading"> {{ t('knowledgeAiReport.confirm3') }} </el-button>
			</span>
		</template>
	</el-dialog>
</template>

<script setup lang="ts" name="AireportConfDialog">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { useMessage } from '/@/hooks/message';
import { getObj, addObj, putObj } from '/@/api/knowledge/aiReportConf';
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
	reportTitle: '',
	reportPrompt: '',
	reportResource: '',
	reportMarked: '',
});

// 定义校验规则
const dataRules = computed(() => ({
	reportTitle: [
		{ required: true, message: t('knowledgeAiReport.enterATitle'), trigger: 'blur' },
		{ validator: rule.overLength, trigger: 'blur' },
	],
	reportPrompt: [{ required: true, message: t('knowledgeAiReport.enterAPromptDescription'), trigger: 'blur' }],
}));

// 打开弹窗
const openDialog = (id: string) => {
	visible.value = true;
	form.id = '';

	// 重置表单数据
	nextTick(() => {
		dataFormRef.value?.resetFields();
	});

	// 获取aireportConf信息
	if (id) {
		form.id = id;
		getAireportConfData(id);
	}
};

// 提交
const onSubmit = async () => {
	const valid = await dataFormRef.value.validate().catch(() => {});
	if (!valid) return false;

	try {
		loading.value = true;
		form.id ? await putObj(form) : await addObj(form);
		useMessage().success(form.id ? t('knowledgeAiReport.changesSaved2') : t('knowledgeAiReport.added'));
		visible.value = false;
		emit('refresh');
	} catch (err: any) {
		useMessage().error(err.msg);
	} finally {
		loading.value = false;
	}
};

// 初始化表单数据
const getAireportConfData = (id: string) => {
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
