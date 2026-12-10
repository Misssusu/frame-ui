<template>
	<el-dialog
		:title="$t('aiFlowMessages.environmentVariables')"
		v-model="visible"
		width="650px"
		class="env-settings-dialog ai-flow-scope"
		append-to-body
	>
		<div class="space-y-4">
			<!-- 顶部操作区 -->
			<div class="flex justify-between items-center pb-3 border-b border-gray-200 dark:border-gray-700">
				<div class="text-sm text-gray-500">
					<span> {{ $t('aiFlowMessages.setVariablesThatAllWorkflowNodesCanUse') }} </span>
				</div>

				<el-button
					class="flex gap-1 items-center text-white bg-blue-500 rounded-md transition-colors hover:bg-blue-600"
					type="primary"
					icon="Plus"
					@click="addEnvVariable"
				>
					<span> {{ $t('aiFlowMessages.add') }} </span>
				</el-button>
			</div>

			<!-- 变量列表 -->
			<div class="space-y-2">
				<transition-group name="env-list">
					<div
						v-for="(item, index) in draftEnv"
						:key="item.id"
						class="flex gap-3 items-center p-2 rounded-lg transition-colors group hover:bg-gray-50 dark:hover:bg-gray-800"
					>
						<div class="w-2/5">
							<el-input v-model="item.name" :placeholder="$t('aiFlowMessages.enterTheVariableName')" class="w-full" />
						</div>
						<div class="w-1/2">
							<el-input v-model="item.value" :placeholder="$t('aiFlowMessages.enterTheVariableValue')" class="w-full" />
						</div>
						<div class="w-auto">
							<el-button icon="delete" class="text-gray-400 transition-colors hover:text-red-500" @click="deleteEnvVariable(index)" />
						</div>
					</div>
				</transition-group>
			</div>

			<!-- 空状态提示 -->
			<div v-if="!draftEnv.length" class="py-8">
				<el-empty :description="$t('aiFlowMessages.noEnvironmentVariables')" :image-size="100" class="flex flex-col items-center">
					<el-button type="primary" class="mt-4 text-white bg-blue-500 rounded-md transition-colors hover:bg-blue-600" @click="addEnvVariable">
						{{ $t('aiFlowMessages.addTheFirstEnvironmentVariable') }}
					</el-button>
				</el-empty>
			</div>
		</div>

		<!-- 底部操作区 -->
		<template #footer>
			<div class="flex gap-2 justify-end">
				<el-button @click="cancel"> {{ $t('aiFlowMessages.cancel') }} </el-button>
				<el-button type="primary" @click="confirm"> {{ $t('aiFlowMessages.confirm') }} </el-button>
			</div>
		</template>
	</el-dialog>
</template>

<script setup lang="ts">
import { i18n } from '/@/i18n';
import { ElMessage } from 'element-plus';
import { inject, ref, watch } from 'vue';
import { flowDesignerContextKey, type FlowEnvironmentVariable } from './types/designer';

defineOptions({ name: 'EnvSettingsPanel' });

interface DraftEnvironmentVariable extends FlowEnvironmentVariable {
	id: number;
}

const parent = inject(flowDesignerContextKey);
if (!parent) throw new Error('EnvSettingsPanel 缺少流程设计器上下文');

const visible = defineModel<boolean>({ default: false });
const draftEnv = ref<DraftEnvironmentVariable[]>([]);
const keyPattern = /^[a-zA-Z_][a-zA-Z0-9_]*$/;
let nextDraftId = 1;

function createDraft(item: Partial<FlowEnvironmentVariable> = {}): DraftEnvironmentVariable {
	return {
		id: nextDraftId++,
		name: item.name ?? '',
		value: item.value ?? '',
	};
}

watch(
	visible,
	(isVisible) => {
		if (!isVisible) return;
		draftEnv.value = (Array.isArray(parent.env) ? parent.env : []).map(createDraft);
	},
	{ immediate: true }
);

function addEnvVariable() {
	draftEnv.value.push(createDraft());
}

function deleteEnvVariable(index: number) {
	draftEnv.value.splice(index, 1);
}

function validateDraft(): string | null {
	const names = new Set<string>();
	for (const item of draftEnv.value) {
		const name = item.name.trim();
		if (!keyPattern.test(name))
			return i18n.global.t('aiFlowMessages.variableNamesMustStartWithALetterOrUnderscoreAndContainOnlyLettersNumbersAndUnderscores');
		if (names.has(name)) return i18n.global.t('aiFlowMessages.duplicateEnvironmentVariableValue', [name]);
		names.add(name);
	}
	return null;
}

function cancel() {
	visible.value = false;
}

function confirm() {
	const error = validateDraft();
	if (error) {
		ElMessage.warning(error);
		return;
	}
	parent.env = draftEnv.value.map(({ name, value }) => ({ name: name.trim(), value }));
	visible.value = false;
}
</script>

<style lang="scss">
.env-settings-dialog {
	/* 基础样式通过 Tailwind 实现 */

	/* 动画效果 */
	.env-list-enter-active,
	.env-list-leave-active {
		transition: all 0.3s ease;
	}

	.env-list-enter-from,
	.env-list-leave-to {
		opacity: 0;
		transform: translateY(-10px);
	}

	:deep(.el-input) {
		.el-input__wrapper {
			@apply border border-gray-300 hover:border-gray-400 focus:border-blue-500 focus:ring-1 focus:ring-blue-500 transition-all;
		}
	}

	:deep(.el-button) {
		@apply transition-all duration-200;

		&.is-disabled {
			@apply opacity-50 cursor-not-allowed;
		}
	}
}
</style>
