<template>
	<div class="layout-padding">
		<div class="layout-padding-auto layout-padding-view">
			<div class="flex h-screen overflow-hidden bg-base-200 dark:bg-base-100">
				<!-- Left sidebar panel container -->
				<div
					:class="[
						'relative shrink-0 bg-base-100 dark:bg-base-200/50 backdrop-blur-sm border-r border-base-300/50 dark:border-base-300/30 transition-all duration-300 ease-in-out',
						isLeftPanelCollapsed ? 'w-16' : 'w-60',
					]"
				>
					<!-- Collapse/Expand button -->
					<button
						@click="toggleLeftPanel"
						class="absolute z-10 transition-all duration-300 border shadow-lg btn btn-ghost btn-sm btn-circle top-14 -right-3 bg-base-100 dark:bg-base-200 border-base-300/50 dark:border-base-300/30 dark:shadow-xl hover:shadow-xl dark:hover:shadow-2xl hover:scale-110 active:scale-95"
						:class="{ 'rotate-180': isLeftPanelCollapsed }"
						:title="isLeftPanelCollapsed ? $t('aiChatUi.expandSidebar') : $t('aiChatUi.collapseSidebar')"
					>
						<svg xmlns="http://www.w3.org/2000/svg" class="w-4 h-4" viewBox="0 0 24 24" fill="none" stroke="currentColor">
							<path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M15 19l-7-7 7-7" />
						</svg>
					</button>

					<!-- Left sidebar content -->
					<div v-show="!isLeftPanelCollapsed" class="h-full">
						<chat-history-sidebar
							:conversation-update="historyConversationUpdate"
							:active-conversation-id="chatWindowRef?.conversationKey || ''"
							:busy="chatWindowRef?.isFinish === false"
							:report-selection-count="reportSelectionCount"
							@conversation-selected="loadMessage"
							@conversation-deleted="(conversationId: string) => chatWindowRef?.removeReportSelectionsByConversation(conversationId)"
							@report-selections-clear="chatWindowRef?.clearReportSelections()"
							@report-create="chatWindowRef?.openReportDrawer()"
						>
							<template #scene="{ disabled }">
								<knowlegeslist :disabled="disabled" @refresh="selectKnowledge" :initial-knowledge-id="selectedKnowledgeId" />
							</template>
						</chat-history-sidebar>
					</div>

					<!-- Collapsed state - icon navigation -->
					<div v-show="isLeftPanelCollapsed" class="flex flex-col items-center py-4 space-y-4">
						<div class="avatar placeholder" v-if="selectedKnowledge?.avatarUrl">
							<div class="flex items-center justify-center w-10 h-10 rounded-full bg-primary text-primary-content">
								<span class="text-xs">AI</span>
							</div>
						</div>
					</div>
				</div>

				<!-- Right chat window -->
				<div class="min-w-0 flex-1 bg-base-100 dark:bg-base-100/95 backdrop-blur-sm">
					<chat-window
						ref="chatWindowRef"
						:flow-id="selectedKnowledge.flowId || ''"
						:show-report-action="false"
						@conversation-updated="refreshChatHistory"
						@report-selection-change="(count: number) => reportSelectionCount = count"
					/>
				</div>
			</div>
		</div>
	</div>
</template>

<script setup lang="ts">
import type { ConversationUpdate, Dataset } from '/@/types/knowledge/chat';
import { defaultWelcomeMessage } from '/@/api/knowledge/chat';
import { useKnowledgeEmitter } from './ts/useKnowledgeEvent';
import { buildCompleteDataset } from './ts/buildDataset';
import knowlegeslist from './components/knowleges.vue';
import ChatWindow from './components/chat-window.vue';
import ChatHistorySidebar from './components/chat-history-sidebar.vue';
import { useRoute } from 'vue-router';
import { ref, watch, nextTick, onBeforeMount } from 'vue';

// Define props
const props = defineProps({
	datasetId: {
		type: String,
		default: '',
	},
	mcpId: {
		type: String,
		default: '',
	},
	skillId: {
		type: String,
		default: '',
	},
	// 新增flowId prop，支持流程编排对话
	flowId: {
		type: String,
		default: '',
	},
});

// Get route to access query parameters
const route = useRoute();

// Selected knowledge
const selectedKnowledgeId = ref('0');
const selectedKnowledge = ref<Dataset>(defaultWelcomeMessage[0]);
const chatWindowRef = ref();
const historyConversationUpdate = ref<ConversationUpdate>();
const reportSelectionCount = ref(0);

// Initialize event emitter
const { emitKnowledgeSelected } = useKnowledgeEmitter();

// Left panel collapse state
const isLeftPanelCollapsed = ref(false);

// Toggle left panel collapse
const toggleLeftPanel = () => {
	isLeftPanelCollapsed.value = !isLeftPanelCollapsed.value;
};

// Load a specific message
const loadMessage = (conversationId: string) => {
	if (chatWindowRef.value) {
		chatWindowRef.value.setConversationId(conversationId);
	}
};

const refreshChatHistory = (conversation: ConversationUpdate) => {
	historyConversationUpdate.value = conversation;
};

// Handle knowledge selection from the sidebar
let sceneRequest = 0;
const selectKnowledge = async (knowledge: Dataset) => {
	const request = ++sceneRequest;
	// 如果传入的 knowledge 已经是完整的（来自 knowleges.vue），直接使用
	// 否则需要重新构建
	let completeDataset: Dataset;

	if (knowledge.welcomeMsg && knowledge.avatarUrl) {
		// 已经是完整数据
		completeDataset = knowledge;
	} else {
		// 需要补充完整信息
		completeDataset = await buildCompleteDataset(knowledge.id, {
			mcpId: knowledge.mcpId,
			skillId: knowledge.skillId,
			flowId: knowledge.flowId,
			dataId: knowledge.dataId,
		});
	}

	if (request !== sceneRequest) return;
	selectedKnowledgeId.value = completeDataset.id;
	selectedKnowledge.value = completeDataset;

	// 发布完整 Dataset
	emitKnowledgeSelected(completeDataset);
};

// Check if there are query parameters to auto-select a knowledge dataset
onBeforeMount(async () => {
	const request = ++sceneRequest;
	let datasetId = '0'; // 默认自由模式
	let enhancementParams: { dataId?: string; mcpId?: string; flowId?: string; skillId?: string } = {};

	// 优先检查 props.datasetId
	if (props.datasetId) {
		datasetId = props.datasetId;
		enhancementParams.mcpId = props.mcpId || '';
		enhancementParams.skillId = props.skillId || '';
		enhancementParams.flowId = props.flowId || '';
	}
	// 其次检查 query 参数
	else if (route.query.datasetId) {
		datasetId = route.query.datasetId as string;
		enhancementParams.dataId = route.query.dataId as string;
		enhancementParams.mcpId = props.mcpId || (route.query.mcpId as string) || '';
		enhancementParams.skillId = props.skillId || (route.query.skillId as string) || '';
		enhancementParams.flowId = route.query.flowId as string;
	}

	// 使用 buildCompleteDataset 构建完整 Dataset（包含 welcomeMsg, avatarUrl 等）
	const completeDataset = await buildCompleteDataset(datasetId, enhancementParams);

	if (request !== sceneRequest) return;
	selectedKnowledgeId.value = completeDataset.id;
	selectedKnowledge.value = completeDataset;

	// 发布完整 Dataset，供所有子组件订阅
	emitKnowledgeSelected(completeDataset);
});

// Reset chat for a new conversation while preserving dataset configuration
const resetChat = () => {
	if (chatWindowRef.value) {
		chatWindowRef.value.setConversationId('');
		// Ensure the chat window is scrolled to the starting position
		nextTick(() => {
			if (chatWindowRef.value) {
				chatWindowRef.value.scrollToBottom();
			}
		});
	}
};

// Watch for changes in the route to handle new chat creation
watch(
	() => route.query._t,
	(newTimestamp, oldTimestamp) => {
		if (newTimestamp && newTimestamp !== oldTimestamp) {
			resetChat();
		}
	}
);
</script>
