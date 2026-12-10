<template>
	<el-dialog v-model="visible" :title="t('aiProofreading.checkProgress')" width="46rem" :close-on-click-modal="false" @close="handleClose">
		<template #header>
			<div>
				<p class="m-0 text-base font-semibold text-gray-900 dark:text-gray-100">{{ t('aiProofreading.checkProgress') }}</p>
				<p class="mt-1 mb-0 text-xs text-gray-400">{{ t('aiProofreading.taskIdentifier', { id: jobId || '--' }) }}</p>
			</div>
		</template>

		<el-steps v-if="steps.length" :active="currentStep" finish-status="success" align-center class="mb-8">
			<el-step v-for="step in steps" :key="step.code" :title="step.name" />
		</el-steps>

		<div class="rounded-lg border border-gray-200 px-6 py-5 dark:border-gray-700">
			<div class="flex items-start gap-3">
				<el-icon v-if="isLoading" class="is-loading mt-0.5 text-xl text-blue-600"><Loading /></el-icon>
				<div class="min-w-0 flex-1">
					<div class="flex items-center justify-between gap-3">
						<p class="m-0 font-medium text-gray-900 dark:text-gray-100">{{ progressDescription }}</p>
						<el-tag :type="statusTone === 'success' ? 'success' : statusTone === 'error' ? 'danger' : 'primary'" effect="plain">
							{{ statusLabel }}
						</el-tag>
					</div>
					<el-progress class="mt-4" :percentage="progressPercentage" :status="statusTone === 'success' ? 'success' : undefined" :show-text="false" />
				</div>
			</div>

			<div class="mt-5 grid grid-cols-2 gap-4 border-t border-gray-100 pt-4 text-sm dark:border-gray-700">
				<div>
					<p class="m-0 text-xs text-gray-400">{{ t('aiProofreading.startedAt') }}</p>
					<p class="mt-1 mb-0 text-gray-700 dark:text-gray-300">{{ startTime || '--' }}</p>
				</div>
				<div>
					<p class="m-0 text-xs text-gray-400">{{ t('aiProofreading.completedAt') }}</p>
					<p class="mt-1 mb-0 text-gray-700 dark:text-gray-300">{{ finishTime || '--' }}</p>
				</div>
			</div>
		</div>

		<el-alert v-if="errorMessage" type="error" :closable="false" class="mt-4">
			{{ errorMessage }}
		</el-alert>

		<el-alert v-if="taskError" type="error" :closable="false" class="mt-2">
			<template #title>{{ t('aiProofreading.errorDetails') }}</template>
			{{ taskError }}
		</el-alert>
	</el-dialog>
</template>

<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { Loading } from '@element-plus/icons-vue';
import { computed, watch } from 'vue';

type ProofreadStep = { name: string; code: string };

const props = defineProps<{
	modelValue: boolean;
	jobId: string;
	statusLabel: string;
	statusTone: 'success' | 'error' | 'processing';
	progressText: string;
	startTime: string;
	finishTime: string;
	errorMessage: string;
	taskError: string;
	isTerminal: boolean;
	steps: ProofreadStep[];
	currentStep: number;
}>();

const emit = defineEmits<{
	(e: 'update:modelValue', value: boolean): void;
	(e: 'close'): void;
}>();

const visible = computed({
	get: () => props.modelValue,
	set: (value: boolean) => emit('update:modelValue', value),
});

const isLoading = computed(() => !props.isTerminal);

const progressPercentage = computed(() => {
	if (props.statusTone === 'success') return 100;
	if (!props.steps.length) return 0;
	return Math.min(96, Math.max(8, Math.round(((props.currentStep + 1) / props.steps.length) * 100)));
});

const progressDescription = computed(() => {
	if (props.progressText && props.progressText !== '--') return props.progressText;
	if (props.statusTone === 'success') return t('aiProofreading.checkCompleteResultsSynchronized');
	if (props.statusTone === 'error') return t('aiProofreading.checkIncompleteReadTheErrorDetails');
	return t('aiProofreading.preparingCheckTask');
});

const handleClose = () => {
	emit('close');
	emit('update:modelValue', false);
};

watch(
	() => props.isTerminal,
	(isTerminalNow, previous) => {
		if (isTerminalNow && !previous && visible.value) {
			handleClose();
		}
	}
);
</script>
