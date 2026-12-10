<template>
	<el-col class="mb20">
		<el-form-item :label="t('knowledgeAiDocument.fileName')" prop="name">
			<el-input :placeholder="t('knowledgeAiDocument.enterAFileName')" v-model="modelValue.name" />
		</el-form-item>
	</el-col>
	<el-col class="mb20">
		<el-form-item :label="t('knowledgeAiDocument.url')" prop="url">
			<el-input :placeholder="t('knowledgeAiDocument.enterAUrl')" v-model="modelValue.url">
				<template #append>
					<el-button :icon="Search" :loading="loading" :aria-label="t('knowledgeAiDocument.fetchWebpage')" @click="handleParse"></el-button>
					<el-divider direction="vertical" class="mx-4" />
					<el-button
						:icon="Setting"
						:disabled="loading"
						:aria-label="t('knowledgeAiDocument.targetSettings')"
						:aria-expanded="showSettings"
						@click="handleToggleSettings"
					></el-button>
				</template>
			</el-input>
		</el-form-item>
	</el-col>
	<el-col class="mb20" v-if="showSettings">
		<el-form-item prop="settings">
			<template #label>
				{{ t('knowledgeAiDocument.target') }} <tip :content="t('knowledgeAiDocument.enterTheTargetElementClassForExampleClass1')"></tip>
			</template>
			<el-input show-word-limit v-model="modelValue.settings" :disabled="loading" />
		</el-form-item>
	</el-col>
	<el-col class="mb20">
		<el-form-item :label="t('knowledgeAiDocument.content')" prop="content">
			<el-input type="textarea" :rows="10" maxlength="3000" show-word-limit v-model="modelValue.content" />
		</el-form-item>
	</el-col>
</template>

<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { ref } from 'vue';
import { Search, Setting } from '@element-plus/icons-vue';
import { crawleObj } from '/@/api/knowledge/aiDocument';
import { ElMessage } from 'element-plus';

const props = defineProps<{
	modelValue: {
		name: string;
		url?: string;
		settings?: string;
		content: string;
	};
}>();

const emit = defineEmits(['update:modelValue']);

const showSettings = ref(false);
const loading = ref(false);

const handleToggleSettings = () => {
	showSettings.value = !showSettings.value;
};

const handleParse = async () => {
	if (loading.value) return;
	if (!props.modelValue.url) {
		ElMessage.warning(t('knowledgeAiDocument.enterAUrl'));
		return;
	}

	loading.value = true;
	try {
		const payload = {
			url: props.modelValue.url,
			settings: props.modelValue.settings,
		};

		const { data } = await crawleObj(payload);
		props.modelValue.content = data;
		emit('update:modelValue', { ...props.modelValue, content: data });
		ElMessage.success(t('knowledgeAiDocument.parsed'));
	} catch (error) {
		const message = error instanceof Error ? error.message : error && typeof error === 'object' && 'msg' in error ? error.msg : '';
		ElMessage.error(typeof message === 'string' && message ? message : t('knowledgeAiDocument.parsingFailedCheckTheServerOrApiDefinition'));
	} finally {
		loading.value = false;
	}
};
</script>
