<template>
	<div class="panel-content">
		<!-- 输入参数配置 -->
		<div class="panel-section mb-2">
			<div class="panel-header flex justify-between items-center">
				<span> {{ $t('aiFlowMessages.inputVariables') }} </span>
				<el-button type="primary" size="small" @click="addParam">
					<el-icon>
						<Plus />
					</el-icon>
					{{ $t('aiFlowMessages.add') }}
				</el-button>
			</div>

			<div class="params-list">
				<div v-for="(param, index) in inputParams" :key="index" class="mb-4">
					<div class="param-item">
						<el-row :gutter="12">
							<el-col :span="9">
								<el-input v-model="param.name" :placeholder="$t('aiFlowMessages.variableNameDescription')" />
							</el-col>
							<el-col :span="12">
								<el-select v-model="param.type" :placeholder="$t('aiFlowMessages.variableValue')" class="w-full">
									<el-option-group v-for="item in previousOutputParams" :key="item.name" :label="item.name">
										<el-option v-for="p in item.list" :key="p.name" :label="p.name" :value="`${item.id}.${p.name}`" />
									</el-option-group>
								</el-select>
							</el-col>
							<el-col :span="3">
								<el-button @click="removeParam(index)">
									<el-icon>
										<Delete />
									</el-icon>
								</el-button>
							</el-col>
						</el-row>
					</div>
				</div>
			</div>
		</div>

		<!-- 循环配置 -->
		<div class="panel-section mb-2">
			<div class="panel-header flex justify-between items-center">
				<span> {{ $t('aiFlowMessages.loopConfiguration') }} </span>
				<!-- 迭代变量快速配置 -->
				<el-popover placement="left" :width="280" trigger="click">
					<template #reference>
						<el-link type="primary" underline="never" class="text-xs">
							<el-icon><Setting /></el-icon>
							${loop.{{ loopParams.iterationVarName || 'index' }}}
						</el-link>
					</template>
					<div>
						<div class="text-sm text-gray-700 mb-2">{{ $t('aiFlowMessages.iterationVariableName') }}</div>
						<el-input v-model="loopParams.iterationVarName" placeholder="index" size="small">
							<template #prepend>loop.</template>
						</el-input>
						<div class="text-xs text-gray-500 mt-2">
							{{ $t('aiFlowMessages.loopIndexHelp', { variable: '${loop.' + (loopParams.iterationVarName || 'index') + '}' }) }}
						</div>
					</div>
				</el-popover>
			</div>

			<!-- 最大循环次数（仅滑块） -->
			<div class="mt-4">
				<div class="flex justify-between items-center mb-3">
					<span class="text-sm text-gray-700"> {{ $t('aiFlowMessages.iterationCount') }} </span>
					<el-tag size="large" type="primary">{{ loopParams.maxIterations }} {{ $t('aiFlowMessages.iterations') }} </el-tag>
				</div>
				<el-slider v-model="loopParams.maxIterations" :min="1" :max="10" :show-tooltip="true" />
			</div>
		</div>

		<!-- 循环体节点配置 -->
		<div class="panel-section mb-2">
			<div class="panel-header flex items-center justify-between gap-2">
				<span> {{ $t('aiFlowMessages.loopBodyNode') }} </span>
				<el-dropdown
					v-if="canSelectChildNode"
					@command="selectChildNode"
					trigger="click"
					popper-class="loop-node-type-dropdown"
					:max-height="LOOP_NODE_DROPDOWN_MAX_HEIGHT"
				>
					<el-button type="primary" size="small">
						<el-icon><Plus /></el-icon> {{ $t('aiFlowMessages.selectNode') }}
					</el-button>
					<template #dropdown>
						<el-dropdown-menu>
							<el-dropdown-item v-for="nodeType in availableNodeTypes" :key="nodeType.type" :command="nodeType.type">
								<svg-icon :size="16" :name="`local-${nodeType.type}`" class="mr-2" />
								{{ nodeType.name }}
							</el-dropdown-item>
						</el-dropdown-menu>
					</template>
				</el-dropdown>
			</div>

			<el-alert v-if="hasMultipleChildNodes" class="mt-3" type="error" :closable="false" :title="LOOP_CHILD_COUNT_ERROR" />
			<el-alert v-if="hasUnsupportedChildNode" class="mt-3" type="error" :closable="false" :title="LOOP_CHILD_TYPE_ERROR" />

			<div
				v-if="childNodesCount === 0"
				class="mt-3 rounded border border-dashed border-[var(--el-border-color-light)] bg-[var(--el-fill-color-lighter)] px-4 py-6"
			>
				<div class="flex flex-col items-center justify-center text-center">
					<el-icon class="mb-2 text-[var(--el-text-color-placeholder)]" :size="30"><InfoFilled /></el-icon>
					<span class="text-sm font-medium text-[var(--el-text-color-regular)]"> {{ $t('aiFlowMessages.noLoopBodyNode') }} </span>
					<div class="mt-1 text-xs text-[var(--el-text-color-secondary)]">
						{{ $t('aiFlowMessages.selectANodeToRunRepeatedly') }} {{ loopParams.maxIterations }} {{ $t('aiFlowMessages.iterations') }}
					</div>
				</div>
			</div>

			<div v-else class="mt-3 space-y-2">
				<div
					v-for="(item, idx) in childNodes"
					:key="item.id || idx"
					class="flex items-center rounded border border-[var(--el-border-color-light)] bg-[var(--el-fill-color-lighter)] px-3 py-2.5 transition-colors hover:border-[var(--el-color-primary-light-5)] hover:bg-[var(--el-bg-color)]"
				>
					<span
						class="mr-2 flex h-7 w-7 shrink-0 items-center justify-center rounded bg-[var(--el-bg-color)] ring-1 ring-[var(--el-border-color-extra-light)]"
					>
						<svg-icon :size="18" :name="`local-${item.type || 'node'}`" />
					</span>
					<div class="flex-1 min-w-0">
						<div class="truncate text-sm font-medium text-[var(--el-text-color-primary)]">{{ item.name || item.type }}</div>
						<div v-if="hasMultipleChildNodes" class="mt-0.5 text-xs text-[var(--el-color-danger)]">
							{{ $t('aiFlowMessages.removeExtraNodesKeepOnlyOneNode') }}
						</div>
						<div v-if="isUnsupportedLoopChildNode(item)" class="mt-0.5 text-xs text-[var(--el-color-danger)]">
							{{ $t('aiFlowMessages.theLoopBodySupportsBusinessNodesOnlyReplaceThisNode') }}
						</div>
					</div>
					<div class="ml-3 flex shrink-0 items-center gap-1">
						<el-button type="primary" size="small" text @click="editChildNode(item, idx)">
							<el-icon><Edit /></el-icon> {{ $t('aiFlowMessages.edit') }}
						</el-button>
						<el-dropdown
							v-if="canReplaceChildNode"
							@command="replaceChildNode"
							trigger="click"
							popper-class="loop-node-type-dropdown"
							:max-height="LOOP_NODE_DROPDOWN_MAX_HEIGHT"
						>
							<el-button size="small" text>
								<el-icon><Refresh /></el-icon> {{ $t('aiFlowMessages.replace') }}
							</el-button>
							<template #dropdown>
								<el-dropdown-menu>
									<el-dropdown-item v-for="nodeType in availableNodeTypes" :key="nodeType.type" :command="nodeType.type">
										<svg-icon :size="16" :name="`local-${nodeType.type}`" class="mr-2" />
										{{ nodeType.name }}
									</el-dropdown-item>
								</el-dropdown-menu>
							</template>
						</el-dropdown>
						<el-button
							type="danger"
							size="small"
							text
							:title="$t('aiFlowMessages.deleteLoopBodyNode')"
							:aria-label="$t('aiFlowMessages.deleteLoopBodyNode')"
							@click="deleteChildNode(idx)"
						>
							<el-icon><Delete /></el-icon>
						</el-button>
					</div>
				</div>
			</div>
		</div>

		<!-- 输出参数 -->
		<div class="panel-section">
			<div class="panel-header">
				<span> {{ $t('aiFlowMessages.outputVariablesFixed') }} </span>
			</div>
			<div class="params-list">
				<div v-for="(output, index) in outputParams" :key="index" class="mb-2">
					<div class="param-item">
						<el-row :gutter="12">
							<el-col :span="10">
								<el-text> {{ $t('aiFlowMessages.variableName') }} </el-text>
								<el-tag>{{ output.name }}</el-tag>
							</el-col>
							<el-col :span="2">
								<el-text>|</el-text>
							</el-col>
							<el-col :span="11">
								<el-text> {{ $t('aiFlowMessages.variableType') }} </el-text>
								<el-tag>{{ output.type }}</el-tag>
							</el-col>
						</el-row>
					</div>
				</div>
			</div>
		</div>

		<!-- append-to-body 后需显式保留节点面板与 aiFlow 样式命名空间 -->
		<el-dialog
			v-model="showChildNodeDialog"
			:title="$t('aiFlowMessages.configureLoopBodyNodeValue', [editingChildNode?.name || editingChildNode?.type || ''])"
			class="ai-flow-node-panel ai-flow-scope"
			width="600px"
			append-to-body
			destroy-on-close
			@close="handleChildNodeDialogClose"
		>
			<div v-if="editingChildNode && childNodePanelComponent" class="child-node-panel">
				<component :is="childNodePanelComponent" :node="editingChildNode" />
			</div>
			<template #footer>
				<el-button @click="showChildNodeDialog = false"> {{ $t('aiFlowMessages.close') }} </el-button>
			</template>
		</el-dialog>
	</div>
</template>

<script setup lang="ts">
import { i18n } from '/@/i18n';
defineOptions({ name: 'LoopPanel' });

import { computed, inject, nextTick, onMounted, provide, ref, toRef, watch } from 'vue';
import { Plus, Delete, InfoFilled, Edit, Setting, Refresh } from '@element-plus/icons-vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { getNodeConfig, nodeTypes, getNodeTypeLabel } from '../nodes/nodeTypes';
import type { NodeOfType } from '../types/node';
import { useNodePanel } from './composables';

const panelModules = import.meta.glob('./*.vue', { eager: true }) as Record<string, { default?: { name?: string } }>;

const props = defineProps<{ node: NodeOfType<'loop'> }>();
const canvasParent = inject<any>('parent', null);
const fixedOutputParams = [
	{ name: 'results', type: 'Array' },
	{ name: 'iterations', type: 'Number' },
];
const LOOP_UNSUPPORTED_CHILD_NODE_TYPES = new Set(['start', 'end', 'loop', 'switch', 'question']);
const LOOP_CHILD_COUNT_ERROR = computed(() => i18n.global.t('aiFlowMessages.aLoopSupportsOnlyOneBodyNodeRemoveExtraNodes'));
const LOOP_CHILD_TYPE_ERROR = computed(() =>
	i18n.global.t('aiFlowMessages.selectABusinessNodeStartEndBranchClassificationAndLoopNodesAreNotSupported')
);
const LOOP_NODE_DROPDOWN_MAX_HEIGHT = 'min(320px, calc(100vh - 120px))';

if (!props.node.loopParams) {
	props.node.loopParams = {
		maxIterations: 10,
		childNodes: [],
		childConnections: [],
		iterationVarName: 'index',
	};
}
props.node.outputParams = fixedOutputParams.map((param) => ({ ...param }));

const { inputParams, outputParams, previousOutputParams, addParam, removeParam, validate, updateValidationStatus } = useNodePanel(
	toRef(props, 'node')
);
const loopParams = ref(props.node.loopParams);
const showChildNodeDialog = ref(false);
const editingChildNode = ref<any | null>(null);
const editingChildNodeIndex = ref(-1);

provide('childNodeParent', {
	get nodes() {
		return canvasParent?.nodes || [];
	},
	get connections() {
		return canvasParent?.connections || [];
	},
	get env() {
		return canvasParent?.env || [];
	},
	get loopNode() {
		return props.node;
	},
	get loopVarName() {
		return loopParams.value?.iterationVarName || 'index';
	},
});

const childNodes = computed(() => loopParams.value.childNodes || []);
const childNodesCount = computed(() => childNodes.value.length);
const hasMultipleChildNodes = computed(() => childNodesCount.value > 1);
const hasUnsupportedChildNode = computed(() => childNodes.value.some(isUnsupportedLoopChildNode));
const canSelectChildNode = computed(() => childNodesCount.value === 0);
const canReplaceChildNode = computed(() => childNodesCount.value === 1);
const availableNodeTypes = computed(() =>
	nodeTypes.filter((type) => !LOOP_UNSUPPORTED_CHILD_NODE_TYPES.has(type.type)).map((type) => ({ ...type, name: getNodeTypeLabel(type.type) }))
);
const childNodePanelComponent = computed(() => {
	if (!editingChildNode.value?.type) {
		return null;
	}

	const panelName = `${editingChildNode.value.type.charAt(0).toUpperCase()}${editingChildNode.value.type.slice(1)}Panel`;
	const panel = Object.values(panelModules).find((module) => module.default?.name === panelName);
	return panel?.default || null;
});

function isUnsupportedLoopChildNode(childNode: { type?: string } | null | undefined) {
	return !childNode?.type || LOOP_UNSUPPORTED_CHILD_NODE_TYPES.has(childNode.type.toLowerCase());
}

function createChildNode(type: string) {
	const nodeConfig = getNodeConfig(type);
	const childNodeId = `${props.node.id}_child_${Date.now()}_${Math.random().toString(36).slice(2, 11)}`;
	return {
		...nodeConfig,
		id: childNodeId,
		name: nodeConfig.name || type,
	};
}

function selectChildNode(type: string) {
	if (childNodesCount.value > 0 || LOOP_UNSUPPORTED_CHILD_NODE_TYPES.has(type.toLowerCase())) {
		updateValidationStatus();
		return;
	}
	const newChildNode = createChildNode(type);
	loopParams.value.childNodes = [newChildNode];
	loopParams.value.childConnections = [];
	ElMessage.success(i18n.global.t('aiFlowMessages.nodeSelectedValue', [newChildNode.name]));
}

function replaceChildNode(type: string) {
	if (childNodesCount.value !== 1 || LOOP_UNSUPPORTED_CHILD_NODE_TYPES.has(type.toLowerCase())) {
		updateValidationStatus();
		return;
	}
	const newChildNode = createChildNode(type);
	loopParams.value.childNodes = [newChildNode];
	loopParams.value.childConnections = [];
	ElMessage.success(i18n.global.t('aiFlowMessages.nodeReplacedWithValue', [newChildNode.name]));
}

async function deleteChildNode(index: number) {
	try {
		await ElMessageBox.confirm(i18n.global.t('aiFlowMessages.deleteThisLoopBodyNode'), i18n.global.t('aiFlowMessages.confirmDeletion'), {
			confirmButtonText: i18n.global.t('aiFlowMessages.delete'),
			cancelButtonText: i18n.global.t('aiFlowMessages.cancel'),
			type: 'warning',
		});
		loopParams.value.childNodes.splice(index, 1);
		loopParams.value.childConnections = [];
		ElMessage.success(i18n.global.t('aiFlowMessages.deleted'));
	} catch {
		// 用户取消删除
	}
}

function editChildNode(childNode: any, index: number) {
	editingChildNode.value = childNode;
	editingChildNodeIndex.value = index;
	showChildNodeDialog.value = true;
}

function handleChildNodeDialogClose() {
	editingChildNode.value = null;
	editingChildNodeIndex.value = -1;
}

watch(
	loopParams,
	(value) => {
		props.node.loopParams = value;
		updateValidationStatus();
	},
	{ deep: true }
);

onMounted(() => {
	nextTick(() => updateValidationStatus());
});

defineExpose({ validate });
</script>

<style scoped>
.space-y-2 > * + * {
	margin-top: 0.5rem;
}

:global(.loop-node-type-dropdown .el-dropdown-menu) {
	min-width: 168px;
}

:global(.loop-node-type-dropdown .el-dropdown-menu__item) {
	display: flex;
	align-items: center;
	min-height: 32px;
}
</style>
