<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { computed, shallowRef, watch } from 'vue';
import { CopyDocument, DataBoard, Delete, Download, EditPen, View } from '@element-plus/icons-vue';
import type { AipptProject } from '/@/types/aippt';
import { parseTime } from '/@/utils/formatTime';
import { baseURL } from '/@/utils/globalProperties';

interface Props {
	project: AipptProject;
	canEdit?: boolean;
	canCopy?: boolean;
	canDelete?: boolean;
	copying?: boolean;
	deleting?: boolean;
}

interface Emits {
	open: [project: AipptProject];
	copy: [project: AipptProject];
	delete: [project: AipptProject];
	download: [project: AipptProject];
}

const props = withDefaults(defineProps<Props>(), {
	canEdit: false,
	canCopy: false,
	canDelete: false,
	copying: false,
	deleting: false,
});
const emit = defineEmits<Emits>();

const coverFailed = shallowRef(false);
const coverSource = computed(() => {
	const coverUrl = props.project.coverUrl?.trim();
	if (!coverUrl) return '';
	if (/^(?:data:|blob:)/iu.test(coverUrl)) return coverUrl;
	return /^https?:\/\//i.test(coverUrl) ? coverUrl : `${baseURL}${coverUrl}`;
});
const showCover = computed(() => Boolean(coverSource.value) && !coverFailed.value);
const statusLabel = computed(() => (props.project.status === 'DRAFT' ? t('aippt.draft') : t('aippt.editable')));
const statusType = computed(() => (props.project.status === 'DRAFT' ? 'warning' : 'success'));
const actionLabel = computed(() => {
	if (!props.canEdit) return t('aippt.view');
	return props.project.status === 'DRAFT' ? t('aippt.continueEditing') : t('aippt.edit');
});
const actionIcon = computed(() => (props.canEdit ? EditPen : View));
const templateLabel = computed(() => {
	if (!props.project.templateId) return t('aippt.noTemplateSelected');
	return t('aippt.templateV', { value0: props.project.templateId, value1: props.project.templateVersion ?? '-' });
});
const updateTimeLabel = computed(() => parseTime(props.project.updateTime) ?? '-');

watch(coverSource, () => {
	coverFailed.value = false;
});
</script>

<template>
	<article
		class="project-card flex h-full flex-col overflow-hidden rounded-lg border border-[var(--el-border-color-lighter)] bg-[var(--el-bg-color)] transition-all duration-200 hover:border-primary-light-5 hover:shadow-light"
		:aria-busy="copying || deleting"
	>
		<button
			type="button"
			class="project-cover relative block aspect-video w-full shrink-0 cursor-pointer overflow-hidden border-0 bg-fill-light p-0 text-left focus-visible:shadow-[inset_0_0_0_3px_var(--el-color-primary-light-5)] focus-visible:outline-none disabled:cursor-wait"
			:aria-label="`${actionLabel}：${project.title}`"
			:disabled="copying || deleting"
			@click="emit('open', project)"
		>
			<img
				v-if="showCover"
				class="block h-full w-full object-cover"
				:src="coverSource"
				:alt="t('aippt.coverFor', { value0: project.title })"
				@error="coverFailed = true"
			/>
			<div
				v-else
				class="flex h-full w-full flex-col items-center justify-center gap-3 bg-gradient-to-br from-[var(--el-fill-color-light)] to-[var(--el-fill-color)] px-8 text-center text-[var(--el-text-color-secondary)]"
			>
				<el-icon :size="42" class="text-[var(--el-color-primary-light-3)]"><DataBoard /></el-icon>
				<span class="max-w-full overflow-hidden text-ellipsis whitespace-nowrap text-sm font-medium text-[var(--el-text-color-regular)]">
					{{ project.title }}
				</span>
				<span class="text-xs text-[var(--el-text-color-placeholder)]">{{ t('aippt.aiPresentations') }}</span>
			</div>
			<span class="absolute inset-0 flex items-center justify-center gap-3 transition-opacity duration-200 opacity-0 project-actions bg-black/55">
				<el-button :icon="actionIcon" type="primary" @click.stop="emit('open', project)">{{ actionLabel }}</el-button>
				<el-button v-if="canCopy" :icon="CopyDocument" :loading="copying" :disabled="deleting" @click.stop="emit('copy', project)">{{
					t('aippt.copy')
				}}</el-button>
				<el-button
					v-if="project.status === 'EDITABLE'"
					:icon="Download"
					:aria-label="t('aippt.downloadPptx')"
					circle
					@click.stop="emit('download', project)"
				/>
				<el-button
					v-if="canDelete"
					:icon="Delete"
					:loading="deleting"
					:disabled="copying"
					:aria-label="t('aippt.delete')"
					circle
					@click.stop="emit('delete', project)"
				/>
			</span>
		</button>

		<div class="flex flex-col flex-1 p-4">
			<h3 class="m-0 truncate text-base font-semibold leading-6 text-[var(--el-text-color-primary)]" :title="project.title">{{ project.title }}</h3>
			<div class="flex items-center justify-between gap-3 mt-2">
				<span class="min-w-0 flex-1 truncate text-sm text-[var(--el-text-color-secondary)]">{{ updateTimeLabel }}</span>
				<el-tag :type="statusType" size="small" effect="light">{{ statusLabel }}</el-tag>
			</div>
			<div
				class="mt-3 flex min-w-0 items-center border-t border-[var(--el-border-color-extra-light)] pt-3 text-xs text-[var(--el-text-color-secondary)]"
			>
				<span class="shrink-0">{{ t('aippt.targetSlideCount', { count: project.contentPageCount }) }}</span>
				<span class="mx-2 text-[var(--el-border-color)]">|</span>
				<span class="truncate" :title="project.creatorName || templateLabel">{{ project.creatorName || templateLabel }}</span>
			</div>
		</div>
	</article>
</template>

<style scoped>
.project-card:hover .project-actions,
.project-cover:focus-visible .project-actions,
.project-cover:focus-within .project-actions {
	opacity: 1;
}
</style>
