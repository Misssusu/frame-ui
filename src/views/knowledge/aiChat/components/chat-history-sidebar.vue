<template>
	<div class="flex h-full min-h-0 flex-col bg-base-100 p-3">
		<el-button type="primary" plain :icon="Plus" class="w-full" :disabled="deleting" @click="createNewChat">{{
			$t('aiChatUi.newConversation')
		}}</el-button>
		<fieldset class="min-w-0" :disabled="deleting"><slot name="scene" :disabled="deleting" /></fieldset>
		<button v-if="isAiDataChat" class="btn btn-outline btn-sm mt-3" :disabled="reportSelectionCount === 0" @click="emit('report-create')">
			{{ $t('aiChatUi.reportCount', { count: reportSelectionCount }) }}
		</button>
		<div class="mb-2 mt-5 flex items-center justify-between gap-2">
			<span class="text-xs text-base-content/60">{{ $t('aiChatUi.recentConversations') }}</span>
			<el-button
				link
				size="small"
				:icon="batchMode ? undefined : Delete"
				:aria-label="batchMode ? $t('aiChatUi.cancel') : $t('aiChatUi.batchDelete')"
				:title="batchMode ? $t('aiChatUi.cancel') : $t('aiChatUi.batchDelete')"
				:disabled="deleting || busy || loadingHistory || !recentConversations.length"
				@click="toggleBatchMode"
			>
				<span v-if="batchMode">{{ $t('aiChatUi.cancel') }}</span>
			</el-button>
		</div>
		<div v-if="batchMode" class="mb-2 flex items-center justify-between gap-2">
			<label class="flex items-center gap-2 text-xs">
				<input
					type="checkbox"
					class="checkbox checkbox-xs"
					:checked="allSelected"
					:indeterminate="selectedChats.length > 0 && !allSelected"
					:disabled="deleting"
					@change="selectedChats = allSelected ? [] : recentConversations.map((item) => item.conversationId)"
				/>{{ $t('aiChatUi.selectAllChats') }}
			</label>
			<el-button
				type="danger"
				link
				size="small"
				:disabled="deleting || busy || loadingHistory || !selectedChats.length"
				@click="removeChats([...selectedChats])"
			>
				{{ deleting ? $t('aiChatUi.deletingChats') : $t('aiChatUi.deleteChatCount', { count: selectedChats.length }) }}
			</el-button>
		</div>
		<div class="min-h-0 flex-1 space-y-1 overflow-y-auto">
			<p v-if="!recentConversations.length" class="py-8 text-center text-sm text-base-content/60">{{ $t('aiChatUi.noChatHistory') }}</p>
			<div v-for="conversation in recentConversations" :key="conversation.conversationId" class="flex items-center gap-1">
				<input
					v-if="batchMode"
					type="checkbox"
					class="checkbox checkbox-xs"
					:aria-label="$t('aiChatUi.selectChatTitle', { title: conversation.title })"
					:checked="selectedChats.includes(conversation.conversationId)"
					:disabled="deleting"
					@change="toggleSelection(conversation.conversationId)"
				/>
				<button
					class="btn btn-ghost btn-sm min-w-0 flex-1 justify-start flex-nowrap"
					:class="{ 'bg-base-200': activeConversationId === conversation.conversationId }"
					:title="conversation.title"
					:disabled="deleting"
					@click="batchMode ? toggleSelection(conversation.conversationId) : handleConversationClick(conversation)"
				>
					<span class="truncate">{{ conversation.title }}</span>
				</button>
			</div>
		</div>
	</div>
</template>

<script setup lang="ts">
import { i18n } from '/@/i18n';
import { computed, ref, watch } from 'vue';
import { Delete, Plus } from '@element-plus/icons-vue';
import { watchImmediate } from '@vueuse/core';
import { Local } from '/@/utils/storage';
import { useUserInfo } from '/@/stores/userInfo';
import { deleteConversationRecords, fetchConversationRecords, fetchRecentConversationRecords } from '/@/api/knowledge/aiChatRecord';
import { getConversationMessagesFromLocal, stripLocalStorageKeyPrefix } from '../ts/chatStorage';
import { ElMessage, ElMessageBox } from 'element-plus';
import { useKnowledgeListener } from '../ts/useKnowledgeEvent';
import type { ChatMessage, ConversationUpdate } from '/@/types/knowledge/chat';

interface Conversation {
	conversationId: string;
	title: string;
	time?: string;
	datasetId: string;
	source?: 'local' | 'remote';
}

const MAX_CONVERSATIONS = 50;

const props = withDefaults(
	defineProps<{
		conversationUpdate?: ConversationUpdate;
		activeConversationId?: string;
		busy?: boolean;
		reportSelectionCount?: number;
	}>(),
	{
		reportSelectionCount: 0,
	}
);

interface AiChatRecord {
	recordId?: string | number;
	conversationId?: string;
	questionText?: string;
	answerText?: string;
	datasetId?: string | number;
	modelName?: string;
	createTime?: string;
	extDetails?: string | ChatMessage['extDetails'];
}

const getRecordTime = (record: AiChatRecord) => record.createTime || undefined;

const { selectedKnowledge } = useKnowledgeListener();
const knowledgeId = computed(() => selectedKnowledge.value?.id || '0');
const emit = defineEmits(['conversation-selected', 'conversation-deleted', 'report-selections-clear', 'report-create']);
const currentDataId = computed(() => String(selectedKnowledge.value?.dataId || ''));
const isAiDataChat = computed(() => selectedKnowledge.value?.id === '-2' && Boolean(currentDataId.value));
const recentConversations = ref<Conversation[]>([]);
const userId = computed(() => useUserInfo().userInfos?.user?.userId);

const toSortableTime = (time?: string) => {
	if (!time) return 0;
	const ms = new Date(time.replace(/-/g, '/')).getTime();
	return Number.isFinite(ms) ? ms : 0;
};

const getConversationBaseKey = () => `chat-${knowledgeId.value}-${userId.value}`;

const isConversationKeyForCurrentKnowledge = (conversationId: string) => conversationId.startsWith(getConversationBaseKey());

const isConversationForCurrentData = (conversationId: string, messages: ChatMessage[] = []) => {
	if (!isAiDataChat.value) return true;

	const dataId = currentDataId.value;
	const keyMatches = conversationId.includes(`-data-${dataId}-`) || conversationId.endsWith(`-data-${dataId}`);
	return keyMatches || messages.some((message) => String(message.extDetails?.dataId || '') === dataId);
};

const isCurrentKnowledgeConversation = (conversationId: string, datasetId?: string | null) => {
	const matchesKnowledge = isConversationKeyForCurrentKnowledge(conversationId) || (datasetId != null && String(datasetId) === knowledgeId.value);
	if (!matchesKnowledge) return false;

	return isConversationForCurrentData(conversationId, getConversationMessagesFromLocal(conversationId));
};

// 获取当前知识库下所有对话的 localStorage key；兼容远端恢复后不符合本地 key 前缀的旧 conversationId。
const getConversationKeys = () => {
	return Object.keys(localStorage)
		.map(stripLocalStorageKeyPrefix)
		.filter((key) => {
			const messages = getConversationMessagesFromLocal(key);
			const matchesKnowledge =
				isConversationKeyForCurrentKnowledge(key) || messages.some((message) => String(message.datasetId ?? '') === knowledgeId.value);
			return matchesKnowledge && isConversationForCurrentData(key, messages);
		});
};

const loadLocalConversations = () => {
	const conversations: Conversation[] = [];

	for (const key of getConversationKeys()) {
		const messageList = getConversationMessagesFromLocal(key);
		if (!messageList.length) continue;

		const userMessage = messageList.find((m) => m.role === 'user');
		if (!userMessage) continue;

		conversations.push({
			conversationId: key,
			title: userMessage.content,
			time: userMessage.time || undefined,
			datasetId: String(userMessage.datasetId ?? knowledgeId.value),
			source: 'local',
		});
	}

	// 本地历史只截断展示数量，不静默删除 localStorage，避免本地优先策略下丢失旧会话。
	conversations.sort((a, b) => toSortableTime(b.time) - toSortableTime(a.time));

	return conversations.slice(0, MAX_CONVERSATIONS);
};

const buildLocalConversation = (conversationId: string, fallback?: ConversationUpdate): Conversation | null => {
	const messageList = getConversationMessagesFromLocal(conversationId);
	const userMessage = messageList.find((m) => m.role === 'user');
	const title = userMessage?.content || fallback?.title;

	if (!title) return null;

	return {
		conversationId,
		title,
		time: userMessage?.time || fallback?.time || undefined,
		datasetId: String(userMessage?.datasetId ?? fallback?.datasetId ?? knowledgeId.value),
		source: 'local',
	};
};

const upsertLocalConversation = (payload?: ConversationUpdate) => {
	if (!payload?.conversationId) return;
	if (!isCurrentKnowledgeConversation(payload.conversationId, payload.datasetId)) return;

	const conversation = buildLocalConversation(payload.conversationId, payload);
	if (!conversation) return;
	if (!isCurrentKnowledgeConversation(conversation.conversationId, conversation.datasetId)) return;

	// 新消息只补进当前知识库的内存列表，避免切换知识库时把旧会话插入新侧边栏。
	const conversations = [conversation, ...recentConversations.value.filter((conv) => conv.conversationId !== conversation.conversationId)];
	conversations.sort((a, b) => toSortableTime(b.time) - toSortableTime(a.time));
	recentConversations.value = conversations.slice(0, MAX_CONVERSATIONS);
};

const loadRemoteConversations = async () => {
	const { data } = await fetchRecentConversationRecords({
		datasetId: knowledgeId.value,
		size: 50,
	});
	const records: AiChatRecord[] = data || [];
	const grouped = new Map<string, AiChatRecord[]>();

	for (const record of records) {
		if (!record.conversationId) continue;
		if (!isConversationForCurrentData(record.conversationId)) continue;

		const list = grouped.get(record.conversationId) || [];
		list.push(record);
		grouped.set(record.conversationId, list);
	}

	const conversations = Array.from(grouped.entries()).map(([conversationId, list]) => {
		const ordered = [...list].sort((a, b) => toSortableTime(getRecordTime(a)) - toSortableTime(getRecordTime(b)));
		const firstQuestion = ordered.find((record) => record.questionText)?.questionText || i18n.global.t('aiChatUi.newConversation');
		const latest = ordered[ordered.length - 1];

		return {
			conversationId,
			title: firstQuestion,
			time: getRecordTime(latest),
			datasetId: String(latest?.datasetId ?? knowledgeId.value),
			source: 'remote' as const,
		};
	});

	conversations.sort((a, b) => toSortableTime(b.time) - toSortableTime(a.time));
	return conversations.slice(0, MAX_CONVERSATIONS);
};

const loadRecentConversations = async () => {
	if (!userId.value) {
		recentConversations.value = [];
		return;
	}

	const currentKnowledgeId = knowledgeId.value;
	const currentUserId = userId.value;
	const requestedDataId = currentDataId.value;
	const localConversations = loadLocalConversations();
	// 本地有任一会话时完全使用本地列表，只有本地为空才走后台兜底，避免每次进页面都请求远端。
	if (localConversations.length > 0) {
		recentConversations.value = localConversations;
		return;
	}

	try {
		const remoteConversations = await loadRemoteConversations();
		if (currentKnowledgeId !== knowledgeId.value || currentUserId !== userId.value || requestedDataId !== currentDataId.value) return;

		recentConversations.value = remoteConversations;
	} catch {
		if (currentKnowledgeId !== knowledgeId.value || currentUserId !== userId.value || requestedDataId !== currentDataId.value) return;

		recentConversations.value = [];
	}
};

const parseRecordDetails = (value: AiChatRecord['extDetails']): ChatMessage['extDetails'] => {
	try {
		const details = typeof value === 'string' ? JSON.parse(value) : value;
		return details && typeof details === 'object' && !Array.isArray(details) ? details : undefined;
	} catch {
		return undefined;
	}
};

const toChatMessages = (records: AiChatRecord[]): ChatMessage[] => {
	return records.flatMap((record) => {
		const messages: ChatMessage[] = [];
		const time = getRecordTime(record) || null;
		const datasetId = record.datasetId == null ? knowledgeId.value : String(record.datasetId);
		const conversationId = record.conversationId || '';
		const messageKey = record.recordId == null ? undefined : String(record.recordId);

		if (record.questionText) {
			messages.push({
				role: 'user',
				content: record.questionText,
				time,
				datasetId,
				conversationId,
				modelName: record.modelName,
				messageKey: messageKey ? `${messageKey}-q` : undefined,
				extDetails: parseRecordDetails(record.extDetails),
			});
		}

		if (record.answerText) {
			messages.push({
				role: 'assistant',
				content: record.answerText,
				time,
				datasetId,
				conversationId,
				modelName: record.modelName,
				messageKey: messageKey ? `${messageKey}-a` : undefined,
			});
		}

		return messages;
	});
};

const restoreRemoteConversation = async (conversationId: string) => {
	const { data } = await fetchConversationRecords(conversationId);
	const records: AiChatRecord[] = data || [];
	const messages = toChatMessages(records);

	if (!messages.length) return false;

	// 点击远端历史时先恢复到 localStorage，后续聊天窗口仍按本地会话加载。
	Local.set(conversationId, JSON.stringify(messages));
	return true;
};

const loadingHistory = ref(false);
let historyRequest = 0;
const handleConversationClick = async (conversation: Conversation) => {
	const request = ++historyRequest;
	loadingHistory.value = false;
	if (!isConversationForCurrentData(conversation.conversationId, getConversationMessagesFromLocal(conversation.conversationId))) {
		ElMessage.warning(i18n.global.t('aiChatUi.thisConversationDoesNotBelongToTheCurrentDataset'));
		return;
	}

	if (conversation.source === 'remote') {
		loadingHistory.value = true;
		try {
			const restored = await restoreRemoteConversation(conversation.conversationId);
			if (!restored || request !== historyRequest) return;

			recentConversations.value = recentConversations.value.map((item) =>
				item.conversationId === conversation.conversationId ? { ...item, source: 'local' } : item
			);
		} catch {
			ElMessage.error(i18n.global.t('aiChatUi.cannotLoadChatHistory'));
			return;
		} finally {
			if (request === historyRequest) loadingHistory.value = false;
		}
	}

	emit('conversation-selected', conversation.conversationId);
};

const batchMode = ref(false);
const selectedChats = ref<string[]>([]);
const deleting = ref(false);
const allSelected = computed(() => recentConversations.value.length > 0 && selectedChats.value.length === recentConversations.value.length);
const toggleSelection = (id: string) => {
	selectedChats.value = selectedChats.value.includes(id) ? selectedChats.value.filter((value) => value !== id) : [...selectedChats.value, id];
};
const toggleBatchMode = () => {
	batchMode.value = !batchMode.value;
	selectedChats.value = [];
};
const removeChats = async (ids: string[]) => {
	if (!ids.length || deleting.value || props.busy || loadingHistory.value) return;
	deleting.value = true;
	try {
		await ElMessageBox.confirm(i18n.global.t('aiChatUi.deleteChatsConfirm', { count: ids.length }), i18n.global.t('aiChatUi.notice'), {
			confirmButtonText: i18n.global.t('aiChatUi.confirm'),
			cancelButtonText: i18n.global.t('aiChatUi.cancel'),
			type: 'warning',
		});
	} catch {
		deleting.value = false;
		return;
	}
	const failed: string[] = [];
	try {
		for (const id of ids) {
			try {
				await deleteConversationRecords(id);
				Local.remove(id);
				recentConversations.value = recentConversations.value.filter((item) => item.conversationId !== id);
				emit('conversation-deleted', id);
				if (id === props.activeConversationId) emit('conversation-selected', '');
			} catch {
				failed.push(id);
			}
		}
		selectedChats.value = failed;
		if (!failed.length) batchMode.value = false;
		else ElMessage.error(i18n.global.t('aiChatUi.deleteChatsFailed', { count: failed.length }));
	} finally {
		deleting.value = false;
	}
};
const createNewChat = () => {
	historyRequest++;
	loadingHistory.value = false;
	emit('conversation-selected', '');
};
watch([knowledgeId, currentDataId], () => {
	historyRequest++;
	loadingHistory.value = false;
	batchMode.value = false;
	selectedChats.value = [];
});

watch([knowledgeId, currentDataId], loadRecentConversations);
watchImmediate(userId, loadRecentConversations);
watch(
	() => props.conversationUpdate,
	(value) => upsertLocalConversation(value)
);
</script>
