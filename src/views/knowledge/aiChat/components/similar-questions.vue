<template>
	<div v-if="shouldShow" class="mt-3">
		<!-- 标题 -->
		<div class="flex items-center gap-2 mb-2 text-sm text-base-content/60">
			<svg xmlns="http://www.w3.org/2000/svg" class="w-4 h-4" fill="none" viewBox="0 0 24 24" stroke="currentColor">
				<path
					stroke-linecap="round"
					stroke-linejoin="round"
					stroke-width="2"
					d="M8.228 9c.549-1.165 2.03-2 3.772-2 2.21 0 4 1.343 4 3 0 1.4-1.278 2.575-3.006 2.907-.542.104-.994.54-.994 1.093m0 3h.01M21 12a9 9 0 11-18 0 9 9 0 0118 0z"
				/>
			</svg>
			<span class="font-medium">{{ $t('aiChatUi.relatedQuestions') }}</span>
		</div>

		<!-- 问题列表 - 垂直排列，简洁样式 -->
		<div class="space-y-2">
			<button
				v-for="(question, index) in questions"
				:key="index"
				@click="handleQuestionClick(question)"
				:disabled="!isFinish"
				class="w-full px-3 py-2 text-sm text-left transition-all duration-200 rounded-lg hover:bg-base-200/40 text-base-content/80 hover:text-base-content group disabled:opacity-50 disabled:cursor-not-allowed disabled:hover:bg-transparent"
			>
				<div class="flex items-start gap-2">
					<span class="transition-transform text-primary group-hover:scale-110">•</span>
					<span class="flex-1 line-clamp-2">{{ question }}</span>
				</div>
			</button>
		</div>
	</div>
</template>

<script setup lang="ts">
import type { SimilarQuestion } from '/@/types/knowledge/chat';

const props = defineProps<{
	questions: SimilarQuestion[];
	status: 'idle' | 'loading' | 'success' | 'error';
	isFinish: boolean;
}>();

const emit = defineEmits<{
	clickQuestion: [question: SimilarQuestion];
}>();

const shouldShow = computed(() => props.questions.length > 0 && props.status === 'success');

const handleQuestionClick = (question: SimilarQuestion) => {
	if (!props.isFinish) return;
	emit('clickQuestion', question);
};
</script>
