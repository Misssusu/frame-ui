<template>
	<el-dialog
		v-model="visible"
		:title="t('knowledgeAiDataset.selectAKnowledgeBaseMode')"
		width="580"
		:close-on-click-modal="false"
		:show-close="true"
		class="!rounded-2xl overflow-hidden [&_.el-dialog\_\_header]:px-6 [&_.el-dialog\_\_header]:pt-6 [&_.el-dialog\_\_header]:pb-3 [&_.el-dialog\_\_header]:mr-0 [&_.el-dialog\_\_title]:text-xl [&_.el-dialog\_\_title]:font-semibold [&_.el-dialog\_\_body]:px-7 [&_.el-dialog\_\_body]:pt-3 [&_.el-dialog\_\_body]:pb-7"
	>
		<div class="py-2">
			<p class="mb-6 text-sm text-center text-gray-500 dark:text-gray-400">{{ t('knowledgeAiDataset.selectAModeYouCannotChangeItAfterCreation') }}</p>
			<div class="grid grid-cols-2 gap-6">
				<div
					v-for="mode in modes"
					:key="mode.value"
					class="relative py-7 px-5 rounded-2xl border-2 cursor-pointer overflow-hidden transition-all duration-300 ease-out border-[var(--el-border-color-lighter)] bg-gradient-to-br from-white to-slate-50 hover:-translate-y-1.5 hover:shadow-[0_20px_40px_-12px_rgba(0,0,0,0.1),0_8px_16px_-8px_rgba(0,0,0,0.06)] hover:border-[var(--el-color-primary-light-5)] dark:from-[var(--next-color-primary)] dark:to-[#1a1a2e] dark:border-[var(--next-border-color)] dark:hover:border-[var(--el-color-primary-light-3)] dark:hover:shadow-[0_20px_40px_-12px_rgba(0,0,0,0.4),0_8px_16px_-8px_rgba(0,0,0,0.3)]"
					:class="{
						'!border-[var(--el-color-primary)] shadow-[0_20px_40px_-12px_rgba(64,158,255,0.25),0_8px_16px_-8px_rgba(64,158,255,0.15)]':
							selectedMode === mode.value,
					}"
					@click="handleSelect(mode.value)"
				>
					<!-- 选中背景渐变层 -->
					<div
						class="absolute inset-0 bg-gradient-to-br from-[var(--el-color-primary-light-9)] to-[var(--el-color-primary-light-8)] transition-opacity duration-300"
						:class="selectedMode === mode.value ? 'opacity-100' : 'opacity-0 group-hover:opacity-30'"
					></div>

					<!-- 选中勾选标识 -->
					<div
						v-if="selectedMode === mode.value"
						class="absolute top-3 right-3 w-6 h-6 rounded-full bg-[var(--el-color-primary)] text-white flex items-center justify-center z-10 animate-[scaleIn_0.25s_cubic-bezier(0.34,1.56,0.64,1)]"
					>
						<el-icon :size="14"><Check /></el-icon>
					</div>

					<div class="relative z-[1] flex flex-col items-center text-center">
						<!-- 图标容器 -->
						<div
							class="w-[72px] h-[72px] rounded-2xl flex items-center justify-center mb-5 transition-all duration-300 bg-gradient-to-br from-gray-100 to-slate-200 text-[var(--el-text-color-secondary)] dark:from-gray-700 dark:to-gray-800 dark:text-[var(--el-text-color-regular)]"
							:class="{
								'!bg-gradient-to-br !from-[var(--el-color-primary)] !to-[var(--el-color-primary-light-3)] !text-white shadow-[0_8px_24px_-4px_rgba(64,158,255,0.4)]':
									selectedMode === mode.value,
							}"
						>
							<el-icon :size="32"><component :is="mode.icon" /></el-icon>
						</div>

						<!-- 标题 -->
						<h3 class="text-lg font-semibold text-[var(--el-text-color-primary)] mb-1 dark:text-[var(--next-color-white)]">
							{{ mode.label }}
						</h3>

						<!-- 副标题 -->
						<p class="text-xs text-[var(--el-color-primary)] font-medium mb-3 tracking-wide">
							{{ mode.subtitle }}
						</p>

						<!-- 描述 -->
						<p class="text-[13px] text-[var(--el-text-color-secondary)] leading-relaxed min-h-[42px] dark:text-[var(--next-text-color-regular)]">
							{{ mode.description }}
						</p>

						<!-- 特性标签 -->
						<div class="flex flex-wrap justify-center gap-2 mt-4">
							<el-tag v-for="tag in mode.tags" :key="tag" size="small" :type="selectedMode === mode.value ? 'primary' : 'info'" effect="plain" round>
								{{ tag }}
							</el-tag>
						</div>
					</div>
				</div>
			</div>
		</div>
	</el-dialog>
</template>

<script setup lang="ts" name="ModeSelectDialog">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { DocumentCopy, ChatDotSquare, Check } from '@element-plus/icons-vue';

const emit = defineEmits(['select']);

const visible = ref(false);
const selectedMode = ref('');

const modes = computed(() => [
	{
		value: '0',
		label: t('knowledgeAiDataset.generalMode'),
		subtitle: t('knowledgeAiDataset.q2aMode'),
		description: t('knowledgeAiDataset.embedQuestionsAndAnswersForDocumentRetrievalAndKnowledgeQuestions'),
		icon: DocumentCopy,
		tags: [t('knowledgeAiDataset.documentRetrieval'), t('knowledgeAiDataset.knowledgeQuestions'), 'RAG'],
	},
	{
		value: '1',
		label: t('knowledgeAiDataset.supportMode'),
		subtitle: t('knowledgeAiDataset.q2qMode'),
		description: t('knowledgeAiDataset.embedOnlyQuestionsForFaqRetrievalAndCustomerSupport'),
		icon: ChatDotSquare,
		tags: [t('knowledgeAiDataset.faqRetrieval'), t('knowledgeAiDataset.customerSupport'), t('knowledgeAiDataset.exactMatching')],
	},
]);

const openDialog = () => {
	visible.value = true;
	selectedMode.value = '';
};

const handleSelect = (mode: string) => {
	selectedMode.value = mode;
	// 短暂延迟后关闭，让用户看到选中效果
	setTimeout(() => {
		visible.value = false;
		emit('select', mode);
	}, 200);
};

defineExpose({
	openDialog,
});
</script>
