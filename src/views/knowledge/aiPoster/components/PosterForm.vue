<script setup lang="ts" name="PosterForm">
import { MagicStick, Refresh } from '@element-plus/icons-vue';
import { useWindowSize } from '@vueuse/core';
import { ElMessage } from 'element-plus';
import type { FormInstance, FormItemRule, FormRules } from 'element-plus';
import { useI18n } from 'vue-i18n';
import UploadImage from '/@/components/Upload/Image.vue';
import { list } from '/@/api/knowledge/aiModel';
import { AiModelType } from '/@/utils/aiModel';
import type { PosterFormData } from '../types';

interface ModelOption {
	id: string;
	name: string;
	provider?: string;
	modelName?: string;
}

interface Props {
	generating: boolean;
}

defineProps<Props>();

const formData = defineModel<PosterFormData>('formData', { required: true });

const emit = defineEmits<{
	generatePoster: [];
	resetForm: [];
}>();

const formRef = useTemplateRef<FormInstance>('formRef');
const modelOptions = ref<ModelOption[]>([]);
const contentCharacterCount = shallowRef(0);
const { height: windowHeight } = useWindowSize();
const { t } = useI18n();

const editorMinHeight = computed(() => Math.max(140, windowHeight.value - 640));

const validateContent: FormItemRule['validator'] = (_rule, _value, callback) => {
	if (contentCharacterCount.value === 0) {
		callback(new Error(t('poster.contentRequired')));
		return;
	}

	if (contentCharacterCount.value < 50 || contentCharacterCount.value > 3000) {
		callback(new Error(t('poster.contentLength')));
		return;
	}

	callback();
};

const rules = ref<FormRules>({
	content: [{ validator: validateContent, trigger: 'blur' }],
	modelName: [
		{
			required: true,
			get message() {
				return t('poster.modelRequired');
			},
			trigger: 'change',
		},
	],
});

async function loadModels() {
	try {
		const { data } = await list({ modelType: AiModelType.Chat });
		if (Array.isArray(data)) {
			modelOptions.value = data;
			if (modelOptions.value.length > 0 && !formData.value.modelName) {
				formData.value.modelName = data[0].name;
			}
		}
	} catch {
		ElMessage.error(t('poster.loadModelFailed'));
	}
}

async function onGeneratePoster() {
	if (!formRef.value) return;

	const valid = await formRef.value.validate().catch(() => false);
	if (!valid) return;

	ElMessage.info({ message: t('poster.waitingMessage'), duration: 5000 });
	emit('generatePoster');
}

function onResetForm() {
	formRef.value?.resetFields();
	emit('resetForm');
}

onMounted(loadModels);
</script>

<template>
	<el-form ref="formRef" class="flex min-h-0 flex-1 flex-col" :model="formData" :rules="rules" label-position="top" @submit.prevent>
		<section class="grid flex-none grid-cols-1 border-b border-base-300/70 md:grid-cols-2 md:divide-x md:divide-base-300/70">
			<el-form-item class="mb-0 px-5 py-5 sm:px-6" :label="t('poster.aiModel')" prop="modelName">
				<el-select v-model="formData.modelName" class="w-full" size="large" :placeholder="t('poster.modelPlaceholder')">
					<el-option v-for="model in modelOptions" :key="model.id" :label="model.name" :value="model.name" />
				</el-select>
			</el-form-item>

			<el-form-item class="mb-0 px-5 py-5 sm:px-6" :label="t('poster.qrcodeOptional')" prop="qrCode">
				<div class="flex items-center gap-4">
					<UploadImage v-model:image-url="formData.qrCode" width="96px" height="96px" border-radius="6px" :file-size="2" dir="poster" />
					<div class="text-xs leading-6 text-base-content/50">
						<p>{{ t('poster.qrcodeFormat') }}</p>
						<p>{{ t('poster.qrcodeSize') }}</p>
						<p>{{ t('poster.qrcodeLimit') }}</p>
					</div>
				</div>
			</el-form-item>
		</section>

		<section class="min-h-0 flex-1">
			<el-form-item class="poster-content-form-item mb-0 h-full" prop="content">
				<ai-editor
					v-model="formData.content"
					class="poster-editor h-full w-full"
					:placeholder="t('poster.placeholder')"
					:min-height="editorMinHeight"
					:max-height="editorMinHeight"
					:character-limit="3000"
					@character-count="contentCharacterCount = $event"
				/>
			</el-form-item>
		</section>

		<footer class="flex flex-none flex-wrap items-center gap-3 border-t border-base-300/70 px-5 py-4 sm:px-6">
			<button type="button" class="btn btn-sm btn-outline gap-2" :disabled="generating" @click="onResetForm">
				<el-icon><Refresh /></el-icon>
				{{ t('poster.resetContent') }}
			</button>

			<p class="ml-auto text-xs text-base-content/50">{{ t('poster.generateHint') }}</p>

			<button type="button" class="btn btn-sm btn-primary min-w-32 gap-2 text-primary-content" :disabled="generating" @click="onGeneratePoster">
				<span v-if="generating" class="loading loading-spinner loading-xs"></span>
				<el-icon v-else><MagicStick /></el-icon>
				{{ generating ? t('poster.generating') : t('poster.generate') }}
			</button>
		</footer>
	</el-form>
</template>

<style scoped>
.poster-content-form-item :deep(.el-form-item__content) {
	display: block;
	height: 100%;
	width: 100%;
}

.poster-editor {
	border: 0 !important;
	border-radius: 0 !important;
	box-shadow: none !important;
}
</style>
