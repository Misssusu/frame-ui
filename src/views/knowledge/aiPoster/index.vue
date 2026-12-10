<script setup lang="ts" name="AiPost">
import { fetchEventSource, type EventSourceMessage } from '@microsoft/fetch-event-source';
import { ElMessage } from 'element-plus';
import { useI18n } from 'vue-i18n';
import { Session } from '/@/utils/storage';
import other from '/@/utils/other';
import PosterForm from './components/PosterForm.vue';
import PosterPreview from './components/PosterPreview.vue';
import TemplateSelector from './components/TemplateSelector.vue';
import { getTemplateSource, type PosterFormData, type PosterTemplate } from './types';

const { t } = useI18n();

const formData = reactive<PosterFormData>({
	content: '',
	qrCode: '',
	modelName: '',
});

const currentTemplate = shallowRef('1');
const templateCode = shallowRef('');
const posterGenerated = shallowRef(false);
const generating = shallowRef(false);

let abortController: AbortController | undefined;

function selectTemplate(template: PosterTemplate) {
	currentTemplate.value = template.id;
	templateCode.value = getTemplateSource(template);
	posterGenerated.value = false;
}

function generatePoster() {
	if (!formData.content) {
		ElMessage.warning(t('poster.contentRequired'));
		return;
	}

	abortController?.abort();
	abortController = new AbortController();
	generating.value = true;
	posterGenerated.value = false;
	templateCode.value = '';

	const data = {
		templateId: currentTemplate.value,
		prompt: formData.content,
		qrCode: formData.qrCode ? baseURL + formData.qrCode : '',
		modelName: formData.modelName,
	};

	fetchEventSource(`${baseURL}${other.adaptationUrl('/knowledge/aiPoster/generate')}`, {
		method: 'POST',
		headers: {
			Authorization: `Bearer ${Session.getToken()}`,
			'Content-Type': 'application/json',
		},
		body: JSON.stringify(data),
		openWhenHidden: true,
		signal: abortController.signal,
		onmessage(message: EventSourceMessage) {
			let payload: { message?: string };
			try {
				payload = JSON.parse(message.data);
			} catch {
				return;
			}
			posterGenerated.value = true;
			templateCode.value += payload.message ?? '';
		},
		onclose() {
			templateCode.value = templateCode.value.replace(/```[\w]*\n?|\n?```/g, '');
			ElMessage.success(t('poster.generateSuccess'));
			generating.value = false;
		},
		onerror(error: unknown) {
			generating.value = false;
			ElMessage.error(t('poster.generateFailed'));
			throw error;
		},
	});
}

onUnmounted(() => abortController?.abort());

function resetForm() {
	formData.content = '';
	formData.qrCode = '';
	posterGenerated.value = false;
}
</script>

<template>
	<div class="layout-padding">
		<div class="layout-padding-auto layout-padding-view overflow-hidden">
			<main class="grid grid-cols-1 gap-4 lg:h-[calc(100vh-110px)] lg:min-h-[640px] lg:grid-cols-[minmax(0,1.65fr)_minmax(360px,0.95fr)]">
				<section class="flex min-h-[640px] min-w-0 flex-col overflow-hidden rounded-xl border border-base-300/70 bg-base-100 lg:min-h-0">
					<TemplateSelector :current-template="currentTemplate" @select-template="selectTemplate" />
					<PosterForm v-model:form-data="formData" :generating="generating" @generate-poster="generatePoster" @reset-form="resetForm" />
				</section>

				<section class="min-h-[640px] min-w-0 overflow-hidden rounded-xl border border-base-300/70 bg-base-100 lg:min-h-0">
					<PosterPreview :poster-generated="posterGenerated" :template-code="templateCode" />
				</section>
			</main>
		</div>
	</div>
</template>
