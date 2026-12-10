<script setup lang="ts" name="AiFlowMountDialog">
import { i18n } from '/@/i18n';
import { computed, shallowRef } from 'vue';
import commonFunction from '/@/utils/commonFunction';
import { Session } from '/@/utils/storage';
import linkIcon from '/@/assets/ai/link.svg?url';
import iframeIcon from '/@/assets/ai/iframe.svg?url';
import scriptIcon from '/@/assets/ai/script.svg?url';

const { copyText } = commonFunction();

const dialogVisible = shallowRef(false);
const selectedFlowId = shallowRef('');
const selectedMethod = shallowRef(1);
const cacheBuster = shallowRef(Date.now());
const methodList = [
	{
		value: 1,
		get label() {
			return i18n.global.t('aiFlowMessages.directLink');
		},
		get description() {
			return i18n.global.t('aiFlowMessages.openTheWorkflowChatDirectly');
		},
		icon: linkIcon,
	},
	{
		value: 2,
		get label() {
			return i18n.global.t('aiFlowMessages.iframeEmbed');
		},
		get description() {
			return i18n.global.t('aiFlowMessages.embedTheWorkflowInAnExistingPage');
		},
		icon: iframeIcon,
	},
	{
		value: 3,
		get label() {
			return i18n.global.t('aiFlowMessages.scriptIntegration');
		},
		get description() {
			return i18n.global.t('aiFlowMessages.addAFloatingWorkflowEntry');
		},
		icon: scriptIcon,
	},
];

const currentHostname = window.location.origin;
const isMicro = computed(() => (import.meta.env.VITE_IS_MICRO === 'true' ? 1 : 0));
const tenantId = computed(() => String(Session.getTenant()));
const selectedMethodItem = computed(() => methodList.find((item) => item.value === selectedMethod.value) ?? methodList[0]);
const panelTitle = computed(() => {
	if (selectedMethod.value === 1) {
		return i18n.global.t('aiFlowMessages.linkUrl');
	}
	if (selectedMethod.value === 2) {
		return i18n.global.t('aiFlowMessages.iframeCode');
	}
	return i18n.global.t('aiFlowMessages.scriptCode');
});
const panelDescription = computed(() => {
	if (selectedMethod.value === 1) {
		return i18n.global.t('aiFlowMessages.copyTheLinkToOpenOrShareTheWorkflowChatItIncludesTheCurrentTenantAndArchitectureParameters');
	}
	if (selectedMethod.value === 2) {
		return i18n.global.t('aiFlowMessages.embedTheWorkflowChatInAnExistingBusinessPage');
	}
	return i18n.global.t('aiFlowMessages.addTheScriptToYourSiteItCreatesAFloatingWorkflowEntryWhenLoaded');
});
const copyButtonText = computed(() =>
	selectedMethod.value === 1 ? i18n.global.t('aiFlowMessages.copyLink') : i18n.global.t('aiFlowMessages.copyCode')
);

const url = computed(() => `${currentHostname}/bot/index.html#/${isMicro.value}/flow/${selectedFlowId.value}/${tenantId.value}/chat`);
const iframe = computed(() => `<iframe src="${url.value}" style="width: 100%; height: 100%;" frameborder="0" allow="microphone"/>`);
const script = computed(
	() =>
		`<script id="chatbot-iframe" src="${currentHostname}/bot/embed.min.js?t=${cacheBuster.value}" data-bot-src="${url.value}" async defer><\/script>`
);

const methodContent = computed(() => {
	if (selectedMethod.value === 1) {
		return url.value;
	}
	if (selectedMethod.value === 2) {
		return iframe.value;
	}
	return script.value;
});

function selectMethod(value: number) {
	selectedMethod.value = value;
}

function isSelectedMethod(value: number) {
	return selectedMethod.value === value;
}

function getMethodCardClass(value: number) {
	if (isSelectedMethod(value)) {
		return 'border-primary ring-2 ring-primary/25 dark:border-primary-light-3 dark:ring-primary/20';
	}

	return 'border-slate-200/90 bg-white/95 hover:border-primary-light-5 dark:border-[var(--next-border-color)] dark:bg-slate-800/85 dark:hover:border-primary-light-3';
}

function openText(targetUrl: string) {
	window.open(targetUrl, '_blank');
}

defineExpose({
	openDialog(flowId: string) {
		dialogVisible.value = true;
		selectedFlowId.value = String(flowId);
		selectedMethod.value = 1;
		cacheBuster.value = Date.now();
	},
});
</script>

<template>
	<el-dialog
		v-model="dialogVisible"
		width="min(780px, calc(100vw - 32px))"
		:modal="false"
		class="!overflow-hidden !rounded-[28px] !shadow-[0_24px_60px_rgba(15,23,42,0.14)] dark:[&_.el-dialog]:border dark:[&_.el-dialog]:border-[var(--next-border-color)] dark:[&_.el-dialog]:bg-[var(--next-bg-topBar)] dark:!shadow-[0_24px_60px_rgba(0,0,0,0.45)] [&_.el-dialog__header]:!m-0 [&_.el-dialog__header]:!p-0 [&_.el-dialog__headerbtn]:!right-[18px] [&_.el-dialog__headerbtn]:!top-[18px] [&_.el-dialog__headerbtn]:text-lg [&_.el-dialog__headerbtn]:text-slate-400 dark:[&_.el-dialog__headerbtn]:text-slate-500 [&_.el-dialog__body]:bg-white dark:[&_.el-dialog__body]:bg-[var(--next-bg-topBar)] [&_.el-dialog__body]:p-5 md:[&_.el-dialog__body]:p-6"
	>
		<div class="flex flex-col gap-[18px]">
			<div class="grid grid-cols-1 gap-3 md:grid-cols-3" role="tablist" :aria-label="$t('aiFlowMessages.agentIntegration')">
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

			<div class="overflow-hidden bg-white border shadow-sm rounded-3xl border-slate-200 dark:border-[var(--next-border-color)] dark:bg-slate-800/90">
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
								{{ $t('aiFlowMessages.agent') }}
							</span>
						</div>
						<p class="mt-3 text-lg font-semibold text-slate-900 dark:text-[var(--next-color-white)]">{{ panelTitle }}</p>
						<p class="mt-1.5 text-[13px] leading-[1.7] text-slate-500 dark:text-[var(--next-text-color-regular)]">
							{{ panelDescription }}
						</p>
					</div>
					<div class="flex shrink-0 items-center gap-2.5 max-md:w-full max-md:[&_.el-button]:flex-1">
						<el-button v-if="selectedMethod === 1" plain @click="openText(url)"> {{ $t('aiFlowMessages.open') }} </el-button>
						<el-button type="primary" @click="copyText(methodContent)">{{ copyButtonText }}</el-button>
					</div>
				</div>

				<div class="border-t border-slate-800 bg-slate-900 px-5 py-[18px] dark:border-slate-700 dark:bg-[#0b1220]">
					<pre
						class="m-0 overflow-x-auto whitespace-pre-wrap break-all text-sm leading-[1.8] text-slate-200 dark:text-slate-300"
					><code>{{ methodContent }}</code></pre>
				</div>
			</div>
		</div>
	</el-dialog>
</template>
