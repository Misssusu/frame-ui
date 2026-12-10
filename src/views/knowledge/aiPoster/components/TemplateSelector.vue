<script setup lang="ts" name="TemplateSelector">
import { Check, Search, Star, StarFilled } from '@element-plus/icons-vue';
import { useDebounceFn } from '@vueuse/core';
import { ElMessage } from 'element-plus';
import { useI18n } from 'vue-i18n';
import { fetchList, putObj } from '/@/api/knowledge/aiPoster';
import { getTemplateSource, type PosterTemplate } from '../types';
import PosterThumbnail from './PosterThumbnail.vue';

interface Props {
	currentTemplate: string;
}

const props = defineProps<Props>();

const emit = defineEmits<{
	selectTemplate: [template: PosterTemplate];
}>();

const { t } = useI18n();
const templates = ref<PosterTemplate[]>([]);
const searchQuery = shallowRef('');
const isLoading = shallowRef(false);
const drawerOpen = shallowRef(false);

const selectedTemplate = computed(() => templates.value.find((template) => template.id === props.currentTemplate) ?? templates.value[0]);

async function getTemplates(query?: string) {
	try {
		isLoading.value = true;
		const params = query ? { templateName: query } : {};
		const { data } = await fetchList(params);
		templates.value = Array.isArray(data) ? data : [];

		if (!query && templates.value.length > 0) {
			const initialTemplate = templates.value.find((template) => template.id === props.currentTemplate) ?? templates.value[0];
			emit('selectTemplate', initialTemplate);
		}
	} finally {
		isLoading.value = false;
	}
}

const searchTemplates = useDebounceFn(() => getTemplates(searchQuery.value.trim()), 250);

function selectTemplate(template: PosterTemplate) {
	emit('selectTemplate', template);
	drawerOpen.value = false;
}

async function setAsDefault(template: PosterTemplate) {
	try {
		await putObj({ ...template, isDefault: '1' });
		ElMessage.success(t('poster.setDefaultSuccess'));
		await getTemplates(searchQuery.value.trim());
	} catch {
		ElMessage.error(t('poster.setDefaultFailed'));
	}
}

onMounted(() => getTemplates());
</script>

<template>
	<section class="flex min-h-[112px] items-center justify-between gap-4 border-b border-base-300/70 px-5 py-4 sm:px-6">
		<div v-if="selectedTemplate" class="flex min-w-0 items-center gap-4">
			<div class="h-20 w-14 shrink-0 overflow-hidden rounded border border-base-300 bg-base-200 shadow-sm">
				<PosterThumbnail :template-code="getTemplateSource(selectedTemplate)" :title="selectedTemplate.templateName" />
			</div>

			<div class="min-w-0">
				<div class="flex items-center gap-2">
					<h2 class="truncate text-lg font-semibold text-base-content">{{ selectedTemplate.templateName }}</h2>
					<el-icon v-if="selectedTemplate.isDefault === '1'" class="shrink-0 text-warning"><StarFilled /></el-icon>
				</div>
				<p class="mt-1 truncate text-sm text-base-content/50">{{ t('poster.templateMeta') }}</p>
			</div>
		</div>

		<div v-else class="flex items-center gap-3">
			<div class="skeleton h-20 w-14 rounded"></div>
			<div class="space-y-2">
				<div class="skeleton h-4 w-32"></div>
				<div class="skeleton h-3 w-48"></div>
			</div>
		</div>

		<button type="button" class="btn btn-sm btn-ghost shrink-0 gap-2" @click="drawerOpen = true">
			{{ t('poster.changeTemplate') }}
			<span aria-hidden="true">›</span>
		</button>
	</section>

	<el-drawer v-model="drawerOpen" :title="t('poster.templateDrawerTitle')" size="min(620px, 94vw)" destroy-on-close>
		<div class="flex h-full min-h-0 flex-col">
			<div class="relative mb-5 flex-none">
				<el-icon class="absolute left-3 top-1/2 z-10 -translate-y-1/2 text-base-content/35"><Search /></el-icon>
				<input
					v-model="searchQuery"
					type="search"
					:placeholder="t('poster.searchPlaceholder')"
					class="input input-bordered h-10 w-full bg-base-200/60 pl-9 focus:outline-primary"
					@input="searchTemplates"
				/>
			</div>

			<div class="min-h-0 flex-1 overflow-y-auto pr-1">
				<div v-if="isLoading" class="grid grid-cols-2 gap-4 sm:grid-cols-3">
					<div v-for="index in 6" :key="index" class="space-y-2">
						<div class="skeleton aspect-[3/4] w-full rounded-lg"></div>
						<div class="skeleton h-3 w-3/4"></div>
					</div>
				</div>

				<div v-else-if="templates.length > 0" class="grid grid-cols-2 gap-4 sm:grid-cols-3">
					<article v-for="template in templates" :key="template.id" class="group min-w-0">
						<button
							type="button"
							class="relative aspect-[3/4] w-full overflow-hidden rounded-lg border bg-base-200/50 text-left transition"
							:class="currentTemplate === template.id ? 'border-primary ring-2 ring-primary/15' : 'border-base-300 hover:border-primary/45'"
							@click="selectTemplate(template)"
						>
							<PosterThumbnail :template-code="getTemplateSource(template)" :title="template.templateName" />
							<span
								v-if="currentTemplate === template.id"
								class="absolute bottom-2 right-2 flex h-6 w-6 items-center justify-center rounded-full bg-primary text-primary-content shadow"
							>
								<el-icon><Check /></el-icon>
							</span>
						</button>

						<div class="mt-2 flex items-center gap-2">
							<p class="min-w-0 flex-1 truncate text-sm text-base-content">{{ template.templateName }}</p>
							<button
								type="button"
								class="btn btn-circle btn-ghost btn-xs shrink-0"
								:title="template.isDefault === '1' ? t('poster.defaultTemplate') : t('poster.setDefault')"
								:disabled="template.isDefault === '1'"
								@click="setAsDefault(template)"
							>
								<el-icon :class="template.isDefault === '1' ? 'text-warning' : 'text-base-content/35'">
									<StarFilled v-if="template.isDefault === '1'" />
									<Star v-else />
								</el-icon>
							</button>
						</div>
					</article>
				</div>

				<el-empty v-else :description="$t('poster.noTemplatesFound')" :image-size="96" />
			</div>
		</div>
	</el-drawer>
</template>
