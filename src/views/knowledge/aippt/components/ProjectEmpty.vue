<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { Document, Plus } from '@element-plus/icons-vue';

interface Props {
	canCreate?: boolean;
}

interface Emits {
	create: [];
}

withDefaults(defineProps<Props>(), {
	canCreate: true,
});
const emit = defineEmits<Emits>();
</script>

<template>
	<div class="flex min-h-[360px] flex-col items-center justify-center px-5 py-12 text-center">
		<el-icon class="mb-4 text-[var(--el-text-color-placeholder)]" :size="48"><Document /></el-icon>
		<h3 class="m-0 text-base font-medium text-[var(--el-text-color-primary)]">{{ t('aippt.noPresentations') }}</h3>
		<p class="mx-0 mb-5 mt-2 text-sm text-[var(--el-text-color-secondary)]">{{ t('aippt.createAPresentationOrChangeTheSearchCriteriaAnd') }}</p>
		<el-button v-if="canCreate" :icon="Plus" type="primary" @click="emit('create')">{{ t('aippt.createPresentation') }}</el-button>
	</div>
</template>
