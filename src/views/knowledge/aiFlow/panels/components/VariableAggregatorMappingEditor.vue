<script setup lang="ts">
import { Delete, Plus } from '@element-plus/icons-vue';
import { computed } from 'vue';
import type { VariableAggregatorMapping } from '../../types/node';
import type { AggregatorBranchVariables, AggregatorValidationError } from '../../utils/variableAggregator';

defineOptions({ name: 'VariableAggregatorMappingEditor' });

const props = withDefaults(defineProps<{ branches: AggregatorBranchVariables[]; errors?: AggregatorValidationError[] }>(), {
	errors: () => [],
});
const model = defineModel<VariableAggregatorMapping[]>({ required: true });
const DEFAULT_NAME_PATTERN = /^field\d+$/;

const mappingRows = computed(() =>
	model.value.map((mapping, index) => ({
		mapping,
		index,
		errors: props.errors.filter((error) => error.field.startsWith(`mappings.${index}.`)),
	}))
);

function nextFieldName(): string {
	let index = model.value.length + 1;
	let name = `field${index}`;
	const names = new Set(model.value.map((mapping) => mapping.name));
	while (names.has(name)) {
		index += 1;
		name = `field${index}`;
	}
	return name;
}

function addMapping() {
	model.value = [...model.value, { name: nextFieldName(), sources: [] }];
}

function removeMapping(index: number) {
	model.value = model.value.filter((_, mappingIndex) => mappingIndex !== index);
}

function updateMapping(index: number, patch: Partial<VariableAggregatorMapping>) {
	model.value = model.value.map((mapping, mappingIndex) => (mappingIndex === index ? { ...mapping, ...patch } : mapping));
}

function sourceOf(mapping: VariableAggregatorMapping, branchIndex: number) {
	return mapping.sources?.find((item) => item.branchIndex === branchIndex)?.source || '';
}

/** 字段名仍是默认 fieldN 时，按所选变量自动命名。 */
function suggestName(index: number, current: string | undefined, source: string): string | undefined {
	if (current && !DEFAULT_NAME_PATTERN.test(current)) return current;
	const base = source.slice(source.indexOf('.') + 1).replace(/[^A-Za-z0-9_]/g, '_');
	const names = new Set(model.value.filter((_, mappingIndex) => mappingIndex !== index).map((mapping) => mapping.name));
	let name = base;
	for (let suffix = 2; names.has(name); suffix += 1) name = `${base}${suffix}`;
	return name;
}

function updateSource(index: number, branchIndex: number, source: string) {
	const mapping = model.value[index];
	const sources = (mapping.sources || []).filter((item) => item.branchIndex !== branchIndex);
	if (source) sources.push({ branchIndex, source });
	sources.sort((left, right) => (left.branchIndex ?? 0) - (right.branchIndex ?? 0));
	updateMapping(index, { sources, name: source ? suggestName(index, mapping.name, source) : mapping.name });
}
</script>

<template>
	<div class="mapping-editor">
		<div class="mb-3 flex items-center justify-between">
			<div>
				<div class="text-sm font-semibold text-slate-700 dark:text-slate-200">{{ $t('aiFlowMessages.aggregateFields') }}</div>
				<div class="mt-1 text-xs text-slate-500 dark:text-slate-400">
					{{ $t('aiFlowMessages.eachFieldTakesTheValueOfItsActiveBranch') }}
				</div>
			</div>
			<el-button type="primary" plain size="small" :disabled="!branches.length" @click="addMapping">
				<el-icon class="mr-1"><Plus /></el-icon> {{ $t('aiFlowMessages.add') }}
			</el-button>
		</div>

		<div v-if="mappingRows.length" class="space-y-3">
			<div
				v-for="row in mappingRows"
				:key="row.index"
				class="rounded-lg border p-3"
				:class="
					row.errors.length
						? 'border-red-400 bg-red-50/70 ring-1 ring-red-200 dark:border-red-700 dark:bg-red-950/20 dark:ring-red-900/60'
						: 'border-slate-200 bg-slate-50 dark:border-slate-700 dark:bg-slate-800/70'
				"
			>
				<div class="flex items-center gap-2">
					<el-input
						:model-value="row.mapping.name"
						:placeholder="$t('aiFlowMessages.fieldName')"
						:aria-invalid="row.errors.some((error) => error.field.endsWith('.name'))"
						class="flex-1"
						@update:model-value="(value) => updateMapping(row.index, { name: String(value) })"
					/>
					<el-tag effect="plain" class="shrink-0">Array</el-tag>
					<el-button text type="danger" :aria-label="$t('aiFlowMessages.deleteAggregateField')" @click="removeMapping(row.index)">
						<el-icon><Delete /></el-icon>
					</el-button>
				</div>
				<div class="mt-2 space-y-2">
					<div v-for="branch in branches" :key="branch.index" class="grid grid-cols-[minmax(0,0.7fr)_minmax(0,1.3fr)] items-center gap-2">
						<span class="truncate text-xs text-slate-600 dark:text-slate-300" :title="branch.label">{{ branch.label }}</span>
						<el-select
							:model-value="sourceOf(row.mapping, branch.index)"
							filterable
							clearable
							:placeholder="$t('aiFlowMessages.selectABranchVariable')"
							:aria-invalid="row.errors.some((error) => error.field === `mappings.${row.index}.sources.${branch.index}`)"
							@update:model-value="(value) => updateSource(row.index, branch.index, String(value || ''))"
						>
							<el-option v-for="variable in branch.variables" :key="variable.value" :label="variable.label" :value="variable.value">
								<div class="flex items-center justify-between gap-4">
									<span>{{ variable.label }}</span>
									<span class="text-xs text-slate-400">{{ variable.type }}</span>
								</div>
							</el-option>
						</el-select>
					</div>
				</div>
				<div class="mt-2 font-mono text-[11px] text-slate-500 dark:text-slate-400">result.{{ row.mapping.name || 'field' }}</div>
				<ul v-if="row.errors.length" class="mt-2 space-y-1 text-xs font-medium text-red-700 dark:text-red-400" role="alert">
					<li v-for="error in row.errors" :key="`${error.field}:${error.message}`">{{ error.message }}</li>
				</ul>
			</div>
		</div>
		<div v-else class="rounded-lg border border-dashed border-slate-300 px-4 py-8 text-center text-sm text-slate-400 dark:border-slate-700">
			{{ $t('aiFlowMessages.noAggregateFields') }}
		</div>
	</div>
</template>

<style scoped>
.mapping-editor {
	width: 100%;
}
</style>
