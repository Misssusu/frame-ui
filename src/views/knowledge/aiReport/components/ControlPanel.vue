<template>
	<div class="flex gap-3">
		<button
			class="flex-1 flex items-center justify-center gap-1.5 px-4 py-2.5 text-sm font-medium rounded-md cursor-pointer transition-all duration-200 border bg-primary border-primary text-white hover:bg-primary-light-3 hover:border-primary-light-3 disabled:opacity-50 disabled:cursor-not-allowed"
			:disabled="!hasDocument"
			@click="$emit('saveData')"
		>
			<el-icon class="text-[15px]"><Document /></el-icon>
			<span> {{ t('knowledgeAiReport.saveTemplate') }} </span>
		</button>
		<button
			class="flex-1 flex items-center justify-center gap-1.5 px-4 py-2.5 text-sm font-medium rounded-md cursor-pointer transition-all duration-200 border bg-base-100 border-base-300 text-base-content/70 hover:bg-base-200 hover:border-base-content/20 hover:text-base-content disabled:opacity-50 disabled:cursor-not-allowed"
			:disabled="!hasDocument"
			@click="$emit('clearAll')"
		>
			<el-icon class="text-[15px]"><Delete /></el-icon>
			<span> {{ t('knowledgeAiReport.clearDocument') }} </span>
		</button>
	</div>
</template>

<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { Document, Delete } from '@element-plus/icons-vue';

defineProps({
	hasDocument: Boolean,
});

defineEmits(['saveData', 'clearAll']);
</script>
