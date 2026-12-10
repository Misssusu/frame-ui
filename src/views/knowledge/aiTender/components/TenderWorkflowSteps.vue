<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { computed } from 'vue';
import { Check } from '@element-plus/icons-vue';
import type { AiTenderProject, AiTenderStage } from '/@/types/aiTender';
import { AI_TENDER_STAGES, stageForProject } from '../core/workflowState';

interface Props {
	project: AiTenderProject;
	current: AiTenderStage;
	completed: AiTenderStage[];
	disabled?: boolean;
}

const props = withDefaults(defineProps<Props>(), {
	disabled: false,
});
const emit = defineEmits<{ select: [stage: AiTenderStage] }>();

const completedSet = computed(() => new Set(props.completed));
const activeProjectStage = computed(() => stageForProject(props.project));
const maxAvailableIndex = computed(() => {
	const completedIndexes = AI_TENDER_STAGES.filter((stage) => completedSet.value.has(stage.key)).map((stage) => stage.index);
	const currentIndex = AI_TENDER_STAGES.find((stage) => stage.key === props.current)?.index ?? 1;
	return Math.min(AI_TENDER_STAGES.length, Math.max(currentIndex, ...completedIndexes, 1) + 1);
});

function select(stage: AiTenderStage): void {
	if (!props.disabled && isAvailable(stage)) emit('select', stage);
}

function isAvailable(stage: AiTenderStage): boolean {
	const index = AI_TENDER_STAGES.find((item) => item.key === stage)?.index ?? 1;
	return index <= maxAvailableIndex.value;
}

function stageStatus(stage: AiTenderStage): string {
	if (stage === activeProjectStage.value && isProjectRunning()) return t('aiTender.inProgress');
	if (completedSet.value.has(stage)) return t('aiTender.completed');
	if (stage === activeProjectStage.value) return t('aiTender.needsConfirmation');
	return isAvailable(stage) ? t('aiTender.readyToStart') : t('aiTender.notStarted');
}

function isProjectRunning(): boolean {
	return ['INTERPRETING', 'EXTRACTING', 'OUTLINING', 'WRITING', 'CHECKING'].includes(props.project.status);
}
</script>

<template>
	<nav
		class="relative grid gap-1.5 before:absolute before:bottom-8 before:left-6 before:top-8 before:w-px before:bg-[var(--el-border-color-lighter)] before:content-[''] max-[1100px]:grid-cols-6 max-[1100px]:overflow-x-auto max-[1100px]:before:hidden"
		:aria-label="t('aiTender.aiBidPreparation')"
	>
		<button
			v-for="stage in AI_TENDER_STAGES"
			:key="stage.key"
			type="button"
			class="relative grid min-h-[58px] w-full cursor-pointer grid-cols-[40px_minmax(0,1fr)] items-center gap-2 rounded-lg border border-transparent bg-transparent px-2 py-2 text-[var(--el-text-color-regular)] transition-colors hover:bg-[var(--el-fill-color-light)] focus-visible:outline focus-visible:outline-[3px] focus-visible:outline-[var(--el-color-primary-light-7)] disabled:hover:bg-transparent max-[1100px]:min-w-[126px]"
			:class="{
				'cursor-not-allowed opacity-[0.45]': disabled || !isAvailable(stage.key),
				'!border-[var(--el-color-primary-light-7)] !bg-[var(--el-color-primary-light-9)] !text-[var(--el-color-primary)]': current === stage.key,
			}"
			:disabled="disabled || !isAvailable(stage.key)"
			:aria-current="current === stage.key ? 'step' : undefined"
			@click="select(stage.key)"
		>
			<span
				class="z-10 grid h-6 w-6 place-items-center justify-self-center rounded-full border border-[var(--el-border-color)] bg-[var(--el-bg-color)] text-[11px] font-semibold text-[var(--el-text-color-secondary)]"
				:class="{
					'border-[var(--el-color-success)] bg-[var(--el-color-success)] text-white': completedSet.has(stage.key),
					'!border-[var(--el-color-primary)] !bg-[var(--el-color-primary)] !text-white': current === stage.key,
				}"
			>
				<el-icon v-if="completedSet.has(stage.key) && current !== stage.key" :size="14"><Check /></el-icon>
				<span v-else>{{ stage.index }}</span>
			</span>
			<span class="min-w-0 text-left">
				<strong class="block truncate text-sm font-medium">{{ stage.label }}</strong>
				<small
					class="mt-0.5 block text-[10px]"
					:class="
						stage.key === activeProjectStage && isProjectRunning()
							? 'font-semibold text-[var(--el-color-primary)]'
							: completedSet.has(stage.key)
							? 'text-[var(--el-color-success)]'
							: 'text-[var(--el-text-color-placeholder)]'
					"
				>
					{{ stageStatus(stage.key) }}
				</small>
			</span>
		</button>
	</nav>
</template>
