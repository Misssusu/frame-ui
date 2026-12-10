<template>
	<div class="check-list-panel">
		<div class="preview-content">
			<div class="preview-header">
				<div class="header-title">
					<span> {{ $t('aiFlowMessages.checklist') }} {{ validation.errors.length }})</span>
				</div>
				<el-button class="close-btn" type="primary" link @click="$emit('close')">
					<el-icon><Close /></el-icon>
				</el-button>
			</div>
			<div class="preview-body">
				<div class="check-list">
					<template v-if="validation.errors.length > 0">
						<div
							v-for="(error, index) in validation.errors"
							:key="index"
							class="check-item"
							:class="{ 'is-locatable': error.nodeId }"
							:role="error.nodeId ? 'button' : undefined"
							:tabindex="error.nodeId ? 0 : undefined"
							:title="error.nodeId ? $t('aiFlowMessages.clickToLocateTheNode') : undefined"
							@click="locateError(error)"
							@keydown.enter.prevent="locateError(error)"
						>
							<div class="item-icon warning">
								<el-icon><Warning /></el-icon>
							</div>
							<div class="item-content">
								<div class="item-type">{{ getErrorType(error) }}</div>
								<div class="item-message">{{ getErrorMessage(error) }}</div>
							</div>
						</div>
					</template>
					<div v-else class="check-item success">
						<div class="item-icon success">
							<el-icon><CheckIcon /></el-icon>
						</div>
						<div class="item-content">
							<div class="item-type success">{{ $t('aiFlowMessages.validationPassed') }}</div>
							<div class="item-message">{{ $t('aiFlowMessages.workflowValidationPassedYouCanPublishTheWorkflow') }}</div>
						</div>
					</div>
				</div>
			</div>
		</div>
	</div>
</template>

<script>
import { i18n } from '/@/i18n';
import { Warning, Close, Select as CheckIcon } from '@element-plus/icons-vue';
import { validateNode } from './utils/nodeValidation';
import { validateBranchConvergences as validateBranchConvergenceRules } from './utils/variableAggregator';

export default {
	name: 'CheckListPanel',
	inject: ['parent'],
	components: {
		Warning,
		Close,
		CheckIcon,
	},
	props: {
		validation: {
			type: Object,
			required: true,
		},
	},
	emits: ['update:validation', 'close'],
	data() {
		return {
			showCheckList: false,
		};
	},
	watch: {
		'$i18n.locale': 'checkChanges',
		'parent.nodes': {
			handler: 'checkChanges',
			deep: true,
			immediate: true,
		},
		'parent.env': { handler: 'checkChanges', deep: true },
		'parent.connections': {
			handler: 'checkChanges',
			deep: true,
			immediate: true,
		},
	},
	methods: {
		checkChanges() {
			const newValidation = this.validateWorkflow();
			this.$emit('update:validation', newValidation);
		},
		validateWorkflow() {
			const validation = {
				isValid: true,
				errors: [],
				warnings: [],
			};

			try {
				if (!this.parent.nodes || this.parent.nodes.length === 0) {
					validation.errors.push({
						type: 'error',
						get message() {
							return i18n.global.t('aiFlowMessages.theWorkflowHasNoNodes');
						},
					});
					validation.isValid = false;
					return validation;
				}

				const startNodes = this.parent.nodes.filter((node) => node.type === 'start');
				const endNodes = this.parent.nodes.filter((node) => node.type === 'end');

				if (startNodes.length === 0) {
					validation.errors.push({
						type: 'error',
						get message() {
							return i18n.global.t('aiFlowMessages.theWorkflowNeedsAStartNode');
						},
					});
					validation.isValid = false;
				} else if (startNodes.length > 1) {
					validation.errors.push({
						type: 'error',
						get message() {
							return i18n.global.t('aiFlowMessages.theWorkflowMustHaveOnlyOneStartNode');
						},
					});
					validation.isValid = false;
				}

				if (endNodes.length === 0) {
					validation.errors.push({
						type: 'error',
						get message() {
							return i18n.global.t('aiFlowMessages.theWorkflowNeedsAnEndNode');
						},
					});
					validation.isValid = false;
				}

				const nodeConnections = new Map();
				this.parent.nodes.forEach((node) => {
					nodeConnections.set(node.id, {
						inbound: [],
						outbound: [],
					});
				});

				this.parent.connections.forEach((conn) => {
					const sourceConn = nodeConnections.get(conn.sourceId);
					const targetConn = nodeConnections.get(conn.targetId);

					if (sourceConn) {
						sourceConn.outbound.push(conn.targetId);
					}
					if (targetConn) {
						targetConn.inbound.push(conn.sourceId);
					}
				});

				this.parent.nodes.forEach((node) => {
					const nodeConn = nodeConnections.get(node.id);

					if (node.type === 'start' && nodeConn.inbound.length > 0) {
						validation.errors.push({
							type: 'error',
							get message() {
								return i18n.global.t('aiFlowMessages.theStartNodeCannotHaveIncomingConnections');
							},
							nodeId: node.id,
						});
						validation.isValid = false;
					}

					if (node.type === 'end' && nodeConn.outbound.length > 0) {
						validation.errors.push({
							type: 'error',
							get message() {
								return i18n.global.t('aiFlowMessages.theEndNodeCannotHaveOutgoingConnections');
							},
							nodeId: node.id,
						});
						validation.isValid = false;
					}

					if (nodeConn.inbound.length === 0 && nodeConn.outbound.length === 0 && node.type !== 'start' && node.type !== 'end') {
						validation.warnings.push({
							type: 'warning',
							get message() {
								return i18n.global.t('aiFlowMessages.theWorkflowHasIsolatedNodes');
							},
							nodeId: node.id,
						});
					}
				});

				this.parent.nodes.forEach((node) => {
					// 始终使用实时校验，避免面板缓存的 validationErrors 过期
					const nodeValidation = validateNode(node, this.parent.nodes, {
						currentFlowId: this.parent.id,
						connections: this.parent.connections,
						env: this.parent.env,
					});
					if (!nodeValidation.valid) {
						nodeValidation.errors.forEach((err) => {
							validation.errors.push({
								type: 'error',
								message: err.message,
								nodeId: err.nodeId || node.id,
							});
						});
						validation.isValid = false;
					}
				});

				this.validateBranchConvergences(validation);

				if (this.hasCircularDependency()) {
					validation.errors.push({
						type: 'error',
						get message() {
							return i18n.global.t('aiFlowMessages.theWorkflowHasCircularDependencies');
						},
					});
					validation.isValid = false;
				}

				return validation;
			} catch (error) {
				validation.errors.push({
					type: 'error',
					message: i18n.global.t('aiFlowMessages.workflowValidationFailed') + error.message,
				});
				validation.isValid = false;
				return validation;
			}
		},
		hasCircularDependency() {
			const visited = new Set();
			const recursionStack = new Set();

			const dfs = (nodeId) => {
				visited.add(nodeId);
				recursionStack.add(nodeId);

				const connections = this.parent.connections.filter((conn) => conn.sourceId === nodeId);
				for (const conn of connections) {
					const targetId = conn.targetId;

					if (!visited.has(targetId)) {
						if (dfs(targetId)) {
							return true;
						}
					} else if (recursionStack.has(targetId)) {
						return true;
					}
				}

				recursionStack.delete(nodeId);
				return false;
			};

			for (const node of this.parent.nodes) {
				if (!visited.has(node.id)) {
					if (dfs(node.id)) {
						return true;
					}
				}
			}

			return false;
		},
		validateBranchConvergences(validation) {
			validateBranchConvergenceRules(this.parent.nodes, this.parent.connections).forEach((item) => {
				validation.errors.push({ type: 'error', nodeId: item.nodeId, message: item.message });
				validation.isValid = false;
			});
		},
		getErrorType(error) {
			const message = error.message || '';

			if (/缺少|needs a (?:start|end) node/i.test(message)) return i18n.global.t('aiFlowMessages.missingNode');
			if (/未连接|not connected/i.test(message)) return i18n.global.t('aiFlowMessages.connectionError');
			if (/循环体节点|最大循环次数|循环节点仅支持|业务节点|loop body|iteration count|business node|loop supports/i.test(message))
				return i18n.global.t('aiFlowMessages.loopConfiguration');
			if (/循环|circular/i.test(message)) return i18n.global.t('aiFlowMessages.circularDependency');
			if (/分支|branch/i.test(message)) return i18n.global.t('aiFlowMessages.branchConfiguration');
			return i18n.global.t('aiFlowMessages.error');
		},
		locateError(error) {
			if (!error?.nodeId) return;
			if (this.parent.locateNode?.(error.nodeId, { openPanel: true })) {
				this.$emit('close');
			}
		},
		getErrorMessage(error) {
			let nodeName = '';
			if (error.nodeId) {
				const node = this.parent.nodes.find((n) => n.id === error.nodeId);
				if (node) {
					nodeName = node.name || i18n.global.t('aiFlowMessages.valueNode', [node.type]);
				}
			}

			if (nodeName) {
				return `${nodeName}: ${error.message}`;
			}
			return error.message;
		},
	},
};
</script>

<style lang="scss" scoped>
.check-list-panel {
	position: fixed;
	top: 80px;
	right: 20px;
	z-index: 1;
	background: white;
	border: 1px solid #e5e7eb;
	border-radius: 8px;
	box-shadow: 0 4px 6px -1px rgba(0, 0, 0, 0.1);
	width: 400px;
}

.preview-content {
	position: relative;
	width: 100%;
}

.preview-header {
	padding: 12px;
	border-bottom: 1px solid #e5e7eb;
	display: flex;
	justify-content: space-between;
	align-items: center;
}

.header-title {
	display: flex;
	flex-direction: column;
	gap: 4px;

	span:first-child {
		font-size: 16px;
		font-weight: 500;
		color: #111827;
	}
}

.subtitle {
	font-size: 14px;
	color: #6b7280;
}

.preview-body {
	padding: 12px;
	max-height: 400px;
	overflow-y: auto;
}

.check-list {
	display: flex;
	flex-direction: column;
	gap: 12px;
}

.check-item {
	display: flex;
	gap: 12px;
	padding: 12px;
	background: #fff;
	border: 1px solid #e5e7eb;
	border-radius: 8px;

	&.is-locatable {
		cursor: pointer;
		transition: border-color 0.2s;

		&:hover,
		&:focus-visible {
			border-color: #3b82f6;
			outline: none;
		}
	}

	&.success {
		background: #f0fdf4;
		border-color: #86efac;
	}
}

.item-icon {
	width: 24px;
	height: 24px;
	color: #ef4444;
	display: flex;
	align-items: center;
	justify-content: center;

	&.warning {
		color: #f59e0b;
	}

	&.success {
		color: #22c55e;
	}

	.el-icon {
		font-size: 20px;
	}
}

.item-content {
	flex: 1;
}

.item-type {
	font-size: 14px;
	font-weight: 500;
	color: #f59e0b;
	margin-bottom: 4px;

	&.success {
		color: #22c55e;
	}
}

.item-message {
	font-size: 14px;
	color: #4b5563;
	line-height: 1.4;
}

.close-btn {
	padding: 4px;
	font-size: 18px;
}
</style>
