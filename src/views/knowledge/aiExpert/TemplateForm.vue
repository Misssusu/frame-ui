<script setup lang="ts">
import { i18n } from '/@/i18n';

import { reactive, ref, nextTick } from 'vue';
import type { FormInstance, FormRules } from 'element-plus';
import { UploadFilled } from '@element-plus/icons-vue';
import { saveDesignTemplate, templateError, type AiDesignTemplate } from '/@/api/knowledge/aiDesignTemplate';
import { useMessage } from '/@/hooks/message';
import { baseURL } from '/@/utils/globalProperties';
const emit = defineEmits<{ saved: [] }>();
const visible = ref(false);
const saving = ref(false);
const formRef = ref<FormInstance>();
const coverPreview = ref('');
const defaults = (): AiDesignTemplate => ({ kind: 'ppt', name: '', style: '', cover: '', guide: '', category: 'PPT', enabled: true });
const form = reactive<AiDesignTemplate>(defaults());
const rules: FormRules = Object.fromEntries(
	['name', 'style', 'cover', 'guide', 'category'].map((key) => [
		key,
		[
			{
				required: true,
				whitespace: true,
				get message() {
					return i18n.global.t('aiExpertUi.completeThisField');
				},
				trigger: 'blur',
			},
		],
	])
);
rules.cover = [
	...(Array.isArray(rules.cover) ? rules.cover : []),
	{
		validator: (_rule, value, callback) => {
			try {
				const url = new URL(value);
				if (!/^https?:\/\/[^\s]+$/.test(value) || !['http:', 'https:'].includes(url.protocol) || !url.hostname) {
					callback(new Error(i18n.global.t('aiExpertUi.enterAValidHTTPSCoverURL')));
					return;
				}
				callback();
			} catch {
				callback(new Error(i18n.global.t('aiExpertUi.enterAValidHTTPSCoverURL')));
			}
		},
		trigger: 'blur',
	},
];
async function open(item?: AiDesignTemplate, kind: AiDesignTemplate['kind'] = 'ppt') {
	Object.assign(form, defaults(), { id: undefined, kind, category: kind === 'ppt' ? 'PPT' : '' }, item ?? {});
	coverPreview.value = form.cover;
	visible.value = true;
	await nextTick();
	formRef.value?.clearValidate();
}
async function updateCover(value: string) {
	form.cover = value;
	if (!value) coverPreview.value = '';
	await nextTick();
	if (await formRef.value?.validateField('cover').catch(() => false)) coverPreview.value = value;
}
function updateUploadedCover(value: string) {
	return updateCover(value.startsWith('/') ? new URL(baseURL + value, window.location.origin).href : value);
}
async function submit() {
	if (saving.value || !(await formRef.value?.validate().catch(() => false))) return;
	saving.value = true;
	try {
		if ((await saveDesignTemplate({ ...form, sortOrder: undefined })).data !== true) throw new Error(i18n.global.t('aiExpertUi.cannotSave2'));
		useMessage().success(i18n.global.t('aiExpertUi.savedChangesApplyAfterPigWorkRefreshesTemplates'));
		visible.value = false;
		emit('saved');
	} catch (error) {
		useMessage().error(templateError(error, i18n.global.t('aiExpertUi.cannotSave')));
	} finally {
		saving.value = false;
	}
}
defineExpose({ open });
</script>

<template>
	<el-dialog
		v-model="visible"
		:title="
			$t(form.id ? 'aiExpertUi.editTemplateTitle' : 'aiExpertUi.addTemplateTitle', { kind: form.kind === 'ppt' ? 'PPT' : $t('aiExpertUi.poster') })
		"
		width="780px"
		:close-on-click-modal="false"
		:close-on-press-escape="!saving"
		:show-close="!saving"
	>
		<el-form ref="formRef" :model="form" :rules="rules" label-width="100px" :disabled="saving">
			<el-form-item :label="$t('aiExpertUi.name')" prop="name"><el-input v-model="form.name" maxlength="100" /></el-form-item>
			<el-form-item :label="$t('aiExpertUi.category')" prop="category"
				><el-input v-model="form.category" maxlength="100" :placeholder="$t('aiExpertUi.posterTemplatesInTheSameCategoryAppearAsOne')"
			/></el-form-item>
			<el-form-item :label="$t('aiExpertUi.styleDescription')" prop="style"
				><el-input v-model="form.style" type="textarea" :rows="2" maxlength="1000"
			/></el-form-item>
			<el-form-item :label="$t('aiExpertUi.cover')" prop="cover">
				<div class="flex w-full items-center gap-5 max-[640px]:flex-wrap max-[640px]:gap-3">
					<upload-img
						class="shrink-0 grow-0 basis-[180px] [&_.el-upload-list__item]:m-0"
						:model-value="coverPreview ? [{ name: coverPreview, url: coverPreview }] : []"
						:limit="1"
						:disabled="saving"
						:drag="false"
						width="180px"
						height="120px"
						@update:model-value="updateUploadedCover"
					>
						<template #empty>
							<el-icon :size="32" class="text-[var(--el-text-color-placeholder)]"><UploadFilled /></el-icon>
							<span class="leading-7 text-[var(--el-color-primary)]">{{ $t('aiExpertUi.clickToUpload') }}</span>
							<span class="text-xs leading-5 text-[var(--el-text-color-secondary)]">{{ $t('aiExpertUi.jpgPNGMaximum5MB') }}</span>
						</template>
					</upload-img>
					<div
						class="flex flex-col items-center gap-2 self-stretch text-[var(--el-text-color-placeholder)] before:w-px before:flex-1 before:bg-[var(--el-border-color-lighter)] before:content-[''] after:w-px after:flex-1 after:bg-[var(--el-border-color-lighter)] after:content-[''] max-[640px]:hidden"
						aria-hidden="true"
					>
						<span>{{ $t('aiExpertUi.or') }}</span>
					</div>
					<div class="min-w-0 flex-1 max-[640px]:basis-full">
						<label for="template-cover-url">{{ $t('aiExpertUi.imageURL') }}</label>
						<div class="my-1.5 flex gap-2">
							<el-input id="template-cover-url" v-model="form.cover" maxlength="2000" clearable placeholder="https://..." @clear="updateCover('')" />
							<el-button type="primary" plain @click="updateCover(form.cover)">{{ $t('aiExpertUi.use') }}</el-button>
						</div>
						<span class="text-xs leading-5 text-[var(--el-text-color-secondary)]">{{ $t('aiExpertUi.pasteACDNImageURL') }}</span>
					</div>
				</div>
			</el-form-item>
			<el-form-item :label="$t('aiExpertUi.designGuide')" prop="guide"
				><el-input
					v-model="form.guide"
					type="textarea"
					:rows="12"
					maxlength="100000"
					show-word-limit
					:placeholder="$t('aiExpertUi.maintainColorsFontsLayoutsAndComponentStylesAsCreation')"
			/></el-form-item>

			<el-form-item :label="$t('aiExpertUi.enable')"><el-switch v-model="form.enabled" /></el-form-item>
		</el-form>
		<template #footer
			><el-button :disabled="saving" @click="visible = false">{{ $t('aiExpertUi.cancel') }}</el-button
			><el-button type="primary" :loading="saving" @click="submit">{{ $t('aiExpertUi.save') }}</el-button></template
		>
	</el-dialog>
</template>
