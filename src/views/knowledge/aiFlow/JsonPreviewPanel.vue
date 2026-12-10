<template>
	<el-dialog
		:title="$t('aiFlowMessages.dataStructure')"
		v-model="dialogVisible"
		width="800px"
		class="json-preview-dialog ai-flow-scope"
		:close-on-click-modal="false"
		:close-on-press-escape="false"
		destroy-on-close
		append-to-body
	>
		<div class="preview-content">
			<!-- 顶部标签页 -->
			<el-tabs v-model="activeTab" class="preview-tabs">
				<el-tab-pane v-for="tab in tabs" :key="tab.key" :label="tab.label" :name="tab.key">
					<template #label>
						<span>{{ tab.label }}</span>
						<el-tag v-if="tab.key === 'nodes'" size="small" type="info" class="ml-2">
							{{ nodeCount }}
						</el-tag>
					</template>
				</el-tab-pane>
			</el-tabs>

			<!-- 代码编辑器 -->
			<div class="preview-body">
				<code-editor :model-value="currentTabData" :read-only="true" theme="idea" :height="400" mode="javascript" />
			</div>
		</div>
		<template #footer>
			<div class="dialog-footer">
				<el-button type="primary" @click="copyData">
					<el-icon><Document /></el-icon> {{ $t('aiFlowMessages.copyContent') }}
				</el-button>
				<el-button @click="dialogVisible = false"> {{ $t('aiFlowMessages.close') }} </el-button>
			</div>
		</template>
	</el-dialog>
</template>

<script>
import { i18n } from '/@/i18n';
import { Document } from '@element-plus/icons-vue';
import { ElMessage } from 'element-plus';
import CodeEditor from '/@/components/CodeEditor/index.vue';

export default {
	name: 'JsonPreviewPanel',
	components: {
		CodeEditor,
		Document,
	},
	inject: ['parent'],
	props: {
		modelValue: {
			type: Boolean,
			default: false,
		},
	},
	data() {
		return {
			activeTab: 'all',
			tabs: [
				{
					key: 'all',
					get label() {
						return i18n.global.t('aiFlowMessages.allData');
					},
				},
				{
					key: 'nodes',
					get label() {
						return i18n.global.t('aiFlowMessages.nodeData');
					},
				},
				{
					key: 'connections',
					get label() {
						return i18n.global.t('aiFlowMessages.connectionData');
					},
				},
				{
					key: 'execution',
					get label() {
						return i18n.global.t('aiFlowMessages.executionOrder');
					},
				},
			],
		};
	},
	computed: {
		dialogVisible: {
			get() {
				return this.modelValue;
			},
			set(value) {
				this.$emit('update:modelValue', value);
			},
		},
		previewData() {
			return {
				nodes: this.parent.nodes,
				connections: this.parent.connections,
				executionOrder: this.parent.workflowExecutionOrder,
			};
		},
		nodeCount() {
			return this.previewData.nodes ? this.previewData.nodes.length : 0;
		},
		currentTabData() {
			let data = '';
			switch (this.activeTab) {
				case 'nodes':
					data = this.previewData.nodes;
					break;
				case 'connections':
					data = this.previewData.connections;
					break;
				case 'execution':
					data = this.previewData.executionOrder;
					break;
				default:
					data = this.previewData;
			}
			return JSON.stringify(data, null, 2);
		},
	},
	methods: {
		copyData() {
			navigator.clipboard
				.writeText(this.currentTabData)
				.then(() => {
					ElMessage({
						get message() {
							return i18n.global.t('aiFlowMessages.copied');
						},
						type: 'success',
						duration: 2000,
					});
				})
				.catch(() => {
					ElMessage({
						get message() {
							return i18n.global.t('aiFlowMessages.copyFailed');
						},
						type: 'error',
						duration: 2000,
					});
				});
		},
	},
};
</script>

<style lang="scss" scoped>
.json-preview-dialog {
	:deep(.el-dialog__body) {
		padding: 0;
	}

	.preview-content {
		.preview-tabs {
			padding: 0 15px;
		}

		.preview-body {
			padding: 10px 15px;
		}
	}

	.dialog-footer {
		padding: 15px;
		text-align: right;
	}

	:deep(.el-tabs__header) {
		margin-bottom: 15px;
	}

	:deep(.el-tag) {
		margin-left: 5px;
	}
}
</style>
