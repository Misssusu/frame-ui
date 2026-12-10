<script setup lang="ts" name="AiDatasetMountDialog">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { computed, defineAsyncComponent, onUnmounted, shallowRef, watch } from 'vue';
import { useIntervalFn } from '@vueuse/core';
import { useMessage } from '/@/hooks/message';
import {
	createIlinkBindSession,
	getIlinkBindSessionStatus,
	getIlinkCurrentBindStatus,
	type ILinkBindStatus,
	type ILinkBindSession,
	type ILinkBindSessionStatus,
	type ILinkBotLoginStatus,
	type ILinkFrontStatus,
} from '/@/api/knowledge/ilink';
import commonFunction from '/@/utils/commonFunction';
import { Session } from '/@/utils/storage';
import linkIcon from '/@/assets/ai/link.svg?url';
import iframeIcon from '/@/assets/ai/iframe.svg?url';
import scriptIcon from '/@/assets/ai/script.svg?url';
import wechatIcon from '/@/assets/icons/wechat.svg?url';

const { copyText } = commonFunction();
const message = useMessage();
const VueQrcode = defineAsyncComponent(() => import('@chenfengyuan/vue-qrcode'));

const METHOD_LINK = 1;
const METHOD_IFRAME = 2;
const METHOD_SCRIPT = 3;
const METHOD_ILINK = 4;
type MountMethod = typeof METHOD_LINK | typeof METHOD_IFRAME | typeof METHOD_SCRIPT | typeof METHOD_ILINK;
type MountMethodInfo = {
	value: MountMethod;
	label: string;
	description: string;
	icon: string;
};
const ILINK_STATUS = {
	botLoggedIn: 'LOGGED_IN',
	botWaitScan: 'WAIT_SCAN',
	botExpired: 'EXPIRED',
	botDisabled: 'DISABLED',
	bindWaitMessage: 'WAIT_MESSAGE',
	bindBound: 'BOUND',
	bindExpired: 'EXPIRED',
	frontExpired: 'EXPIRED',
} as const satisfies Record<string, ILinkBindStatus | ILinkBotLoginStatus | ILinkFrontStatus>;
const panelTextMap = computed<Record<MountMethod, { title: string; description: string }>>(() => ({
	[METHOD_LINK]: {
		title: t('knowledgeAiDataset.link'),
		description: t('knowledgeAiDataset.openOrShareThisLinkInABrowserItIncludesTheCurrent'),
	},
	[METHOD_IFRAME]: {
		title: t('knowledgeAiDataset.iframeCode'),
		description: t('knowledgeAiDataset.embedTheKnowledgeBaseInAnExistingPageAndPreserveYourSite'),
	},
	[METHOD_SCRIPT]: {
		title: t('knowledgeAiDataset.scriptCode'),
		description: t('knowledgeAiDataset.addAFloatingChatEntryToYourSiteWhenTheScriptLoads'),
	},
	[METHOD_ILINK]: {
		title: t('knowledgeAiDataset.scanToBind'),
		description: t('knowledgeAiDataset.scanTheQrCodeWithWechatToBindTheIlinkUserTo'),
	},
}));

const dialogVisible = shallowRef(false);
const selectedDatasetId = shallowRef('');
const selectedMethod = shallowRef<MountMethod>(METHOD_LINK);
const cacheBuster = shallowRef(Date.now());
const ilinkChecking = shallowRef(false);
const ilinkLoading = shallowRef(false);
const ilinkCurrentStatus = shallowRef<ILinkBindSessionStatus | null>(null);
const ilinkSession = shallowRef<ILinkBindSession | null>(null);
const ilinkStatus = shallowRef<ILinkBindSessionStatus | null>(null);
const ilinkRequestSeq = shallowRef(0);
const ilinkPolling = shallowRef(false);
const methodList = computed<MountMethodInfo[]>(() => [
	{ value: METHOD_LINK, label: t('knowledgeAiDataset.directLink'), description: t('knowledgeAiDataset.openOrShareALink'), icon: linkIcon },
	{
		value: METHOD_IFRAME,
		label: t('knowledgeAiDataset.iframeEmbedding'),
		description: t('knowledgeAiDataset.embedInAnExistingPage'),
		icon: iframeIcon,
	},
	{
		value: METHOD_SCRIPT,
		label: t('knowledgeAiDataset.scriptIntegration'),
		description: t('knowledgeAiDataset.addAFloatingEntryToYourSite'),
		icon: scriptIcon,
	},
	{ value: METHOD_ILINK, label: 'iLink Bot', description: t('knowledgeAiDataset.chatAfterBindingThroughAWechatQrCode'), icon: wechatIcon },
]);
const qrCodeOptions = {
	width: 188,
	height: 188,
	margin: 1,
	scale: 1,
};

const currentHostname = window.location.origin;
const isMicro = computed(() => (import.meta.env.VITE_IS_MICRO === 'true' ? 1 : 0));
const tenantId = computed(() => String(Session.getTenant()));
const selectedMethodItem = computed(() => methodList.value.find((item) => item.value === selectedMethod.value) ?? methodList.value[0]);
const panelText = computed(() => panelTextMap.value[selectedMethod.value] ?? panelTextMap.value[METHOD_SCRIPT]);
const panelTitle = computed(() => panelText.value.title);
const panelDescription = computed(() => panelText.value.description);
const copyButtonText = computed(() => (selectedMethod.value === METHOD_LINK ? t('knowledgeAiDataset.copyLink') : t('knowledgeAiDataset.copyCode')));
const isIlinkMethod = computed(() => selectedMethod.value === METHOD_ILINK);

const url = computed(() => `${currentHostname}/bot/index.html#/${isMicro.value}/dataset/${selectedDatasetId.value}/${tenantId.value}/chat`);
const iframe = computed(() => `<iframe src="${url.value}" style="width: 100%; height: 100%;" frameborder="0" allow="microphone"/>`);
const script = computed(
	() =>
		`<script id="chatbot-iframe" src="${currentHostname}/bot/embed.min.js?t=${cacheBuster.value}" data-bot-src="${url.value}" async defer><\/script>`
);

const methodContent = computed(() => {
	if (selectedMethod.value === METHOD_LINK) {
		return url.value;
	}
	if (selectedMethod.value === METHOD_IFRAME) {
		return iframe.value;
	}
	if (selectedMethod.value === METHOD_ILINK) {
		return '';
	}
	return script.value;
});
const ilinkScene = computed(() => ilinkSession.value?.scene || ilinkSession.value?.code || '');
const ilinkQrContent = computed(() => ilinkSession.value?.qrCodeContent || ilinkSession.value?.bindQrContent || '');
const ilinkReady = computed(() => Boolean(ilinkSession.value?.ready));
const ilinkActiveStatus = computed(() => ilinkStatus.value || ilinkCurrentStatus.value);
const ilinkCurrentBound = computed(() => isBoundIlinkStatus(ilinkCurrentStatus.value));
const ilinkBound = computed(() =>
	Boolean(ilinkCurrentBound.value || isBoundIlinkStatus(ilinkStatus.value) || isIlinkSessionBindStatus(ILINK_STATUS.bindBound))
);
const ilinkExpired = computed(() => isExpiredIlinkStatus(ilinkActiveStatus.value) || isIlinkSessionBindStatus(ILINK_STATUS.bindExpired));
const ilinkWaitingMessage = computed(() => Boolean(ilinkActiveStatus.value?.waitingMessage || isIlinkActiveBindStatus(ILINK_STATUS.bindWaitMessage)));
const ilinkBusy = computed(() => ilinkChecking.value || ilinkLoading.value);
const ilinkStatusText = computed(() => {
	if (ilinkChecking.value) {
		return t('knowledgeAiDataset.checkBindingStatus');
	}
	if (ilinkCurrentBound.value && !ilinkSession.value) {
		return t('knowledgeAiDataset.bound');
	}
	if (ilinkBound.value) {
		return t('knowledgeAiDataset.bindingComplete');
	}
	if (ilinkExpired.value) {
		return t('knowledgeAiDataset.expired');
	}
	if (ilinkWaitingMessage.value) {
		return t('knowledgeAiDataset.waitingForWechatMessageConfirmation');
	}
	if (ilinkReady.value) {
		return t('knowledgeAiDataset.waitingForAWechatScan');
	}
	return t('knowledgeAiDataset.waitingToGenerateAQrCode');
});
const ilinkStatusType = computed<'success' | 'info' | 'warning'>(() => {
	if (ilinkChecking.value) {
		return 'info';
	}
	if (ilinkBound.value) {
		return 'success';
	}
	if (ilinkExpired.value || !ilinkSession.value?.ready) {
		return 'warning';
	}
	return 'info';
});
const ilinkExpireText = computed(() => {
	const expireTime = ilinkActiveStatus.value?.expireTime || ilinkSession.value?.expireTime;
	if (!expireTime) {
		return '';
	}
	return t('knowledgeAiDataset.expiresAtTime', { time: expireTime.replace('T', ' ') });
});
const ilinkLoginMessage = computed(() => {
	if (ilinkChecking.value) {
		return t('knowledgeAiDataset.checkingTheCurrentBindingStatus');
	}
	if (!ilinkSession.value) {
		if (ilinkCurrentBound.value) {
			return t('knowledgeAiDataset.bound');
		}
		return ilinkCurrentStatus.value?.message || '';
	}
	if (ilinkSession.value.ready) {
		return '';
	}
	return ilinkSession.value.message || t('knowledgeAiDataset.ilinkBotIsTemporarilyUnavailable');
});
const ilinkBotStatusText = computed(() => {
	const botLoginStatus = ilinkActiveStatus.value?.botLoginStatus || ilinkSession.value?.botLoginStatus;
	if (botLoginStatus === ILINK_STATUS.botLoggedIn || ilinkSession.value?.loggedIn) {
		return t('knowledgeAiDataset.loggedIn');
	}
	if (botLoginStatus === ILINK_STATUS.botWaitScan) {
		return t('knowledgeAiDataset.waitingForAScan');
	}
	if (botLoginStatus === ILINK_STATUS.botExpired) {
		return t('knowledgeAiDataset.expired');
	}
	if (botLoginStatus === ILINK_STATUS.botDisabled) {
		return t('knowledgeAiDataset.disabled');
	}
	if (ilinkChecking.value) {
		return t('knowledgeAiDataset.checking');
	}
	return ilinkSession.value ? t('knowledgeAiDataset.notLoggedIn') : t('knowledgeAiDataset.notGenerated');
});
const ilinkFromUserId = computed(() => ilinkActiveStatus.value?.ilinkUserId || ilinkSession.value?.ilinkUserId || '');
const ilinkActionText = computed(() => {
	if (ilinkBound.value) {
		return t('knowledgeAiDataset.bindAgain');
	}
	if (ilinkQrContent.value) {
		return t('knowledgeAiDataset.refresh');
	}
	return t('knowledgeAiDataset.generateQrCode');
});
const ilinkTipText = computed(() => {
	if (ilinkBound.value) {
		return t('knowledgeAiDataset.toChangeTheWechatUserSelectBindAgainToGenerateANew');
	}
	return t('knowledgeAiDataset.scanTheQrCodeOnTheLeftWithWechatToCompleteBinding');
});

const { pause: pauseIlinkPoll, resume: resumeIlinkPoll } = useIntervalFn(
	() => {
		pollIlinkBindStatus();
	},
	2500,
	{ immediate: false }
);

function selectMethod(value: MountMethod) {
	selectedMethod.value = value;
	if (value === METHOD_ILINK) {
		loadIlinkCurrentStatus();
		return;
	}
	resetIlinkBind();
}

function isSelectedMethod(value: MountMethod) {
	return selectedMethod.value === value;
}

function getMethodCardClass(value: MountMethod) {
	if (isSelectedMethod(value)) {
		return 'border-primary ring-2 ring-primary/25 dark:border-primary-light-3 dark:ring-primary/20';
	}

	return 'border-slate-200/90 bg-white/95 hover:border-primary-light-5 dark:border-[var(--next-border-color)] dark:bg-slate-800/85 dark:hover:border-primary-light-3';
}

function openText(targetUrl: string) {
	window.open(targetUrl, '_blank');
}

async function loadIlinkCurrentStatus() {
	if (!selectedDatasetId.value) {
		return;
	}
	const datasetId = selectedDatasetId.value;
	pauseIlinkPoll();
	const requestSeq = nextIlinkRequestSeq();
	ilinkChecking.value = true;
	ilinkLoading.value = false;
	ilinkPolling.value = false;
	ilinkCurrentStatus.value = null;
	ilinkSession.value = null;
	ilinkStatus.value = null;
	let shouldCreateBind = false;
	try {
		const response = await getIlinkCurrentBindStatus(datasetId);
		if (!isCurrentIlinkRequest(requestSeq, datasetId)) {
			return;
		}
		ilinkCurrentStatus.value = response.data;
		shouldCreateBind = !isBoundIlinkStatus(response.data);
	} catch (error: unknown) {
		if (!isCurrentIlinkRequest(requestSeq, datasetId)) {
			return;
		}
		message.error(getErrorMessage(error, t('knowledgeAiDataset.cannotCheckTheIlinkBindingStatus')));
	} finally {
		if (isCurrentIlinkRequest(requestSeq, datasetId)) {
			ilinkChecking.value = false;
		}
	}
	if (shouldCreateBind && isCurrentIlinkRequest(requestSeq, datasetId)) {
		await createIlinkBind();
	}
}

async function createIlinkBind() {
	if (!selectedDatasetId.value) {
		return;
	}
	const datasetId = selectedDatasetId.value;
	pauseIlinkPoll();
	const requestSeq = nextIlinkRequestSeq();
	ilinkPolling.value = false;
	ilinkLoading.value = true;
	ilinkCurrentStatus.value = null;
	ilinkStatus.value = null;
	try {
		const response = await createIlinkBindSession(datasetId);
		if (!isCurrentIlinkRequest(requestSeq, datasetId)) {
			return;
		}
		ilinkSession.value = response.data;
		if (ilinkSession.value?.ready && ilinkScene.value) {
			resumeIlinkPoll();
		}
	} catch (error: unknown) {
		if (!isCurrentIlinkRequest(requestSeq, datasetId)) {
			return;
		}
		ilinkSession.value = null;
		message.error(getErrorMessage(error, t('knowledgeAiDataset.cannotGenerateTheIlinkQrCode')));
	} finally {
		if (isCurrentIlinkRequest(requestSeq, datasetId)) {
			ilinkLoading.value = false;
		}
	}
}

async function pollIlinkBindStatus() {
	const scene = ilinkScene.value;
	const requestSeq = ilinkRequestSeq.value;
	if (!scene) {
		pauseIlinkPoll();
		return;
	}
	if (ilinkPolling.value) {
		return;
	}
	ilinkPolling.value = true;
	try {
		const response = await getIlinkBindSessionStatus(scene);
		if (!isCurrentIlinkPoll(requestSeq, scene, response.data)) {
			return;
		}
		ilinkStatus.value = response.data;
		if (ilinkBound.value || ilinkExpired.value) {
			pauseIlinkPoll();
		}
	} catch (error: unknown) {
		if (!isCurrentIlinkPoll(requestSeq, scene)) {
			return;
		}
		pauseIlinkPoll();
		message.error(getErrorMessage(error, t('knowledgeAiDataset.cannotCheckTheIlinkBindingStatus')));
	} finally {
		if (ilinkRequestSeq.value === requestSeq) {
			ilinkPolling.value = false;
		}
	}
}

function resetIlinkBind() {
	nextIlinkRequestSeq();
	pauseIlinkPoll();
	ilinkChecking.value = false;
	ilinkLoading.value = false;
	ilinkPolling.value = false;
	ilinkCurrentStatus.value = null;
	ilinkSession.value = null;
	ilinkStatus.value = null;
}

function nextIlinkRequestSeq() {
	ilinkRequestSeq.value += 1;
	return ilinkRequestSeq.value;
}

function isCurrentIlinkRequest(requestSeq: number, datasetId: string) {
	return (
		ilinkRequestSeq.value === requestSeq && dialogVisible.value && selectedMethod.value === METHOD_ILINK && selectedDatasetId.value === datasetId
	);
}

function isCurrentIlinkPoll(requestSeq: number, scene: string, status?: ILinkBindSessionStatus | null) {
	if (ilinkRequestSeq.value !== requestSeq || !dialogVisible.value || selectedMethod.value !== METHOD_ILINK || ilinkScene.value !== scene) {
		return false;
	}
	const responseScene = status?.scene || status?.code || '';
	return !responseScene || responseScene === scene;
}

function isBoundIlinkStatus(status?: ILinkBindSessionStatus | null) {
	return Boolean(status?.bound || status?.status === ILINK_STATUS.bindBound || status?.bindStatus === ILINK_STATUS.bindBound);
}

function isExpiredIlinkStatus(status?: ILinkBindSessionStatus | null) {
	return Boolean(status?.status === ILINK_STATUS.frontExpired || status?.bindStatus === ILINK_STATUS.bindExpired);
}

function isIlinkActiveBindStatus(bindStatus: ILinkBindStatus) {
	return ilinkActiveStatus.value?.bindStatus === bindStatus || isIlinkSessionBindStatus(bindStatus);
}

function isIlinkSessionBindStatus(bindStatus: ILinkBindStatus) {
	return ilinkSession.value?.bindStatus === bindStatus;
}

function getErrorMessage(error: unknown, fallback: string) {
	if (typeof error === 'object' && error !== null) {
		const responseError = error as { msg?: string; message?: string };
		return responseError.msg || responseError.message || fallback;
	}
	return fallback;
}

watch(dialogVisible, (visible) => {
	if (!visible) {
		resetIlinkBind();
	}
});

onUnmounted(() => {
	pauseIlinkPoll();
});

defineExpose({
	openDialog(datasetId: string) {
		dialogVisible.value = true;
		selectedDatasetId.value = String(datasetId);
		selectedMethod.value = METHOD_LINK;
		cacheBuster.value = Date.now();
		resetIlinkBind();
	},
});
</script>

<template>
	<el-dialog
		v-model="dialogVisible"
		width="min(880px, calc(100vw - 32px))"
		:modal="false"
		class="!overflow-hidden !rounded-[28px] !shadow-[0_24px_60px_rgba(15,23,42,0.14)] dark:[&_.el-dialog]:border dark:[&_.el-dialog]:border-[var(--next-border-color)] dark:[&_.el-dialog]:bg-[var(--next-bg-topBar)] dark:!shadow-[0_24px_60px_rgba(0,0,0,0.45)] [&_.el-dialog__header]:!m-0 [&_.el-dialog__header]:!p-0 [&_.el-dialog__headerbtn]:!right-[18px] [&_.el-dialog__headerbtn]:!top-[18px] [&_.el-dialog__headerbtn]:text-lg [&_.el-dialog__headerbtn]:text-slate-400 dark:[&_.el-dialog__headerbtn]:text-slate-500 [&_.el-dialog__body]:bg-white dark:[&_.el-dialog__body]:bg-[var(--next-bg-topBar)] [&_.el-dialog__body]:p-5 md:[&_.el-dialog__body]:p-6"
	>
		<div class="flex flex-col gap-[18px]">
			<div class="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4" role="tablist" :aria-label="t('knowledgeAiDataset.datasetIntegration')">
				<button
					v-for="method in methodList"
					:key="method.value"
					type="button"
					role="tab"
					:aria-selected="selectedMethod === method.value"
					class="flex h-full flex-col items-stretch gap-3 rounded-[24px] border p-4 text-left transition-colors duration-200"
					:class="getMethodCardClass(method.value)"
					@click="selectMethod(method.value)"
				>
					<span
						class="flex items-center justify-center w-full h-24 p-2 overflow-hidden border rounded-2xl border-slate-200 bg-slate-50 dark:border-slate-700 dark:bg-slate-900/80 md:h-28"
					>
						<img :src="method.icon" :alt="method.label" class="object-contain w-full h-full" />
					</span>
					<span class="flex flex-col flex-1 min-w-0">
						<span class="text-base font-semibold text-slate-900 dark:text-[var(--next-color-white)]">{{ method.label }}</span>
						<span class="mt-1 text-xs leading-[1.6] text-slate-500 dark:text-slate-400">{{ method.description }}</span>
					</span>
				</button>
			</div>

			<div
				v-if="!isIlinkMethod"
				class="overflow-hidden bg-white border shadow-sm rounded-3xl border-slate-200 dark:border-[var(--next-border-color)] dark:bg-slate-800/90"
			>
				<div class="flex flex-col gap-4 bg-white px-5 pb-4 pt-[18px] md:flex-row md:items-start md:justify-between dark:bg-slate-800/90">
					<div class="min-w-0">
						<div class="flex items-center gap-2">
							<span
								class="inline-flex items-center rounded-full bg-primary-light-9 px-2.5 py-1 text-xs font-semibold text-primary dark:bg-primary/15 dark:text-primary-light-3"
							>
								{{ selectedMethodItem.label }}
							</span>
							<span
								class="inline-flex items-center rounded-full bg-slate-100 px-2.5 py-1 text-xs font-semibold text-slate-600 dark:bg-slate-700 dark:text-slate-200"
							>
								{{ t('knowledgeAiDataset.knowledgeBase') }}
							</span>
						</div>
						<p class="mt-3 text-lg font-semibold text-slate-900 dark:text-[var(--next-color-white)]">{{ panelTitle }}</p>
						<p class="mt-1.5 text-[13px] leading-[1.7] text-slate-500 dark:text-[var(--next-text-color-regular)]">
							{{ panelDescription }}
						</p>
					</div>
					<div class="flex shrink-0 items-center gap-2.5 max-md:w-full max-md:[&_.el-button]:flex-1">
						<el-button v-if="selectedMethod === METHOD_LINK" plain @click="openText(url)"> {{ t('knowledgeAiDataset.open') }} </el-button>
						<el-button type="primary" @click="copyText(methodContent)">{{ copyButtonText }}</el-button>
					</div>
				</div>

				<div class="border-t border-slate-800 bg-slate-900 px-5 py-[18px] dark:border-slate-700 dark:bg-[#0b1220]">
					<pre
						class="m-0 overflow-x-auto whitespace-pre-wrap break-all text-sm leading-[1.8] text-slate-200 dark:text-slate-300"
					><code>{{ methodContent }}</code></pre>
				</div>
			</div>

			<div
				v-else
				class="overflow-hidden bg-white border shadow-sm rounded-3xl border-slate-200 dark:border-[var(--next-border-color)] dark:bg-slate-800/90"
			>
				<div class="flex flex-col gap-4 bg-white px-5 pb-4 pt-[18px] md:flex-row md:items-start md:justify-between dark:bg-slate-800/90">
					<div class="min-w-0">
						<div class="flex flex-wrap items-center gap-2">
							<span
								class="inline-flex items-center rounded-full bg-primary-light-9 px-2.5 py-1 text-xs font-semibold text-primary dark:bg-primary/15 dark:text-primary-light-3"
							>
								{{ selectedMethodItem.label }}
							</span>
							<span
								class="inline-flex items-center rounded-full bg-slate-100 px-2.5 py-1 text-xs font-semibold text-slate-600 dark:bg-slate-700 dark:text-slate-200"
							>
								{{ t('knowledgeAiDataset.knowledgeBase') }}
							</span>
							<el-tag size="small" :type="ilinkStatusType">{{ ilinkStatusText }}</el-tag>
						</div>
						<p class="mt-3 text-lg font-semibold text-slate-900 dark:text-[var(--next-color-white)]">{{ panelTitle }}</p>
						<p class="mt-1.5 text-[13px] leading-[1.7] text-slate-500 dark:text-[var(--next-text-color-regular)]">
							{{ panelDescription }}
						</p>
					</div>
					<div class="flex shrink-0 items-center gap-2.5 max-md:w-full max-md:[&_.el-button]:flex-1">
						<el-button :loading="ilinkBusy" plain @click="createIlinkBind">{{ ilinkActionText }}</el-button>
					</div>
				</div>

				<div class="grid gap-5 border-t border-slate-200 bg-slate-50/80 p-5 dark:border-slate-700 dark:bg-slate-900/70 md:grid-cols-[240px_1fr]">
					<div
						class="flex min-h-[240px] items-center justify-center rounded-2xl border border-slate-200 bg-white p-4 dark:border-slate-700 dark:bg-slate-950/80"
					>
						<el-skeleton v-if="ilinkBusy" animated>
							<template #template>
								<el-skeleton-item variant="image" class="!h-[188px] !w-[188px] !rounded-xl" />
							</template>
						</el-skeleton>
						<div v-else-if="ilinkBound" class="px-4 text-center">
							<div class="text-xl font-semibold text-emerald-600 dark:text-emerald-400">{{ ilinkStatusText }}</div>
							<div class="mt-3 break-all text-xs leading-6 text-slate-500 dark:text-slate-400">From User ID：{{ ilinkFromUserId || '-' }}</div>
						</div>
						<div v-else-if="ilinkQrContent" class="rounded-xl bg-white p-3 shadow-[0_10px_34px_-22px_rgba(15,23,42,0.4)]">
							<vue-qrcode class="block h-[188px] w-[188px]" :value="ilinkQrContent" :options="qrCodeOptions" />
						</div>
						<div v-else class="px-4 text-center text-sm leading-7 text-slate-500 dark:text-slate-400">
							{{ ilinkLoginMessage || t('knowledgeAiDataset.generateABindingQrCode') }}
						</div>
					</div>

					<div class="flex min-w-0 flex-col justify-between gap-4">
						<div class="rounded-2xl border border-slate-200 bg-white p-4 dark:border-slate-700 dark:bg-slate-950/70">
							<div class="text-sm font-semibold text-slate-900 dark:text-slate-100">{{ t('knowledgeAiDataset.bindingStatus') }}</div>
							<p class="mt-3 text-sm leading-7 text-slate-500 dark:text-slate-400">{{ ilinkLoginMessage || ilinkStatusText }}</p>
							<p v-if="ilinkExpireText" class="mt-3 text-xs text-slate-500 dark:text-slate-400">{{ ilinkExpireText }}</p>
						</div>

						<div class="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
							<div class="rounded-2xl border border-slate-200 bg-white p-4 dark:border-slate-700 dark:bg-slate-950/70">
								<div class="text-xs font-medium text-slate-500 dark:text-slate-400">{{ t('knowledgeAiDataset.botStatus') }}</div>
								<div class="mt-2 text-sm font-semibold text-slate-900 dark:text-slate-100">
									{{ ilinkBotStatusText }}
								</div>
							</div>
							<div class="rounded-2xl border border-slate-200 bg-white p-4 dark:border-slate-700 dark:bg-slate-950/70">
								<div class="text-xs font-medium text-slate-500 dark:text-slate-400">{{ t('knowledgeAiDataset.bindingStatus') }}</div>
								<div class="mt-2 text-sm font-semibold text-slate-900 dark:text-slate-100">{{ ilinkStatusText }}</div>
							</div>
							<div class="rounded-2xl border border-slate-200 bg-white p-4 dark:border-slate-700 dark:bg-slate-950/70">
								<div class="text-xs font-medium text-slate-500 dark:text-slate-400">From User ID</div>
								<div class="mt-2 truncate text-sm font-semibold text-slate-900 dark:text-slate-100">{{ ilinkFromUserId || '-' }}</div>
							</div>
							<div class="rounded-2xl border border-slate-200 bg-white p-4 dark:border-slate-700 dark:bg-slate-950/70">
								<div class="text-xs font-medium text-slate-500 dark:text-slate-400">{{ t('knowledgeAiDataset.knowledgeBaseId') }}</div>
								<div class="mt-2 truncate text-sm font-semibold text-slate-900 dark:text-slate-100">{{ selectedDatasetId }}</div>
							</div>
						</div>

						<div
							class="rounded-2xl border border-primary/20 bg-primary-light-9/60 p-4 text-sm leading-7 text-primary dark:border-primary/30 dark:bg-primary/10 dark:text-primary-light-3"
						>
							{{ ilinkTipText }}
						</div>
					</div>
				</div>
			</div>
		</div>
	</el-dialog>
</template>
