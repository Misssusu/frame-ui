<script setup lang="ts">
import { AI_WORK_PLATFORM, AI_WORK_ARCHITECTURE, AI_WORK_PACKAGE_TYPE, AI_WORK_RELEASE_STATUS } from '/@/api/knowledge/ai-work-release.constants';
import { computed, onScopeDispose, ref, watch } from 'vue';
import { useAsyncState, useClipboard } from '@vueuse/core';
import { i18n } from '/@/i18n';
import { getAiWorkInstaller, aiWorkInstallerUrl } from '/@/api/knowledge/AiWorkRelease';
import type { AiWorkInstaller } from '/@/types/knowledge/ai-work-installer';
import { useMessage } from '/@/hooks/message';

const { t } = i18n.global;
const message = useMessage();
const open = ref(false);
const platform = ref<string>(AI_WORK_PLATFORM.MAC);
const arch = ref<string>(AI_WORK_ARCHITECTURE.ARM64);
const revision = ref(0);
interface InstallResult {
	id: number;
	installer?: AiWorkInstaller | null;
	error?: string;
}
// 当前 VueUse 版本不丢弃过期请求，序号避免快速切换时旧响应覆盖当前选择。
const { state: result, execute } = useAsyncState(
	async (id: number, selectedPlatform: string, selectedArch: string): Promise<InstallResult | null> => {
		try {
			const { data } = await getAiWorkInstaller(selectedPlatform, selectedArch);
			return id === revision.value ? { id, installer: data } : result.value;
		} catch (error) {
			const detail = error as { msg?: string; message?: string } | undefined;
			return id === revision.value ? { id, error: detail?.msg || detail?.message || t('aiExpertUi.release.installerLoadFailed') } : result.value;
		}
	},
	null as InstallResult | null,
	{ immediate: false }
);
const current = computed(() => (result.value?.id === revision.value ? result.value : null));
const url = computed(() => (current.value?.installer ? aiWorkInstallerUrl(platform.value, arch.value) : ''));
function reload() {
	void execute(0, ++revision.value, platform.value, arch.value);
}
watch([open, platform, arch], () => {
	if (open.value) reload();
	else revision.value++;
});
onScopeDispose(() => revision.value++);
function changePlatform() {
	arch.value = platform.value === AI_WORK_PLATFORM.MAC ? AI_WORK_ARCHITECTURE.ARM64 : AI_WORK_ARCHITECTURE.X64;
}
const { copy, isSupported } = useClipboard();
async function copyLink() {
	if (!url.value) return;
	try {
		if (!isSupported.value) throw new Error('Clipboard unavailable');
		await copy(url.value);
		message.success(t('aiExpertUi.release.linkCopied'));
	} catch {
		message.error(t('aiExpertUi.release.copyFailed'));
	}
}
</script>

<template>
	<el-button v-auth="'knowledge_ai_work_release_view'" class="!ml-0" icon="Share" @click="open = true">{{
		$t('aiExpertUi.release.installLink')
	}}</el-button>
	<el-dialog v-model="open" :title="$t('aiExpertUi.release.installLinkTitle')" width="min(576px, calc(100vw - 32px))">
		<div class="flex flex-col gap-5">
			<p class="text-sm text-[var(--el-text-color-secondary)]">{{ $t('aiExpertUi.release.installLinkDescription') }}</p>
			<el-form label-width="100px" label-position="left">
				<el-form-item :label="$t('aiExpertUi.release.platform')">
					<el-select v-model="platform" :aria-label="$t('aiExpertUi.release.platform')" class="w-full" @change="changePlatform">
						<el-option
							v-for="value in [AI_WORK_PLATFORM.MAC, AI_WORK_PLATFORM.WINDOWS, AI_WORK_PLATFORM.LINUX]"
							:key="value"
							:value="value"
							:label="$t(`aiExpertUi.release.platform_${value}`)"
						/>
					</el-select>
				</el-form-item>
				<el-form-item :label="$t('aiExpertUi.release.architecture')" class="!mb-0">
					<el-select v-model="arch" :aria-label="$t('aiExpertUi.release.architecture')" class="w-full">
						<el-option
							:value="AI_WORK_ARCHITECTURE.ARM64"
							:label="platform === AI_WORK_PLATFORM.MAC ? 'Apple Silicon (arm64)' : AI_WORK_ARCHITECTURE.ARM64"
						/>
						<el-option :value="AI_WORK_ARCHITECTURE.X64" :label="platform === AI_WORK_PLATFORM.MAC ? 'Intel (x64)' : AI_WORK_ARCHITECTURE.X64" />
					</el-select>
				</el-form-item>
			</el-form>
			<div class="flex flex-col gap-2" aria-live="polite">
				<span>{{ $t('aiExpertUi.release.installerFile') }}</span>
				<p v-if="!current" class="text-sm text-[var(--el-text-color-secondary)]">{{ $t('aiExpertUi.release.loadingInstaller') }}</p>
				<div v-else-if="current.error" class="flex flex-col items-start gap-2">
					<p role="alert" class="text-sm text-[var(--el-color-danger)]">{{ current.error }}</p>
					<el-button @click="reload">{{ $t('aiExpertUi.release.retry') }}</el-button>
				</div>
				<div v-else-if="current.installer" class="flex flex-wrap items-center gap-2 rounded bg-[var(--el-fill-color-light)] p-3">
					<el-icon><Document /></el-icon>
					<span class="min-w-0 flex-1 break-all">{{ current.installer.fileName }}</span>
					<el-tag type="info">{{ $t(`aiExpertUi.release.packageType_${AI_WORK_PACKAGE_TYPE.INSTALLER}`) }}</el-tag>
					<el-tag type="success">{{ $t(`aiExpertUi.release.status_${AI_WORK_RELEASE_STATUS.PUBLISHED}`) }}</el-tag>
				</div>
				<p v-else class="text-sm text-[var(--el-text-color-secondary)]">{{ $t('aiExpertUi.release.noInstaller') }}</p>
			</div>
			<el-divider class="!my-0" />
			<div class="flex flex-col gap-2">
				<label for="install-url">{{ $t('aiExpertUi.release.downloadLink') }}</label>
				<el-input
					id="install-url"
					:model-value="url"
					readonly
					:placeholder="$t('aiExpertUi.release.linkPlaceholder')"
					@focus="($event.target as HTMLInputElement).select()"
				/>
			</div>
			<p class="flex items-center gap-2 text-sm text-[var(--el-text-color-secondary)]">
				<el-icon><InfoFilled /></el-icon>{{ $t('aiExpertUi.release.incrementalHint') }}
			</p>
		</div>
		<template #footer
			><el-button type="primary" icon="CopyDocument" :disabled="!url" @click="copyLink">{{ $t('aiExpertUi.release.copyLink') }}</el-button></template
		>
	</el-dialog>
</template>
