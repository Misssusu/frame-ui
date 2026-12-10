<script setup lang="ts" name="AnalysisConfig">
import { useI18n } from 'vue-i18n';
import { useAsyncState } from '@vueuse/core';
import { list } from '/@/api/knowledge/aiModel';

const { t } = useI18n();

import ModelList from '/@/components/ModelList/index.vue';
import { AiModelType } from '/@/utils/aiModel';
import { SECURITY_LEVELS } from '../constants';
import type { AiSecurityModel, SecurityLevel } from '../types';

interface Props {
	modelType?: AiModelType[];
	securityLevel: SecurityLevel;
}

const props = withDefaults(defineProps<Props>(), {
	modelType: () => [AiModelType.Chat],
});

const emit = defineEmits<{
	'update:securityLevel': [level: SecurityLevel];
	modelChange: [model: AiSecurityModel | null];
}>();

const { state: decisionModelName } = useAsyncState(async () => {
	const { data } = await list({ modelType: 'Decision' });
	const model = data?.find((item: { defaultModel: string; enabled: string }) => item.defaultModel === '1' && item.enabled === '1');
	if (model?.provider === 'TypeSafe') {
		try {
			if (JSON.parse(model.extData || '{}').scenes?.includes('security')) {
				emit('modelChange', { id: String(model.id), name: `TypeSafe · ${model.name}` });
				return model.name;
			}
		} catch {
			return '';
		}
	}
	return '';
}, '');

const currentLevel = computed({
	get: () => props.securityLevel,
	set: (value: SecurityLevel) => emit('update:securityLevel', value),
});

function onLevelChange(event: Event) {
	const target = event.target as HTMLSelectElement;
	emit('update:securityLevel', target.value as SecurityLevel);
}

function onModelChange(model: AiSecurityModel | null) {
	emit('modelChange', model);
}
</script>

<template>
	<section class="rounded-xl border border-base-300/70 bg-base-100 p-5 sm:p-6">
		<div class="mb-5 flex items-start gap-3">
			<span class="flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-primary text-sm font-semibold text-primary-content">2</span>
			<div>
				<h2 class="m-0 text-base font-semibold text-base-content">{{ t('aiSecurityUi.configureDetection') }}</h2>
				<p class="mt-1 text-sm text-base-content/55">{{ t('aiSecurityUi.selectARecognitionModelAndDetectionSensitivity') }}</p>
			</div>
		</div>

		<div class="form-control mb-5">
			<label class="label px-0 pt-0">
				<span class="label-text font-medium">{{ t('aiSecurityUi.aiModels') }}</span>
			</label>
			<p v-if="decisionModelName" class="text-sm text-base-content">TypeSafe · {{ decisionModelName }}</p>
			<ModelList v-else :model-type="modelType" vision-only @change="onModelChange" />
		</div>

		<div class="h-px bg-base-300/70"></div>

		<div class="form-control mt-5">
			<label class="label px-0 pt-0">
				<span class="label-text font-medium">{{ t('aiSecurityUi.safetyLevel') }}</span>
				<span class="label-text-alt">{{ t('aiSecurityUi.detectionSensitivity') }}</span>
			</label>
			<select v-model="currentLevel" class="select select-bordered w-full" @change="onLevelChange">
				<option disabled value="">{{ t('aiSecurityUi.selectASafetyLevel') }}</option>
				<option v-for="level in SECURITY_LEVELS" :key="level.value" :value="level.value">
					{{ level.label }}
				</option>
			</select>
			<label class="label px-0 pb-0">
				<span class="label-text-alt">{{ t('aiSecurityUi.higherLevelsApplyStricterDetection') }}</span>
			</label>
		</div>
	</section>
</template>
