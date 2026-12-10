<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { computed } from 'vue';
import { decisionModelDefaults } from '/@/utils/aiModel';

const props = defineProps<{ modelValue: string; provider: string }>();
const emit = defineEmits<{ 'update:modelValue': [value: string] }>();
const parsed = computed<Record<string, unknown> | null>(() => {
	try {
		const value = props.modelValue ? JSON.parse(props.modelValue) : {};
		return value && typeof value === 'object' && !Array.isArray(value) ? value : null;
	} catch {
		return null;
	}
});
const options = computed(() => ({ ...decisionModelDefaults, ...parsed.value }));
const scenes = computed(() => (Array.isArray(options.value.scenes) ? options.value.scenes : []));
const update = (key: keyof typeof decisionModelDefaults, value: unknown) => {
	if (parsed.value) emit('update:modelValue', JSON.stringify({ ...options.value, [key]: value }));
};
const numericFields = [
	{
		key: 'timeoutMs',
		get label() {
			return t('aiModelUi.timeoutMs');
		},
		min: 200,
		max: 30000,
		step: 100,
	},
	{
		key: 'minConfidence',
		get label() {
			return t('aiModelUi.classificationConfidence');
		},
		min: 0,
		max: 1,
		step: 0.05,
	},
	{
		key: 'skillThreshold',
		get label() {
			return t('aiModelUi.skillMatchThreshold');
		},
		min: 0,
		max: 1,
		step: 0.05,
	},
	{
		key: 'maxCandidates',
		get label() {
			return t('aiModelUi.maximumCandidates');
		},
		min: 1,
		max: 254,
		step: 1,
	},
	{
		key: 'maxSkills',
		get label() {
			return t('aiModelUi.maximumSelectedSkills');
		},
		min: 1,
		max: 20,
		step: 1,
	},
] as const;
</script>

<template>
	<div class="mb-4">
		<p class="mb-4 text-sm text-[var(--el-text-color-secondary)]">{{ t('aiModelUi.theseScenariosApplyWhenThisModelIsEnabledAnd') }}</p>
		<el-form-item :label="t('aiModelUi.scenarios')">
			<el-checkbox-group :model-value="scenes" :disabled="!parsed" @update:model-value="update('scenes', $event)">
				<el-checkbox value="dataset">{{ t('aiModelUi.knowledgeBase') }}</el-checkbox>
				<el-checkbox value="skills">{{ t('aiModelUi.standardSkills') }}</el-checkbox>
				<el-checkbox value="workflow">{{ t('aiModelUi.workflowIntentRecognition') }}</el-checkbox>
				<el-checkbox v-if="provider === 'TypeSafe'" value="security">{{ t('aiModelUi.securityAnalysis') }}</el-checkbox>
				<el-checkbox value="chat2sql">{{ t('aiModelUi.aiDataQuery') }}</el-checkbox>
			</el-checkbox-group>
		</el-form-item>
		<div class="grid grid-cols-2 gap-x-8">
			<el-form-item v-for="field in numericFields" :key="field.key" :label="field.label">
				<el-input-number
					:model-value="options[field.key]"
					:min="field.min"
					:max="field.max"
					:step="field.step"
					:disabled="!parsed"
					@update:model-value="update(field.key, $event)"
				/>
			</el-form-item>
			<el-form-item :label="t('aiModelUi.resourceSelectionFallback')">
				<el-switch :model-value="options.fallbackOnError" :disabled="!parsed" @update:model-value="update('fallbackOnError', $event)" />
			</el-form-item>
		</div>

		<p class="text-sm text-[var(--el-text-color-secondary)]">{{ t('aiModelUi.resourceSelectionFallbackAppliesOnlyWhenACallFails') }}</p>
	</div>
</template>
