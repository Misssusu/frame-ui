<template>
	<div class="mt-4">
		<label for="chat-dataset" class="mb-2 block text-xs text-base-content/60">{{ $t('aiChatUi.aiScene') }}</label>
		<el-select
			:disabled="disabled"
			id="chat-dataset"
			:model-value="initialKnowledgeId"
			class="w-full"
			:aria-label="$t('aiChatUi.aiScene')"
			@change="selectKnowledge"
		>
			<el-option
				v-for="knowledge in scenes"
				:key="knowledge.id"
				:value="String(knowledge.id)"
				:label="knowledge.id === '0' ? $t('aiChatUi.freeChat') : knowledge.name"
			/>
		</el-select>
	</div>
</template>
<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { fetchDataList } from '/@/api/knowledge/aiDataset';
import type { Dataset } from '/@/types/knowledge/chat';
import { defaultWelcomeMessage } from '/@/api/knowledge/chat';

const emit = defineEmits<{ refresh: [knowledge: Dataset] }>();
defineProps<{ initialKnowledgeId: string; disabled?: boolean }>();
const knowledges = ref<Dataset[]>([]);
const scenes = computed(() => {
	const entries = new Map(defaultWelcomeMessage.filter((item) => item.display).map((item) => [String(item.id), item]));
	for (const item of knowledges.value) entries.set(String(item.id), { ...item, id: String(item.id) });
	return [...entries.values()];
});
const selectKnowledge = (id: string) => {
	const knowledge = scenes.value.find((item) => item.id === id);
	if (knowledge) emit('refresh', knowledge);
};
onMounted(async () => {
	try {
		const { data } = await fetchDataList();
		knowledges.value = data || [];
	} catch {
		knowledges.value = [];
	}
});
</script>
