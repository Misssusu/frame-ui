<script setup lang="ts" name="WorkflowSteps">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

interface Props {
	activeStep: 1 | 2 | 3;
}

const props = defineProps<Props>();

const steps = [
	{
		value: 1,
		get label() {
			return t('aiSecurityUi.uploadImage');
		},
	},
	{
		value: 2,
		get label() {
			return t('aiSecurityUi.configureDetection');
		},
	},
	{
		value: 3,
		get label() {
			return t('aiSecurityUi.analysisResults');
		},
	},
] as const;

function isReached(step: number) {
	return props.activeStep >= step;
}
</script>

<template>
	<nav class="workflow-steps" :aria-label="t('aiSecurityUi.safetyAnalysisProcess')">
		<div v-for="(step, index) in steps" :key="step.value" class="contents">
			<div
				class="workflow-step"
				:class="{ 'workflow-step-active': isReached(step.value) }"
				:aria-current="activeStep === step.value ? 'step' : undefined"
			>
				<span class="workflow-step-index">{{ step.value }}</span>
				<span class="workflow-step-label">{{ step.label }}</span>
			</div>
			<div v-if="index < steps.length - 1" class="workflow-connector" :class="{ 'workflow-connector-active': activeStep > step.value }"></div>
		</div>
	</nav>
</template>

<style scoped>
.workflow-steps {
	display: grid;
	grid-template-columns: max-content minmax(32px, 1fr) max-content minmax(32px, 1fr) max-content;
	align-items: center;
	gap: 16px;
	padding: 18px clamp(20px, 8vw, 220px);
	border: 1px solid var(--el-border-color-lighter);
	border-radius: var(--border-radius-lg);
	background: var(--el-bg-color);
}

.workflow-step {
	display: inline-flex;
	align-items: center;
	gap: 12px;
	color: var(--el-text-color-secondary);
	font-size: 14px;
	font-weight: 600;
	white-space: nowrap;
}

.workflow-step-index {
	display: inline-flex;
	width: 34px;
	height: 34px;
	align-items: center;
	justify-content: center;
	border: 1px solid var(--el-border-color);
	border-radius: 9999px;
	background: var(--el-fill-color-light);
	color: var(--el-text-color-regular);
}

.workflow-step-active {
	color: var(--el-text-color-primary);
}

.workflow-step-active .workflow-step-index {
	border-color: var(--el-color-primary);
	background: var(--el-color-primary);
	color: var(--el-color-white);
}

.workflow-connector {
	height: 2px;
	border-radius: 9999px;
	background: var(--el-border-color-lighter);
}

.workflow-connector-active {
	background: var(--el-color-primary);
}

@media (max-width: 640px) {
	.workflow-steps {
		gap: 8px;
		padding: 14px 12px;
	}

	.workflow-step {
		flex-direction: column;
		gap: 6px;
		font-size: 12px;
	}

	.workflow-step-index {
		width: 28px;
		height: 28px;
	}
}
</style>
