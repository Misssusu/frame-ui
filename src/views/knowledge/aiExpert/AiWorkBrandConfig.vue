<script setup lang="ts">
import { i18n } from '/@/i18n';
import { computed, onMounted, reactive, ref } from 'vue';
import { useElementSize } from '@vueuse/core';
import { Lock, User, Plus, ChatDotRound, Setting, Monitor } from '@element-plus/icons-vue';
import type { FormInstance, FormRules, FormItemRule } from 'element-plus';
import UploadImg from '/@/components/Upload/Image.vue';
import { AiWorkBrandGet, AiWorkBrandSave, type AiWorkBrandConfig } from '/@/api/knowledge/AiWorkBrand';
import { auth } from '/@/utils/authFunction';
import { useMessage } from '/@/hooks/message';
import defaultLight from '/@/assets/pigwork/logo-light.svg';
import defaultDark from '/@/assets/pigwork/logo-dark.svg';

const message = useMessage();
const loading = ref(true);
const loaded = ref(false);
const saving = ref(false);
const formRef = ref<FormInstance>();
const previewRef = ref<HTMLElement>();
const { width } = useElementSize(previewRef);
const scene = ref('login');
const theme = ref('light');
const canEdit = computed(() => auth('knowledge_ai_work_brand_edit'));
const form = reactive<AiWorkBrandConfig>({
	appName: 'PigWork',
	logoLight: '',
	logoDark: '',
	loginDescription: '',
	copyright: '',
	termsUrl: '',
	privacyUrl: '',
});
function validBrandUrl(value: string, relative = false): boolean {
	if (!value) return true;
	// Java URI rejects raw whitespace, reserved delimiters and malformed escapes.
	if (/[\s\\<>"{}|^`]/.test(value) || /%(?![\da-fA-F]{2})/.test(value)) return false;
	if (relative && value.startsWith('/') && !value.startsWith('//')) {
		return !/[[\]]/.test(value) && value.split('#').length <= 2;
	}
	const authority = value.match(/^https?:\/\/([^/?#]+)(.*)$/);
	if (!authority || /[^a-zA-Z0-9.:[\]-]/.test(authority[1]) || /[[\]]/.test(authority[2]) || authority[2].split('#').length > 2) return false;
	try {
		const url = new URL(value);
		if (url.username || url.password) return false;
		if (url.hostname.startsWith('[')) return true;
		const host = authority[1].replace(/:\d*$/, '');
		if (/^\d+(\.\d+){3}$/.test(host)) return host.split('.').every((part) => Number(part) <= 255);
		return /^(?:[a-zA-Z0-9](?:[a-zA-Z0-9-]*[a-zA-Z0-9])?\.)*[a-zA-Z](?:[a-zA-Z0-9-]*[a-zA-Z0-9])?\.?$/.test(host);
	} catch {
		return false;
	}
}
// Java @Size counts UTF-16 code units, unlike async-validator's string max rule.
const lengthRule = (max: number): FormItemRule => ({
	validator: (_rule, value, callback) =>
		!value || value.length <= max ? callback() : callback(new Error(i18n.global.t('aiExpertUi.brand.maxLength', { max }))),
	trigger: ['blur', 'change'],
});
const urlRules = (relative = false): FormRules[string] => [
	lengthRule(1024),
	{
		validator: (_rule, value, callback) =>
			validBrandUrl(value || '', relative)
				? callback()
				: callback(new Error(relative ? i18n.global.t('aiExpertUi.brand.logoUrlInvalid') : i18n.global.t('aiExpertUi.brand.urlInvalid'))),
		trigger: ['blur', 'change'],
	},
];
const rules: FormRules = {
	appName: [
		{
			required: true,
			whitespace: true,
			get message() {
				return i18n.global.t('aiExpertUi.brand.enterName');
			},
			trigger: 'blur',
		},
		lengthRule(50),
	],
	logoLight: urlRules(true),
	logoDark: urlRules(true),
	loginDescription: [lengthRule(200)],
	copyright: [lengthRule(100)],
	termsUrl: urlRules(),
	privacyUrl: urlRules(),
};
const logo = computed(() => {
	const value = theme.value === 'dark' ? form.logoDark : form.logoLight;
	return value ? (/^https?:\/\//.test(value) ? value : baseURL + value) : theme.value === 'dark' ? defaultDark : defaultLight;
});
const fallbackLogo = () => (theme.value === 'dark' ? defaultDark : defaultLight);
function onLogoError(event: Event) {
	const image = event.target as HTMLImageElement;
	if (image.getAttribute('src') !== fallbackLogo()) image.src = fallbackLogo();
}
async function load() {
	loading.value = true;
	try {
		const { data } = await AiWorkBrandGet();
		for (const key of Object.keys(form) as (keyof AiWorkBrandConfig)[]) form[key] = data?.[key] ?? (key === 'appName' ? 'PigWork' : '');
		loaded.value = true;
	} catch {
		message.error(i18n.global.t('aiExpertUi.brand.loadFailed'));
	} finally {
		loading.value = false;
	}
}
async function save() {
	if (!canEdit.value || !loaded.value || !(await formRef.value?.validate().catch(() => false))) return;
	saving.value = true;
	try {
		await AiWorkBrandSave({ ...form, appName: form.appName.trim() });
		message.success(i18n.global.t('aiExpertUi.brand.saved'));
	} finally {
		saving.value = false;
	}
}
onMounted(load);
</script>

<template>
	<div
		v-loading="loading"
		class="grid grid-cols-[minmax(320px,0.85fr)_minmax(440px,1.35fr)] gap-2.5 overflow-auto min-h-0 text-[var(--el-text-color-primary)] max-[1100px]:grid-cols-1"
	>
		<section class="bg-[var(--el-bg-color)] p-6 rounded-md min-w-0">
			<el-alert v-if="!loading && !loaded" :title="$t('aiExpertUi.brand.notLoaded')" type="error" :closable="false">
				<el-button text @click="load">{{ $t('aiExpertUi.brand.reload') }}</el-button>
			</el-alert>
			<el-form
				ref="formRef"
				:model="form"
				:rules="rules"
				label-position="left"
				label-width="88px"
				:disabled="!canEdit || !loaded || saving"
				class="brand-form"
			>
				<el-form-item :label="$t('aiExpertUi.brand.appName')" prop="appName"
					><el-input v-model="form.appName" maxlength="50" :placeholder="$t('aiExpertUi.brand.enterName')"
				/></el-form-item>
				<div class="logo-fields flex gap-5 mb-6">
					<el-form-item :label="$t('aiExpertUi.brand.logoLight')" prop="logoLight">
						<UploadImg
							v-model="form.logoLight"
							:limit="1"
							:file-size="2"
							:file-type="['png', 'jpg', 'jpeg', 'webp', 'svg']"
							:drag="false"
							:disabled="!canEdit || !loaded || saving"
							width="96px"
							height="96px"
						>
							<template #empty
								><img :src="defaultLight" class="w-[55px] h-[55px] object-contain" :alt="$t('aiExpertUi.brand.uploadLight')"
							/></template>
						</UploadImg>
					</el-form-item>
					<el-form-item :label="$t('aiExpertUi.brand.logoDark')" prop="logoDark">
						<UploadImg
							v-model="form.logoDark"
							:limit="1"
							:file-size="2"
							:file-type="['png', 'jpg', 'jpeg', 'webp', 'svg']"
							:drag="false"
							:disabled="!canEdit || !loaded || saving"
							width="96px"
							height="96px"
							class="dark-logo-upload"
						>
							<template #empty><img :src="defaultDark" class="w-[55px] h-[55px] object-contain" :alt="$t('aiExpertUi.brand.uploadDark')" /></template>
						</UploadImg>
					</el-form-item>
				</div>
				<el-form-item :label="$t('aiExpertUi.brand.description')" prop="loginDescription"
					><el-input
						v-model="form.loginDescription"
						type="textarea"
						:rows="3"
						maxlength="200"
						show-word-limit
						:placeholder="$t('aiExpertUi.brand.optional')"
				/></el-form-item>
				<el-form-item :label="$t('aiExpertUi.brand.copyright')" prop="copyright"
					><el-input v-model="form.copyright" maxlength="100" :placeholder="$t('aiExpertUi.brand.optional')"
				/></el-form-item>
				<el-form-item :label="$t('aiExpertUi.brand.terms')" prop="termsUrl"
					><el-input v-model="form.termsUrl" maxlength="1024" :placeholder="$t('aiExpertUi.brand.termsPlaceholder')"
				/></el-form-item>
				<el-form-item :label="$t('aiExpertUi.brand.privacy')" prop="privacyUrl"
					><el-input v-model="form.privacyUrl" maxlength="1024" :placeholder="$t('aiExpertUi.brand.privacyPlaceholder')"
				/></el-form-item>
				<div
					class="flex items-center gap-4 mt-[30px] [&_.el-button]:h-10 [&_.el-button]:px-6 [&_.el-button]:py-0 [&_span]:text-[var(--el-text-color-secondary)] [&_span]:text-[13px] [&_span]:leading-[1.6]"
				>
					<el-button v-auth="'knowledge_ai_work_brand_edit'" type="primary" :loading="saving" @click="save">{{
						$t('aiExpertUi.brand.save')
					}}</el-button
					><span>{{ $t('aiExpertUi.brand.saveHint') }}</span>
				</div>
			</el-form>
		</section>
		<section class="bg-[var(--el-bg-color)] p-6 rounded-md min-w-0 max-[1100px]:row-start-1">
			<h2 class="m-0 text-[23px] font-[650] leading-normal">{{ $t('aiExpertUi.brand.preview') }}</h2>
			<div class="flex justify-between gap-3 mt-[30px] mb-5 flex-wrap">
				<el-radio-group v-model="scene" :aria-label="$t('aiExpertUi.brand.previewPage')"
					><el-radio-button value="login">{{ $t('aiExpertUi.brand.loginPage') }}</el-radio-button
					><el-radio-button value="app">{{ $t('aiExpertUi.brand.inApp') }}</el-radio-button></el-radio-group
				>
				<el-radio-group v-model="theme" :aria-label="$t('aiExpertUi.brand.previewTheme')"
					><el-radio-button value="light">{{ $t('aiExpertUi.brand.light') }}</el-radio-button
					><el-radio-button value="dark">{{ $t('aiExpertUi.brand.dark') }}</el-radio-button></el-radio-group
				>
			</div>
			<div class="bg-fill-light p-6 rounded-md">
				<div
					ref="previewRef"
					class="preview-viewport w-full aspect-[1180/820] overflow-hidden relative border border-solid border-br rounded-lg shadow-[0_8px_20px_#0000000d]"
					:class="{ 'preview-dark': theme === 'dark' }"
				>
					<div
						class="absolute w-[1180px] h-[820px] origin-top-left bg-[var(--preview-bg)] text-[var(--preview-text)]"
						:style="{ transform: `scale(${width / 1180})` }"
					>
						<div
							class="h-10 border-b border-solid border-[var(--preview-border)] flex items-center gap-3 px-[18px] text-[14px] [&_span]:flex-1 [&_span]:text-center [&_span]:pr-[30px]"
						>
							<el-icon><Monitor /></el-icon><span>{{ form.appName || 'PigWork' }}</span>
						</div>
						<div v-if="scene === 'login'" class="h-[780px] flex items-center justify-center bg-[var(--preview-surface)] relative">
							<div class="w-[480px] p-9 border border-solid border-[var(--preview-border)] rounded-[20px] bg-[var(--preview-bg)] box-border">
								<div
									class="flex items-center justify-center gap-3 [overflow-wrap:anywhere] [&_img]:w-9 [&_img]:h-9 [&_img]:object-contain [&_img]:shrink-0 [&_strong]:text-[26px] [&_strong]:leading-[1.4]"
								>
									<img :src="logo" alt="" @error="onLogoError" /><strong>{{ form.appName || 'PigWork' }}</strong>
								</div>
								<p
									v-if="form.loginDescription"
									class="text-center text-[var(--preview-muted)] mt-[18px] mb-7 text-[16px] [overflow-wrap:anywhere] whitespace-pre-wrap"
								>
									{{ form.loginDescription }}
								</p>
								<div
									class="h-[46px] border border-solid border-[var(--preview-border)] rounded-md flex items-center gap-3 px-4 mt-[18px] text-[16px] text-[var(--preview-muted)]"
								>
									<el-icon><User /></el-icon>{{ $t('aiExpertUi.brand.account') }}
								</div>
								<div
									class="h-[46px] border border-solid border-[var(--preview-border)] rounded-md flex items-center gap-3 px-4 mt-[18px] text-[16px] text-[var(--preview-muted)]"
								>
									<el-icon><Lock /></el-icon>{{ $t('aiExpertUi.brand.password') }}
								</div>
								<div class="p-3 mt-5 rounded-md bg-[var(--preview-primary)] text-white text-center text-[17px]">
									{{ $t('aiExpertUi.brand.login') }}
								</div>
							</div>
							<footer class="absolute bottom-5 inset-x-5">
								<div v-if="form.termsUrl || form.privacyUrl" class="flex justify-center gap-6 text-[11px] text-[var(--preview-muted)] underline">
									<span v-if="form.termsUrl">{{ $t('aiExpertUi.brand.terms') }}</span
									><span v-if="form.privacyUrl">{{ $t('aiExpertUi.brand.privacy') }}</span>
								</div>
								<p v-if="form.copyright" class="mt-1 mb-0 text-center text-[11px] text-[var(--preview-muted)] [overflow-wrap:anywhere]">
									{{ form.copyright }}
								</p>
							</footer>
						</div>
						<div v-else class="flex h-[780px]">
							<aside class="w-[260px] px-5 py-7 bg-[var(--preview-surface)] flex flex-col gap-7 border-r border-solid border-[var(--preview-border)]">
								<div
									class="flex items-center [justify-content:start] gap-3 [overflow-wrap:anywhere] [&_img]:w-9 [&_img]:h-9 [&_img]:object-contain [&_img]:shrink-0 [&_strong]:text-[22px] [&_strong]:leading-[1.4]"
								>
									<img :src="logo" alt="" @error="onLogoError" /><strong>{{ form.appName || 'PigWork' }}</strong>
								</div>
								<div class="flex items-center gap-3 text-[16px]">
									<el-icon><Plus /></el-icon>{{ $t('aiExpertUi.brand.newChat') }}
								</div>
								<div class="flex items-center gap-3 text-[16px]">
									<el-icon><ChatDotRound /></el-icon>{{ $t('aiExpertUi.brand.history') }}
								</div>
								<div class="flex items-center gap-3 text-[16px] mt-auto">
									<el-icon><Setting /></el-icon>{{ $t('aiExpertUi.brand.settings') }}
								</div>
							</aside>
							<main class="flex-1 pt-40 px-[60px] text-center">
								<img :src="logo" class="w-14 h-14 object-contain" alt="" @error="onLogoError" />
								<h3 class="text-[30px] [overflow-wrap:anywhere]">{{ form.appName || 'PigWork' }}</h3>
								<p class="text-[var(--preview-muted)] text-[18px]">{{ $t('aiExpertUi.brand.welcome') }}</p>
								<div
									class="border border-solid border-[var(--preview-border)] rounded-[18px] p-7 mt-[70px] text-left text-[var(--preview-muted)] text-[16px]"
								>
									{{ $t('aiExpertUi.brand.task') }}
								</div>
							</main>
						</div>
					</div>
				</div>
				<p class="mt-3.5 mb-0 text-[var(--el-text-color-secondary)] text-[13px] leading-[1.6]">{{ $t('aiExpertUi.brand.windowSize') }}</p>
			</div>
		</section>
	</div>
</template>

<style scoped>
.brand-form :deep(.el-form-item) {
	margin-bottom: 24px;
}
.logo-fields :deep(.el-form-item) {
	margin-bottom: 0;
	flex: 1;
	min-width: 0;
}
.logo-fields :deep(.el-form-item__label) {
	width: 76px !important;
}
.dark-logo-upload :deep(.el-upload--picture-card) {
	background: #17191e;
}
/* 模拟客户端主题，独立于管理端当前主题。 */
.preview-viewport {
	--preview-bg: #fff;
	--preview-text: #171923;
	--preview-muted: #7a8597;
	--preview-border: #dce1ea;
	--preview-surface: #f5f7fb;
	--preview-primary: #2256e8;
}
.preview-dark {
	--preview-bg: #181b22;
	--preview-text: #f0f2f6;
	--preview-muted: #a4adbc;
	--preview-border: #373e4c;
	--preview-surface: #101217;
}
</style>
