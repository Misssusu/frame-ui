<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { computed, onMounted, ref, shallowRef, watch } from 'vue';
import { Refresh } from '@element-plus/icons-vue';
import { listAipptTemplates } from '/@/api/knowledge/aippt';
import type { AipptId, AipptTemplate } from '/@/types/aippt';
import other from '/@/utils/other';
import { Session } from '/@/utils/storage';
import { isPreviewMode } from '../../utils/previewMock';
import { PREVIEW_AIPPT_TEMPLATES } from '../mock/previewData';

interface Props {
	disabled?: boolean;
	compact?: boolean;
}
interface Emits {
	selected: [template: AipptTemplate | null];
}

const props = withDefaults(defineProps<Props>(), { disabled: false, compact: false });
const emit = defineEmits<Emits>();
const model = defineModel<AipptId | null>({ required: true });
const templates = ref<AipptTemplate[]>([]);
const loading = shallowRef(false);
const error = shallowRef('');
const enabledTemplates = computed(() => templates.value.filter((item) => item.status === '1'));

function getTemplateCoverUrl(coverUrl: string): string {
	if (/^(?:data:|blob:)/iu.test(coverUrl)) return coverUrl;
	const url = new URL(`${baseURL}${other.adaptationUrl(coverUrl)}`, window.location.origin);
	const accessToken = Session.getToken();
	const tenantId = Session.getTenant();
	if (accessToken) url.searchParams.set('access_token', String(accessToken));
	if (tenantId) url.searchParams.set('TENANT-ID', String(tenantId));
	return url.toString();
}

async function loadTemplates(): Promise<void> {
	loading.value = true;
	error.value = '';
	try {
		if (isPreviewMode) {
			templates.value = PREVIEW_AIPPT_TEMPLATES.map((template) => structuredClone(template));
		} else {
			const response = await listAipptTemplates();
			templates.value = response.data ?? [];
		}
		const selected = enabledTemplates.value.find((item) => String(item.id) === String(model.value));
		if (selected) {
			emit('selected', selected);
		} else {
			const firstTemplate = enabledTemplates.value[0] ?? null;
			model.value = firstTemplate?.id ?? null;
			emit('selected', firstTemplate);
		}
	} catch {
		templates.value = [];
		error.value = t('aippt.failedToLoadSystemTemplates');
	} finally {
		loading.value = false;
	}
}

function selectTemplate(template: AipptTemplate): void {
	if (props.disabled) return;
	model.value = template.id;
	emit('selected', template);
}

onMounted(loadTemplates);

watch(model, (id) => {
	if (id == null) {
		const firstTemplate = enabledTemplates.value[0] ?? null;
		model.value = firstTemplate?.id ?? null;
		emit('selected', firstTemplate);
		return;
	}
	const template = enabledTemplates.value.find((item) => String(item.id) === String(id));
	emit('selected', template ?? null);
});
</script>

<template>
	<section :class="compact ? '' : 'rounded-xl border border-[var(--el-border-color-lighter)] bg-[var(--el-bg-color)] p-5'">
		<div class="flex items-start justify-between gap-4">
			<div>
				<h2 :class="compact ? 'text-base' : 'text-xl'" class="m-0 font-semibold text-[var(--el-text-color-primary)]">
					{{ t('aippt.demoTemplate') }}
				</h2>
				<p v-if="!compact" class="mb-0 mt-1.5 text-sm text-[var(--el-text-color-secondary)]">
					{{ t('aippt.onlyBuiltInSystemTemplatesAreSupportedTemplateUpload') }}
				</p>
			</div>
			<el-button :icon="Refresh" :loading="loading" :disabled="disabled" :text="compact" @click="loadTemplates">{{
				compact ? '' : t('aippt.refresh')
			}}</el-button>
		</div>
		<div v-loading="loading" :class="compact ? 'mt-3 min-h-[90px]' : 'mt-4 min-h-[140px]'">
			<el-result v-if="error" icon="error" :title="t('aippt.failedToLoadTemplates')" :sub-title="error">
				<template #extra
					><el-button type="primary" @click="loadTemplates">{{ t('aippt.reload') }}</el-button></template
				>
			</el-result>
			<el-empty v-else-if="!enabledTemplates.length && !loading" :description="t('aippt.noSystemTemplatesAvailable')">
				<el-button type="primary" @click="loadTemplates">{{ t('aippt.refreshTemplates') }}</el-button>
			</el-empty>
			<div v-else :class="compact ? 'flex gap-2 overflow-x-auto pb-1' : 'grid gap-3.5 [grid-template-columns:repeat(auto-fill,minmax(210px,1fr))]'">
				<button
					v-for="item in enabledTemplates"
					:key="item.id"
					type="button"
					class="cursor-pointer overflow-hidden border bg-[var(--el-bg-color)] p-0 text-left text-inherit transition-colors duration-200 disabled:cursor-not-allowed disabled:opacity-65"
					:class="[
						compact ? 'w-44 shrink-0' : '',
						String(model) === String(item.id)
							? 'border-primary bg-primary-light-9'
							: 'border-[var(--el-border-color-lighter)] hover:border-primary-light-5',
					]"
					:disabled="disabled"
					@click="selectTemplate(item)"
				>
					<div class="flex items-center justify-center overflow-hidden aspect-video bg-fill-light">
						<img
							v-if="item.coverUrl"
							class="object-cover w-full h-full"
							:src="getTemplateCoverUrl(item.coverUrl)"
							:alt="t('aippt.coverFor', { value0: item.name })"
						/>
						<div v-else class="text-[26px] font-extrabold tracking-[0.12em] text-primary">PPT</div>
					</div>
					<div :class="compact ? 'p-2' : 'grid gap-1 p-3'">
						<strong class="truncate text-[var(--el-text-color-primary)]">{{ item.name }}</strong>
						<span v-if="!compact" class="text-xs text-[var(--el-text-color-secondary)]">{{
							t('aippt.layoutVersion', { count: item.layoutCount, version: item.templateVersion })
						}}</span>
						<p v-if="!compact" class="m-0 truncate text-xs leading-[18px] text-[var(--el-text-color-regular)]">
							{{ item.description || t('aippt.systemPresentationTemplates') }}
						</p>
					</div>
				</button>
			</div>
		</div>
	</section>
</template>
