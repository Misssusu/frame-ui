<script setup lang="ts" name="PageAgent">
import { computed, nextTick, onBeforeUnmount, ref, shallowRef, useTemplateRef, watch, type Component } from 'vue';
import { ElMessage } from 'element-plus';
import { Close, MagicStick, Promotion, RefreshRight, Setting, TrendCharts, VideoPause, WarningFilled } from '@element-plus/icons-vue';
import { onKeyStroke, until, useEventListener } from '@vueuse/core';
import { storeToRefs } from 'pinia';
import { PageAgentCore, type AgentActivity, type AgentStatus, type ExecutionResult, type HistoricalEvent } from 'page-agent';
import { PageController } from '@page-agent/page-controller';
import { useThemeConfig } from '/@/stores/themeConfig';
import MdRenderer from '/@/components/MdRenderer/MdRenderer.vue';
import robotIcon from '/@/assets/ai/robot.svg?url';
import { Session } from '/@/utils/storage';
import { CommonHeaderEnum } from '/@/utils/request';
import other from '/@/utils/other';

interface ChatMessage {
	id: string;
	role: 'user' | 'assistant';
	content: string;
}

interface HistoryItem {
	id: string;
	title: string;
	detail: string;
}

interface QuickPrompt {
	id: string;
	title: string;
	description: string;
	prompt: string;
	icon: Component;
}

const { themeConfig } = storeToRefs(useThemeConfig());
const panelVisible = shallowRef(false);
const configVisible = shallowRef(false);
const taskInput = shallowRef('');
const messages = ref<ChatMessage[]>([
	{
		id: 'welcome',
		role: 'assistant',
		content: '可以输入指令，我会操作当前管理端页面中可交互的区域。',
	},
]);
const historyItems = ref<HistoryItem[]>([]);
const currentActivity = shallowRef('');
const waitingForAnswer = shallowRef(false);
const pendingAnswer = shallowRef('');
const agentRef = shallowRef<PageAgentCore>();
const agentStatus = shallowRef<AgentStatus>('idle');
const messageListRef = useTemplateRef<HTMLElement>('messageList');

const maxStepOptions = [8, 12, 16];
const agentMaxSteps = shallowRef(12);
const enableMask = shallowRef(true);
const quickPrompts: QuickPrompt[] = [
	{
		id: 'today-failed-logs',
		title: '自动化日志统计',
		description: '统计系统日志情况',
		prompt: '帮我查看总的系统日志，统计有多少失败情况',
		icon: WarningFilled,
	},
	{
		id: 'site-stat-today',
		title: '今日站点数据',
		description: '跳转站点统计工具',
		prompt: '帮我跳转到站点统计工具，查看今天的站点数据，并总结关键指标。',
		icon: TrendCharts,
	},
];

const isPreviewMode = import.meta.env.VITE_PREVIEW_MODEL === 'true';
const isPageAgentEnabled = computed(() => Boolean(themeConfig.value.isPageAgent));
const isRunning = computed(() => agentStatus.value === 'running');
const statusLabel = computed(() => currentActivity.value || formatStatus(agentStatus.value));
const canSendTask = computed(() => Boolean(taskInput.value.trim()) && (!isRunning.value || waitingForAnswer.value));
const inputPlaceholder = computed(() => {
	if (waitingForAnswer.value) return '请输入补充信息，或按 ESC 退出当前任务';
	if (isRunning.value) return '超级助手执行中，按 ESC 可随时停止';
	return '输入新任务，详细描述步骤，回车提交';
});

const nextId = () => `${Date.now()}-${Math.random().toString(36).slice(2)}`;

const scrollToBottom = () => {
	nextTick(() => {
		messageListRef.value?.scrollTo({ top: messageListRef.value.scrollHeight });
	});
};

const pageAgentBaseURL = () => {
	if (isPreviewMode) return 'https://page-ag-testing-ohftxirgbn.cn-shanghai.fcapp.run';
	return `${import.meta.env.VITE_API_URL}${other.adaptationUrl('/knowledge/page-agent/v1')}`;
};

// 给 page-agent 的模型请求附加当前会话的 token 和租户头（预览模式直连外部服务，不需要）
const createAuthFetch = (): typeof fetch => {
	return (input, init) => {
		const headers = new Headers(init?.headers);
		const token = Session.getToken();
		const tenant = Session.getTenant();
		if (token) headers.set(CommonHeaderEnum.AUTHORIZATION, `Bearer ${token}`);
		if (tenant) headers.set(CommonHeaderEnum.TENANT_ID, String(tenant));
		return fetch(input, { ...init, headers });
	};
};

const initAgent = () => {
	if (agentRef.value) return;
	const pageController = new PageController({ enableMask: enableMask.value });
	const agent = new PageAgentCore({
		pageController,
		baseURL: pageAgentBaseURL(),
		model: isPreviewMode ? 'qwen3.5-plus' : 'page-agent-proxy',
		language: 'zh-CN',
		maxSteps: agentMaxSteps.value,
		customFetch: isPreviewMode ? (input, init) => fetch(input, init) : createAuthFetch(),
		instructions: {
			system:
				'你是 PIGX 管理端里的全局超级助手。你可以操作当前页面中未被忽略的可交互元素。不要操作带 data-page-agent-ignore、data-browser-use-ignore、data-page-agent-not-interactive 的元素。不要操作超级助手自身面板、现有 AI 聊天面板或其他浮动助手面板。涉及真实提交、删除、审批、付款、关闭任务等高风险操作前，必须先询问用户确认。当前版本只处理当前页面，不承诺跨标签页、多站点或浏览器插件能力。',
		},
	});

	// Agent 执行中途向用户提问：重新打开面板等待输入，任务被中止（ESC/停止）时通过 signal 解除等待
	agent.onAskUser = async (question, options) => {
		const signal = options?.signal;
		waitingForAnswer.value = true;
		pendingAnswer.value = '';
		panelVisible.value = true;
		messages.value.push({ id: nextId(), role: 'assistant', content: question });
		scrollToBottom();
		try {
			return await Promise.race([
				until(pendingAnswer).toBeTruthy(),
				new Promise<never>((_, reject) => {
					const abort = () => reject(signal?.reason || new DOMException('Aborted', 'AbortError'));
					if (signal?.aborted) abort();
					else signal?.addEventListener('abort', abort, { once: true });
				}),
			]);
		} finally {
			waitingForAnswer.value = false;
		}
	};

	agentRef.value = agent;
	handleStatusChange();
};

const formatStatus = (status: AgentStatus) => {
	if (status === 'idle') return '准备就绪';
	if (status === 'running') return '执行中';
	if (status === 'completed') return '执行完成';
	if (status === 'error') return '执行异常';
	if (status === 'stopped') return '已停止';
	return status;
};

const handleStatusChange = () => {
	agentStatus.value = agentRef.value?.status || 'idle';
	currentActivity.value = formatStatus(agentStatus.value);
};

const handleActivity = (event: Event) => {
	const activity = (event as CustomEvent<AgentActivity>).detail;
	currentActivity.value = formatActivity(activity);
};

const handleHistoryChange = () => {
	const history = agentRef.value?.history || [];
	historyItems.value = history.flatMap((event, index) => mapHistoryEvent(event, index));
	scrollToBottom();
};

useEventListener(agentRef, 'statuschange', handleStatusChange);
useEventListener(agentRef, 'activity', handleActivity);
useEventListener(agentRef, 'historychange', handleHistoryChange);

const formatActivity = (activity: AgentActivity) => {
	if (activity.type === 'thinking') return '思考中';
	if (activity.type === 'executing') return `执行 ${activity.tool}`;
	if (activity.type === 'executed') return `完成 ${activity.tool}`;
	if (activity.type === 'retrying') return `重试 ${activity.attempt}/${activity.maxAttempts}`;
	return activity.message;
};

const formatEventValue = (value: unknown) => {
	if (typeof value === 'string') return value;
	if (value === undefined || value === null) return '';
	return JSON.stringify(value);
};

const mapHistoryEvent = (event: HistoricalEvent, index: number): HistoryItem[] => {
	if (event.type === 'step') {
		const action = event.action;
		return [
			{
				id: `step-${index}`,
				title: `步骤 ${event.stepIndex + 1}${action ? `：${action.name}` : ''}`,
				detail: formatEventValue(action?.output || event.reflection?.next_goal),
			},
		];
	}
	if (event.type === 'error' || event.type === 'retry') {
		return [{ id: `${event.type}-${index}`, title: event.type, detail: event.message }];
	}
	if (event.type === 'observation') {
		return [{ id: `observation-${index}`, title: '观察', detail: event.content }];
	}
	return [];
};

const pushAssistantMessage = (content: string) => {
	messages.value.push({ id: nextId(), role: 'assistant', content });
	scrollToBottom();
};

const reopenPanelAfterTask = () => {
	if (isPageAgentEnabled.value) panelVisible.value = true;
};

const sendTask = async () => {
	const input = taskInput.value.trim();
	if (!input) return;
	initAgent();
	if (!agentRef.value) return;
	taskInput.value = '';
	messages.value.push({ id: nextId(), role: 'user', content: input });
	scrollToBottom();
	// 收起面板让 Agent 无遮挡地操作页面，任务结束或需要追问时再打开
	panelVisible.value = false;

	if (waitingForAnswer.value) {
		pendingAnswer.value = input;
		return;
	}

	try {
		const result = (await agentRef.value.execute(input)) as ExecutionResult;
		if (agentRef.value.status === 'stopped') return;
		pushAssistantMessage(result.data || (result.success ? '执行完成' : '执行失败'));
		reopenPanelAfterTask();
	} catch (error) {
		if (agentRef.value?.status === 'stopped') return;
		pushAssistantMessage(error instanceof Error ? error.message : '执行失败');
		reopenPanelAfterTask();
	}
};

const sendQuickPrompt = async (prompt: QuickPrompt) => {
	if (isRunning.value) return;
	taskInput.value = prompt.prompt;
	await sendTask();
};

const stopTask = async () => {
	try {
		await agentRef.value?.stop();
		pushAssistantMessage('已停止当前任务，可以重新发送新指令。');
	} catch (error) {
		ElMessage.error(error instanceof Error ? error.message : '停止失败');
	}
};

onKeyStroke('Escape', () => {
	if (isRunning.value && panelVisible.value) stopTask();
});

const togglePanel = () => {
	initAgent();
	panelVisible.value = !panelVisible.value;
};

const toggleConfig = () => {
	configVisible.value = !configVisible.value;
};

const closePanel = () => {
	panelVisible.value = false;
};

const clearPanel = () => {
	messages.value = [
		{
			id: 'welcome',
			role: 'assistant',
			content: '可以输入指令，我会操作当前管理端页面中可交互的区域。',
		},
	];
	historyItems.value = [];
	currentActivity.value = formatStatus(agentRef.value?.status || 'idle');
};

// Agent 配置在实例化时固定，修改遮罩/步数后销毁实例，下次发任务时按新配置重建
const resetAgentWithCurrentConfig = () => {
	if (isRunning.value) return;
	agentRef.value?.dispose();
	agentRef.value = undefined;
	agentStatus.value = 'idle';
	currentActivity.value = formatStatus('idle');
	historyItems.value = [];
};

const toggleEnableMask = () => {
	if (isRunning.value) return;
	enableMask.value = !enableMask.value;
	resetAgentWithCurrentConfig();
};

const changeMaxSteps = (event: Event) => {
	if (isRunning.value) return;
	const nextValue = Number((event.target as HTMLSelectElement).value);
	if (!maxStepOptions.includes(nextValue)) return;
	agentMaxSteps.value = nextValue;
	resetAgentWithCurrentConfig();
};

// 设置面板关闭超级助手时：收起面板并中止进行中的任务
watch(isPageAgentEnabled, (enabled) => {
	if (enabled) return;
	panelVisible.value = false;
	if (isRunning.value) {
		agentRef.value?.stop();
	}
});

onBeforeUnmount(() => {
	agentRef.value?.dispose();
});
</script>

<template>
	<div v-if="isPageAgentEnabled" class="z-[1001]" data-browser-use-ignore="true" data-page-agent-ignore="true" data-page-agent-not-interactive="true">
		<el-tooltip :content="$t('layout.pageAgentTooltip')" placement="top" effect="dark" :show-after="200" :teleported="false">
			<button
				id="open-page-agent"
				type="button"
				class="inline-flex fixed right-4 bottom-24 z-[1001] justify-center items-center p-0 m-0 mr-4 mb-16 w-16 h-16 text-sm font-medium leading-5 normal-case bg-transparent border-0 cursor-pointer transition hover:scale-105 disabled:pointer-events-none disabled:opacity-50"
				:aria-expanded="panelVisible"
				aria-haspopup="dialog"
				:data-state="panelVisible ? 'open' : 'closed'"
				data-browser-use-ignore="true"
				data-page-agent-ignore="true"
				data-page-agent-not-interactive="true"
				@click="togglePanel"
			>
				<img :src="robotIcon" alt="超级助手" class="h-14 w-14 object-contain drop-shadow-[0_10px_22px_rgba(15,23,42,0.18)]" />
			</button>
		</el-tooltip>

		<div
			v-show="panelVisible"
			class="fixed bottom-56 right-4 top-24 z-[1001] w-[680px] max-w-[calc(100vw-2rem)]"
			role="dialog"
			aria-label="超级助手"
			data-browser-use-ignore="true"
			data-page-agent-ignore="true"
			data-page-agent-not-interactive="true"
		>
			<div
				class="flex h-full min-h-[420px] w-full flex-col overflow-hidden rounded-xl border border-gray-200 bg-white shadow-[0_20px_60px_rgba(15,23,42,0.18)] dark:border-gray-700 dark:bg-gray-800"
			>
				<div
					class="flex items-center justify-between px-4 py-3 text-white border-b shrink-0 border-primary-light-3/30 bg-primary dark:border-gray-600 dark:bg-gray-700"
				>
					<div class="flex items-center min-w-0 gap-3">
						<span class="inline-flex items-center justify-center rounded-lg h-9 w-9 shrink-0 bg-white/15 ring-1 ring-white/20">
							<el-icon class="text-[20px]"><MagicStick /></el-icon>
						</span>
						<div class="min-w-0">
							<div class="flex items-center gap-2">
								<p class="text-base font-semibold truncate">超级助手</p>
								<span class="inline-flex items-center rounded-full bg-white/15 px-2 py-0.5 text-[11px] text-white/85 ring-1 ring-white/15">
									当前页面
								</span>
							</div>
							<p class="text-xs truncate text-white/75">{{ statusLabel }}</p>
						</div>
					</div>
					<div class="flex items-center space-x-2">
						<button
							@click="toggleConfig"
							class="flex items-center justify-center w-8 h-8 transition rounded-lg text-white/70 hover:bg-white/10 hover:text-white focus:outline-none"
							:class="{ 'bg-white/10 text-white': configVisible }"
							:title="configVisible ? '收起配置' : 'Agent 配置'"
						>
							<el-icon class="text-[18px]"><Setting /></el-icon>
						</button>
						<button
							@click="clearPanel"
							class="flex items-center justify-center w-8 h-8 transition rounded-lg text-white/70 hover:bg-white/10 hover:text-white focus:outline-none"
							title="清空"
						>
							<el-icon class="text-[18px]"><RefreshRight /></el-icon>
						</button>
						<button
							v-if="isRunning"
							@click="stopTask"
							class="flex items-center justify-center w-8 h-8 text-red-100 transition rounded-lg hover:bg-red-500/25 hover:text-white focus:outline-none"
							title="停止"
						>
							<el-icon class="text-[18px]"><VideoPause /></el-icon>
						</button>
						<button
							@click="closePanel"
							class="flex items-center justify-center w-8 h-8 transition rounded-lg text-white/70 hover:bg-white/10 hover:text-white focus:outline-none"
							title="关闭"
						>
							<el-icon class="text-[18px]"><Close /></el-icon>
						</button>
					</div>
				</div>

				<div v-show="configVisible" class="p-3 border-b border-gray-200 shrink-0 bg-gray-50/80 dark:border-gray-700 dark:bg-gray-900/30">
					<div class="grid grid-cols-2 gap-2 text-sm">
						<div
							class="flex items-center justify-between px-3 py-2 text-gray-700 bg-white border border-gray-200 rounded-lg shadow-sm dark:border-gray-700 dark:bg-gray-800 dark:text-gray-300"
						>
							<span>操作范围</span>
							<span class="text-primary dark:text-primary-light-3">当前页面</span>
						</div>
						<div
							class="flex items-center justify-between px-3 py-2 text-gray-700 bg-white border border-gray-200 rounded-lg shadow-sm dark:border-gray-700 dark:bg-gray-800 dark:text-gray-300"
						>
							<span>安全确认</span>
							<span class="text-primary dark:text-primary-light-3">高风险询问</span>
						</div>
						<button
							class="flex items-center justify-between px-3 py-2 text-gray-700 transition bg-white border border-gray-200 rounded-lg shadow-sm hover:border-primary/30 hover:bg-primary/5 disabled:cursor-not-allowed disabled:opacity-60 dark:border-gray-700 dark:bg-gray-800 dark:text-gray-300 dark:hover:bg-gray-700"
							:disabled="isRunning"
							@click="toggleEnableMask"
						>
							<span>操作遮罩</span>
							<span class="text-primary dark:text-primary-light-3">{{ enableMask ? '开启' : '关闭' }}</span>
						</button>
						<label
							class="flex items-center justify-between px-3 py-2 text-gray-700 bg-white border border-gray-200 rounded-lg shadow-sm dark:border-gray-700 dark:bg-gray-800 dark:text-gray-300"
						>
							<span>最大步数</span>
							<select
								:value="agentMaxSteps"
								:disabled="isRunning"
								class="px-2 py-1 text-sm text-gray-700 border border-gray-200 rounded-md outline-none bg-gray-50 focus:ring-2 focus:ring-primary disabled:cursor-not-allowed disabled:opacity-60 dark:border-gray-600 dark:bg-gray-700 dark:text-gray-100"
								@change="changeMaxSteps"
							>
								<option v-for="option in maxStepOptions" :key="option" :value="option">{{ option }}</option>
							</select>
						</label>
					</div>
				</div>

				<div ref="messageList" class="flex-1 min-h-0 p-4 space-y-4 overflow-y-auto bg-gray-50/70 dark:bg-gray-900/20">
					<div v-for="message in messages" :key="message.id" class="space-y-2">
						<div v-if="message.role === 'user'" class="flex justify-end">
							<div class="max-w-[82%] rounded-2xl rounded-br-md bg-primary px-4 py-2.5 text-white shadow-sm whitespace-pre-wrap break-words">
								{{ message.content }}
							</div>
						</div>

						<div v-else class="flex flex-col space-y-2">
							<div
								class="max-w-[82%] rounded-2xl rounded-bl-md border border-gray-200 bg-white p-4 text-gray-700 shadow-sm dark:border-gray-700 dark:bg-gray-800 dark:text-gray-200"
							>
								<div class="prose max-w-none dark:prose-invert">
									<MdRenderer :source="message.content" />
								</div>
							</div>
						</div>
					</div>

					<div
						v-if="historyItems.length"
						class="overflow-hidden bg-white border border-gray-200 shadow-sm rounded-xl dark:border-gray-700 dark:bg-gray-800"
					>
						<div class="flex items-center justify-between p-2">
							<div class="flex items-center space-x-2">
								<span class="inline-flex w-2 h-2 rounded-full bg-primary"></span>
								<span class="text-sm font-medium text-gray-700 dark:text-gray-300">执行轨迹</span>
							</div>
						</div>
						<div class="p-3 text-sm text-gray-600 border-t border-gray-200 bg-gray-50 dark:border-gray-700 dark:bg-gray-900/30 dark:text-gray-300">
							<div v-for="item in historyItems" :key="item.id" class="relative pl-3 mb-3 border-l-2 border-gray-200 last:mb-0 dark:border-gray-600">
								<span class="absolute -left-[5px] top-1 h-2 w-2 rounded-full border-2 border-gray-50 bg-primary dark:border-gray-800"></span>
								<p class="font-medium text-gray-800 dark:text-gray-200">{{ item.title }}</p>
								<p class="mt-1 overflow-auto text-xs leading-relaxed text-gray-500 break-words max-h-24 dark:text-gray-400">
									{{ item.detail }}
								</p>
							</div>
						</div>
					</div>

					<div v-if="isRunning" class="flex">
						<div class="max-w-[82%] rounded-2xl rounded-bl-md border border-gray-200 bg-white p-4 shadow-sm dark:border-gray-700 dark:bg-gray-800">
							<div class="flex items-center space-x-2 text-sm text-gray-600 dark:text-gray-300">
								<span class="inline-flex w-2 h-2 rounded-full bg-primary"></span>
								<span>{{ statusLabel }}</span>
							</div>
						</div>
					</div>
				</div>

				<div class="px-4 py-3 bg-white border-t border-gray-200 shrink-0 dark:border-gray-700 dark:bg-gray-800">
					<div class="flex items-center justify-between mb-2">
						<span class="text-xs font-medium text-gray-500 dark:text-gray-400">快捷操作</span>
						<span class="text-xs text-gray-400 dark:text-gray-500">点击立即执行</span>
					</div>
					<div class="grid grid-cols-3 gap-2">
						<button
							v-for="prompt in quickPrompts"
							:key="prompt.id"
							class="group flex min-w-0 items-start gap-2 rounded-xl border border-gray-200 bg-gray-50 px-3 py-2.5 text-left shadow-sm transition hover:-translate-y-0.5 hover:border-primary/40 hover:bg-primary/5 hover:shadow-md disabled:cursor-not-allowed disabled:opacity-60 dark:border-gray-700 dark:bg-gray-700/70 dark:hover:bg-gray-700"
							:disabled="isRunning"
							:title="prompt.prompt"
							@click="sendQuickPrompt(prompt)"
						>
							<span
								class="mt-0.5 inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-primary/10 text-primary transition group-hover:bg-primary group-hover:text-white dark:bg-primary/20 dark:text-primary-light-3"
							>
								<el-icon class="text-[16px]"><component :is="prompt.icon" /></el-icon>
							</span>
							<span class="min-w-0">
								<span class="block text-sm font-medium text-gray-800 truncate dark:text-gray-100">{{ prompt.title }}</span>
								<span class="mt-0.5 block truncate text-xs text-gray-500 dark:text-gray-400">{{ prompt.description }}</span>
							</span>
						</button>
					</div>
				</div>
				<div class="flex items-center gap-2 p-4 bg-white border-t border-gray-200 shrink-0 dark:border-gray-700 dark:bg-gray-800">
					<input
						v-model="taskInput"
						type="text"
						:placeholder="inputPlaceholder"
						:readonly="isRunning && !waitingForAnswer"
						class="w-full px-3 text-gray-900 transition border border-gray-200 outline-none h-11 rounded-xl bg-gray-50 placeholder:text-gray-500 focus:border-primary focus:bg-white focus:ring-2 focus:ring-primary/20 dark:border-gray-600 dark:bg-gray-700 dark:text-gray-100 dark:placeholder:text-gray-400 dark:focus:bg-gray-700"
						@keydown.enter.exact.prevent="sendTask"
					/>
					<button
						class="inline-flex h-11 min-w-[78px] shrink-0 items-center justify-center gap-1 rounded-xl bg-primary px-4 text-white shadow-sm transition hover:bg-primary-focus disabled:cursor-not-allowed disabled:opacity-50 dark:bg-primary-light-3 dark:hover:bg-primary-light-5"
						:disabled="!canSendTask"
						@click="sendTask"
					>
						<el-icon class="text-[16px]"><Promotion /></el-icon>
						<span class="whitespace-nowrap">发送</span>
					</button>
				</div>
			</div>
		</div>
	</div>
</template>
