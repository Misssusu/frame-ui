<template>
	<div
		class="ai-flow-scope min-h-screen bg-gradient-to-br from-slate-50 via-white to-blue-50/30 dark:from-gray-900 dark:via-gray-900 dark:to-gray-800 relative flex"
	>
		<!-- 添加未发布遮罩组件 -->
		<UnpublishedMask :visible="!isEnabled" />

		<!-- 执行面板 -->
		<div class="w-full h-full bg-white/80 dark:bg-gray-900/80 backdrop-blur-sm flex flex-col" v-if="isEnabled">
			<!-- 头部 -->
			<div
				class="px-6 py-4 border-b border-slate-200/60 dark:border-gray-700 bg-gradient-to-r from-slate-50 to-white dark:from-gray-800 dark:to-gray-900"
			>
				<div class="flex items-center gap-3">
					<div class="w-8 h-8 rounded-lg bg-gradient-to-br from-blue-500 to-indigo-600 flex items-center justify-center shadow-lg shadow-blue-500/20">
						<svg class="w-4 h-4 text-white" fill="none" stroke="currentColor" viewBox="0 0 24 24">
							<path
								stroke-linecap="round"
								stroke-linejoin="round"
								stroke-width="2"
								d="M14.752 11.168l-3.197-2.132A1 1 0 0010 9.87v4.263a1 1 0 001.555.832l3.197-2.132a1 1 0 000-1.664z"
							/>
							<path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M21 12a9 9 0 11-18 0 9 9 0 0118 0z" />
						</svg>
					</div>
					<h3 class="text-lg font-semibold text-slate-800 dark:text-gray-100">{{ $t('aiFlowMessages.workflowRun') }}</h3>
					<span class="text-xs text-slate-400 font-mono">#{{ id }}</span>
					<el-switch v-model="isStream" active-text="Streaming" inactive-text="Blocking" :disabled="isRunning" class="ml-auto" />
				</div>
			</div>

			<div class="flex flex-1 overflow-hidden">
				<!-- 左侧参数输入区域 -->
				<div class="w-[380px] border-r border-slate-200/60 dark:border-gray-700 bg-white dark:bg-gray-900 flex flex-col">
					<div class="p-5 flex-1 overflow-y-auto">
						<!-- 参数表单卡片 -->
						<div
							class="bg-gradient-to-br from-slate-50 to-white dark:from-gray-800 dark:to-gray-900 rounded-xl border border-slate-200/80 dark:border-gray-700 p-5 shadow-sm"
						>
							<div class="flex items-center gap-2 mb-4">
								<div class="w-1 h-4 bg-gradient-to-b from-blue-500 to-indigo-500 rounded-full"></div>
								<span class="text-sm font-medium text-slate-700"> {{ $t('aiFlowMessages.inputParameters') }} </span>
							</div>

							<div class="space-y-4">
								<div v-for="(param, index) in startNodeParams" :key="index" class="group">
									<label class="block text-sm font-medium text-slate-600 mb-1.5">
										{{ param.name }}
										<span v-if="param.required" class="text-red-500 ml-0.5">*</span>
									</label>

									<input
										v-if="param.inputType === 'input'"
										v-model="param.value"
										:disabled="isRunning"
										:placeholder="$t('aiFlowMessages.enterParameter', { name: param.name })"
										class="flow-input"
										:class="showError && param.required && isExecutionValueEmpty(param.value) ? 'flow-input--error' : 'flow-input--normal'"
									/>

									<input
										v-else-if="param.inputType === 'number'"
										type="number"
										v-model.number="param.value"
										:disabled="isRunning"
										:placeholder="$t('aiFlowMessages.enterParameter', { name: param.name })"
										class="flow-input"
										:class="showError && param.required && isExecutionValueEmpty(param.value) ? 'flow-input--error' : 'flow-input--normal'"
									/>

									<textarea
										v-else-if="param.inputType === 'textarea'"
										v-model="param.value"
										:disabled="isRunning"
										:placeholder="$t('aiFlowMessages.enterParameter', { name: param.name })"
										:rows="3"
										class="flow-input resize-none"
										:class="showError && param.required && isExecutionValueEmpty(param.value) ? 'flow-input--error' : 'flow-input--normal'"
									></textarea>

									<select
										v-else-if="param.inputType === 'select'"
										v-model="param.value"
										:disabled="isRunning"
										class="flow-input cursor-pointer"
										:class="showError && param.required && isExecutionValueEmpty(param.value) ? 'flow-input--error' : 'flow-input--normal'"
									>
										<option value="">{{ $t('aiFlowMessages.selectAValue') }} {{ param.name }}</option>
										<option v-for="option in param.options" :key="option.value" :value="option.value">
											{{ option.label }}
										</option>
									</select>

									<upload-file
										v-else-if="param.inputType === 'file'"
										v-model="param.value"
										:limit="fileUploadLimit"
										:file-size="fileUploadSize"
										:file-type="fileUploadTypes"
									/>

									<AiFlowMediaUpload v-else-if="param.inputType === 'image'" v-model="param.value" />

									<p
										v-if="
											(param.inputType === 'file' || param.inputType === 'image') && showError && param.required && isExecutionValueEmpty(param.value)
										"
										class="mt-1.5 text-xs text-red-500 flex items-center gap-1"
									>
										<svg class="w-3.5 h-3.5" fill="currentColor" viewBox="0 0 20 20">
											<path
												fill-rule="evenodd"
												d="M18 10a8 8 0 11-16 0 8 8 0 0116 0zm-7 4a1 1 0 11-2 0 1 1 0 012 0zm-1-9a1 1 0 00-1 1v4a1 1 0 102 0V6a1 1 0 00-1-1z"
												clip-rule="evenodd"
											/>
										</svg>
										{{ $t('aiFlowMessages.uploadAFile') }} {{ param.name }}
									</p>
								</div>
							</div>

							<button
								@click="handleParamRun"
								:disabled="isRunning"
								class="mt-5 w-full py-2.5 px-4 rounded-lg text-sm font-medium transition-all duration-200 bg-gradient-to-r from-blue-500 to-indigo-600 text-white hover:from-blue-600 hover:to-indigo-700 hover:shadow-lg hover:shadow-blue-500/25 active:scale-[0.98] disabled:from-slate-300 disabled:to-slate-400 disabled:cursor-not-allowed disabled:shadow-none flex items-center justify-center gap-2"
							>
								<svg v-if="isRunning" class="w-4 h-4 animate-spin" fill="none" viewBox="0 0 24 24">
									<circle class="opacity-25" cx="12" cy="12" r="10" stroke="currentColor" stroke-width="4"></circle>
									<path class="opacity-75" fill="currentColor" d="M4 12a8 8 0 018-8V0C5.373 0 0 5.373 0 12h4z"></path>
								</svg>
								<svg v-else class="w-4 h-4" fill="none" stroke="currentColor" viewBox="0 0 24 24">
									<path
										stroke-linecap="round"
										stroke-linejoin="round"
										stroke-width="2"
										d="M14.752 11.168l-3.197-2.132A1 1 0 0010 9.87v4.263a1 1 0 001.555.832l3.197-2.132a1 1 0 000-1.664z"
									/>
								</svg>
								{{ isRunning ? $t('aiFlowMessages.running') : $t('aiFlowMessages.runWorkflow') }}
							</button>
						</div>

						<!-- 执行状态卡片 -->
						<div
							v-if="executionNodes.length"
							class="mt-5 rounded-xl overflow-hidden border shadow-sm"
							:class="{
								'bg-gradient-to-br from-emerald-50 to-green-50/50 border-emerald-200/80': executionStatus.class === 'status-success',
								'bg-gradient-to-br from-red-50 to-rose-50/50 border-red-200/80': executionStatus.class === 'status-error',
								'bg-gradient-to-br from-blue-50 to-indigo-50/50 border-blue-200/80': executionStatus.class === 'status-running',
								'bg-gradient-to-br from-slate-50 to-gray-50/50 border-slate-200/80': executionStatus.class === 'status-pending',
							}"
						>
							<div
								class="grid grid-cols-3 divide-x"
								:class="{
									'divide-emerald-200/60': executionStatus.class === 'status-success',
									'divide-red-200/60': executionStatus.class === 'status-error',
									'divide-blue-200/60': executionStatus.class === 'status-running',
									'divide-slate-200/60': executionStatus.class === 'status-pending',
								}"
							>
								<div class="p-3.5 text-center">
									<p class="text-xs text-slate-500 mb-1">{{ $t('aiFlowMessages.status') }}</p>
									<p
										class="text-sm font-semibold"
										:class="{
											'text-emerald-600': executionStatus.class === 'status-success',
											'text-red-600': executionStatus.class === 'status-error',
											'text-blue-600': executionStatus.class === 'status-running',
											'text-slate-500': executionStatus.class === 'status-pending',
										}"
									>
										{{ executionStatus.text }}
									</p>
								</div>
								<div class="p-3.5 text-center">
									<p class="text-xs text-slate-500 mb-1">{{ $t('aiFlowMessages.runTime') }}</p>
									<p class="text-sm font-semibold text-slate-700 font-mono">{{ formatTotalTime(executionTime) }}</p>
								</div>
								<div class="p-3.5 text-center">
									<p class="text-xs text-slate-500 mb-1">{{ $t('aiFlowMessages.tokenUsage') }}</p>
									<p class="text-sm font-semibold text-slate-700">{{ totalTokens }}</p>
								</div>
							</div>
						</div>
					</div>
				</div>

				<!-- 右侧执行结果区域 -->
				<div class="flex-1 overflow-y-auto bg-slate-50/50 dark:bg-gray-800/70 p-6">
					<!-- 执行进度和结果区域 -->
					<node-list :nodes="executionNodes" @end="handleEnd" v-if="executionNodes.length" />

					<!-- 最终执行结果 -->
					<div
						v-if="executionResult"
						class="mt-6 bg-white dark:bg-gray-900 rounded-xl border border-slate-200/80 dark:border-gray-700 shadow-sm overflow-hidden"
					>
						<div
							class="px-4 py-3 bg-gradient-to-r from-slate-50 to-white dark:from-gray-800 dark:to-gray-900 border-b border-slate-200/60 dark:border-gray-700"
						>
							<h4 class="text-sm font-medium text-slate-700 flex items-center gap-2">
								<svg class="w-4 h-4 text-emerald-500" fill="none" stroke="currentColor" viewBox="0 0 24 24">
									<path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M9 12l2 2 4-4m6 2a9 9 0 11-18 0 9 9 0 0118 0z" />
								</svg>
								{{ $t('aiFlowMessages.executionResult') }}
							</h4>
						</div>
						<pre class="p-4 text-sm text-slate-600 dark:text-gray-300 font-mono leading-relaxed overflow-x-auto bg-slate-50/50 dark:bg-gray-800">{{
							JSON.stringify(executionResult, null, 2)
						}}</pre>
					</div>

					<!-- 空状态 -->
					<div v-if="!executionNodes.length && !executionResult" class="h-full flex flex-col items-center justify-center text-slate-400">
						<div class="w-16 h-16 rounded-full bg-slate-100 flex items-center justify-center mb-4">
							<svg class="w-8 h-8 text-slate-300" fill="none" stroke="currentColor" viewBox="0 0 24 24">
								<path stroke-linecap="round" stroke-linejoin="round" stroke-width="1.5" d="M13 10V3L4 14h7v7l9-11h-7z" />
							</svg>
						</div>
						<p class="text-sm">{{ $t('aiFlowMessages.configureTheParametersThenRunTheWorkflow') }}</p>
					</div>
				</div>
			</div>
		</div>
	</div>
</template>

<script>
import { i18n } from '/@/i18n';
import { getObj } from '/@/api/knowledge/aiFlow';
import NodeList from './components/NodeList.vue';
import NodeCommon from './mixins/Node.ts';
import UnpublishedMask from './components/UnpublishedMask.vue';
import AiFlowMediaUpload from './components/AiFlowMediaUpload.vue';
import { isExecutionValueEmpty } from './utils/executionParams';
import { normalizeWorkflowState } from './utils/workflowPersistence';

export default {
	name: 'WorkflowRun',
	mixins: [NodeCommon],
	components: {
		NodeList,
		UnpublishedMask,
		AiFlowMediaUpload,
	},
	provide() {
		return {
			parent: this,
		};
	},
	data() {
		return {
			form: { enabled: true },
			executionNodes: [],
			executionResult: null,
			executionTime: 0,
			totalTokens: 0,
			startNodeParams: [], // 添加开始节点参数
			showError: false,
			isRunning: false, // 添加运行状态控制
			fileUploadLimit: 1,
			fileUploadSize: 2,
			fileUploadTypes: ['doc', 'docx', 'xls', 'xlsx', 'ppt', 'pptx', 'pdf'],
		};
	},
	computed: {
		isEnabled() {
			return this.form.enabled === true || String(this.form.enabled) === '1';
		},
		executionStatus() {
			const lastNode = this.executionNodes[this.executionNodes.length - 1];
			if (!lastNode)
				return {
					get text() {
						return i18n.global.t('aiFlowMessages.waiting');
					},
					class: 'status-pending',
				};

			const statusMap = {
				running: {
					get text() {
						return i18n.global.t('aiFlowMessages.runningMessage');
					},
					class: 'status-running',
				},
				success: {
					get text() {
						return i18n.global.t('aiFlowMessages.success');
					},
					class: 'status-success',
				},
				error: {
					get text() {
						return i18n.global.t('aiFlowMessages.failed');
					},
					class: 'status-error',
				},
				skipped: {
					get text() {
						return i18n.global.t('aiFlowMessages.skipped');
					},
					class: 'status-skipped',
				},
			};

			return (
				statusMap[lastNode.status] || {
					get text() {
						return i18n.global.t('aiFlowMessages.waiting');
					},
					class: 'status-pending',
				}
			);
		},
	},
	created() {
		this.loadFromStorage();
	},
	beforeUnmount() {
		this.resetConversation();
	},
	methods: {
		// 修改 loadFromStorage 方法
		async loadFromStorage() {
			try {
				const res = await getObj(this.id);
				this.form = res.data?.data || res.data || {};
				const { dsl = '{}' } = this.form;
				const data = normalizeWorkflowState(dsl);
				this.nodes = data.nodes;
				this.connections = data.connections;
				this.env = data.env;
				this.handleRunClick();
			} catch (error) {
				this.$message.error(error instanceof Error ? error.message : i18n.global.t('aiFlowMessages.failedToLoadWorkflow'));
			}
		},

		formatTotalTime(time) {
			if (!time) return '0ms';
			return `${Number(time).toFixed(3)}ms`;
		},
		handleParamRun() {
			const hasError = this.startNodeParams.some((param) => param.required && isExecutionValueEmpty(param.value));
			this.showError = hasError;

			if (hasError) {
				return;
			}

			this.runWorkflow(this.startNodeParams);
			this.showError = false;
		},
		handleEnd() {
			this.isRunning = false;
		},
	},
};
</script>

<style lang="scss" scoped>
@use './styles/flow.scss';
</style>
