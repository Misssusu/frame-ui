<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { computed, defineAsyncComponent, shallowRef, watch } from 'vue';
import { putObj, type SliceItem } from '/@/api/knowledge/aiSlice';
import { useMessage, useMessageBox } from '/@/hooks/message';

// 异步加载，cherry-markdown 体积大，仅在抽屉打开时载入
const MarkdownEditor = defineAsyncComponent(() => import('./MarkdownEditor.vue'));

type SliceEditField = 'answerText' | 'content';

const props = defineProps<{
	modelValue: boolean;
	slice?: SliceItem | null;
}>();

const emit = defineEmits<{
	'update:modelValue': [value: boolean];
	saved: [];
}>();

const draftContent = shallowRef('');
const originalContent = shallowRef('');
const saving = shallowRef(false);

const visible = computed({
	get: () => props.modelValue,
	set: (value: boolean) => emit('update:modelValue', value),
});

const targetField = computed<SliceEditField>(() => (props.slice?.answerText ? 'answerText' : 'content'));
const drawerTitle = computed(() => {
	if (!props.slice) return t('knowledgeAiSlice.chunkContent');
	if (props.slice.answerText) return props.slice.content || props.slice.name || t('knowledgeAiSlice.chunkContent');
	return props.slice.name || t('knowledgeAiSlice.chunkContent');
});
const isDirty = computed(() => draftContent.value !== originalContent.value);

const initDraft = () => {
	const slice = props.slice;
	const value = targetField.value === 'answerText' ? slice?.answerText || '' : slice?.content || '';
	originalContent.value = value;
	draftContent.value = value;
};

watch(
	() => [props.modelValue, props.slice?.sliceId],
	([isVisible]) => {
		if (isVisible) initDraft();
	},
	{ immediate: true }
);

const closeDrawer = () => {
	visible.value = false;
};

const confirmDiscard = async () => {
	if (!isDirty.value) return true;

	try {
		await useMessageBox().confirm(t('knowledgeAiSlice.closeWithoutSavingChanges'));
		return true;
	} catch {
		return false;
	}
};

const handleBeforeClose = async (done: () => void) => {
	const canClose = await confirmDiscard();
	if (canClose) done();
};

const handleCancel = async () => {
	const canClose = await confirmDiscard();
	if (canClose) closeDrawer();
};

const handleSave = async () => {
	if (!props.slice) return;

	const nextContent = draftContent.value;
	if (!nextContent.trim()) {
		useMessage().error(t('knowledgeAiSlice.contentIsRequired'));
		return;
	}

	if (nextContent === originalContent.value) {
		closeDrawer();
		return;
	}

	try {
		saving.value = true;
		await putObj({ ...props.slice, [targetField.value]: nextContent });
		originalContent.value = nextContent;
		useMessage().success(t('knowledgeAiSlice.changesSaved'));
		emit('saved');
		closeDrawer();
	} catch (err: any) {
		useMessage().error(err.msg || t('knowledgeAiSlice.cannotSave'));
	} finally {
		saving.value = false;
	}
};

const resetState = () => {
	draftContent.value = '';
	originalContent.value = '';
	saving.value = false;
};
</script>

<template>
	<el-drawer
		v-model="visible"
		size="50%"
		direction="rtl"
		:close-on-click-modal="true"
		class="slice-markdown-drawer"
		:before-close="handleBeforeClose"
		@closed="resetState"
	>
		<template #header>
			<div class="flex items-center justify-between w-full gap-3 pr-4">
				<div class="min-w-0">
					<h2 class="text-lg font-semibold text-gray-900 truncate dark:text-gray-100">{{ drawerTitle }}</h2>
					<div class="flex items-center gap-3 mt-1 text-xs text-gray-500 dark:text-gray-400">
						<span v-if="slice?.sliceStatus === '1'" class="px-2 py-0.5 text-white rounded-full bg-primary">
							{{ t('knowledgeAiSlice.trained') }}
						</span>
						<span> {{ t('knowledgeAiSlice.hits2') }} {{ slice?.hitCount || 0 }}</span>
						<span>{{ draftContent.length }} {{ t('knowledgeAiSlice.characters2') }} </span>
					</div>
				</div>
				<span v-if="isDirty" class="text-xs text-amber-600 dark:text-amber-400"> {{ t('knowledgeAiSlice.unsavedChanges') }} </span>
			</div>
		</template>

		<div class="flex flex-col h-full">
			<div class="flex-1 min-h-0 px-4 pb-4">
				<MarkdownEditor v-if="visible && slice" v-model="draftContent" :disabled="saving" />
			</div>

			<div class="flex items-center justify-end px-5 py-4 border-t border-gray-100 dark:border-gray-700/50">
				<div class="flex items-center gap-2">
					<el-button :disabled="saving" @click="handleCancel"> {{ t('knowledgeAiSlice.cancel') }} </el-button>
					<el-button type="primary" :loading="saving" @click="handleSave"> {{ t('knowledgeAiSlice.save') }} </el-button>
				</div>
			</div>
		</div>
	</el-drawer>
</template>

<style scoped lang="scss">
.slice-markdown-drawer {
	:deep(.el-drawer__header) {
		margin-bottom: 0;
	}

	:deep(.el-drawer__body) {
		padding: 0;
		overflow: hidden;
	}
}
</style>
