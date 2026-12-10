<template>
	<el-dialog
		v-model="visible"
		:title="t('knowledgeAiDocument.editQA')"
		width="700px"
		:close-on-click-modal="false"
		destroy-on-close
		@closed="handleClosed"
	>
		<el-skeleton :loading="loading" :rows="8" animated>
			<el-form ref="formRef" :model="form" label-width="80px">
				<manual-qa-form v-model="form.manualQa" :dataset-id="form.datasetId" />
			</el-form>
		</el-skeleton>

		<template #footer>
			<el-button @click="visible = false"> {{ t('knowledgeAiDocument.cancel') }} </el-button>
			<el-button type="primary" :loading="submitting" @click="handleSubmit"> {{ t('knowledgeAiDocument.confirm') }} </el-button>
		</template>
	</el-dialog>
</template>

<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import ManualQaForm from './ManualQaForm.vue';
import { getManualQaDetail, updateManualQa } from '/@/api/knowledge/aiSlice';
import { useMessage } from '/@/hooks/message';

const emit = defineEmits(['success']);

const visible = ref(false);
const loading = ref(false);
const submitting = ref(false);

const form = reactive({
	documentId: '' as string | number,
	datasetId: '' as string | number,
	manualQa: {
		question: '',
		answer: '',
		similarQuestions: [] as string[],
		images: [] as string[],
	},
});

// 打开弹窗并加载数据
const open = async (documentId: string | number) => {
	visible.value = true;
	loading.value = true;

	try {
		const { data } = await getManualQaDetail(documentId);
		if (data) {
			form.documentId = data.documentId;
			form.datasetId = data.datasetId;
			form.manualQa = {
				question: data.question || '',
				answer: data.answer || '',
				similarQuestions: data.similarQuestions || [],
				images: data.images || [],
			};
		}
	} catch (err: any) {
		useMessage().error(err.msg || t('knowledgeAiDocument.cannotLoadQADetails'));
		visible.value = false;
	} finally {
		loading.value = false;
	}
};

// 提交更新
const handleSubmit = async () => {
	if (!form.manualQa.question?.trim()) {
		useMessage().warning(t('knowledgeAiDocument.enterAQuestion'));
		return;
	}
	if (!form.manualQa.answer?.trim()) {
		useMessage().warning(t('knowledgeAiDocument.enterAnAnswer'));
		return;
	}

	try {
		submitting.value = true;
		await updateManualQa({
			documentId: form.documentId,
			question: form.manualQa.question,
			answer: form.manualQa.answer,
			similarQuestions: form.manualQa.similarQuestions?.filter((q) => q?.trim()) || [],
			images: form.manualQa.images || [],
		});
		useMessage().success(t('knowledgeAiDocument.updated'));
		visible.value = false;
		emit('success');
	} catch (err: any) {
		useMessage().error(err.msg || t('knowledgeAiDocument.cannotUpdate'));
	} finally {
		submitting.value = false;
	}
};

// 关闭后重置表单
const handleClosed = () => {
	form.documentId = '';
	form.datasetId = '';
	form.manualQa = {
		question: '',
		answer: '',
		similarQuestions: [],
		images: [],
	};
};

defineExpose({ open });
</script>
