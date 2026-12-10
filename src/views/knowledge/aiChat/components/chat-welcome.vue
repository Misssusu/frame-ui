<template>
	<div class="flex flex-col justify-center items-center min-h-[40vh] px-4 py-8">
		<div class="max-w-2xl w-full">
			<div class="items-center text-center py-6 px-4">
				<!-- 头像 -->
				<div class="mb-6" v-if="selectedKnowledge?.avatarUrl">
					<div
						class="w-16 h-16 mx-auto rounded-full bg-gradient-to-br from-primary/20 to-primary/10 dark:from-primary/30 dark:to-primary/20 flex items-center justify-center overflow-hidden shadow-lg dark:shadow-primary/10 ring-2 ring-primary/10 dark:ring-primary/20 transition-all duration-300 hover:scale-105"
					>
						<div
							v-if="selectedKnowledge?.avatarUrl?.includes('svg')"
							v-html="selectedKnowledge?.avatarUrl"
							class="flex justify-center items-center w-full h-full"
						/>
						<img
							v-else
							:src="selectedKnowledge?.avatarUrl?.includes('http') ? selectedKnowledge?.avatarUrl : baseURL + selectedKnowledge?.avatarUrl"
							alt="Avatar"
							class="object-cover w-full h-full"
						/>
					</div>
				</div>

				<!-- 欢迎消息 -->
				<div class="w-full mb-8 space-y-3">
					<div v-for="(item, index) in prologueItems" :key="index" class="animate-fadeIn">
						<div v-if="item.type === 'md' && item.str" class="prose prose-sm dark:prose-invert max-w-none">
							<MdRenderer :source="item.str" class="w-full text-base-content/70 dark:text-base-content/80" />
						</div>
					</div>
				</div>

				<!-- 分隔线 -->
				<div v-if="hasQuestions" class="w-full my-8 flex items-center">
					<div class="flex-1 border-t border-base-300/50 dark:border-base-300/30"></div>
					<span class="px-4 text-xs text-base-content/50 font-medium uppercase tracking-wider">{{ $t('aiChatUi.quickStart') }}</span>
					<div class="flex-1 border-t border-base-300/50 dark:border-base-300/30"></div>
				</div>

				<!-- 快速问题 -->
				<div v-if="hasQuestions" :class="['grid gap-3 w-full', questionCount === 1 ? 'grid-cols-1' : 'grid-cols-1 lg:grid-cols-2']">
					<template v-for="(item, index) in prologueItems">
						<button
							v-if="item.type === 'question' && item.str"
							:key="'q-' + index"
							@click="emit('quickProblem', item.str)"
							class="flex items-center gap-3 px-4 py-3 text-left text-sm text-base-content/80 hover:text-base-content bg-base-100 dark:bg-base-200/50 border border-base-300/50 dark:border-base-300/30 hover:border-primary/50 dark:hover:border-primary/40 rounded-xl transition-all duration-200 hover:bg-base-200 dark:hover:bg-base-300/40 hover:shadow-md dark:hover:shadow-primary/10 hover:scale-[1.02] active:scale-[0.98] group backdrop-blur-sm"
						>
							<div
								class="flex-shrink-0 w-8 h-8 rounded-lg bg-primary/10 dark:bg-primary/20 flex items-center justify-center group-hover:bg-primary/20 dark:group-hover:bg-primary/30 transition-colors"
							>
								<svg
									xmlns="http://www.w3.org/2000/svg"
									class="w-4 h-4 text-primary dark:text-primary/90"
									fill="none"
									viewBox="0 0 24 24"
									stroke="currentColor"
									stroke-width="2"
								>
									<path
										stroke-linecap="round"
										stroke-linejoin="round"
										d="M8.228 9c.549-1.165 2.03-2 3.772-2 2.21 0 4 1.343 4 3 0 1.4-1.278 2.575-3.006 2.907-.542.104-.994.54-.994 1.093m0 3h.01M21 12a9 9 0 11-18 0 9 9 0 0118 0z"
									/>
								</svg>
							</div>
							<span class="flex-1 min-w-0 line-clamp-2 font-medium">{{ item.str }}</span>
							<svg
								xmlns="http://www.w3.org/2000/svg"
								class="w-4 h-4 flex-shrink-0 text-base-content/30 group-hover:text-primary group-hover:translate-x-1 transition-all"
								fill="none"
								viewBox="0 0 24 24"
								stroke="currentColor"
								stroke-width="2"
							>
								<path stroke-linecap="round" stroke-linejoin="round" d="M9 5l7 7-7 7" />
							</svg>
						</button>
					</template>
				</div>
			</div>
		</div>
	</div>
</template>

<script setup lang="ts">
import { ref, watch, computed } from 'vue';
import MdRenderer from '/@/components/MdRenderer/MdRenderer.vue';
import type { PrologueItem } from '/@/types/knowledge/chat';
import { parseWelcomeMessage } from '../ts/message';
import { useKnowledgeListener } from '../ts/useKnowledgeEvent';

const props = defineProps({
	prologueList: {
		type: Array as () => PrologueItem[],
		required: true,
	},
});

const { selectedKnowledge } = useKnowledgeListener();
const emit = defineEmits(['quickProblem']);

const prologueItems = ref<PrologueItem[]>([...props.prologueList]);

const hasQuestions = computed(() => {
	return prologueItems.value.some((item) => item.type === 'question' && item.str);
});

const questionCount = computed(() => {
	return prologueItems.value.filter((item) => item.type === 'question' && item.str).length;
});

watch(
	() => selectedKnowledge.value?.welcomeMsg,
	(welcomeMsg) => {
		if (welcomeMsg) {
			prologueItems.value = parseWelcomeMessage(welcomeMsg);
		} else {
			prologueItems.value = [...props.prologueList];
		}
	},
	{ immediate: true }
);
</script>
