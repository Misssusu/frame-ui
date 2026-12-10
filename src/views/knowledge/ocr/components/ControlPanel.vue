<template>
	<div class="flex gap-3">
		<button
			v-if="!isPreview"
			class="flex-1 flex items-center justify-center gap-1.5 px-4 py-2.5 text-sm font-medium rounded-md cursor-pointer transition-all duration-200 border bg-primary border-primary text-white hover:bg-primary-light-3 hover:border-primary-light-3 disabled:opacity-50 disabled:cursor-not-allowed"
			@click="$emit('saveData')"
		>
			<el-icon class="text-[15px]"><Document /></el-icon>
			<span> {{ t('knowledgeOcr.saveData') }} </span>
		</button>
		<button
			v-if="isPreview"
			class="flex-1 flex items-center justify-center gap-1.5 px-4 py-2.5 text-sm font-medium rounded-md cursor-pointer transition-all duration-200 border bg-primary border-primary text-white hover:bg-primary-light-3 hover:border-primary-light-3 disabled:opacity-50 disabled:cursor-not-allowed"
			@click="$emit('parseData')"
			:disabled="isParsing || !hasImage"
		>
			<span v-if="isParsing" class="ctrl-spinner"></span>
			<el-icon v-else class="text-[15px]"><Connection /></el-icon>
			<span>{{ isParsing ? t('knowledgeOcr.parsing2') : t('knowledgeOcr.parseData') }}</span>
		</button>
		<button
			class="flex-1 flex items-center justify-center gap-1.5 px-4 py-2.5 text-sm font-medium rounded-md cursor-pointer transition-all duration-200 border bg-white border-gray-200 text-gray-600 hover:bg-gray-50 hover:border-gray-300 hover:text-gray-700 disabled:opacity-50 disabled:cursor-not-allowed"
			@click="$emit('clearAll')"
		>
			<el-icon class="text-[15px]"><Delete /></el-icon>
			<span> {{ t('knowledgeOcr.clearImage') }} </span>
		</button>
	</div>
</template>

<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { Document, Connection, Delete } from '@element-plus/icons-vue';

defineProps({
	isPreview: Boolean,
	isParsing: Boolean,
	hasImage: Boolean,
});
</script>

<style scoped lang="scss">
/* Loading spinner animation - custom timing requires SCSS */
.ctrl-spinner {
	width: 14px;
	height: 14px;
	border: 2px solid rgba(255, 255, 255, 0.3);
	border-top-color: #fff;
	border-radius: 50%;
	animation: spin 0.8s linear infinite;
}

@keyframes spin {
	to {
		transform: rotate(360deg);
	}
}
</style>
