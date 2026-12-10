<template>
	<div class="relative flex min-h-0 flex-col flex-1 w-full h-full">
		<!-- 独立操作栏，与消息滚动区域分离 -->
		<div
			v-if="showModelList || showClearButton || (showReportAction && reportDataId)"
			class="chat-toolbar flex min-h-16 shrink-0 flex-wrap items-center justify-end gap-3 px-4 py-3"
		>
			<button
				v-if="showReportAction && reportDataId"
				class="gap-1 border shadow-lg btn btn-sm bg-base-100/80 backdrop-blur-md border-base-300/50"
				:disabled="selectedReportCount === 0"
				:title="
					selectedReportCount === 0
						? $t('aiChatUi.selectQueryResultsToIncludeInTheReportFirst')
						: $t('aiChatUi.reportSelectionHint', { count: selectedReportCount })
				"
				@click="openReportDrawer"
			>
				<svg xmlns="http://www.w3.org/2000/svg" class="w-4 h-4" fill="none" viewBox="0 0 24 24" stroke="currentColor">
					<path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M4 19V9m6 10V5m6 14v-7m4 7H2" /></svg
				>{{ $t('aiChatUi.generateReport') }}<span v-if="selectedReportCount > 0">（{{ selectedReportCount }}）</span>
			</button>

			<div v-if="showModelList || showClearButton" class="flex min-w-0 max-w-full items-center gap-3">
				<!-- 模型选择器 -->
				<ModelList
					v-if="showModelList"
					plain
					short-label
					:modelType="modelType"
					:support-json="supportJson"
					:thinking-only="isThinkingModelOnly"
					@change="handleModelChange"
					class="chat-model-picker !w-auto min-w-0 max-w-[240px]"
				/>

				<!-- 清空对话按钮 -->
				<button
					v-if="showClearButton"
					@click="clearStoreMessageList"
					type="button"
					:aria-label="$t('aiChatUi.clearConversation')"
					class="tooltip tooltip-left flex h-9 w-9 shrink-0 cursor-pointer items-center justify-center rounded-lg border-0 bg-transparent p-0 text-[var(--el-text-color-regular)] shadow-none transition-colors hover:bg-[var(--el-fill-color-light)] hover:text-error focus-visible:outline focus-visible:outline-2 focus-visible:outline-primary/40"
					:data-tip="$t('aiChatUi.clearConversation')"
				>
					<!-- Heroicons trash icon -->
					<svg xmlns="http://www.w3.org/2000/svg" class="w-4 h-4" fill="none" viewBox="0 0 24 24" stroke="currentColor" stroke-width="2">
						<path
							stroke-linecap="round"
							stroke-linejoin="round"
							d="M19 7l-.867 12.142A2 2 0 0116.138 21H7.862a2 2 0 01-1.995-1.858L5 7m5 4v6m4-6v6m1-10V4a1 1 0 00-1-1h-4a1 1 0 00-1 1v3M4 7h16"
						/>
					</svg>
				</button>
			</div>
		</div>

		<!-- 聊天内容区 -->
		<chat-content
			class="!h-auto min-h-0 flex-1"
			:message-list="messageList"
			:prologue-list="prologueList"
			:is-finish="isFinish"
			:role-alias="roleAlias"
			:collapse-states="collapseStates"
			:report-data-id="reportDataId"
			:selected-report-record-ids="selectedReportRecordIds"
			:rag-trace-states="traceStates"
			@quick-problem="quickProblemHandle"
			@copy-text="copyText"
			@regenerate="regenerateText"
			@stop-generate="stopGenerateText"
			@add-message="handleAddMessage"
			@toggle-report-selection="toggleReportSelection"
			@open-rag-trace="openRagTrace"
			ref="chatContentRef"
		/>

		<!-- 流程参数配置区 -->
		<flow-params-config
			:flow-id="props.flowId"
			:flow-start-params="flowStartParams"
			v-model:selected-chat-field="selectedChatField"
			v-model:is-collapsed="isFlowParamsCollapsed"
			@params-change="handleFlowParamsChange"
			ref="flowParamsConfigRef"
		/>

		<!-- 输入区 -->
		<chat-input
			:key="conversationKey"
			ref="chatInputRef"
			:placeholder="placeholder"
			:is-finish="isFinish"
			:is-voice-recording="isVoiceRecording"
			:is-voice-processing="isVoiceProcessing"
			:voice-status-text="voiceStatusText"
			v-model:message-content="messageContent"
			v-model:is-reasoning-mode="isReasoningMode"
			v-model:super-mode="superMode"
			v-model:files="uploadedFiles"
			v-model:images="uploadedImages"
			:vision-enabled="selectedModelVisionEnabled"
			@send-message="sendOrSave"
			@select-skill="selectSkills"
			@open-dialog="openDialog"
			@open-audio="handleVoiceInput"
			@open-mcp="mcpsRef?.openDialog"
		/>

		<!-- 提示词抽屉 -->
		<prompts-dialog ref="promptsRef" @refresh="selectPrompt">
			<template #title>
				<span class="dark:text-gray-200">{{ $t('aiChatUi.prompt') }}</span>
			</template>
		</prompts-dialog>
		<func-dialog :selected-id="functionName" ref="funcsRef" @refresh="selectFunc" />
		<table-dialog :selected-id="dataId" @clear="dataId = ''" ref="tablesRef" @refresh="selectTable" />
		<mcps-dialog :selected-id="mcpId" ref="mcpsRef" @refresh="selectMcps" />
		<skills-dialog :selected-id="skillId" ref="skillsRef" @refresh="selectSkills" />
		<chat-report-drawer
			ref="reportDrawerRef"
			:data-id="reportDataId"
			:dataset-name="selectedKnowledge?.name"
			:model-name="currentModelName"
			:sources="selectedReportSources"
			@submitted="handleReportSubmitted"
		/>
		<rag-trace-drawer v-model="ragTraceDrawerVisible" :state="activeRagTraceState" :answer="activeRagTraceAnswer" />
	</div>
</template>

<script setup lang="ts">
import { i18n } from '/@/i18n';
import { isPreviewMode } from '/@/views/knowledge/utils/previewMock';

import type { ChatMessage, ConversationUpdate, Dataset, FileBase64, SimilarQuestion } from '/@/types/knowledge/chat';
import { AiModelType, isChatThinkingSupported, isChatVisionEnabled } from '/@/utils/aiModel';
import { parseTime } from '/@/utils/formatTime';
import { useUserInfo } from '/@/stores/userInfo';
import commonFunction from '/@/utils/commonFunction';
import { Local, Session } from '/@/utils/storage';
import { useMessage } from '/@/hooks/message';
import { useDebounceFn, useEventSource, useToggle } from '@vueuse/core';
import { useRouter } from 'vue-router';
import { initSseConnection, deleteConversation, getSimilarQuestions } from '/@/api/knowledge/chat';
import { generateConversationKey, withMessageThought, parseWelcomeMessage } from '../ts/message';
import { getConversationMessagesFromLocal } from '../ts/chatStorage';
import ModelList from '/@/components/ModelList/index.vue';
import ChatContent from './chat-content.vue';
import ChatInput from './chat-input.vue';
import FlowParamsConfig from './flow-params-config.vue';
import other from '/@/utils/other';
import { useKnowledgeListener } from '../ts/useKnowledgeEvent';
import { useRealtimeVoiceInput } from '../ts/useRealtimeVoiceInput';
import type { ReportChartOption, ReportRow } from '../ts/reportSelection';
import { normalizeReportRecordId } from '../ts/reportSelection';
import { useAiDataReportSelection } from '../ts/useAiDataReportSelection';
// 导入流程编排相关的API和类型
import { executeFlowSSEWithChat, FlowExecutionCallbacks, getObj } from '/@/api/knowledge/aiFlow';
import { generateUUID } from '/@/utils/other';
import type { RagTraceEvent } from '../ts/ragTrace';
import { useRagTrace } from '../ts/useRagTrace';

const { copyText } = commonFunction();
const { error, warning } = useMessage();
const router = useRouter();
const PromptsDialog = defineAsyncComponent(() => import('./prompts.vue'));
const FuncDialog = defineAsyncComponent(() => import('./functions.vue'));
const TableDialog = defineAsyncComponent(() => import('./tables.vue'));
const McpsDialog = defineAsyncComponent(() => import('./mcps.vue'));
const SkillsDialog = defineAsyncComponent(() => import('./skills.vue'));
const ChatReportDrawer = defineAsyncComponent(() => import('./chat-report-drawer.vue'));
const RagTraceDrawer = defineAsyncComponent(() => import('./rag-trace/RagTraceDrawer.vue'));

interface SkillSelectionPayload {
	skillId: string;
	skillNames: string[];
}

const props = defineProps({
	showClearButton: {
		type: Boolean,
		default: true,
	},
	showModelList: {
		type: Boolean,
		default: true,
	},
	showReportAction: {
		type: Boolean,
		default: false,
	},
	roleAlias: {
		type: Object,
		default: () => ({ user: useUserInfo().userInfos.user.avatar, assistant: i18n.global.t('aiChatUi.aiAssistant'), system: 'System' }),
	},
	functionName: {
		type: String,
		default: '',
	},
	// 流程编排ID
	flowId: {
		type: String,
		default: '',
	},
});

const emit = defineEmits<{
	(e: 'conversation-updated', conversation: ConversationUpdate): void;
	(e: 'report-selection-change', count: number): void;
}>();

const messageContent = ref('');
const placeholder = ref('Your message...');
const placeholderSource = ref<'default' | 'function' | 'mcp'>('default');
const placeholderMcpName = ref('');
const promptsRef = ref();
const funcsRef = ref();
const tablesRef = ref();
const mcpsRef = ref();
const skillsRef = ref();
const reportDrawerRef = ref();
const chatContentRef = ref();
const chatInputRef = ref<InstanceType<typeof ChatInput>>();
const flowParamsConfigRef = ref();
const functionName = ref(props.functionName);
const messageList = ref<ChatMessage[]>([]);
const collapseStates = ref<{ [key: string]: boolean }>({});
const isFinish = ref(true);
const isReasoningMode = ref(false);
const superMode = ref(false);
const uploadedFiles = ref<FileBase64[]>([]);
const uploadedImages = ref<FileBase64[]>([]);
const selectedModelVisionEnabled = ref(false);
const eventSourceRef = ref<{ close: () => void } | null>(null);
const selectedKnowledge = ref<Dataset>({ id: '' });
const dataId = ref('');
const mcpId = ref('');
const skillId = ref('');
const {
	traceStates,
	applyEvent: applyRagTraceEvent,
	complete: completeRagTrace,
	fail: failRagTrace,
	interrupt: interruptRagTrace,
	remove: removeRagTrace,
	clear: clearRagTraces,
} = useRagTrace();
const [ragTraceDrawerVisible, toggleRagTraceDrawer] = useToggle(false);
const activeRagTraceMessageKey = ref('');
const activeRagTraceState = computed(() => traceStates.value[activeRagTraceMessageKey.value]);
const activeRagTraceAnswer = computed(
	() =>
		messageList.value.find((message) => message.role === 'assistant' && String(message.messageKey || '') === activeRagTraceMessageKey.value)
			?.content || ''
);

const openRagTrace = (messageKey: string) => {
	if (!traceStates.value[messageKey]) return;
	activeRagTraceMessageKey.value = messageKey;
	toggleRagTraceDrawer(true);
};

const clearRagTraceSession = () => {
	clearRagTraces();
	activeRagTraceMessageKey.value = '';
	toggleRagTraceDrawer(false);
};
const reportDataId = computed(() => (selectedKnowledge.value?.id === '-2' ? dataId.value : ''));
const {
	selectedSources: selectedReportSources,
	selectedRecordIds: selectedReportRecordIds,
	selectedCount: selectedReportCount,
	toggle: toggleSelectedReportSource,
	remove: removeSelectedReportSource,
	removeConversation: removeReportSelectionsByConversation,
	clear: clearReportSelections,
} = useAiDataReportSelection(reportDataId);

interface ReportSelectionPayload {
	message: ChatMessage;
	recordId: string;
	rows: ReportRow[];
	chartType?: string;
	chartOption?: ReportChartOption;
}

const findQuestionForAnswer = (answer: ChatMessage) => {
	const answerIndex = messageList.value.indexOf(answer);
	for (let index = answerIndex - 1; index >= 0; index -= 1) {
		if (messageList.value[index]?.role === 'user') return messageList.value[index];
	}
	return undefined;
};

const toggleReportSelection = (payload: ReportSelectionPayload) => {
	const question = findQuestionForAnswer(payload.message);
	if (!question || !reportDataId.value) return;
	if (String(question.extDetails?.dataId || '') !== reportDataId.value) {
		warning(i18n.global.t('aiChatUi.thisQueryResultDoesNotBelongToTheCurrent'));
		return;
	}
	const result = toggleSelectedReportSource({
		conversationId: payload.message.conversationId || question.conversationId || conversationKey.value,
		recordId: payload.recordId,
		question: question.content,
		answer: payload.message.content,
		chartType: payload.chartType,
		chartOption: payload.chartOption,
		createTime: payload.message.time || question.time || undefined,
		rows: payload.rows,
	});
	if (result.limited) warning(i18n.global.t('aiChatUi.selectNoMoreThan20QueryResults'));
};

const openReportDrawer = () => {
	if (selectedReportCount.value === 0) return;
	reportDrawerRef.value?.open();
};

const handleReportSubmitted = () => {
	clearReportSelections();
	router.push({
		path: '/knowledge/aiDataReport/index',
		query: { dataId: reportDataId.value },
	});
};

watch(selectedReportCount, (count) => emit('report-selection-change', count), { immediate: true });
// 根据知识库ID生成会话key
const conversationKey = ref('');
// 流程开始节点参数配置
const flowStartParams = ref<any[]>([]);
// 对话字段映射 - 存储选择的对话字段名称
const selectedChatField = ref<string>('');
// 流程参数配置区折叠状态
const isFlowParamsCollapsed = ref(false);
// 当前选中的模型名称
const currentModelName = ref<string>('');

interface ChatStreamContext {
	id: number;
	conversationKey: string;
	messageIndex: number;
	knowledgeId: string;
	cleanup?: () => void;
}

let streamContextSeq = 0;
const activeStreamContext = ref<ChatStreamContext | null>(null);
const similarQuestionsPollingTimers = new Map<string, ReturnType<typeof window.setInterval>>();
const similarQuestionsPollingAttempts = new Map<string, number>();
const SIMILAR_QUESTIONS_POLL_LIMIT = 10;

const shouldPollSimilarQuestionsByDataset = (datasetId?: string | null) => {
	const normalizedDatasetId = String(datasetId ?? '');
	const numericDatasetId = Number(normalizedDatasetId);
	return normalizedDatasetId === '-2' || (Number.isInteger(numericDatasetId) && numericDatasetId > 0);
};

const normalizeSimilarQuestions = (questions: unknown): SimilarQuestion[] => {
	if (!Array.isArray(questions)) return [];

	return questions
		.map((question) => {
			if (typeof question === 'string') return question;
			if (question && typeof question === 'object' && 'text' in question) {
				const text = (question as { text?: unknown }).text;
				return typeof text === 'string' ? text : '';
			}
			return '';
		})
		.filter(Boolean)
		.slice(0, 5);
};

const createChatStreamContext = (messageIndex: number): ChatStreamContext => {
	const context = {
		id: ++streamContextSeq,
		conversationKey: conversationKey.value,
		messageIndex,
		knowledgeId: selectedKnowledge.value?.id || '0',
	};

	activeStreamContext.value = context;
	return context;
};

const isActiveChatStream = (context?: ChatStreamContext) => {
	if (!context) return true;

	return (
		activeStreamContext.value?.id === context.id &&
		conversationKey.value === context.conversationKey &&
		messageList.value[context.messageIndex]?.role === 'assistant'
	);
};

const finishChatStream = (context?: ChatStreamContext) => {
	if (!isActiveChatStream(context)) return false;

	if (!context || activeStreamContext.value?.id === context.id) {
		activeStreamContext.value = null;
	}

	eventSourceRef.value = null;
	isFinish.value = true;
	return true;
};

const getSimilarQuestionsTargetMessage = (messageKey: string, streamContext: ChatStreamContext) => {
	if (conversationKey.value !== streamContext.conversationKey) return null;

	const contextMessage = messageList.value[streamContext.messageIndex];
	if (
		contextMessage?.role === 'assistant' &&
		contextMessage.messageKey === messageKey &&
		shouldPollSimilarQuestionsByDataset(contextMessage.datasetId)
	) {
		return contextMessage;
	}

	return (
		messageList.value.find(
			(item) => item.role === 'assistant' && item.messageKey === messageKey && shouldPollSimilarQuestionsByDataset(item.datasetId)
		) || null
	);
};

const updateSimilarQuestions = (
	messageKey: string,
	streamContext: ChatStreamContext,
	questions: SimilarQuestion[],
	status: ChatMessage['similarStatus']
) => {
	const targetMessage = getSimilarQuestionsTargetMessage(messageKey, streamContext);
	if (!targetMessage) return false;

	targetMessage.similarQuestions = questions;
	targetMessage.similarStatus = status;
	Local.set(streamContext.conversationKey, JSON.stringify(messageList.value));
	return true;
};

const stopSimilarQuestionsPolling = (messageKey?: string) => {
	if (messageKey) {
		const timer = similarQuestionsPollingTimers.get(messageKey);
		if (timer) {
			window.clearInterval(timer);
		}
		similarQuestionsPollingTimers.delete(messageKey);
		similarQuestionsPollingAttempts.delete(messageKey);
		return;
	}

	similarQuestionsPollingTimers.forEach((timer) => window.clearInterval(timer));
	similarQuestionsPollingTimers.clear();
	similarQuestionsPollingAttempts.clear();
};

const fetchSimilarQuestions = async (messageKey: string, streamContext: ChatStreamContext) => {
	try {
		const { data } = await getSimilarQuestions(messageKey);
		const questions = normalizeSimilarQuestions(data);
		if (questions.length > 0) {
			updateSimilarQuestions(messageKey, streamContext, questions, 'success');
			stopSimilarQuestionsPolling(messageKey);
			return;
		}
	} catch (error) {
		// 相似问题生成可能仍在进行中，失败先按轮询次数兜底。
	}

	const attempts = (similarQuestionsPollingAttempts.get(messageKey) || 0) + 1;
	similarQuestionsPollingAttempts.set(messageKey, attempts);
	if (attempts >= SIMILAR_QUESTIONS_POLL_LIMIT) {
		updateSimilarQuestions(messageKey, streamContext, [], 'error');
		stopSimilarQuestionsPolling(messageKey);
	}
};

const startSimilarQuestionsPolling = (messageKey: string, streamContext: ChatStreamContext) => {
	const targetMessage = getSimilarQuestionsTargetMessage(messageKey, streamContext);
	if (!targetMessage || !shouldPollSimilarQuestionsByDataset(targetMessage.datasetId)) return;
	if (targetMessage.similarStatus === 'success' && targetMessage.similarQuestions?.length) return;

	updateSimilarQuestions(messageKey, streamContext, [], 'loading');
	if (similarQuestionsPollingTimers.has(messageKey)) return;

	similarQuestionsPollingAttempts.set(messageKey, 0);
	const timer = window.setInterval(() => {
		void fetchSimilarQuestions(messageKey, streamContext);
	}, 2000);
	similarQuestionsPollingTimers.set(messageKey, timer);
	void fetchSimilarQuestions(messageKey, streamContext);
};

const stopGenerateText = async () => {
	try {
		const currentContext = activeStreamContext.value;
		const currentMessageKey = currentContext ? messageList.value[currentContext.messageIndex]?.messageKey : undefined;
		activeStreamContext.value = null;
		streamContextSeq += 1;

		stopSimilarQuestionsPolling();
		currentContext?.cleanup?.();
		eventSourceRef.value?.close();
		eventSourceRef.value = null;
		interruptRagTrace(currentMessageKey);
	} finally {
		isFinish.value = true;
	}
};

const { isVoiceRecording, isVoiceProcessing, voiceStatusText, handleVoiceButtonClick, cleanupRealtimeVoice } = useRealtimeVoiceInput({
	getInput: () => messageContent.value,
	setInput: (value) => {
		messageContent.value = value;
	},
	onError(message) {
		error(message);
	},
	onAutoStop(message) {
		warning(message);
	},
});

const handleVoiceInput = async (inputText?: string) => {
	const latestInput = typeof inputText === 'string' ? inputText : messageContent.value;

	if (latestInput !== messageContent.value) {
		messageContent.value = latestInput;
	}

	await handleVoiceButtonClick(latestInput);
};

const clearPendingAttachments = () => {
	uploadedFiles.value = [];
	uploadedImages.value = [];
	chatInputRef.value?.clearAttachmentStatus();
};

// 使用 EventBus 监听完整的 knowledge 数据
const { selectedKnowledge: eventKnowledge } = useKnowledgeListener();

const getDefaultPlaceholder = () => selectedKnowledge.value.placeholder || i18n.global.t('aiChatUi.enterYourQuestion');

const getSelectedSkillIds = () => {
	return skillId.value
		.split(',')
		.map((item) => item.trim())
		.filter(Boolean);
};

const syncSkillsPlaceholder = (selectedCount = getSelectedSkillIds().length) => {
	placeholderSource.value = 'default';
	if (selectedKnowledge.value?.id !== '-10') {
		placeholder.value = getDefaultPlaceholder();
		return;
	}

	placeholder.value =
		selectedCount > 0 ? i18n.global.t('aiChatUi.skillsPreactivatedP0EnterYourTask', { p0: selectedCount }) : getDefaultPlaceholder();
};

// Refresh only UI-generated placeholders. A business function's prompt remains unchanged.
watch([() => i18n.global.locale.value, () => selectedKnowledge.value.placeholder], () => {
	if (placeholderSource.value === 'mcp') {
		placeholder.value = i18n.global.t('aiChatUi.useMCPP0', { p0: placeholderMcpName.value });
	} else if (placeholderSource.value === 'default') {
		syncSkillsPlaceholder();
	}
});

// 监听 EventBus 传来的完整 knowledge（入口已构建好，无需再调用 API）
watch(
	() => eventKnowledge.value,
	async (newKnowledge) => {
		if (newKnowledge && newKnowledge.id) {
			await stopGenerateText();
			await cleanupRealtimeVoice();
			clearRagTraceSession();
			clearPendingAttachments();
			// 直接使用入口传来的完整 Dataset
			selectedKnowledge.value = newKnowledge;
			if (isPreviewMode && newKnowledge.id === '-10') superMode.value = true;
			dataId.value = newKnowledge.dataId || '';
			mcpId.value = newKnowledge.mcpId || '';
			skillId.value = newKnowledge.skillId || '';
			// 更新会话key
			conversationKey.value = generateConversationKey(newKnowledge.id, false, mcpId.value, dataId.value);
			// 场景切换进入新会话，历史记录从左侧选择。
			syncSkillsPlaceholder();
			messageContent.value = '';
			messageList.value = [];
		}
	},
	{ immediate: true }
);

const modelType = computed<AiModelType[]>(() => {
	switch (selectedKnowledge.value?.id) {
		case '-3':
			return [AiModelType.Image];
		case '-7':
			return [AiModelType.Chat];
		default:
			return [AiModelType.Chat];
	}
});

const isThinkingModelOnly = computed(() => selectedKnowledge.value?.id === '-7');

const selectedAiModelStorageKey = computed(() => {
	const suffix = isThinkingModelOnly.value ? ':thinking' : '';
	return `selectedAiModel:${modelType.value.join('-')}${suffix}`;
});

const supportJson = computed(() => {
	return selectedKnowledge.value?.id === '-2' || selectedKnowledge.value?.id === '-6';
});

/**
 * 从流程定义中解析开始节点的参数配置
 * @param {string} flowId - 流程ID
 * @returns {Promise<any[]>} 开始节点的参数配置
 */
const loadFlowStartParams = async (flowId: string): Promise<any[]> => {
	try {
		const { data } = await getObj(flowId);
		if (data) {
			selectedKnowledge.value.welcomeMsg = data.description;
			selectedKnowledge.value.avatarUrl = `<svg t="1721410000000" class="w-12 h-12 rounded-full" viewBox="0 0 1024 1024" version="1.1" xmlns="http://www.w3.org/2000/svg" p-id="1025" width="256" height="256"><path d="M512 1024C230.4 1024 0 793.6 0 512S230.4 0 512 0s512 230.4 512 512-230.4 512-512 512z m0-928c-204.8 0-368 163.2-368 368s163.2 368 368 368 368-163.2 368-368-163.2-368-368-368z" fill="#000000" p-id="1026"></path><path d="M768 512a256 256 0 1 1-512 0 256 256 0 0 1 512 0z" fill="#000000" p-id="1027"></path></svg>`;
			const dsl = JSON.parse(data.dsl);
			// 查找开始节点
			const startNode = dsl.nodes?.find((node: any) => node.type === 'start');
			if (startNode && startNode.outputParams) {
				// 返回开始节点的输出参数作为流程的输入参数
				return startNode.outputParams.map((param: any) => ({
					...param,
					value: '', // 初始化值为空
				}));
			}
		}
		return [];
	} catch (error) {
		// eslint-disable-next-line no-console
		console.error(i18n.global.t('aiChatUi.cannotLoadWorkflowParameters'), error);
		return [];
	}
};

// 处理模型切换
const handleModelChange = (model: any) => {
	currentModelName.value = model?.name || '';
	selectedModelVisionEnabled.value = isChatVisionEnabled(model?.extData);
	if (!selectedModelVisionEnabled.value && uploadedImages.value.length > 0) {
		uploadedImages.value = [];
		warning(i18n.global.t('aiChatUi.theCurrentModelDoesNotSupportVisionPendingImages'));
	}
};

onMounted(async () => {
	// 如果有流程ID，加载流程参数配置
	if (props.flowId) {
		flowStartParams.value = await loadFlowStartParams(props.flowId);
	}

	// 初始化当前模型名称
	const selectedModel = Local.get(selectedAiModelStorageKey.value);
	if (selectedModel && selectedModel.name) {
		currentModelName.value = selectedModel.name;
	}
	selectedModelVisionEnabled.value = isChatVisionEnabled(selectedModel?.extData);
});

const loadMessageHistory = () => {
	syncSkillsPlaceholder();
	const storedMessages = getConversationMessagesFromLocal(conversationKey.value);
	const messages = [...storedMessages];

	while (isUnfinishedAssistantMessage(messages[messages.length - 1])) {
		messages.pop();
	}

	messageList.value = messages;
	// 会话选择以最后一条用户消息为准，旧记录缺失字段时清空，避免沿用上一会话。
	const lastQuestion = [...messages].reverse().find((message) => message.role === 'user');
	const details = lastQuestion?.extDetails;
	dataId.value = String(details?.dataId ?? '');
	mcpId.value = String(details?.mcpId ?? '');
	skillId.value = String(details?.skillId ?? '');
	functionName.value = String(details?.funcName ?? '');
	superMode.value = lastQuestion ? String(lastQuestion.datasetId) === '-12' : isPreviewMode && selectedKnowledge.value.id === '-10';
	syncSkillsPlaceholder();
	if (messages.length !== storedMessages.length) {
		Local.set(conversationKey.value, JSON.stringify(messages));
	}
};

const isUnfinishedAssistantMessage = (message?: ChatMessage) => {
	// 仅清理历史恢复时残留的空 assistant 占位；引用资料、相似问题、extDetails 不是可单独渲染的回答主体。
	return (
		message?.role === 'assistant' &&
		!message.content &&
		!message.reasoning_content &&
		!message.agentQuestions?.length &&
		!message.toolInfo &&
		!message.toolInfoList?.length &&
		!message.confirmForm &&
		!message.chartId &&
		!message.infographicSyntax &&
		!message.agentInfo
	);
};

const applyConversationId = async (nextConversationId?: string) => {
	await cleanupRealtimeVoice();
	await stopGenerateText();
	clearRagTraceSession();

	clearPendingAttachments();
	messageContent.value = '';

	if (!nextConversationId) {
		if (isPreviewMode && selectedKnowledge.value.id === '-10') superMode.value = true;
		conversationKey.value = generateConversationKey(selectedKnowledge.value.id, false, mcpId.value, dataId.value);
		messageList.value = [];
	} else {
		conversationKey.value = nextConversationId;
		loadMessageHistory();
	}

	isFinish.value = true;
	syncSkillsPlaceholder();
};

// 当知识库通过EventBus变更时，已在上方watch中处理，无需额外监听props

// 当流程ID变更时，重新加载流程参数配置
watch(
	() => props.flowId,
	async (newFlowId) => {
		if (newFlowId) {
			flowStartParams.value = await loadFlowStartParams(newFlowId);
			// 如果加载了参数，默认展开配置区
			if (flowStartParams.value.length > 0) {
				isFlowParamsCollapsed.value = false;
			}
			// 如果有参数且没有选择对话字段，自动选择第一个适合的参数作为对话字段
			if (flowStartParams.value.length > 0 && !selectedChatField.value) {
				// 优先选择名称包含 prompt、message、input、content 的参数
				const preferredField = flowStartParams.value.find((param) => /prompt|message|input|content|text/i.test(param.name));
				if (preferredField) {
					selectedChatField.value = preferredField.name;
				} else {
					// 如果没有找到优先字段，选择第一个字符串类型的参数
					const firstStringField = flowStartParams.value.find((param) => param.inputType === 'input' || param.inputType === 'textarea');
					if (firstStringField) {
						selectedChatField.value = firstStringField.name;
					}
				}
			}
		} else {
			flowStartParams.value = [];
			selectedChatField.value = '';
		}
	},
	{ immediate: true }
);

// Watch for changes in the functionName prop
watch(
	() => props.functionName,
	(newValue) => {
		if (newValue) {
			functionName.value = newValue;
		}
	}
);

// Define a debounced scroll function to prevent too many scroll events
const debouncedScrollToBottom = useDebounceFn(() => {
	if (chatContentRef.value && isFinish.value === false) {
		// Only scroll when actively generating messages
		chatContentRef.value.scrollToBottom(false);
	}
}, 300); // Increase debounce time to reduce update frequency

// 流程编排对话方法
const sendFlowChatMessage = async (content: string, streamContext: ChatStreamContext) => {
	try {
		// 生成conversationId（如果没有的话）
		let flowConversationId = conversationKey.value;
		if (!flowConversationId || flowConversationId === 'default') {
			flowConversationId = generateUUID();
		}

		// 动态构建执行参数，基于流程开始节点的参数配置
		const executeParams: Record<string, any> = {};

		if (flowStartParams.value && flowStartParams.value.length > 0) {
			// 根据参数配置构建执行参数
			flowStartParams.value.forEach((param: any) => {
				if (param.name === selectedChatField.value) {
					// 对话字段使用用户输入的内容
					executeParams[param.name] = content;
				} else {
					// 其他类型的参数使用配置的值或空值
					executeParams[param.name] = param.value || '';
				}
			});
		} else {
			// 兜底：如果没有参数配置，使用默认的 prompt 参数
			executeParams.prompt = content;
		}

		// 添加流式消息占位符的索引
		const aiMessageIndex = streamContext.messageIndex;

		// 定义SSE回调
		const callbacks: FlowExecutionCallbacks = {
			onChatMessage: (content: string, isComplete: boolean) => {
				if (!isActiveChatStream(streamContext)) return;

				// 实时更新消息内容
				const currentMessage = messageList.value[aiMessageIndex];
				if (currentMessage && currentMessage.role === 'assistant') {
					nextTick(() => {
						if (!isActiveChatStream(streamContext)) return;

						// 累积拼接消息内容，而不是替换
						currentMessage.content = (currentMessage.content || '') + content;
						// @ts-ignore - 添加流式标识
						currentMessage.stream = !isComplete;
						// 保存到本地存储
						Local.set(streamContext.conversationKey, JSON.stringify(messageList.value));
					});
				}

				// 滚动到底部
				debouncedScrollToBottom();
			},
			onComplete: () => undefined,
			onError: (error: string) => {
				if (!finishChatStream(streamContext)) return;
				useMessage().error(error || i18n.global.t('aiChatUi.workflowExecutionFailed'));
			},
		};

		// 执行流程SSE聊天
		const flowRequest = executeFlowSSEWithChat(
			{
				id: props.flowId,
				conversationId: flowConversationId,
				params: executeParams,
				envs: {},
			},
			callbacks
		);
		streamContext.cleanup = flowRequest.cleanup;
		const chatResult = await flowRequest;

		if (!isActiveChatStream(streamContext)) return;

		// 处理最终结果
		nextTick(() => {
			if (!isActiveChatStream(streamContext)) return;

			const currentMessage = messageList.value[aiMessageIndex];
			if (currentMessage && currentMessage.role === 'assistant') {
				if (chatResult.chatMessage && !currentMessage.content) {
					currentMessage.content = chatResult.chatMessage;
				}
				// @ts-ignore - 流程执行结果
				currentMessage.result = chatResult.result;
				// @ts-ignore - 流式完成标识
				currentMessage.stream = false;
				currentMessage.time = parseTime(new Date());

				// 保存到本地存储
				Local.set(streamContext.conversationKey, JSON.stringify(messageList.value));
				finishChatStream(streamContext);
			}
		});
	} catch (error: any) {
		if (!isActiveChatStream(streamContext)) return;

		// 更新错误消息
		const aiMessageIndex = streamContext.messageIndex;
		const currentMessage = messageList.value[aiMessageIndex];
		if (currentMessage && currentMessage.role === 'assistant') {
			currentMessage.content = i18n.global.t('aiChatUi.executionFailedP0', { p0: error.message || i18n.global.t('aiChatUi.unknownError') });
			// @ts-ignore - 流式完成标识
			currentMessage.stream = false;
			currentMessage.time = parseTime(new Date());

			// 保存到本地存储
			Local.set(streamContext.conversationKey, JSON.stringify(messageList.value));
		}

		finishChatStream(streamContext);
		useMessage().error(error.message || i18n.global.t('aiChatUi.workflowExecutionFailed'));
	}
};

const warnIfAttachmentBusy = () => {
	if (chatInputRef.value?.isParsingFile) {
		warning(i18n.global.t('aiChatUi.attachmentParsing'));
		return true;
	}
	if (!chatInputRef.value?.isUploadingPaste) return false;
	warning(i18n.global.t('aiChatUi.uploadingAttachments'));
	return true;
};

const sendChatMessage = async (content: string = messageContent.value) => {
	if (isVoiceRecording.value) {
		await cleanupRealtimeVoice();
		content = messageContent.value;
	}
	if (warnIfAttachmentBusy()) return;

	const selectedModel = Local.get(selectedAiModelStorageKey.value);
	if (isThinkingModelOnly.value && (selectedModel?.modelType !== AiModelType.Chat || !isChatThinkingSupported(selectedModel?.provider))) {
		warning(i18n.global.t('aiChatUi.selectAChatModelThatSupportsReasoningFirst'));
		return;
	}

	isFinish.value = false;

	const requestMessage: ChatMessage = {
		modelName: selectedModel?.name,
		conversationId: conversationKey.value,
		role: 'user',
		content,
		time: parseTime(new Date()),
		datasetId: (() => {
			const currentId = selectedKnowledge.value?.id;
			if (currentId === '-10' && superMode.value) {
				return '-12';
			}
			return currentId ?? '0';
		})(),
		extDetails: {
			// @ts-ignore - 使用可能存在的知识库dataId或者本地dataId
			dataId: dataId.value,
			funcName: functionName.value,
			mcpId: mcpId.value,
			skillId: skillId.value,
			files: uploadedFiles.value.length > 0 ? uploadedFiles.value : undefined,
			images: uploadedImages.value.length > 0 ? uploadedImages.value : undefined,
			ragTraceRequested: (() => {
				const knowledgeId = Number(selectedKnowledge.value?.id);
				return Number.isInteger(knowledgeId) && knowledgeId > 0;
			})(),
		},
		websearch: isReasoningMode.value && (selectedKnowledge.value?.id === '-7' || selectedKnowledge.value?.id === '0'),
	};

	try {
		// 通用逻辑：添加用户消息并准备助手响应
		const addMessagesAndPrepareResponse = (requestMessage: ChatMessage) => {
			messageList.value.push(requestMessage);
			clearMessageContent();
			clearPendingAttachments();
			messageList.value.push({
				role: 'assistant',
				content: '',
				messageKey: requestMessage.messageKey,
				conversationId: requestMessage.conversationId,
				datasetId: requestMessage.datasetId,
				extDetails: requestMessage.extDetails,
				// @ts-ignore
				_startThinkTime: Date.now(),
				// 新增：相似问题初始状态
				similarQuestions: [],
				similarStatus: 'loading',
			});
			const streamContext = createChatStreamContext(messageList.value.length - 1);
			emit('conversation-updated', {
				conversationId: streamContext.conversationKey,
				title: requestMessage.content,
				time: requestMessage.time,
				datasetId: requestMessage.datasetId,
			});

			nextTick(() => {
				debouncedScrollToBottom();
			});

			return streamContext;
		};

		if (props.flowId) {
			// 流程编排对话
			const streamContext = addMessagesAndPrepareResponse(requestMessage);
			await sendFlowChatMessage(content, streamContext);
		} else {
			// 使用原有的普通聊天方式
			const { data } = await initSseConnection(requestMessage);
			requestMessage.messageKey = data;
			const streamContext = addMessagesAndPrepareResponse(requestMessage);
			sseMessageSend(data, streamContext);
		}
	} catch (error: any) {
		if (activeStreamContext.value) {
			appendLastMessageContent(
				{
					get message() {
						return i18n.global.t('aiChatUi.networkRequestTimedOutTryAgainLater');
					},
				},
				activeStreamContext.value
			);
		} else {
			useMessage().error(i18n.global.t('aiChatUi.networkRequestTimedOutTryAgainLater'));
		}
		isFinish.value = true;
	}
};

/**
 * 从会话存储中获取访问令牌
 * @returns {string} 访问令牌
 */
const token = computed(() => {
	return Session.getToken();
});

const tenant = computed(() => {
	return Session.getTenant();
});

/**
 * 创建websocket 链接
 */
const sseMessageSend = (messageKey: string, streamContext: ChatStreamContext) => {
	// baseURL
	const { eventSource, error, close } = useEventSource(
		`${baseURL}${other.adaptationUrl('/knowledge/chat/msg/list')}?access_token=${token.value}&TENANT-ID=${tenant.value}&key=${messageKey}`,
		[],
		// 错误时主动关闭，避免原生 EventSource 自动重连导致 msg/list 重复请求。
		{ autoReconnect: false }
	);

	const failStream = (message: string) => {
		if (!isActiveChatStream(streamContext)) return;
		close();
		failRagTrace(messageKey);
		stopSimilarQuestionsPolling(messageKey);
		appendLastMessageContent({ message, finish: true, skipSimilarPolling: true }, streamContext);
		const lastMessage = messageList.value[streamContext.messageIndex];
		if (lastMessage?.similarStatus === 'loading') {
			lastMessage.similarStatus = 'error';
			lastMessage.similarQuestions = [];
		}
		finishChatStream(streamContext);
		Local.set(streamContext.conversationKey, JSON.stringify(messageList.value));
	};

	try {
		eventSourceRef.value = { close };
		streamContext.cleanup = close;
		if (!error.value) {
			let lastScrollTime = 0; // Track last scroll time

			eventSource.value?.addEventListener('message', (result) => {
				if (!isActiveChatStream(streamContext)) return;

				let resultData;
				try {
					resultData = JSON.parse(result.data);
				} catch {
					failStream(i18n.global.t('aiChatUi.invalidResponseDataTryAgain'));
					return;
				}
				if (!resultData || typeof resultData !== 'object') {
					failStream(i18n.global.t('aiChatUi.invalidResponseDataTryAgain'));
					return;
				}
				// 全局异常处理可能返回 R.failed，而非聊天消息 DTO。
				if (resultData.code != null && Number(resultData.code) !== 0) {
					failStream(resultData.msg || i18n.global.t('aiChatUi.cannotAnswerTryAgain'));
					return;
				}
				if (resultData.traceEvent) {
					applyRagTraceEvent(String(messageKey), resultData.traceEvent as RagTraceEvent);
					// 这些阶段失败会终止 RAG；WEB_SEARCH_FALLBACK 失败仍可能返回兜底答案。
					if (
						resultData.traceEvent.status === 'FAILED' &&
						['QUERY_EMBEDDING', 'STANDARD_RETRIEVAL', 'PRIMARY_RETRIEVAL', 'SYNONYM_EXPANSION', 'SYNONYM_RETRIEVAL', 'LLM_GENERATION'].includes(
							resultData.traceEvent.stage
						)
					) {
						failStream(resultData.traceEvent.error?.message || i18n.global.t('aiChatUi.cannotAnswerFromTheKnowledgeBaseTryAgain'));
						return;
					}
					const isTraceOnlyEvent =
						!resultData.message &&
						!resultData.reasoningContent &&
						!resultData.path &&
						!resultData.chartId &&
						!resultData.chartType &&
						!resultData.toolInfo &&
						!resultData.agentInfo &&
						!resultData.confirmForm &&
						!resultData.functionName &&
						!resultData.infographicSyntax &&
						!resultData.finish;
					if (isTraceOnlyEvent) return;
				}
				if (eventSource.value?.OPEN && resultData.message === '[DONE]') {
					completeRagTrace(messageKey);
					close();

					// 兜底处理：如果相似问题还在loading状态，设置为error
					const lastMessage = messageList.value[streamContext.messageIndex];
					if (lastMessage && shouldPollSimilarQuestionsByDataset(lastMessage.datasetId)) {
						startSimilarQuestionsPolling(messageKey, streamContext);
					} else if (lastMessage?.similarStatus === 'loading') {
						lastMessage.similarStatus = 'error';
						lastMessage.similarQuestions = [];
					}

					Local.set(streamContext.conversationKey, JSON.stringify(messageList.value));
					finishChatStream(streamContext);
					return;
				}

				if (eventSource.value?.OPEN && resultData.message !== 'pong') {
					appendLastMessageContent(resultData, streamContext);

					// Only trigger scroll if enough time has passed (throttle scrolling)
					const now = Date.now();
					if (now - lastScrollTime > 500) {
						lastScrollTime = now;
						debouncedScrollToBottom();
					}
				}
			});

			// 添加错误处理监听器
			eventSource.value?.addEventListener('error', () => {
				failStream(i18n.global.t('aiChatUi.connectionClosedTryAgain'));
			});
		} else {
			failStream(i18n.global.t('aiChatUi.networkRequestTimedOutTryAgainLater'));
		}
	} catch (e) {
		failStream(i18n.global.t('aiChatUi.networkRequestTimedOutTryAgainLater'));
	}
};

const appendLastMessageContent = (result: any, streamContext?: ChatStreamContext | null) => {
	if (streamContext && !isActiveChatStream(streamContext)) return;
	if (messageList.value.length === 0) return;

	// Create a copy of the last message to avoid direct reactive updates
	const lastMessageIndex = streamContext?.messageIndex ?? messageList.value.length - 1;
	const lastMessage = messageList.value[lastMessageIndex];
	if (!lastMessage) return;

	// Update properties only if result contains valid data
	if (result.message && result.message !== 'null') {
		lastMessage.content = (lastMessage.content || '') + result.message;
	}

	// Only update these properties if they exist in the result
	lastMessage.time = parseTime(new Date());
	if (result.messageKey) {
		lastMessage.messageKey = result.messageKey;
	}

	if (result.extLinks) {
		lastMessage.extLinks = result.extLinks;
	}

	if (result.path) {
		lastMessage.path = result.path;
	}

	if (result.chartId) {
		lastMessage.chartId = result.chartId;
	}

	if (result.chartType) {
		lastMessage.chartType = result.chartType;
	}

	// Add reasoning content if present and not "null"
	if (result.reasoningContent && result.reasoningContent !== 'null') {
		lastMessage.reasoning_content = (lastMessage.reasoning_content || '') + result.reasoningContent;
	}

	// 检测并提取 infographic 语法（信息图生成模式）
	if (result.infographicSyntax && (streamContext?.knowledgeId ?? selectedKnowledge.value?.id) === '-9') {
		lastMessage.infographicSyntax = (lastMessage.infographicSyntax || '') + result.infographicSyntax;
	}

	if (result.questionInfo) {
		const incoming = result.questionInfo;
		lastMessage.agentQuestions ??= [];
		const existing = lastMessage.agentQuestions.find((question) => question.id === incoming.id);
		if (existing) {
			existing.status = incoming.status;
		} else if (incoming.status === 'asked') {
			lastMessage.agentQuestions.push({ ...incoming, contentOffset: lastMessage.content.length, toolOffset: lastMessage.toolInfoList?.length || 0 });
		}
	}

	// Add tool info if present
	if (result.toolInfo) {
		// 如果还没有toolInfoList，初始化为空数组
		if (!lastMessage.toolInfoList) {
			lastMessage.toolInfoList = [];
		}
		// 将新的toolInfo添加到列表中
		lastMessage.toolInfoList.push(result.toolInfo);
		// 保持向后兼容，同时设置单个toolInfo（用于显示最新的一个）
		lastMessage.toolInfo = result.toolInfo;
	}

	// Add confirmForm if present
	if (result.confirmForm && result.confirmForm !== 'null') {
		lastMessage.confirmForm = result.confirmForm;
	}

	if (result.functionName) {
		lastMessage.functionName = result.functionName;
	}

	// ===== 新增：处理相似问题 =====
	const similarQuestions = normalizeSimilarQuestions(result.similarQuestions);
	if (similarQuestions.length > 0) {
		lastMessage.similarQuestions = similarQuestions;
		lastMessage.similarStatus = 'success';
	}

	// ===== 处理 ACP Agent 执行信息 =====
	if (result.agentInfo) {
		lastMessage.agentInfo = result.agentInfo;
	}

	// @ts-ignore - Pass start time to calculate thinking duration
	withMessageThought(lastMessage, lastMessage._startThinkTime);

	// finish 仅用于触发相似问题轮询，流状态统一由 [DONE] 和 finishChatStream 收尾
	if (result.finish) {
		if (streamContext && !result.skipSimilarPolling && lastMessage.messageKey && shouldPollSimilarQuestionsByDataset(lastMessage.datasetId)) {
			startSimilarQuestionsPolling(String(lastMessage.messageKey), streamContext);
		}
	}
};

const sendOrSave = async () => {
	if (!messageContent.value.trim().length || !isFinish.value) return;

	// 如果是流程编排模式，使用流程参数配置组件进行验证
	if (props.flowId && flowStartParams.value.length > 0 && flowParamsConfigRef.value) {
		const validation = flowParamsConfigRef.value.validateRequiredParams();
		if (!validation.isValid) {
			useMessage().error(i18n.global.t('aiChatUi.completeRequiredParametersP0', { p0: validation.missingParams.join(', ') }));
			return;
		}
	}

	await sendChatMessage();
};

// 处理流程参数变更
const handleFlowParamsChange = () => {
	// 参数变更时可以在这里执行额外的逻辑
	// 目前参数是通过双向绑定自动更新的，所以这里暂时不需要额外处理
};

const prologueList = computed(() => {
	if (selectedKnowledge.value?.welcomeMsg) {
		return parseWelcomeMessage(selectedKnowledge.value?.welcomeMsg);
	}
	return [];
});

function quickProblemHandle(val: string) {
	messageContent.value = val;
	sendChatMessage(val);
}

const openDialog = () => {
	if (selectedKnowledge.value?.id === '0') {
		promptsRef.value.openDialog();
	} else if (selectedKnowledge.value?.id === '-1' || selectedKnowledge.value?.id === '-6') {
		funcsRef.value.openDialog();
	} else if (selectedKnowledge.value?.id === '-2') {
		tablesRef.value.openDialog();
	} else if (selectedKnowledge.value?.id === '-10') {
		skillsRef.value.openDialog(getSelectedSkillIds());
	} else if (selectedKnowledge.value?.id === '-3' || selectedKnowledge.value?.id === '-7' || selectedKnowledge.value?.id === '-8') {
		mcpsRef.value.openDialog();
	}
};

const selectPrompt = (prompt: string) => {
	messageContent.value = prompt;
};

const selectFunc = (func: { showInfo: string; funcName: string }) => {
	const key = generateConversationKey(selectedKnowledge.value.id, false, mcpId.value, dataId.value);
	// 调用后台缓存
	deleteConversation(key);
	placeholderSource.value = 'function';
	placeholder.value = func.showInfo;
	functionName.value = func.funcName;

	// 发送
	sendOrSave();
};

/**
 * 选择数据集
 * @param id 表ID
 */
const selectTable = (id: string) => {
	dataId.value = id;
	sendOrSave();
};

const clearMessageContent = () => (messageContent.value = '');

const clearStoreMessageList = async () => {
	await cleanupRealtimeVoice();
	await stopGenerateText();
	clearRagTraceSession();
	removeReportSelectionsByConversation(conversationKey.value);

	// 调用后台缓存
	deleteConversation(conversationKey.value);
	Local.remove(conversationKey.value);

	// 清空会话但保留知识库配置
	messageList.value = [];
	clearMessageContent();
	isFinish.value = true;

	// 重置占位符为知识库默认值
	syncSkillsPlaceholder();
};

const scrollToBottom = () => {
	chatContentRef.value?.scrollToBottom();
};

// 处理添加新消息
const handleAddMessage = (message: ChatMessage) => {
	messageList.value.push(message);
	// 保存到本地存储
	Local.set(conversationKey.value, JSON.stringify(messageList.value));
	// 滚动到底部
	nextTick(() => {
		debouncedScrollToBottom();
	});
};

const regenerateText = async () => {
	if (warnIfAttachmentBusy()) return;
	try {
		// 获取messageList 最后一个 role: "assistant" 的消息
		const lastAssistantMessage = messageList.value
			.slice()
			.reverse()
			.find((item) => item.role === 'assistant');
		// 获取messageList 最后一个 role: "user" 的消息
		const lastUserMessage = messageList.value
			.slice()
			.reverse()
			.find((item) => item.role === 'user');
		removeSelectedReportSource(normalizeReportRecordId(lastAssistantMessage?.messageKey));
		removeRagTrace(lastAssistantMessage?.messageKey);
		messageContent.value = lastUserMessage?.content || '';
		// 删除最后一个 role: "assistant" 的消息 和 最后一个 role: "user" 的消息
		messageList.value = messageList.value.filter((item) => item !== lastAssistantMessage && item !== lastUserMessage);
		await sendChatMessage();
		Local.set(conversationKey.value, JSON.stringify(messageList.value));
	} catch (error) {
		useMessage().error(i18n.global.t('aiChatUi.cannotRegenerateTryAgainLater'));
		isFinish.value = true; // 确保出错时也将isFinish设为true
	}
};

const selectMcps = (mcp: { mcpId: string; mcpName: string }) => {
	// Optionally add the MCP name to the message content
	placeholderSource.value = 'mcp';
	placeholderMcpName.value = mcp.mcpName;
	placeholder.value = i18n.global.t('aiChatUi.useMCPP0', { p0: mcp.mcpName });
	mcpId.value = mcp.mcpId;
};

const selectSkills = (payload: SkillSelectionPayload) => {
	skillId.value = payload.skillId;
	syncSkillsPlaceholder(payload.skillNames.length || getSelectedSkillIds().length);
};

onBeforeUnmount(() => {
	void stopGenerateText();
	void cleanupRealtimeVoice();
	clearRagTraceSession();
});

// 对外暴露方法
defineExpose({
	conversationKey,
	isFinish,
	sendChatMessage,
	clearStoreMessageList,
	regenerateText,
	stopGenerateText,
	scrollToBottom,
	setConversationId: (conversationId: string) => applyConversationId(conversationId),
	getMessages: () => messageList.value,
	openReportDrawer,
	removeReportSelectionsByConversation,
	clearReportSelections,
	getSelectedKnowledge: () => selectedKnowledge.value,
	getFlowStartParams: () => flowStartParams.value,
	setFlowParams: (params: any[]) => {
		flowStartParams.value = params;
	},
	getSelectedChatField: () => selectedChatField.value,
	setSelectedChatField: (fieldName: string) => {
		selectedChatField.value = fieldName;
	},
	getFlowParamsCollapsed: () => isFlowParamsCollapsed.value,
	setFlowParamsCollapsed: (collapsed: boolean) => {
		isFlowParamsCollapsed.value = collapsed;
	},
	toggleFlowParamsCollapsed: () => {
		isFlowParamsCollapsed.value = !isFlowParamsCollapsed.value;
	},
});
</script>

<style scoped>
.btn {
	transition: all 0.15s ease-in-out;

	&:active {
		transform: scale(0.95);
	}
}

.dropdown-content {
	animation: slideDown 0.2s ease-in-out;
}

@keyframes slideDown {
	from {
		opacity: 0;
		transform: translateY(-10px);
	}
	to {
		opacity: 1;
		transform: translateY(0);
	}
}

.chat-model-picker :deep(button[data-chat-model-select]) {
	min-height: 30px;
	padding: 5px 12px;
	border: 0;
	border-radius: 9999px;
	background: var(--el-fill-color-light);
	color: var(--el-text-color-regular);
}

.chat-model-picker :deep(button[data-chat-model-select]:hover) {
	background: var(--el-fill-color);
	color: var(--el-text-color-primary);
}

.chat-model-picker :deep(button[data-chat-model-select] > span:first-child) {
	overflow: hidden;
	text-overflow: ellipsis;
	white-space: nowrap;
	font-size: 13px;
	line-height: 20px;
	font-weight: 400;
}
</style>
