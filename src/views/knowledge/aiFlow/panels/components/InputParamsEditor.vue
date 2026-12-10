<script setup lang="ts">
import { inject } from 'vue';
import { templateInputStateKey, inputSourceErrorsKey } from '../composables/useNodePanel';
import { Delete, Plus } from '@element-plus/icons-vue';
import type { ParamItem } from '../../types/node';
import type { PreviousNodeOutput } from '../../types/panel';

defineOptions({ name: 'InputParamsEditor' });

withDefaults(
	defineProps<{
		previousOutputParams: PreviousNodeOutput[];
		fixedNames?: string[];
		sourcePlaceholders?: Record<string, string>;
	}>(),
	{ fixedNames: () => [], sourcePlaceholders: () => ({}) }
);
const templateState = inject(templateInputStateKey, undefined);
const sourceErrors = inject(inputSourceErrorsKey, undefined);
const inputParams = defineModel<ParamItem[]>({ required: true });

defineEmits<{
	add: [];
	remove: [index: number];
}>();
</script>

<template>
	<div class="mb-2 panel-section">
		<div class="flex items-center justify-between panel-header">
			<span> {{ $t('aiFlowMessages.variableInput') }} </span>
			<el-button type="primary" size="small" @click="$emit('add')">
				<el-icon>
					<Plus />
				</el-icon>
				{{ $t('aiFlowMessages.add') }}
			</el-button>
		</div>

		<p v-if="templateState?.supported" class="mb-2">
			<el-text size="small" type="info">{{ $t('aiFlowMessages.templateInputsHint') }}</el-text>
		</p>
		<div class="params-list">
			<div v-for="(param, index) in inputParams" :key="index" class="mb-2">
				<div class="param-item">
					<el-row :gutter="12">
						<el-col :span="9">
							<el-input
								v-model="param.name"
								:readonly="fixedNames.includes(param.name || '') || templateState?.names.includes(param.name || '')"
								:placeholder="$t('aiFlowMessages.variableNameDescription')"
							/>
						</el-col>
						<el-col :span="12">
							<el-select
								v-model="param.type"
								:aria-invalid="!!sourceErrors?.[param.name || '']"
								:aria-required="templateState?.names.includes(param.name || '')"
								:placeholder="sourcePlaceholders[param.name || ''] || $t('aiFlowMessages.variableValue')"
								class="w-full"
								clearable
							>
								<el-option-group v-for="item in previousOutputParams" :key="item.name" :label="item.name">
									<el-option v-for="output in item.list" :key="output.name" :label="output.name" :value="`${item.id}.${output.name}`" />
								</el-option-group>
							</el-select>
						</el-col>
						<el-col :span="3">
							<el-button
								v-if="!fixedNames.includes(param.name || '')"
								:disabled="templateState?.names.includes(param.name || '')"
								@click="$emit('remove', index)"
							>
								<el-icon>
									<Delete />
								</el-icon>
							</el-button>
						</el-col>
					</el-row>
					<p v-if="sourceErrors?.[param.name || '']" role="alert">
						<el-text type="danger" size="small">{{ sourceErrors?.[param.name || ''] }}</el-text>
					</p>
					<el-text v-if="templateState?.unusedNames.includes(param.name || '')" size="small" type="info">{{
						$t('aiFlowMessages.templateInputUnused')
					}}</el-text>
				</div>
			</div>
		</div>
	</div>
</template>
