<template>
	<el-dialog v-model="visible" :title="t('aiProofreading.checkRules')" width="52rem" :close-on-click-modal="false" @close="handleClose">
		<template #header>
			<div>
				<h2 class="m-0 text-lg font-semibold text-gray-900 dark:text-white">{{ t('aiProofreading.checkRules') }}</h2>
				<p class="mb-0 mt-1 text-sm text-gray-500 dark:text-gray-400">
					{{ t('aiProofreading.selectRulesToCheckThisDocument')
					}}<span v-if="selectedDimensionCount" class="ml-2 text-primary">{{
						t('aiProofreading.selectedRuleCount', { count: selectedDimensionCount })
					}}</span>
				</p>
			</div>
		</template>

		<div v-if="dimensionTreeLoading" class="py-12 text-center text-gray-500">{{ t('aiProofreading.loadingRules') }}</div>
		<div v-else-if="dimensionTreeError" class="py-12 text-center">
			<p class="mb-4 text-gray-600">{{ dimensionTreeError }}</p>
			<el-button type="primary" @click="loadDimensionTree()">{{ t('aiProofreading.reload') }}</el-button>
		</div>
		<div v-else-if="!dimensionSections.length" class="py-12 text-center text-gray-500">{{ t('aiProofreading.noRulesAvailable') }}</div>
		<div v-else class="max-h-[60vh] divide-y divide-gray-100 overflow-y-auto pr-2 dark:divide-gray-700/60">
			<div v-for="section in dimensionSections" :key="section.id" class="py-4 first:pt-0 last:pb-0">
				<el-checkbox
					v-model="dimensionCheckState[section.id]"
					:indeterminate="getNodeSelectionState(section) === 'indeterminate'"
					class="text-base font-semibold"
					@change="handleDimensionToggle(section, $event)"
				>
					{{ section.name }}
				</el-checkbox>
				<p v-if="getDimensionDescription(section)" class="mb-0 ml-6 mt-1 text-sm text-gray-500 dark:text-gray-400">
					{{ getDimensionDescription(section) }}
				</p>

				<div v-if="section.children?.length" class="ml-6 mt-3 grid grid-cols-2 gap-x-8 gap-y-4 max-md:grid-cols-1">
					<div v-for="group in section.children" :key="group.id" class="border-l-2 border-gray-100 pl-3 dark:border-gray-700">
						<el-checkbox
							v-model="dimensionCheckState[group.id]"
							:indeterminate="getNodeSelectionState(group) === 'indeterminate'"
							class="font-medium"
							@change="handleDimensionToggle(group, $event)"
						>
							{{ group.name }}
						</el-checkbox>
						<p v-if="getDimensionDescription(group)" class="mb-0 ml-6 mt-1 text-xs leading-5 text-gray-500 dark:text-gray-400">
							{{ getDimensionDescription(group) }}
						</p>
						<div v-if="group.children?.length" class="ml-6 mt-2 grid gap-2">
							<div v-for="leaf in group.children" :key="leaf.id" class="flex min-w-0 items-center gap-1">
								<el-checkbox v-model="dimensionCheckState[leaf.id]" class="text-sm" @change="handleDimensionToggle(leaf, $event)">
									{{ leaf.name }}
								</el-checkbox>
								<el-tooltip
									v-if="getDimensionDescription(leaf)"
									:content="getDimensionDescription(leaf)"
									placement="top"
									effect="dark"
									:show-after="200"
								>
									<el-icon class="cursor-help text-gray-400">
										<InfoFilled />
									</el-icon>
								</el-tooltip>
							</div>
						</div>
					</div>
				</div>
			</div>
		</div>

		<template #footer>
			<div class="flex items-center justify-between">
				<span class="text-xs text-gray-400">{{ t('aiProofreading.rulesAffectOnlyThisCheckDictionarySettingsDoNot') }}</span>
				<div class="flex gap-3">
					<el-button :disabled="!dimensionSections.length" @click="handleDimensionReset">{{ t('aiProofreading.restoreDefaults') }}</el-button>
					<el-button type="primary" :disabled="!dimensionSections.length || confirmLoading" :loading="confirmLoading" @click="handleConfirm">{{
						t('aiProofreading.applyAndStartCheck')
					}}</el-button>
				</div>
			</div>
		</template>
	</el-dialog>
</template>

<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();
import { computed, ref, watch } from 'vue';
import { InfoFilled } from '@element-plus/icons-vue';
import { useMessage } from '/@/hooks/message';
import { fetchProofreadDimensionTree } from '/@/api/knowledge/aiProofreading';
import type { DimensionCheckState, DimensionSelectionState, ProofreadDimensionNode, SelectedDimensionPayload } from '../types';

const props = defineProps<{
	modelValue: boolean;
	confirmLoading?: boolean;
}>();

const emit = defineEmits<{
	(e: 'update:modelValue', value: boolean): void;
	(e: 'apply', payload: SelectedDimensionPayload[]): void;
}>();

const message = useMessage();

const visible = computed({
	get: () => props.modelValue,
	set: (value: boolean) => emit('update:modelValue', value),
});

const dimensionTree = ref<ProofreadDimensionNode[]>([]);
const dimensionTreeLoading = ref(false);
const dimensionTreeLoaded = ref(false);
const dimensionTreeError = ref('');
const dimensionParentMap = ref<Record<string, string | null>>({});
const dimensionFlatMap = ref<Record<string, ProofreadDimensionNode>>({});
const dimensionDefaultState = ref<DimensionCheckState>({});
const dimensionCheckState = ref<DimensionCheckState>({});

const getDimensionDescription = (node: ProofreadDimensionNode) => {
	const desc = node.extra?.description ?? (node as { description?: string }).description;
	return typeof desc === 'string' ? desc.trim() : '';
};

const getDimensionCode = (node: ProofreadDimensionNode) => {
	const extract = (value?: string | number | null) => String(value ?? '').trim();
	return extract(node.extra?.code) || extract((node as { code?: string | number | null }).code) || node.id;
};

const getDimensionDefaultEnabled = (node: ProofreadDimensionNode, parentEnabled = false) => {
	const raw = (node as { defaultEnabled?: unknown }).defaultEnabled ?? node.extra?.defaultEnabled;
	return raw === true || raw === 'true' || Number(raw) === 1 || parentEnabled;
};

const dimensionSections = computed<ProofreadDimensionNode[]>(() => {
	if (!dimensionTree.value.length) return [];
	return dimensionTree.value.length === 1 && dimensionTree.value[0].children?.length ? dimensionTree.value[0].children : dimensionTree.value;
});

const selectedDimensionCount = computed(() => Object.values(dimensionCheckState.value).filter(Boolean).length);

const dimensionNodeStateMap = computed<Record<string, DimensionSelectionState>>(() => {
	const stateMap: Record<string, DimensionSelectionState> = {};
	const computeState = (node: ProofreadDimensionNode): DimensionSelectionState => {
		const children = node.children ?? [];
		const selfChecked = Boolean(dimensionCheckState.value[node.id]);
		if (!children.length) {
			const state: DimensionSelectionState = selfChecked ? 'checked' : 'unchecked';
			stateMap[node.id] = state;
			return state;
		}
		let allChildrenChecked = true;
		let hasCheckedChild = false;
		children.forEach((child) => {
			const childState = computeState(child);
			if (childState !== 'checked') allChildrenChecked = false;
			if (childState !== 'unchecked') hasCheckedChild = true;
		});
		const state: DimensionSelectionState = allChildrenChecked ? 'checked' : selfChecked || hasCheckedChild ? 'indeterminate' : 'unchecked';
		stateMap[node.id] = state;
		return state;
	};
	dimensionTree.value.forEach((node) => computeState(node));
	return stateMap;
});

const getNodeSelectionState = (node: ProofreadDimensionNode): DimensionSelectionState =>
	dimensionNodeStateMap.value[node.id] ?? (dimensionCheckState.value[node.id] ? 'checked' : 'unchecked');

const buildDimensionMaps = (nodes: ProofreadDimensionNode[]) => {
	const parentMap: Record<string, string | null> = {};
	const flatMap: Record<string, ProofreadDimensionNode> = {};
	const traverse = (items: ProofreadDimensionNode[], parentId: string | null) => {
		items.forEach((item) => {
			parentMap[item.id] = parentId;
			flatMap[item.id] = item;
			if (item.children?.length) traverse(item.children, item.id);
		});
	};
	traverse(nodes, null);
	dimensionParentMap.value = parentMap;
	dimensionFlatMap.value = flatMap;
};

const buildDimensionDefaults = (nodes: ProofreadDimensionNode[]) => {
	const defaults: DimensionCheckState = {};
	const traverse = (items: ProofreadDimensionNode[], parentEnabled = false) => {
		items.forEach((item) => {
			const resolved = getDimensionDefaultEnabled(item, parentEnabled);
			defaults[item.id] = resolved;
			if (item.children?.length) traverse(item.children, resolved);
		});
	};
	traverse(nodes, false);
	dimensionDefaultState.value = defaults;
	dimensionCheckState.value = { ...defaults };
};

const applyStateToChildren = (stateMap: DimensionCheckState, node: ProofreadDimensionNode, checked: boolean) => {
	stateMap[node.id] = checked;
	node.children?.forEach((child) => applyStateToChildren(stateMap, child, checked));
};

const updateAncestorsState = (stateMap: DimensionCheckState, startNodeId: string, checked: boolean) => {
	let parentId = dimensionParentMap.value[startNodeId];
	while (parentId) {
		const parentNode = dimensionFlatMap.value[parentId];
		if (!parentNode) break;
		if (checked) {
			const allChildrenChecked = (parentNode.children ?? []).every((child) => stateMap[child.id]);
			stateMap[parentId] = allChildrenChecked;
			if (!allChildrenChecked) {
				break;
			}
		} else {
			stateMap[parentId] = false;
		}
		parentId = dimensionParentMap.value[parentId];
	}
};

const handleDimensionToggle = (node: ProofreadDimensionNode, checked: boolean) => {
	const nextState: DimensionCheckState = { ...dimensionCheckState.value };
	applyStateToChildren(nextState, node, checked);
	updateAncestorsState(nextState, node.id, checked);
	dimensionCheckState.value = nextState;
};

const buildSelectedDimensionPayload = (): SelectedDimensionPayload[] => {
	const cloneNode = (node: ProofreadDimensionNode): SelectedDimensionPayload | null => {
		const enabled = Boolean(dimensionCheckState.value[node.id]);
		const children = node.children?.map(cloneNode).filter(Boolean) as SelectedDimensionPayload[] | undefined;
		if (!enabled && (!children || !children.length)) {
			return null;
		}
		return {
			code: getDimensionCode(node),
			name: node.name,
			enabled,
			children,
		};
	};
	return dimensionSections.value.map(cloneNode).filter(Boolean) as SelectedDimensionPayload[];
};

const loadDimensionTree = async () => {
	if (dimensionTreeLoading.value) return;
	dimensionTreeLoading.value = true;
	dimensionTreeError.value = '';
	try {
		const response = await fetchProofreadDimensionTree();
		const tree = response?.data ?? [];
		dimensionTree.value = tree;
		buildDimensionMaps(tree);
		buildDimensionDefaults(tree);
		dimensionTreeLoaded.value = true;
	} catch (error) {
		dimensionTreeError.value = (error as { msg?: string })?.msg ?? t('aiProofreading.failedToLoadProofreadingDimensions');
	} finally {
		dimensionTreeLoading.value = false;
	}
};

const handleConfirm = () => {
	const payload = buildSelectedDimensionPayload();
	if (!payload.length) {
		message.error(t('aiProofreading.selectAtLeastOneProofreadingDimension'));
		return;
	}
	emit('apply', payload);
};

const handleDimensionReset = () => {
	dimensionCheckState.value = { ...dimensionDefaultState.value };
};

const handleClose = () => {
	emit('update:modelValue', false);
};

watch(
	() => props.modelValue,
	(visible) => {
		if (visible && !dimensionTreeLoaded.value && !dimensionTreeLoading.value) {
			void loadDimensionTree();
		}
	},
	{ immediate: true }
);
</script>
