<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { useVModel, useClipboard } from '@vueuse/core';
import { useMessage } from '/@/hooks/message';

const props = defineProps<{
	modelValue: boolean;
	content: string;
}>();

const emit = defineEmits<{
	'update:modelValue': [value: boolean];
}>();

const visible = useVModel(props, 'modelValue', emit);
const { copy } = useClipboard();

async function handleCopy() {
	await copy(props.content);
	useMessage().success(t('apiSkillsUi.copiedToClipboard'));
}

function handleDownload() {
	const blob = new Blob([props.content], { type: 'text/markdown' });
	const url = URL.createObjectURL(blob);
	const a = document.createElement('a');
	a.href = url;
	a.download = 'SKILL.md';
	a.click();
	URL.revokeObjectURL(url);
	useMessage().success(t('apiSkillsUi.downloadSuccessful'));
}
</script>

<template>
	<el-dialog v-model="visible" :title="t('apiSkillsUi.generatedSkillsDocument')" width="50%" :close-on-click-modal="false">
		<el-input v-model="props.content" type="textarea" :rows="20" readonly class="font-mono text-sm" />
		<template #footer>
			<el-button @click="handleDownload">{{ t('apiSkillsUi.downloadSkillMd') }}</el-button>
			<el-button type="primary" @click="handleCopy">{{ t('apiSkillsUi.copy') }}</el-button>
		</template>
	</el-dialog>
</template>
