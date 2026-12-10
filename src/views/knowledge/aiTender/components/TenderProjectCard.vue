<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { computed } from 'vue';
import { ArrowRight, Delete } from '@element-plus/icons-vue';
import type { AiTenderProject } from '/@/types/aiTender';
import { parseTime } from '/@/utils/formatTime';
import { getStatusLabel } from '../core/workflowState';

interface Props {
	project: AiTenderProject;
	canEdit?: boolean;
	canDelete?: boolean;
	deleting?: boolean;
}

interface Emits {
	open: [project: AiTenderProject];
	delete: [project: AiTenderProject];
}

const props = withDefaults(defineProps<Props>(), {
	canEdit: false,
	canDelete: false,
	deleting: false,
});
const emit = defineEmits<Emits>();

const statusType = computed(() => {
	if (props.project.status === 'FAILED') return 'danger';
	if (props.project.status === 'CHECKED') return 'success';
	if (['INTERPRETING', 'EXTRACTING', 'OUTLINING', 'WRITING', 'CHECKING'].includes(props.project.status)) return 'primary';
	return 'warning';
});
const projectTypeLabel = computed(
	() =>
		({
			ENGINEERING: t('aiTender.construction'),
			GOODS: t('aiTender.goods'),
			SERVICE: t('aiTender.services'),
			OTHER: t('aiTender.other'),
		}[props.project.projectType] ?? t('aiTender.uncategorized'))
);
</script>

<template>
	<article
		class="flex min-h-[150px] flex-col rounded-lg border border-[var(--el-border-color-lighter)] bg-[var(--el-bg-color)] px-5 py-4 transition duration-150 hover:border-[var(--el-color-primary-light-5)] hover:shadow-[0_8px_22px_rgb(31_56_88/0.08)] motion-reduce:transition-none max-[720px]:px-4"
		:aria-busy="deleting"
	>
		<div class="min-w-0">
			<div class="flex min-w-0 items-center gap-3">
				<h3 class="m-0 truncate text-base font-semibold text-[var(--el-text-color-primary)]" :title="project.projectName">
					{{ project.projectName }}
				</h3>
				<el-tag :type="statusType" size="small" effect="light">{{ getStatusLabel(project.status) }}</el-tag>
			</div>
			<div class="mt-2">
				<el-tag size="small" effect="plain">{{ projectTypeLabel }}</el-tag>
			</div>
		</div>

		<div
			class="mt-auto flex items-center justify-between gap-4 border-t border-[var(--el-border-color-extra-light)] pt-3 text-xs text-[var(--el-text-color-secondary)] max-[720px]:flex-col max-[720px]:items-start"
		>
			<span>{{ t('aiTender.updatedAtTime', { time: parseTime(project.updateTime) || '-' }) }}</span>
			<div class="flex shrink-0 items-center gap-1 max-[720px]:self-end">
				<el-button :icon="ArrowRight" type="primary" link :disabled="deleting" @click="emit('open', project)">{{
					canEdit ? t('aiTender.continuePreparation') : t('aiTender.view')
				}}</el-button>
				<el-button
					v-if="canDelete"
					:icon="Delete"
					:loading="deleting"
					type="danger"
					link
					:aria-label="t('aiTender.deleteProject')"
					@click="emit('delete', project)"
				/>
			</div>
		</div>
	</article>
</template>
