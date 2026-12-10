<template>
	<div class="layout-padding">
		<div
			class="!grid min-h-[720px] grid-cols-1 gap-4 layout-padding-auto layout-padding-view min-[901px]:min-h-[calc(100vh-122px)] min-[901px]:grid-cols-[minmax(0,1fr)_minmax(360px,430px)]"
		>
			<section ref="crmFormSection" class="flex min-h-0 flex-col rounded-xl border border-br-light bg-[var(--el-bg-color)] p-4 shadow-lighter">
				<div
					class="flex items-start justify-between gap-3 pb-4 border-b border-br-extra-light"
					data-browser-use-ignore="true"
					data-page-agent-ignore="true"
					data-page-agent-not-interactive="true"
				>
					<div class="min-w-0">
						<div class="flex flex-wrap items-center gap-2">
							<h2 class="m-0 text-lg font-semibold leading-snug text-[var(--el-text-color-primary)]">{{ $t('aiOfficeUi.crmFollowUpAssistant') }}</h2>
							<el-tag type="warning" effect="light">{{ crmOptionLabel(crmForm.stage) }}</el-tag>
							<el-tag type="info" effect="plain">{{ crmOptionLabel(crmForm.followStatus) }}</el-tag>
						</div>
						<p class="mb-0 mt-1 text-sm leading-snug text-[var(--el-text-color-secondary)]">
							{{ crmForm.customerName }} · {{ crmForm.contactName }} · {{ crmForm.mobile }}
						</p>
					</div>
					<div class="flex gap-2 shrink-0">
						<el-button icon="Refresh" @click="resetForm">{{ $t('aiOfficeUi.reset') }}</el-button>
						<el-button icon="DocumentCopy" @click="copySummary">{{ $t('aiOfficeUi.copySummary') }}</el-button>
					</div>
				</div>

				<div
					class="grid grid-cols-1 mt-4 overflow-hidden rounded-xl bg-fill-lighter sm:grid-cols-3 sm:divide-x sm:divide-br"
					data-browser-use-ignore="true"
					data-page-agent-ignore="true"
					data-page-agent-not-interactive="true"
				>
					<div class="px-4 py-3">
						<div class="text-xs text-[var(--el-text-color-secondary)]">{{ $t('aiOfficeUi.estimatedAmount') }}</div>
						<div class="mt-1 text-lg font-semibold text-[var(--el-text-color-primary)]">{{ amountLabel }}</div>
					</div>
					<div class="px-4 py-3">
						<div class="text-xs text-[var(--el-text-color-secondary)]">{{ $t('aiOfficeUi.productsOfInterest') }}</div>
						<div class="mt-1 truncate text-sm font-medium text-[var(--el-text-color-primary)]">{{ crmForm.intentProduct }}</div>
					</div>
					<div class="px-4 py-3">
						<div class="text-xs text-[var(--el-text-color-secondary)]">{{ $t('aiOfficeUi.nextFollowUp') }}</div>
						<div class="mt-1 truncate text-sm font-medium text-[var(--el-text-color-primary)]">{{ nextFollowLabel }}</div>
					</div>
				</div>

				<el-form :model="crmForm" label-position="top" class="flex-1 min-h-0 pr-1 mt-5 overflow-y-auto overflow-x-hidden">
					<div class="flex items-center justify-between pb-2 mb-3 border-b border-br-extra-light">
						<span class="text-sm font-semibold text-[var(--el-text-color-primary)]">{{ $t('aiOfficeUi.customerProfile') }}</span>
						<span class="text-xs text-[var(--el-text-color-secondary)]">{{ $t('aiOfficeUi.basicInformation') }}</span>
					</div>
					<div class="grid grid-cols-1 gap-x-4 sm:grid-cols-2">
						<el-form-item :label="$t('aiOfficeUi.customerName')">
							<el-input v-model="crmForm.customerName" clearable />
						</el-form-item>
						<el-form-item :label="$t('aiOfficeUi.contact')">
							<el-input v-model="crmForm.contactName" clearable />
						</el-form-item>
						<el-form-item :label="$t('aiOfficeUi.mobileNumber')">
							<el-input v-model="crmForm.mobile" clearable />
						</el-form-item>
						<el-form-item :label="$t('aiOfficeUi.productsOfInterest')">
							<el-input v-model="crmForm.intentProduct" clearable />
						</el-form-item>
					</div>

					<div class="flex items-center justify-between pb-2 mt-2 mb-3 border-b border-br-extra-light">
						<span class="text-sm font-semibold text-[var(--el-text-color-primary)]">{{ $t('aiOfficeUi.followUpStatus') }}</span>
						<span class="text-xs text-[var(--el-text-color-secondary)]">{{ $t('aiOfficeUi.theAgentCanUpdateThisDirectly') }}</span>
					</div>
					<div class="grid grid-cols-1 gap-x-4 sm:grid-cols-2">
						<el-form-item :label="$t('aiOfficeUi.customerStage')">
							<el-select v-model="crmForm.stage" class="w-full">
								<el-option v-for="item in stageOptions" :key="item" :label="crmOptionLabel(item)" :value="item" />
							</el-select>
						</el-form-item>
						<el-form-item :label="$t('aiOfficeUi.followUpStatus')">
							<el-select v-model="crmForm.followStatus" class="w-full">
								<el-option v-for="item in followStatusOptions" :key="item" :label="crmOptionLabel(item)" :value="item" />
							</el-select>
						</el-form-item>
						<el-form-item :label="$t('aiOfficeUi.estimatedAmount')">
							<el-input-number v-model="crmForm.expectedAmount" :min="0" :step="1000" class="w-full" />
						</el-form-item>
						<el-form-item :label="$t('aiOfficeUi.nextFollowUp')">
							<el-date-picker v-model="crmForm.nextFollowTime" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" class="w-full" />
						</el-form-item>
						<el-form-item :label="$t('aiOfficeUi.followUpNotes')" class="sm:col-span-2">
							<el-input v-model="crmForm.remark" type="textarea" :rows="6" resize="none" />
						</el-form-item>
					</div>
				</el-form>
			</section>

			<section
				class="flex min-h-0 flex-col overflow-hidden rounded-xl border border-br-light bg-[var(--el-bg-color)] p-4 shadow-lighter"
				data-browser-use-ignore="true"
				data-page-agent-ignore="true"
				data-page-agent-not-interactive="true"
			>
				<div class="flex items-start justify-between gap-3 pb-3 border-b border-br-extra-light">
					<div class="min-w-0">
						<h3 class="m-0 text-lg font-semibold leading-snug text-[var(--el-text-color-primary)]">Agent Panel</h3>
						<p class="mb-0 mt-1 text-sm leading-snug text-[var(--el-text-color-secondary)]">
							{{ $t('aiOfficeUi.describeTheProgressTheAgentUpdatesTheFieldsOn') }}
						</p>
					</div>
					<el-tag :type="statusTagType">{{ statusLabel }}</el-tag>
				</div>

				<div class="flex flex-wrap gap-2 mt-3">
					<el-button v-for="(prompt, index) in quickPrompts" :key="prompt" size="small" plain round @click="fillPrompt(prompt)">
						{{ $t(quickPromptKeys[index]) }}
					</el-button>
				</div>

				<div ref="messageList" class="flex-1 min-h-0 mt-3 overflow-auto rounded-xl bg-fill-lighter p-3.5">
					<div v-for="message in messages" :key="message.id" class="mb-3" :class="message.role === 'user' ? 'text-right' : 'text-left'">
						<div class="mb-1 text-xs text-[var(--el-text-color-secondary)]">{{ message.role === 'user' ? $t('aiOfficeUi.me') : 'Agent' }}</div>
						<div
							v-if="message.role === 'user'"
							class="inline-block max-w-full rounded-2xl rounded-br-md bg-primary px-3.5 py-2.5 text-left leading-relaxed break-words whitespace-pre-wrap text-white"
						>
							{{ message.content }}
						</div>
						<div
							v-else
							class="inline-block max-w-full rounded-2xl rounded-bl-md border border-br-extra-light bg-[var(--el-bg-color)] px-3.5 py-2.5 text-left leading-relaxed break-words text-[var(--el-text-color-primary)]"
						>
							<MdRenderer :source="message.id === 'welcome' ? $t('aiOfficeUi.describeTheLatestCustomerProgressIWillUpdateThe') : message.content" />
						</div>
					</div>

					<div v-if="historyItems.length" class="mt-4 border-t border-br pt-2.5">
						<div class="mb-2.5 text-xs font-semibold text-[var(--el-text-color-primary)]">{{ $t('aiOfficeUi.executionTrace') }}</div>
						<div v-for="item in historyItems" :key="item.id" class="relative mb-2.5 flex flex-col gap-1 border-l-2 border-br pl-3 text-xs">
							<span class="absolute -left-[5px] top-1 size-2 rounded-full border-2 border-[var(--el-bg-color)] bg-primary"></span>
							<span class="font-medium text-[var(--el-text-color-primary)]">{{ item.title }}</span>
							<small class="leading-normal break-words text-[var(--el-text-color-secondary)]">{{ item.detail }}</small>
						</div>
					</div>
				</div>

				<div class="mt-3 flex flex-col gap-2.5 border-t border-br-extra-light pt-3">
					<el-input
						v-model="taskInput"
						type="textarea"
						:rows="3"
						:disabled="isRunning && !waitingForAnswer"
						:placeholder="inputPlaceholder"
						resize="none"
						@keydown.enter.exact.prevent="sendTask"
					/>
					<div class="flex items-center justify-between gap-3">
						<el-button @click="clearChat">{{ $t('aiOfficeUi.clearConversation') }}</el-button>
						<div class="flex gap-2">
							<el-button v-if="isRunning" type="danger" plain @click="exitAgent">{{ $t('aiOfficeUi.exitAgentESC') }}</el-button>
							<el-button v-if="!isRunning || waitingForAnswer" type="primary" :disabled="!taskInput.trim()" @click="sendTask">{{
								$t('aiOfficeUi.send')
							}}</el-button>
						</div>
					</div>
				</div>
			</section>
		</div>
	</div>
</template>

<script setup lang="ts" name="CrmAgent">
import { i18n } from '/@/i18n';

import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, shallowRef, useTemplateRef } from 'vue';
import { ElMessage } from 'element-plus';
import { onKeyStroke, until, useClipboard, useEventListener } from '@vueuse/core';
import { PageAgentCore, type AgentActivity, type AgentStatus, type ExecutionResult, type HistoricalEvent } from 'page-agent';
import { PageController } from '@page-agent/page-controller';
import MdRenderer from '/@/components/MdRenderer/MdRenderer.vue';
import { Session } from '/@/utils/storage';
import { CommonHeaderEnum } from '/@/utils/request';
import other from '/@/utils/other';

interface CrmForm {
	customerName: string;
	contactName: string;
	mobile: string;
	stage: string;
	followStatus: string;
	intentProduct: string;
	expectedAmount: number;
	nextFollowTime: string;
	remark: string;
}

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

type TagType = 'success' | 'warning' | 'danger' | 'info';
type CrmTextKey = 'customerName' | 'contactName' | 'mobile' | 'intentProduct' | 'nextFollowTime' | 'remark';

const createInitialForm = (): CrmForm => ({
	customerName: '上海云启科技有限公司',
	contactName: '王晓峰',
	mobile: '13800138000',
	stage: '初步接洽',
	followStatus: '待跟进',
	intentProduct: 'PIG AI 知识库',
	expectedAmount: 50000,
	nextFollowTime: '2026-07-06 10:00:00',
	remark: '客户关注私有化部署和权限控制，需补充报价方案。',
});

const crmOptionLabel = (value: string) => {
	const keys: Record<string, string> = {
		初步接洽: 'aiOfficeUi.initialContact',
		需求确认: 'aiOfficeUi.requirementsConfirmed',
		方案报价: 'aiOfficeUi.proposalQuotation',
		商机推进: 'aiOfficeUi.opportunityDevelopment',
		赢单: 'aiOfficeUi.won',
		输单: 'aiOfficeUi.lost',
		待跟进: 'aiOfficeUi.pendingFollowUp',
		已联系: 'aiOfficeUi.contacted',
		需回访: 'aiOfficeUi.followUpRequired',
		方案中: 'aiOfficeUi.proposalInProgress',
		已成交: 'aiOfficeUi.dealClosed',
	};
	return keys[value] ? i18n.global.t(keys[value]) : value;
};
const stageOptions = ['初步接洽', '需求确认', '方案报价', '商机推进', '赢单', '输单'];
const followStatusOptions = ['待跟进', '已联系', '需回访', '方案中', '已成交'];
const quickPromptKeys = ['aiOfficeUi.exampleBudgetFollowUp', 'aiOfficeUi.exampleContactProducts', 'aiOfficeUi.exampleFollowUpProposal'];
const quickPrompts = [
	'客户预算 8 万，下周二回访，阶段改成商机推进。',
	'联系人改成李雷，客户关注 AI 办公和知识库。',
	'跟进状态改为需回访，备注补充需要发送私有化部署方案。',
];

const messageListRef = useTemplateRef<HTMLElement>('messageList');
const crmFormSectionRef = useTemplateRef<HTMLElement>('crmFormSection');
const crmForm = reactive<CrmForm>(createInitialForm());
const taskInput = shallowRef('');
const messages = ref<ChatMessage[]>([
	{
		id: 'welcome',
		role: 'assistant',
		content: i18n.global.t('aiOfficeUi.describeTheLatestCustomerProgressIWillUpdateThe'),
	},
]);
const historyItems = ref<HistoryItem[]>([]);
const currentActivity = shallowRef('');
const waitingForAnswer = shallowRef(false);
const pendingAnswer = shallowRef('');
const agentRef = shallowRef<PageAgentCore>();
// agent.status 是普通 getter 不具备响应式，statuschange 事件同步到这里驱动 UI
const agentStatus = shallowRef<AgentStatus>('idle');

const isPreviewMode = import.meta.env.VITE_PREVIEW_MODEL === 'true';
const { copy } = useClipboard({ legacy: true });
const isRunning = computed(() => agentStatus.value === 'running');
const inputPlaceholder = computed(() => {
	if (waitingForAnswer.value) return i18n.global.t('aiOfficeUi.enterAdditionalInformationOrPressESCToExitThe');
	if (isRunning.value) return i18n.global.t('aiOfficeUi.theAgentIsRunningPressESCToExit');
	return i18n.global.t('aiOfficeUi.forExampleCustomerBudgetIs80000FollowUpNext');
});
const amountLabel = computed(() => `¥${Number(crmForm.expectedAmount || 0).toLocaleString('zh-CN')}`);
const nextFollowLabel = computed(() => crmForm.nextFollowTime || i18n.global.t('aiOfficeUi.notSet'));
const statusLabel = computed(() => currentActivity.value || agentStatus.value);
const statusTagType = computed<TagType>(() => {
	const status = agentStatus.value;
	if (status === 'running') return 'warning';
	if (status === 'error') return 'danger';
	if (status === 'stopped') return 'info';
	return 'success';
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

const createPreviewFetch = (): typeof fetch => {
	return (input, init) => fetch(input, init);
};

const findFormItem = (label: string) => {
	const root = crmFormSectionRef.value;
	if (!root) return null;
	return Array.from(root.querySelectorAll<HTMLElement>('.el-form-item')).find(
		(item) => item.querySelector('.el-form-item__label')?.textContent?.trim() === label
	);
};

const readFormValue = (label: string) => {
	const field = findFormItem(label)?.querySelector<HTMLInputElement | HTMLTextAreaElement>('input, textarea');
	return field?.value;
};

const readSelectedOption = (label: string, options: string[]) => {
	const text = findFormItem(label)?.textContent || '';
	return options.find((item) => text.includes(crmOptionLabel(item)));
};

const parseAmount = (value: string) => {
	const matched = value.replace(/,/g, '').match(/\d+(\.\d+)?/);
	if (!matched) return undefined;
	const amount = Number(matched[0]);
	if (!Number.isFinite(amount)) return undefined;
	return value.includes('万') ? amount * 10000 : amount;
};

const syncTextField = (label: string, key: CrmTextKey) => {
	const value = readFormValue(label);
	if (value !== undefined) crmForm[key] = value.trim();
};

const syncCrmFormFromDom = async () => {
	await nextTick();
	// ponytail: page-level Element Plus bridge; move to PageAgent adapter if reused.
	syncTextField(i18n.global.t('aiOfficeUi.customerName'), 'customerName');
	syncTextField(i18n.global.t('aiOfficeUi.contact'), 'contactName');
	syncTextField(i18n.global.t('aiOfficeUi.mobileNumber'), 'mobile');
	syncTextField(i18n.global.t('aiOfficeUi.productsOfInterest'), 'intentProduct');
	syncTextField(i18n.global.t('aiOfficeUi.nextFollowUp'), 'nextFollowTime');
	syncTextField(i18n.global.t('aiOfficeUi.followUpNotes'), 'remark');
	const stage = readSelectedOption(i18n.global.t('aiOfficeUi.customerStage'), stageOptions);
	const followStatus = readSelectedOption(i18n.global.t('aiOfficeUi.followUpStatus'), followStatusOptions);
	const amount = parseAmount(readFormValue(i18n.global.t('aiOfficeUi.estimatedAmount')) || '');
	if (stage) crmForm.stage = stage;
	if (followStatus) crmForm.followStatus = followStatus;
	if (amount !== undefined) crmForm.expectedAmount = amount;
};

// page-agent 模拟输入是程序化赋值，不会设置浏览器 dirty flag，blur 时原生 change 不触发，
// el-input-number 的编辑态（userInput）被 blur 清掉却未提交，显示回退到修改前的值
// （alibaba/page-agent#572）。对合成 input 事件立刻补发 change，让组件在 blur 前完成提交。
const commitAgentNumberInput = (event: Event) => {
	const target = event.target as HTMLElement | null;
	if (!event.isTrusted && target?.matches('.el-input-number input')) {
		target.dispatchEvent(new Event('change', { bubbles: true }));
	}
};
useEventListener(crmFormSectionRef, 'input', commitAgentNumberInput);

const initAgent = () => {
	const pageController = new PageController({ enableMask: true });
	const agent = new PageAgentCore({
		pageController,
		baseURL: pageAgentBaseURL(),
		model: isPreviewMode ? 'qwen3.5-plus' : 'page-agent-proxy',
		language: 'zh-CN',
		maxSteps: 12,
		customFetch: isPreviewMode ? createPreviewFetch() : createAuthFetch(),
		onAfterStep: syncCrmFormFromDom,
		onAfterTask: syncCrmFormFromDom,
		instructions: {
			system:
				'你只能更新当前 CRM 跟进助手页面左侧表单字段。不要提交真实业务，不要跳转页面，不要操作菜单。字段包括客户名称、联系人、手机号、客户阶段、跟进状态、意向产品、预计金额、下次跟进时间、跟进备注。预计金额输入框只能填纯数字，单位为元（例如 8 万填 80000）。',
		},
	});

	agent.onAskUser = async (question, options) => {
		const signal = options?.signal;
		waitingForAnswer.value = true;
		pendingAnswer.value = '';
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

const handleStatusChange = () => {
	agentStatus.value = agentRef.value?.status || 'idle';
	currentActivity.value = agentStatus.value;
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
	if (activity.type === 'thinking') return i18n.global.t('aiOfficeUi.thinking');
	if (activity.type === 'executing') return i18n.global.t('aiOfficeUi.runP0', { p0: activity.tool });
	if (activity.type === 'executed') return i18n.global.t('aiOfficeUi.completeP0', { p0: activity.tool });
	if (activity.type === 'retrying') return i18n.global.t('aiOfficeUi.retryP0P1', { p0: activity.attempt, p1: activity.maxAttempts });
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
				title: i18n.global.t('aiOfficeUi.stepP0P1', { p0: event.stepIndex + 1, p1: action ? `：${action.name}` : '' }),
				detail: formatEventValue(action?.output || event.reflection?.next_goal),
			},
		];
	}
	if (event.type === 'error' || event.type === 'retry') {
		return [{ id: `${event.type}-${index}`, title: event.type, detail: event.message }];
	}
	if (event.type === 'observation') {
		return [
			{
				id: `observation-${index}`,
				get title() {
					return i18n.global.t('aiOfficeUi.observe');
				},
				detail: event.content,
			},
		];
	}
	return [];
};

const resetForm = () => {
	Object.assign(crmForm, createInitialForm());
	ElMessage.success(i18n.global.t('aiOfficeUi.sampleCustomerRestored'));
};

const currentSummary = () => {
	return i18n.global.t('aiOfficeUi.customerP0ContactP1MobileP2StageP3Status', {
		p0: crmForm.customerName,
		p1: crmForm.contactName,
		p2: crmForm.mobile,
		p3: crmForm.stage,
		p4: crmForm.followStatus,
		p5: crmForm.intentProduct,
		p6: crmForm.expectedAmount,
		p7: crmForm.nextFollowTime,
		p8: crmForm.remark,
	});
};

const copySummary = async () => {
	try {
		await copy(currentSummary());
		ElMessage.success(i18n.global.t('aiOfficeUi.summaryCopied'));
	} catch {
		ElMessage.error(i18n.global.t('aiOfficeUi.cannotCopy'));
	}
};

const fillPrompt = (prompt: string) => {
	taskInput.value = prompt;
};

const pushAssistantMessage = (content: string) => {
	messages.value.push({ id: nextId(), role: 'assistant', content });
	scrollToBottom();
};

const sendTask = async () => {
	const input = taskInput.value.trim();
	if (!input || !agentRef.value) return;
	taskInput.value = '';
	messages.value.push({ id: nextId(), role: 'user', content: input });
	scrollToBottom();

	if (waitingForAnswer.value) {
		pendingAnswer.value = input;
		return;
	}

	try {
		const result = (await agentRef.value.execute(input)) as ExecutionResult;
		if (agentRef.value.status === 'stopped') return;
		pushAssistantMessage(
			result.data || (result.success ? i18n.global.t('aiOfficeUi.executionComplete') : i18n.global.t('aiOfficeUi.executionFailed'))
		);
	} catch (error) {
		if (agentRef.value?.status === 'stopped') return;
		pushAssistantMessage(error instanceof Error ? error.message : i18n.global.t('aiOfficeUi.executionFailed'));
	}
};

// 主动退出：stop() 会 abort ask_user 的 signal，任务不会卡在等待补充信息的状态
const exitAgent = async () => {
	try {
		await agentRef.value?.stop();
		pushAssistantMessage(i18n.global.t('aiOfficeUi.exitedTheCurrentTaskYouCanSendANew'));
	} catch (error) {
		ElMessage.error(error instanceof Error ? error.message : i18n.global.t('aiOfficeUi.cannotExit'));
	}
};

onKeyStroke('Escape', () => {
	if (isRunning.value) exitAgent();
});

const clearChat = () => {
	messages.value = [];
	historyItems.value = [];
	currentActivity.value = agentRef.value?.status || '';
};

onMounted(initAgent);

onBeforeUnmount(() => {
	agentRef.value?.dispose();
});
</script>
