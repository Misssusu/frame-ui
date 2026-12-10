<template>
	<div class="ai-flow-toolbar ai-flow-scope py-1 absolute right-0 bg-white dark:bg-gray-800 z-[100]">
		<div class="flex gap-3 items-center px-5">
			<!-- 主工具栏分组 -->
			<div class="flex gap-1 p-1">
				<el-tooltip :content="$t('aiFlowMessages.checkWorkflow')" placement="bottom">
					<el-button class="!m-0 !px-3 !py-2 !h-auto" @click="handleCheck">
						<el-icon>
							<List />
						</el-icon>
						<span v-if="validation && !validation.isValid" class="px-1.5 bg-red-500 rounded-xl text-white text-xs leading-4">
							{{ validation.errors.length }}
						</span>
					</el-button>
				</el-tooltip>

				<el-tooltip :content="$t('aiFlowMessages.environmentSettings')" placement="bottom">
					<el-button class="!m-0 !px-3 !py-2 !h-auto" @click="handleEnvSettings">
						<el-icon>
							<Setting />
						</el-icon>
					</el-button>
				</el-tooltip>

				<el-tooltip :content="$t('aiFlowMessages.dataStructure')" placement="bottom">
					<el-button class="!m-0 !px-3 !py-2 !h-auto" @click="handlePreview">
						<el-icon>
							<Document />
						</el-icon>
					</el-button>
				</el-tooltip>

				<el-tooltip :content="$t('aiFlowMessages.apiInformation')" placement="bottom">
					<el-button class="!m-0 !px-3 !py-2 !h-auto" @click="showApi = true">
						<el-icon>
							<Connection />
						</el-icon>
					</el-button>
				</el-tooltip>

				<template v-if="parent.isChatFlow">
					<el-tooltip :content="$t('aiFlowMessages.greetingSettings')" placement="bottom">
						<el-button class="!m-0 !px-3 !py-2 !h-auto" @click="showGreetingEditor = true">
							<el-icon>
								<ChatDotRound />
							</el-icon>
						</el-button>
					</el-tooltip>
				</template>
			</div>

			<!-- 发布按钮 -->
			<el-dropdown @command="handleCommand">
				<el-button class="ml-1" type="primary" icon="circle-check" :disabled="!parent.isWorkflowLoaded" @click="saveDraft()">
					{{ $t('aiFlowMessages.save') }}
				</el-button>
				<template #dropdown>
					<el-dropdown-menu>
						<el-dropdown-item command="publish" :disabled="!parent.isWorkflowLoaded">
							<el-icon><Upload /></el-icon> {{ $t('aiFlowMessages.saveAndPublish') }}
						</el-dropdown-item>
					</el-dropdown-menu>
				</template>
			</el-dropdown>

			<!-- 关闭按钮 -->
			<el-tooltip :content="$t('aiFlowMessages.close')" placement="bottom">
				<el-button class="ml-2" @click="handleClose">
					<el-icon>
						<CloseBold />
					</el-icon>
				</el-button>
			</el-tooltip>

			<!-- 面板组件 -->
			<json-preview-panel v-model="showPreview" />
			<checkListPanel v-show="showCheck" v-model:validation="validation" @close="showCheck = false" />
			<envSettingsPanel v-model="showEnv" @close="closeEnvPanel" />
			<api-panel v-model="showApi" :flow-id="parent.id" :start-params="parent.startNodeParams" :public-password="parent.form?.publicPassword" />
			<!-- 添加开场白编辑器组件 -->
			<greeting-editor v-model="showGreetingEditor" />
		</div>
	</div>
</template>

<script>
import { i18n } from '/@/i18n';
import { putObj } from '/@/api/knowledge/aiFlow';
import { List, Setting, Upload, Document, ChatDotRound, CloseBold, Connection } from '@element-plus/icons-vue';
import JsonPreviewPanel from './JsonPreviewPanel.vue';
import CheckListPanel from './CheckListPanel.vue';
import EnvSettingsPanel from './EnvSettingsPanel.vue';
import ApiPanel from './ApiPanel.vue';
import GreetingEditor from './GreetingEditor.vue';
import { createWorkflowSavePayload } from './utils/workflowPersistence';

export default {
	name: 'Toolbar',
	inject: ['parent'],
	components: {
		CheckListPanel,
		EnvSettingsPanel,
		JsonPreviewPanel,
		GreetingEditor,
		ApiPanel,
		Upload,
		List,
		Setting,
		Document,
		Connection,
		ChatDotRound,
		CloseBold,
	},
	data() {
		return {
			showGreetingEditor: false,
			showApi: false,
			validation: {
				errors: [],
				isValid: false,
			},
			showEnv: false,
			showPreview: false,
			showCheck: false,
			publishedSaveConfirmed: false,
		};
	},
	methods: {
		handlePreview() {
			this.showPreview = !this.showPreview;
		},
		async saveDraft() {
			return this.saveWorkflow();
		},
		async saveAndPublish() {
			return this.saveWorkflow(true);
		},
		async saveWorkflow(publish) {
			if (this.parent?.loadStatus === 'error') {
				this.$message.error(i18n.global.t('aiFlowMessages.failedToLoadTheWorkflowTryAgain'));
				return;
			}
			if (!this.parent?.isWorkflowLoaded) {
				this.$message.warning(i18n.global.t('aiFlowMessages.theWorkflowIsStillLoading'));
				return;
			}

			// 草稿允许保留临时无效结构；试运行和发布仍由统一校验阻断。
			if (publish === true && !this.validation.isValid) {
				this.$message.error(i18n.global.t('aiFlowMessages.correctTheValidationErrorsFirst'));
				this.showCheck = true; // 显示错误列表
				return;
			}

			// 已发布流程没有独立草稿，保存会立即影响线上调用；本次编辑会话内只提示一次
			if (publish !== true && String(this.parent.form?.enabled) === '1' && !this.publishedSaveConfirmed) {
				try {
					await this.$confirm(
						i18n.global.t('aiFlowMessages.savePublishedWorkflowConfirm'),
						i18n.global.t('aiFlowMessages.savePublishedWorkflowTitle'),
						{
							confirmButtonText: i18n.global.t('aiFlowMessages.continueSave'),
							cancelButtonText: i18n.global.t('aiFlowMessages.cancel'),
							type: 'warning',
						}
					);
				} catch {
					return;
				}
				this.publishedSaveConfirmed = true;
			}

			this.showPreview = false;

			try {
				const workflowData = createWorkflowSavePayload(
					{
						id: this.parent.id,
						nodes: this.parent.nodes,
						connections: this.parent.connections,
						env: this.parent.env,
						dsl: this.parent.dsl,
					},
					publish
				);

				// 调用API保存工作流
				await putObj(workflowData);
				if (publish === true && this.parent.form) {
					// 刚刚主动发布，后续保存不再重复提示
					this.parent.form.enabled = '1';
					this.publishedSaveConfirmed = true;
				}

				this.$message.success(
					!this.validation.isValid ? i18n.global.t('aiFlowMessages.draftSavedValidationErrorsRemain') : i18n.global.t('aiFlowMessages.saved')
				);
			} catch (error) {
				const message = error instanceof Error ? error.message : i18n.global.t('aiFlowMessages.unknownError');
				this.$message.error(i18n.global.t('aiFlowMessages.saveFailedValue', [message]));
			}
		},

		handleCheck() {
			this.showCheck = !this.showCheck;
		},
		handleEnvSettings() {
			this.showEnv = true;
		},
		// 关闭环境设置面板
		closeEnvPanel() {
			this.showEnv = false;
		},
		// 添加下拉菜单命令处理方法
		handleCommand(command) {
			if (command === 'publish') return this.saveAndPublish();
		},
		// 添加关闭方法
		handleClose() {
			this.$router.go(-1); // 返回上一页
		},
	},
	emits: ['update:validation'],
	watch: {
		validation: {
			handler(newVal) {
				this.$emit('update:validation', newVal);
			},
			deep: true,
			immediate: true,
		},
	},
};
</script>
