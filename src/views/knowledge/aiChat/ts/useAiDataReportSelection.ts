import { computed, type Ref } from 'vue';
import { useSessionStorage } from '@vueuse/core';
import type { ReportSourceInput } from '/@/api/knowledge/aiDataReport';

export interface ChatReportSelection extends ReportSourceInput {
	conversationId: string;
}

const MAX_SELECTIONS = 20;
const STORAGE_KEY = 'ai-data-report-chat-selections';

export const useAiDataReportSelection = (dataId: Ref<string>) => {
	const baskets = useSessionStorage<Record<string, ChatReportSelection[]>>(STORAGE_KEY, {});
	const selectedSources = computed(() => baskets.value[dataId.value] || []);
	const selectedRecordIds = computed(() => selectedSources.value.map((item) => item.recordId));
	const selectedCount = computed(() => selectedSources.value.length);

	const replaceCurrent = (sources: ChatReportSelection[]) => {
		if (!dataId.value) return;
		baskets.value = {
			...baskets.value,
			[dataId.value]: sources,
		};
	};

	const toggle = (source: ChatReportSelection) => {
		const existing = selectedSources.value;
		const selected = existing.some((item) => item.recordId === source.recordId);
		if (selected) {
			replaceCurrent(existing.filter((item) => item.recordId !== source.recordId));
			return { selected: false, limited: false };
		}
		if (existing.length >= MAX_SELECTIONS) {
			return { selected: false, limited: true };
		}
		replaceCurrent([...existing, source]);
		return { selected: true, limited: false };
	};

	const remove = (recordId?: string) => {
		if (!recordId) return;
		replaceCurrent(selectedSources.value.filter((item) => item.recordId !== recordId));
	};

	const removeConversation = (conversationId: string) => {
		replaceCurrent(selectedSources.value.filter((item) => item.conversationId !== conversationId));
	};

	const clear = () => replaceCurrent([]);

	return {
		selectedSources,
		selectedRecordIds,
		selectedCount,
		toggle,
		remove,
		removeConversation,
		clear,
	};
};
