<template>
	<el-drawer v-model="visible" :with-header="false" :size="800" class="ai-flow-scope" body-class="!p-0" @close="handleClose">
		<div class="flex flex-col h-full bg-white dark:bg-[#15202b]">
			<!-- 顶部只保留标签页和关闭按钮，固定在面板内，不随内容滚动 -->
			<div class="flex items-center justify-between shrink-0 px-4 border-b border-gray-200 dark:border-[#38444d]">
				<div class="flex gap-6" role="tablist">
					<button
						v-for="tab in visibleTabs"
						:key="tab.key"
						type="button"
						role="tab"
						:aria-selected="activeTab === tab.key"
						class="relative py-3.5 text-sm transition-colors select-none outline-none focus-visible:text-blue-500"
						:class="
							activeTab === tab.key
								? 'font-medium text-blue-600 dark:text-blue-400 after:absolute after:-bottom-px after:left-0 after:right-0 after:h-0.5 after:rounded-full after:bg-blue-500'
								: 'text-gray-500 dark:text-[#8b98a5] hover:text-gray-800 dark:hover:text-[#e7e9ea]'
						"
						@click="activeTab = tab.key"
					>
						{{ tab.label }}
					</button>
				</div>
				<button
					type="button"
					:aria-label="$t('aiFlowMessages.close')"
					class="flex items-center justify-center w-8 h-8 text-gray-400 rounded-lg transition-colors hover:bg-gray-100 hover:text-gray-700 dark:hover:bg-[#273340] dark:hover:text-[#e7e9ea]"
					@click="visible = false"
				>
					<el-icon :size="18"><Close /></el-icon>
				</button>
			</div>

			<div v-if="failedNode" class="shrink-0 px-4 pt-3">
				<el-alert type="error" :closable="false" show-icon>
					<template #title>
						<span>{{ $t('aiFlowMessages.failedNodeValue', [failedNode.name]) }}</span>
						<el-button class="ml-2" link type="primary" @click="emit('locate', failedNode.id)">{{ $t('aiFlowMessages.locateNode') }}</el-button>
					</template>
				</el-alert>
			</div>

			<div class="flex-1 min-h-0">
				<!-- 调试：整体随面板高度自适应，只有消息区滚动 -->
				<div v-show="activeTab === 'run'" class="flex flex-col h-full px-4 pt-3 pb-3">
					<div class="flex items-center justify-between shrink-0 mb-3">
						<div class="flex items-center gap-2 text-sm text-gray-600 dark:text-[#8b98a5]">
							<span>{{ $t('aiFlowMessages.streaming') }}</span>
							<el-switch v-model="chat.isStream" size="small" />
						</div>
						<div class="flex items-center gap-1">
							<el-button v-if="hasStartParams" link type="primary" @click="chat.showParams = !chat.showParams">
								<el-icon class="mr-1"><Setting /></el-icon>
								{{ chat.showParams ? $t('aiFlowMessages.hideSettings') : $t('aiFlowMessages.showSettings') }}
							</el-button>
							<el-button link @click="handleClear">
								<el-icon class="mr-1"><Delete /></el-icon>
								{{ $t('aiFlowMessages.clear') }}
							</el-button>
						</div>
					</div>

					<el-collapse-transition>
						<div
							v-if="chat.showParams && hasStartParams"
							class="shrink-0 max-h-[40%] overflow-y-auto mb-3 rounded-xl border border-gray-200 bg-white dark:bg-[#1e2732] dark:border-[#38444d]"
						>
							<el-form label-position="top" require-asterisk-position="right" :model="form" class="run-params-form">
								<!-- 对话字段：说明在左、选择在右，一眼看懂下方输入框的内容会填到哪个变量 -->
								<div class="flex items-center justify-between gap-4 px-4 py-3">
									<div class="min-w-0">
										<div class="text-sm font-medium text-gray-800 dark:text-[#e7e9ea]">
											{{ $t('aiFlowMessages.chatField') }}<span class="ml-0.5 text-red-500">*</span>
										</div>
										<div class="mt-0.5 text-xs text-gray-500 dark:text-[#8b98a5]">{{ $t('aiFlowMessages.chatFieldHint') }}</div>
									</div>
									<el-select
										v-model="chat.contentId"
										:placeholder="$t('aiFlowMessages.selectTheChatField')"
										:aria-label="$t('aiFlowMessages.chatField')"
										class="shrink-0 !w-60"
									>
										<el-option v-for="item in startParamsForChat" :key="item.value" :label="item.name" :value="item.type" />
									</el-select>
								</div>

								<!-- 其他开始参数：选择对话字段后显示，两列网格，长内容占满整行 -->
								<div
									v-if="chat.contentId && filteredParams.length"
									class="grid grid-cols-2 gap-x-4 gap-y-3 px-4 pt-3 pb-4 border-t border-gray-100 dark:border-[#38444d]"
								>
									<el-form-item
										v-for="param in filteredParams"
										:key="param.type"
										:label="param.name"
										:required="param.required"
										:class="['textarea', 'file', 'image'].includes(param.inputType) ? 'col-span-2' : ''"
									>
										<AiFlowMediaUpload v-if="param.inputType === 'image'" v-model="param.value" />
										<upload-file
											v-else-if="param.inputType === 'file'"
											v-model="param.value"
											:limit="fileUploadLimit"
											:file-size="fileUploadSize"
											:file-type="fileUploadTypes"
										/>
										<el-input-number
											v-else-if="param.inputType === 'number'"
											v-model.number="param.value"
											:placeholder="$t('aiFlowMessages.enterParameter', { name: param.name })"
											class="!w-full"
										/>
										<el-input
											v-else-if="param.inputType === 'textarea'"
											v-model="param.value"
											:placeholder="$t('aiFlowMessages.enterParameter', { name: param.name })"
											type="textarea"
											:rows="3"
										/>
										<el-select
											v-else-if="param.inputType === 'select'"
											v-model="param.value"
											:placeholder="$t('aiFlowMessages.selectParameter', { name: param.name })"
											class="w-full"
										>
											<el-option v-for="option in param.options" :key="option.value" :label="option.label" :value="option.value" />
										</el-select>
										<el-input v-else v-model="param.value" :placeholder="$t('aiFlowMessages.enterParameter', { name: param.name })" />
										<div v-if="showError && param.required && isExecutionValueEmpty(param.value)" class="mt-1 text-xs text-red-500">
											{{ getRequiredParameterMessage(param) }}
										</div>
									</el-form-item>
								</div>
							</el-form>
						</div>
					</el-collapse-transition>

					<!-- 聊天消息区域 -->
					<div class="flex-1 min-h-0 rounded-xl border border-gray-200 bg-gray-50/60 dark:bg-[#192734] dark:border-[#38444d]">
						<el-scrollbar ref="chatScrollbarRef" height="100%" @scroll="handleScroll">
							<div class="px-4 py-5 space-y-5" ref="chatContentRef" @wheel="handleWheel">
								<!-- 空状态 -->
								<div v-if="chatMessages.length === 0" class="flex flex-col items-center justify-center py-16 text-center">
									<div
										class="flex items-center justify-center mb-3 w-11 h-11 text-sm font-semibold text-white rounded-2xl shadow-sm bg-gradient-to-br from-blue-500 to-indigo-500"
									>
										AI
									</div>
									<p class="text-sm text-gray-500 dark:text-[#8b98a5]">{{ $t('aiFlowMessages.enterYourQuestionBelowToStartANewConversation') }}</p>
								</div>

								<div v-for="(message, index) in chatMessages" :key="index">
									<!-- 用户消息：靠右，宽度随内容 -->
									<div v-if="message.role === 'user'" class="flex justify-end">
										<div
											class="max-w-[80%] px-4 py-2.5 text-[14px] leading-[1.7] text-white whitespace-pre-wrap break-words rounded-2xl rounded-tr-md shadow-sm bg-blue-600"
										>
											{{ message.content }}
										</div>
									</div>

									<!-- AI 消息 -->
									<div v-else class="flex items-start gap-3">
										<div
											class="flex items-center justify-center shrink-0 w-8 h-8 text-xs font-semibold text-white rounded-xl shadow-sm bg-gradient-to-br from-blue-500 to-indigo-500"
										>
											AI
										</div>
										<div
											class="min-w-0 max-w-[85%] rounded-2xl rounded-tl-md border border-gray-100 bg-white shadow-sm dark:bg-[#1e2732] dark:border-[#38444d]"
										>
											<MdRenderer
												v-if="message.content"
												:source="message.content || ''"
												class="chat-md w-full prose-sm prose max-w-none dark:prose-invert"
												@rendered="() => scrollToBottom(false)"
											/>
											<!-- 流式传输指示器 -->
											<div v-if="message.isStreaming && index === streamingMessageIndex" class="flex items-center px-4 py-3">
												<div class="flex space-x-1">
													<div class="w-1.5 h-1.5 bg-blue-400 rounded-full animate-bounce"></div>
													<div class="w-1.5 h-1.5 bg-blue-400 rounded-full animate-bounce" style="animation-delay: 0.2s"></div>
													<div class="w-1.5 h-1.5 bg-blue-400 rounded-full animate-bounce" style="animation-delay: 0.4s"></div>
												</div>
												<span class="ml-2 text-xs text-gray-400 dark:text-[#8b98a5]"> {{ $t('aiFlowMessages.generating') }} </span>
											</div>
										</div>
									</div>
								</div>

								<!-- 加载中状态 - 只在没有流式消息占位符时显示 -->
								<div v-if="isLoading && streamingMessageIndex === -1" class="flex items-start gap-3">
									<div
										class="flex items-center justify-center shrink-0 w-8 h-8 text-xs font-semibold text-white rounded-xl shadow-sm bg-gradient-to-br from-blue-500 to-indigo-500"
									>
										AI
									</div>
									<div class="px-4 py-3 rounded-2xl rounded-tl-md border border-gray-100 bg-white shadow-sm dark:bg-[#1e2732] dark:border-[#38444d]">
										<div class="flex space-x-1.5">
											<div class="w-1.5 h-1.5 bg-blue-400 rounded-full animate-bounce"></div>
											<div class="w-1.5 h-1.5 bg-blue-400 rounded-full animate-bounce" style="animation-delay: 0.2s"></div>
											<div class="w-1.5 h-1.5 bg-blue-400 rounded-full animate-bounce" style="animation-delay: 0.4s"></div>
										</div>
									</div>
								</div>
							</div>
						</el-scrollbar>
					</div>

					<!-- 输入区：输入框与发送按钮合为一体，说明文字常驻在下方 -->
					<div class="shrink-0 pt-3">
						<div
							class="flex items-center gap-2 py-1.5 pl-4 pr-1.5 rounded-xl border border-gray-300 bg-white transition-shadow focus-within:border-blue-500 focus-within:ring-2 focus-within:ring-blue-500/15 dark:bg-[#273340] dark:border-[#38444d] dark:focus-within:border-blue-400"
						>
							<input
								v-model="userInput"
								class="flex-1 min-w-0 py-1.5 text-sm text-gray-800 bg-transparent outline-none dark:text-[#e7e9ea] placeholder:text-gray-400 dark:placeholder:text-[#536471]"
								:placeholder="chatPlaceholder"
								:aria-label="chatPlaceholder"
								@keyup.enter="sendMessage"
							/>
							<el-button type="primary" class="!rounded-lg" :disabled="isExecuting || !userInput.trim() || !canSendMessage" @click="sendMessage">
								<el-icon class="mr-1"><Promotion /></el-icon>{{ $t('aiFlowMessages.send') }}
							</el-button>
						</div>
						<p class="mt-2 text-xs text-center text-gray-400 dark:text-[#8b98a5]">{{ $t('aiFlowMessages.canvasRunHint') }}</p>
					</div>
				</div>

				<!-- 结果标签页 -->
				<div v-show="activeTab === 'result'" class="h-full overflow-y-auto p-4">
					<div class="bg-green-50 dark:bg-[#1e2732] rounded-lg border border-green-200 dark:border-[#38444d]">
						<div class="flex items-center justify-between">
							<div class="flex-1 py-2 text-center border-r border-green-200/80 dark:border-[#38444d]">
								<div class="mb-1 text-xs text-gray-600 dark:text-[#8b98a5]">{{ $t('aiFlowMessages.status') }}</div>
								<div
									class="text-sm font-medium"
									:class="{
										'text-green-500': executionStatus.class === 'status-success',
										'text-red-500': executionStatus.class === 'status-error',
										'text-blue-500 dark:text-blue-400': executionStatus.class === 'status-running',
										'text-gray-400 dark:text-[#536471]': executionStatus.class === 'status-pending',
									}"
								>
									{{ executionStatus.text }}
								</div>
							</div>
							<div class="flex-1 py-2 text-center border-r border-green-200/80 dark:border-[#38444d]">
								<div class="mb-1 text-xs text-gray-600 dark:text-[#8b98a5]">{{ $t('aiFlowMessages.runTime') }}</div>
								<div class="text-sm font-medium text-green-500 dark:text-green-400">{{ formattedExecutionTime }}</div>
							</div>
							<div class="flex-1 py-2 text-center">
								<div class="mb-1 text-xs text-gray-600 dark:text-[#8b98a5]">{{ $t('aiFlowMessages.totalTokens') }}</div>
								<div class="text-sm font-medium text-green-500 dark:text-green-400">{{ calculatedTotalTokens }} Tokens</div>
							</div>
						</div>
					</div>
					<!-- 执行结果 -->
					<div class="p-4 mt-5" v-if="finalResult">
						<div class="bg-white dark:bg-[#1e2732] rounded border border-gray-200 dark:border-[#38444d] shadow-sm overflow-hidden">
							<div class="flex justify-between items-center px-3 py-2 bg-gray-50 dark:bg-[#15202b] border-b border-gray-200 dark:border-[#38444d]">
								<span class="text-sm font-medium text-gray-700 dark:text-[#e7e9ea]"> {{ $t('aiFlowMessages.executionResult') }} </span>
								<div class="flex gap-2">
									<el-button type="primary" size="small" @click="copyResult" class="flex items-center">
										<el-icon class="mr-1"><Document /></el-icon> {{ $t('aiFlowMessages.copy') }}
									</el-button>
								</div>
							</div>
							<code-editor v-model="resultJsonText" :json="true" :readonly="false" theme="nord" height="250px" />
						</div>
					</div>
				</div>

				<!-- 追踪标签页 -->
				<div v-show="activeTab === 'trace'" class="h-full overflow-y-auto p-4">
					<!-- 执行进度状态指示器 -->
					<div v-if="isExecuting" class="flex flex-col items-center justify-center mb-6">
						<div class="flex items-center justify-center mb-3">
							<div class="loading loading-spinner loading-md text-primary"></div>
							<span class="ml-3 text-sm font-medium text-gray-700 dark:text-[#e7e9ea]"> {{ $t('aiFlowMessages.executing') }} </span>
						</div>
					</div>

					<!-- 执行完成状态 -->
					<div v-if="isExecutionComplete" class="flex items-center justify-center py-2 mb-6">
						<div class="flex items-center justify-center">
							<div
								class="flex items-center justify-center w-6 h-6 rounded-full"
								:class="{
									'bg-green-100 dark:bg-green-900/30': executionStatus.class === 'status-success',
									'bg-red-100 dark:bg-red-900/30': executionStatus.class === 'status-error',
								}"
							>
								<i
									class="text-lg"
									:class="{
										'i-tabler-check text-green-500 dark:text-green-400': executionStatus.class === 'status-success',
										'i-tabler-x text-red-500 dark:text-red-400': executionStatus.class === 'status-error',
									}"
								></i>
							</div>
							<span
								class="ml-2 text-sm font-medium"
								:class="{
									'text-green-600 dark:text-green-400': executionStatus.class === 'status-success',
									'text-red-600 dark:text-red-400': executionStatus.class === 'status-error',
								}"
							>
								{{ executionStatus.text }}
							</span>
						</div>
					</div>

					<!-- 执行进度 -->
					<node-list :nodes="executionNodes" @end="handleEnd" />
				</div>
			</div>
		</div>
	</el-drawer>
</template>

<script setup>
import { i18n } from '/@/i18n';
import { ref, computed, watch, nextTick, onMounted, onBeforeUnmount } from 'vue';
import { useClipboard, useDebounceFn, useTimeoutFn } from '@vueuse/core';
import NodeList from './components/NodeList.vue';
import CodeEditor from './components/CodeEditor.vue';
import AiFlowMediaUpload from './components/AiFlowMediaUpload.vue';
import { Close, Delete, Document, Promotion, Setting } from '@element-plus/icons-vue';
import { ElMessage } from 'element-plus';
import MdRenderer from '/@/components/MdRenderer/MdRenderer.vue';
import { deleteConversation } from '/@/api/knowledge/chat';
import { buildExecutionParams, hasMissingRequiredExecutionParam, isExecutionValueEmpty } from './utils/executionParams';

// 定义组件属性
const props = defineProps({
	modelValue: {
		type: Boolean,
		default: false,
	},
	id: {
		type: [String, Number],
		default: '',
	},
	executionNodes: {
		type: Array,
		default: () => [],
	},
	finalResult: {
		type: Object,
		default: null,
	},
	executionTime: {
		type: [Number, String],
		default: 0,
	},
	totalTokens: {
		type: Number,
		default: 0,
	},
	startParams: {
		type: Array,
		default: () => [],
	},
	startPrologue: {
		type: String,
		default: '',
	},
	conversationId: {
		type: String,
		default: '',
	},
	sseCleanupFn: {
		type: Function,
		default: null,
	},
	failedNode: {
		type: Object,
		default: null,
	},
});

// 定义需要发送的事件
const emit = defineEmits(['update:modelValue', 'close', 'run', 'update:stream', 'resetConversation', 'locate']);

// 响应式状态
const form = ref({});
const activeTab = ref('');
const showError = ref(false);
const isExecuting = ref(false);
const chat = ref({
	showParams: true,
	contentId: '',
	isStream: true,
});
const normalizedStartPrologue = computed(() => (typeof props.startPrologue === 'string' ? props.startPrologue.trim() : ''));
const hasStartPrologue = computed(() => normalizedStartPrologue.value.length > 0);
const createInitialChatMessages = () => (hasStartPrologue.value ? [{ role: 'ai', content: normalizedStartPrologue.value }] : []);
const chatMessages = ref(createInitialChatMessages());
const editableStartParams = ref(buildExecutionParams(props.startParams));
const hasStartParams = computed(() => editableStartParams.value.length > 0);
const canShowRunTab = computed(() => hasStartParams.value || hasStartPrologue.value);
const visibleTabs = computed(() =>
	[
		{ key: 'run', label: i18n.global.t('aiFlowMessages.debug'), show: canShowRunTab.value },
		{ key: 'result', label: i18n.global.t('aiFlowMessages.result'), show: true },
		{ key: 'trace', label: i18n.global.t('aiFlowMessages.trace'), show: true },
	].filter((tab) => tab.show)
);
const userInput = ref('');
const isLoading = ref(false);
const isAtBottom = ref(true);
const chatScrollbarRef = ref(null);
const streamingMessageIndex = ref(-1); // 正在流式传输的消息索引
const resultJsonText = ref(''); // 可编辑的结果JSON文本
const fileUploadLimit = 1;
const fileUploadSize = 2;
const fileUploadTypes = ['doc', 'docx', 'xls', 'xlsx', 'ppt', 'pptx', 'pdf'];
let scrollAnimationFrame = 0;

// 滚动备用方案定时器（useTimeoutFn 自动在组件卸载时清理）
const { start: startScrollFallback, stop: stopScrollFallback } = useTimeoutFn(
	() => {
		try {
			const wrapper = chatScrollbarRef.value?.wrapRef;
			if (!wrapper) return;
			const scrollHeight = wrapper.scrollHeight;
			if (wrapper.scrollTop + wrapper.clientHeight < scrollHeight - 10) {
				chatScrollbarRef.value.setScrollTop(scrollHeight);
			}
			isAtBottom.value = true;
		} catch {
			// 静默处理错误
		}
	},
	100,
	{ immediate: false }
);

// 改进滚动到底部的逻辑
const scrollToBottom = (smooth = true) => {
	if (!chatScrollbarRef.value) return;

	nextTick(() => {
		try {
			const wrapper = chatScrollbarRef.value.wrapRef;
			if (!wrapper) return;

			// 使用 requestAnimationFrame 确保在下一帧渲染前执行滚动
			cancelAnimationFrame(scrollAnimationFrame);
			scrollAnimationFrame = requestAnimationFrame(() => {
				scrollAnimationFrame = 0;
				const scrollHeight = wrapper.scrollHeight;

				// 对于非流式传输场景，使用平滑滚动；流式传输时直接滚动
				if (smooth && streamingMessageIndex.value === -1) {
					wrapper.scrollTo({
						top: scrollHeight,
						behavior: 'smooth',
					});
				} else {
					// 立即滚动，用于流式传输场景
					chatScrollbarRef.value.setScrollTop(scrollHeight);
				}

				// 确保滚动生效的备用方案（useTimeoutFn 自动管理清理）
				stopScrollFallback();
				startScrollFallback();
			});
		} catch (error) {
			// 静默处理错误
		}
	});
};

// 专门用于流式传输的滚动函数（使用 VueUse 防抖）
const scrollToBottomForStreaming = useDebounceFn(() => {
	if (!chatScrollbarRef.value || streamingMessageIndex.value === -1) return;

	nextTick(() => {
		try {
			const wrapper = chatScrollbarRef.value.wrapRef;
			if (!wrapper) return;

			// 检查是否需要滚动（只有在用户在底部时才自动滚动）
			if (isAtBottom.value) {
				const scrollHeight = wrapper.scrollHeight;
				chatScrollbarRef.value.setScrollTop(scrollHeight);
			}
		} catch (error) {
			// 静默处理错误
		}
	});
}, 50);

const buildRunParams = (message) => {
	if (!hasStartParams.value) {
		return [
			{
				name: 'prompt',
				type: 'prompt',
				value: message,
				inputType: 'textarea',
			},
		];
	}
	return buildExecutionParams(editableStartParams.value, chat.value.contentId, message);
};

const handleRun = (message = userInput.value, runParams = buildRunParams(message)) => {
	// 验证必填参数
	const hasError = hasStartParams.value && hasMissingRequiredExecutionParam(runParams);
	showError.value = hasError;

	if (hasError) {
		ElMessage.warning(i18n.global.t('aiFlowMessages.completeAllRequiredParameters'));
		return;
	}

	isExecuting.value = true;

	emit('run', runParams);
	showError.value = false;
};

const handleEnd = () => {
	isExecuting.value = false;
};

const { copy: copyToClipboard } = useClipboard({ legacy: true });

const copyResult = async () => {
	if (resultJsonText.value) {
		try {
			await copyToClipboard(resultJsonText.value);
			ElMessage.success(i18n.global.t('aiFlowMessages.copied'));
		} catch {
			ElMessage.error(i18n.global.t('aiFlowMessages.copyFailed'));
		}
	}
};

const handleClose = () => {
	// 直接调用SSE清理函数（如果存在）
	if (props.sseCleanupFn && typeof props.sseCleanupFn === 'function') {
		props.sseCleanupFn();
	}

	// 在关闭抽屉时通知父组件重置会话和清理SSE连接
	emit('resetConversation');
	emit('close');
};

const resetChatMessages = () => {
	chatMessages.value = createInitialChatMessages();
};

const handleClear = async () => {
	if (props.conversationId) {
		try {
			await deleteConversation(props.conversationId);
		} catch (error) {
			ElMessage.error(i18n.global.t('aiFlowMessages.failedToClearTheConversation'));
		}
	}
	resetChatMessages();
	isLoading.value = false;
	isExecuting.value = false;
	streamingMessageIndex.value = -1;

	// 停止待执行的滚动备用方案
	stopScrollFallback();

	props?.sseCleanupFn?.();

	// 重置会话ID，确保下次对话使用全新的记忆
	emit('resetConversation');

	ElMessage.success(i18n.global.t('aiFlowMessages.chatHistoryCleared'));
};

const handleScroll = (e) => {
	// Store scroll position info if needed for auto-scrolling behavior
	const { scrollTop, scrollHeight, clientHeight } = e;
	isAtBottom.value = scrollTop + clientHeight >= scrollHeight - 10;
};

// 添加鼠标滚轮事件处理
const handleWheel = (e) => {
	if (!chatScrollbarRef.value || !chatScrollbarRef.value.wrapRef) return;

	// 阻止默认滚动行为，使用自定义滚动
	e.preventDefault();

	// 平滑滚动处理
	smoothScroll(e);
};

// 平滑滚动处理函数
const smoothScroll = (e) => {
	// 获取滚动容器
	const wrapper = chatScrollbarRef.value.wrapRef;

	// 计算滚动距离，根据内容高度动态调整滚动速度
	const contentHeight = wrapper.scrollHeight;
	const viewportHeight = wrapper.clientHeight;
	const contentRatio = contentHeight / viewportHeight;

	// 滚动速度系数: 内容越多，滚动越快
	const speedFactor = Math.max(1, Math.min(3, contentRatio / 5));

	// 计算滚动距离，使用 deltaY 滚动方向
	const delta = e.deltaY * speedFactor;

	// 获取当前滚动位置并计算新位置
	const currentScrollTop = wrapper.scrollTop;
	const newScrollTop = Math.max(0, Math.min(currentScrollTop + delta, contentHeight - viewportHeight));

	// 平滑滚动到新位置
	chatScrollbarRef.value.setScrollTop(newScrollTop);

	// 更新是否位于底部的状态
	isAtBottom.value = newScrollTop + viewportHeight >= contentHeight - 10;
};

// 计算属性
const visible = computed({
	get: () => props.modelValue,
	set: (value) => emit('update:modelValue', value),
});

const STATUS_MAP = {
	running: {
		get text() {
			return i18n.global.t('aiFlowMessages.runningMessage');
		},
		class: 'status-running',
	},
	success: {
		get text() {
			return i18n.global.t('aiFlowMessages.success');
		},
		class: 'status-success',
	},
	error: {
		get text() {
			return i18n.global.t('aiFlowMessages.failed');
		},
		class: 'status-error',
	},
	skipped: {
		get text() {
			return i18n.global.t('aiFlowMessages.skipped');
		},
		class: 'status-skipped',
	},
};
const DEFAULT_STATUS = {
	get text() {
		return i18n.global.t('aiFlowMessages.waiting');
	},
	class: 'status-pending',
};

const getRequiredParameterMessage = (param) => {
	const key = param.inputType === 'select' ? 'selectParameter' : ['file', 'image'].includes(param.inputType) ? 'uploadParameter' : 'enterParameter';
	return i18n.global.t('aiFlowMessages.' + key, { name: param.name });
};

const executionStatus = computed(() => {
	// 优先从 finalResult 的 nodes 中获取状态信息
	if (props.finalResult?.result?.nodes?.length > 0) {
		const nodes = props.finalResult.result.nodes;
		const lastNode = nodes[nodes.length - 1];
		if (lastNode?.status) {
			return STATUS_MAP[lastNode.status] || DEFAULT_STATUS;
		}
	}

	// 如果没有 finalResult 的 nodes，则使用 executionNodes
	const lastNode = props.executionNodes[props.executionNodes.length - 1];
	if (!lastNode) return DEFAULT_STATUS;

	return STATUS_MAP[lastNode.status] || DEFAULT_STATUS;
});

const isExecutionComplete = computed(() => {
	return props.executionNodes.length > 0 && (executionStatus.value.class === 'status-success' || executionStatus.value.class === 'status-error');
});

const formattedExecutionTime = computed(() => {
	// Priority 1: Get duration from finalResult.result.nodes (for streaming calls)
	if (props.finalResult?.result?.nodes && props.finalResult.result.nodes.length > 0) {
		const lastNode = props.finalResult.result.nodes[props.finalResult.result.nodes.length - 1];
		if (lastNode.duration !== undefined) {
			const seconds = Number(lastNode.duration) / 1000;
			return i18n.global.t('aiFlowMessages.valueS', [seconds.toFixed(3)]);
		}
	}

	// Fallback: Use executionTime prop
	if (!props.executionTime) return i18n.global.t('aiFlowMessages.0S');
	const seconds = Number(props.executionTime) / 1000;
	return i18n.global.t('aiFlowMessages.valueS', [seconds.toFixed(3)]);
});

const calculatedTotalTokens = computed(() => {
	// Priority: Calculate from finalResult.result.nodes
	if (props.finalResult?.result?.nodes && props.finalResult.result.nodes.length > 0) {
		return props.finalResult.result.nodes.reduce((sum, node) => {
			return sum + (node.tokens || 0);
		}, 0);
	}

	// Fallback: Use totalTokens prop
	return props.totalTokens || 0;
});

const startParamsForChat = computed(() => {
	return editableStartParams.value.filter((e) => e.inputType == 'input' || e.inputType == 'string');
});

const chatPlaceholder = computed(() => {
	if (!hasStartParams.value) {
		return i18n.global.t('aiFlowMessages.enterYourQuestion');
	}
	if (!chat.value.contentId) {
		return i18n.global.t('aiFlowMessages.selectAChatFieldInSettingsFirst');
	}
	return i18n.global.t('aiFlowMessages.enterYourQuestion');
});

// 添加判断是否可以发送消息的计算属性
const canSendMessage = computed(() => {
	if (!hasStartParams.value) return true;

	// 如果没有选择对话字段，不能发送
	if (!chat.value.contentId) return false;

	return !hasMissingRequiredExecutionParam(buildRunParams(userInput.value));
});

// 添加过滤参数的方法
const filteredParams = computed(() => {
	if (!hasStartParams.value) return [];

	// 过滤掉内容字段，只展示其他字段
	if (!chat.value.contentId) return [];

	return editableStartParams.value.filter((param) => {
		// 确保参数存在且类型不是当前选中的内容字段
		return param && param.type !== chat.value.contentId;
	});
});

// 将下方的sendMessage函数的检查逻辑修改为：
const sendMessage = () => {
	if (isExecuting.value || !userInput.value.trim()) return;
	const currentUserInput = userInput.value;

	// Check if content field is selected
	if (hasStartParams.value && !chat.value.contentId) {
		// Show error message if no content field is selected
		chatMessages.value.push({
			role: 'ai',
			content: i18n.global.t('aiFlowMessages.selectAChatFieldInSettingsFirstMessage'),
		});
		userInput.value = '';
		return;
	}

	const runParams = buildRunParams(currentUserInput);

	// 验证必填参数
	const hasError = hasStartParams.value && hasMissingRequiredExecutionParam(runParams);
	showError.value = hasError;

	if (hasError) {
		chatMessages.value.push({
			role: 'ai',
			content: i18n.global.t('aiFlowMessages.completeAllRequiredParametersFirst'),
		});
		return;
	}

	// Add user message to chat
	chatMessages.value.push({
		role: 'user',
		content: currentUserInput,
	});

	// 根据stream参数决定是否添加流式传输占位符
	if (chat.value.isStream) {
		// 立即添加一个空的AI消息作为流式传输的占位符
		const aiMessageIndex = chatMessages.value.length;
		chatMessages.value.push({
			role: 'ai',
			content: '',
			isStreaming: true,
		});

		streamingMessageIndex.value = aiMessageIndex;
		// 由于已经有流式消息占位符，不需要额外的 loading 状态
		isLoading.value = false;
	} else {
		// 对于非流式调用，显示loading状态
		isLoading.value = true;
		streamingMessageIndex.value = -1;
	}

	userInput.value = '';

	// Force scroll to bottom after sending message
	scrollToBottom();

	// Run the flow with the user input
	handleRun(currentUserInput, runParams);
};

// 观察器
watch(
	() => props.finalResult,
	(newResult) => {
		if (!newResult || typeof newResult !== 'object') return;

		// 处理流式聊天消息
		if (newResult.chatMessage !== undefined) {
			const currentMessage = chatMessages.value[streamingMessageIndex.value];
			if (currentMessage && currentMessage.role === 'ai') {
				// 更新流式消息内容
				currentMessage.content = newResult.chatMessage;

				// 检查是否完成流式传输
				if (!newResult.isStreaming) {
					currentMessage.isStreaming = false;
					streamingMessageIndex.value = -1;
					isLoading.value = false;
					isExecuting.value = false;
				}

				// 滚动到底部（流式传输时使用专门的滚动函数）
				if (newResult.isStreaming) {
					scrollToBottomForStreaming();
				} else {
					scrollToBottom(false);
				}
			}

			if (newResult.isStreaming) {
				return;
			}
			if (!isLoading.value) {
				isExecuting.value = false;
				return;
			}
		}

		// 处理传统的执行结果（非流式调用）
		isExecuting.value = false;

		const hasWrappedResult = Object.prototype.hasOwnProperty.call(newResult, 'result');
		const responsePayload = hasWrappedResult ? newResult.result : newResult;
		const shouldRenderResponse = hasWrappedResult || (responsePayload !== undefined && (isLoading.value || streamingMessageIndex.value !== -1));

		// 如果没有流式消息，但有结果，显示传统格式
		if (shouldRenderResponse) {
			let responseText = '';

			// 如果有聊天消息字段，优先显示
			if (newResult.chatMessage) {
				responseText = newResult.chatMessage;
			} else if (responsePayload?.chatMessage || responsePayload?.content) {
				responseText = responsePayload.chatMessage || responsePayload.content;
			} else if (typeof responsePayload === 'string') {
				responseText = responsePayload;
			} else if (responsePayload === undefined) {
				responseText = 'null';
			} else {
				responseText = JSON.stringify(responsePayload, null, 2);
			}

			// 对于非流式调用，直接添加AI消息
			if (!chat.value.isStream) {
				chatMessages.value.push({
					role: 'ai',
					content: responseText,
					isStreaming: false,
				});
			} else {
				// 更新当前的AI消息
				const currentMessage = chatMessages.value[streamingMessageIndex.value];
				if (currentMessage && currentMessage.role === 'ai') {
					currentMessage.content = responseText;
					currentMessage.isStreaming = false;
				} else {
					chatMessages.value.push({
						role: 'ai',
						content: responseText,
						isStreaming: false,
					});
				}
			}

			isLoading.value = false;
			streamingMessageIndex.value = -1;
			scrollToBottom();
		}
	},
	{ deep: true }
);

// Also watch for execution status changes
watch(
	() => executionStatus.value,
	(newStatus) => {
		if (newStatus.class === 'status-error') {
			// 如果有正在流式传输的消息，更新它的内容
			if (streamingMessageIndex.value !== -1) {
				const currentMessage = chatMessages.value[streamingMessageIndex.value];
				if (currentMessage && currentMessage.role === 'ai') {
					currentMessage.content = i18n.global.t('aiFlowMessages.executionFailedSeeTheTraceTabForDetails');
					currentMessage.isStreaming = false;
				}
				streamingMessageIndex.value = -1;
			} else if (isLoading.value) {
				// 如果只是 loading 状态，添加新的失败消息
				chatMessages.value.push({
					role: 'ai',
					content: i18n.global.t('aiFlowMessages.executionFailedSeeTheTraceTabForDetails'),
				});
			}
			isLoading.value = false;
		}
	}
);

watch(
	chatMessages,
	() => {
		// Always scroll to bottom when messages change
		nextTick(() => {
			scrollToBottom();
		});
	},
	{ deep: true, immediate: true }
);

watch(isExecutionComplete, (newVal) => {
	if (newVal) {
		isExecuting.value = false;
	}
});

// 同步resultJsonText与finalResult
watch(
	() => props.finalResult,
	(newResult) => {
		if (newResult) {
			resultJsonText.value = JSON.stringify(newResult, null, 2);
		} else {
			resultJsonText.value = '';
		}
	},
	{ immediate: true }
);

// 监听stream变化并通知父组件
watch(
	() => chat.value.isStream,
	(newValue) => {
		emit('update:stream', newValue);
	},
	{ immediate: true }
);

watch(
	() => props.startParams,
	(params) => {
		editableStartParams.value = buildExecutionParams(params);
	},
	{ deep: true }
);

// 监听可用对话字段变化：保留仍有效的选择，否则默认选中 question 或第一个输入框，用户可直接发送
watch(
	startParamsForChat,
	(fields) => {
		if (fields.some((field) => field.type === chat.value.contentId)) return;
		chat.value.contentId = (fields.find((field) => field.type === 'question') || fields[0])?.type || '';
	},
	{ immediate: true }
);

// 生命周期钩子
onMounted(() => {
	resetChatMessages();
	activeTab.value = canShowRunTab.value ? 'run' : 'trace';
});

onBeforeUnmount(() => {
	cancelAnimationFrame(scrollAnimationFrame);
	scrollAnimationFrame = 0;
	stopScrollFallback();
	scrollToBottomForStreaming.cancel?.();
});
</script>

<style scoped>
/* 运行参数表单：去掉 Element 默认的表单项下边距，间距统一由网格控制 */
.run-params-form :deep(.el-form-item) {
	margin-bottom: 0;
}

.run-params-form :deep(.el-form-item__label) {
	margin-bottom: 4px;
	line-height: 20px;
}

/* 聊天气泡内 Markdown 与用户消息保持同一字号和行高 */
.chat-md :deep(p),
.chat-md :deep(li) {
	font-size: 14px;
	line-height: 1.7;
	color: #1f2937;
}

/* 深色模式下 prose-invert 未生效，单独提高正文对比度 */
.dark .chat-md :deep(p),
.dark .chat-md :deep(li),
[data-theme='dark'] .chat-md :deep(p),
[data-theme='dark'] .chat-md :deep(li) {
	color: #e7e9ea;
}
</style>
