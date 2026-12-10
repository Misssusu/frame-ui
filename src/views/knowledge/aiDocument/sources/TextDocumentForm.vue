<template>
	<el-col class="mb20">
		<el-form-item :label="t('knowledgeAiDocument.fileName')" prop="name">
			<el-input :placeholder="t('knowledgeAiDocument.enterAFileName')" v-model="modelValue.name" />
		</el-form-item>
	</el-col>
	<el-col class="mb20">
		<el-form-item :label="t('knowledgeAiDocument.content')" prop="content">
			<ai-editor v-model="modelValue.content" output="text" :placeholder="t('knowledgeAiDocument.selectTextToUseAiAssistance')" :minHeight="400" />
		</el-form-item>
	</el-col>
</template>

<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { PropType } from 'vue';

defineProps({
	modelValue: {
		type: Object as PropType<any>,
		required: true,
	},
});

defineEmits(['update:modelValue']);
</script>
