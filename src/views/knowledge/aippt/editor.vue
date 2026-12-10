<script setup lang="ts" name="AipptOnlyOfficeEditorPage">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { computed, onMounted, shallowRef } from 'vue';
import { Back, Download, PictureFilled, Refresh } from '@element-plus/icons-vue';
import { useRoute, useRouter } from 'vue-router';
import { saveAs } from 'file-saver';
import { downloadAipptDocument, getAipptEditorConfig, getAipptProject, refreshAipptCover } from '/@/api/knowledge/aippt';
import { useMessage } from '/@/hooks/message';
import type { AipptOnlyOfficeEditorConfig, AipptProject } from '/@/types/aippt';
import { auth } from '/@/utils/authFunction';
import OnlyOfficeEditor from './components/OnlyOfficeEditor.vue';

const route = useRoute();
const router = useRouter();
const message = useMessage();
const project = shallowRef<AipptProject | null>(null);
const editorConfig = shallowRef<AipptOnlyOfficeEditorConfig | null>(null);
const loading = shallowRef(true);
const coverLoading = shallowRef(false);
const error = shallowRef('');
const id = String(route.query.id ?? '');
const canEdit = computed(() => route.query.readonly !== '1' && auth('knowledge_aippt_edit'));

async function load(): Promise<void> {
	if (!id) {
		error.value = t('aippt.projectIdIsMissing');
		loading.value = false;
		return;
	}
	loading.value = true;
	error.value = '';
	try {
		const [projectResponse, configResponse] = await Promise.all([getAipptProject(id), getAipptEditorConfig(id)]);
		if (projectResponse.data.status !== 'EDITABLE') throw new Error(t('aippt.theProjectHasNoEditablePptx'));
		project.value = projectResponse.data;
		editorConfig.value = configResponse.data;
	} catch (reason: unknown) {
		error.value = getErrorMessage(reason, t('aippt.failedToInitializeTheOnlyofficeEditor'));
	} finally {
		loading.value = false;
	}
}

async function download(): Promise<void> {
	try {
		const document = await downloadAipptDocument(id);
		saveAs(document, `${project.value?.title || t('aippt.aiPresentation')}.pptx`);
	} catch (reason: unknown) {
		message.error(getErrorMessage(reason, t('aippt.pptxDownloadFailed')));
	}
}

async function setCover(): Promise<void> {
	if (!project.value || coverLoading.value) return;
	coverLoading.value = true;
	try {
		const response = await refreshAipptCover(id);
		project.value = response.data;
		message.success(t('aippt.coverSettingsSaved'));
	} catch (reason: unknown) {
		message.error(getErrorMessage(reason, t('aippt.failedToSetCover')));
	} finally {
		coverLoading.value = false;
	}
}

function handleEditorError(reason: unknown): void {
	error.value = getErrorMessage(reason, t('aippt.failedToLoadTheOnlyofficeEditor'));
}

function back(): void {
	void router.push('/knowledge/aippt/index');
}

function getErrorMessage(reason: unknown, fallback: string): string {
	if (reason instanceof Error && reason.message) return reason.message;
	if (reason && typeof reason === 'object' && 'msg' in reason && typeof reason.msg === 'string') return reason.msg;
	return fallback;
}

onMounted(load);
</script>

<template>
	<div class="layout-padding">
		<div class="layout-padding-auto layout-padding-view flex min-h-0 flex-col overflow-hidden !p-0">
			<header class="flex shrink-0 items-center justify-between gap-4 border-b border-[var(--el-border-color-lighter)] px-5 py-3">
				<div class="flex min-w-0 items-center gap-3">
					<el-button :icon="Back" circle :aria-label="t('aippt.backToProjects')" @click="back" />
					<div class="min-w-0">
						<h1 class="m-0 truncate text-lg font-semibold">{{ project?.title || t('aippt.aiPresentations') }}</h1>
						<p class="m-0 mt-1 text-xs text-[var(--el-text-color-secondary)]">{{ t('aippt.editWithOnlyoffice') }}</p>
					</div>
				</div>
				<div class="flex items-center gap-2">
					<el-button v-if="canEdit" :icon="PictureFilled" :loading="coverLoading" :disabled="!project" @click="setCover">{{
						t('aippt.setCover')
					}}</el-button>
					<el-button :icon="Download" type="primary" :disabled="!project" @click="download">{{ t('aippt.downloadPptx') }}</el-button>
				</div>
			</header>
			<main v-loading="loading" class="min-h-0 flex-1">
				<el-result v-if="error" icon="error" :title="t('aippt.failedToLoadEditor')" :sub-title="error">
					<template #extra
						><div class="flex justify-center gap-2">
							<el-button :icon="Refresh" type="primary" @click="load">{{ t('aippt.retry') }}</el-button
							><el-button :icon="Download" type="primary" :disabled="!project" @click="download">{{ t('aippt.downloadPptx') }}</el-button
							><el-button @click="back">{{ t('aippt.back') }}</el-button>
						</div></template
					>
				</el-result>
				<OnlyOfficeEditor
					v-else-if="editorConfig"
					class="h-full"
					:document-server-url="editorConfig.documentServerUrl"
					:config="editorConfig.config"
					@error="handleEditorError"
				/>
			</main>
		</div>
	</div>
</template>
