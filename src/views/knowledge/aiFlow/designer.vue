<template>
	<div class="workflow-designer ai-flow-scope">
		<div class="workflow-main" v-loading="loadStatus === 'loading'">
			<div v-if="loadStatus === 'error'" class="workflow-load-error">
				<el-result
					icon="error"
					:title="$t('aiFlowMessages.failedToLoadTheWorkflow')"
					:sub-title="loadError || $t('aiFlowMessages.checkTheNetworkConnectionAndTryAgain')"
				>
					<template #extra>
						<el-button type="primary" @click="retryLoad"> {{ $t('aiFlowMessages.reload') }} </el-button>
					</template>
				</el-result>
			</div>
			<!-- 执行面板 -->
			<template v-if="showExecutionPanel">
				<ExecutionPanel
					ref="executionPanel"
					v-model="showExecutionPanel"
					:execution-nodes="executionNodes"
					:final-result="executionResult"
					:execution-time="executionTime"
					:total-tokens="totalTokens"
					:start-params="startNodeParams"
					:start-prologue="startNodePrologue"
					:conversation-id="conversationId"
					:sse-cleanup-fn="sseCleanupFn"
					:failed-node="runtimeErrorNode"
					@locate="(nodeId) => locateNode(nodeId, { openPanel: false })"
					@run="runWorkflow"
					@update:stream="(value) => (isStream = value)"
					@close="showExecutionPanel = false"
					@resetConversation="resetConversation"
				/>
			</template>

			<!-- 工具栏 -->
			<Toolbar ref="toolbar" @update:validation="(v) => (validation = v)" />

			<!-- 底部工具栏（缩放控制 + 添加节点 + 试运行） -->
			<BottomToolbar
				ref="bottomToolbar"
				v-model:showMiniMap="showMiniMap"
				:zoom="zoom"
				:position="position"
				:min-zoom="minZoom"
				:max-zoom="maxZoom"
				:zoom-step="zoomStep"
				:can-run="validation?.isValid"
				:can-undo="undoStack.length > 0"
				:can-redo="redoStack.length > 0"
				@undo="undo"
				@redo="redo"
				@update:zoom="handleUpdateZoom"
				@update:position="handleUpdatePosition"
				@run="handleRunClick"
				@add-node="handleBottomAddNode"
			/>

			<!-- 缩略图组件 -->
			<MiniMap
				v-if="showMiniMap"
				:nodes="nodes"
				:connections="connections"
				:zoom="zoom"
				:position="position"
				:width="170"
				:height="150"
				@update:position="handleUpdatePosition"
			/>

			<!-- 工作区容器 -->
			<div
				class="workflow-container"
				id="workflow-container"
				@mousedown="startDrag"
				@mousemove="onDrag"
				@mouseup="stopDrag"
				@mouseleave="stopDrag"
				@wheel="handleWheel"
			>
				<div
					class="workflow-canvas"
					ref="canvas"
					:style="{
						transform: `scale(${zoom})`,
						left: `${position.x}px`,
						top: `${position.y}px`,
						width: `${safeCanvasWidth}px`,
						height: `${safeCanvasHeight}px`,
					}"
				>
					<!-- 节点项 -->
					<NodeItem
						v-for="node in nodes"
						:key="node.id"
						:node="node"
						:is-selected="selectedNode && selectedNode.id === node.id"
						:has-runtime-error="runtimeErrorNode?.canvasId === node.id"
						@select="selectNode"
						@dblclick="handleNodeDblClick(node, $event)"
						@node-mouseenter="mouseenter"
						@node-mouseleave="mouseleave"
						@showContextMenu="showContextMenu"
						@showMenu="showMenu"
					/>
				</div>
			</div>

			<!-- 节点右键菜单 -->
			<nodeContextMenu
				v-model:visible="contextMenuVisible"
				:position="contextMenuPosition"
				:node="contextMenuNode"
				:add-position="contextMenuAddPosition"
				:port-index="contextMenuPortIndex"
				@add="addNode"
			/>

			<!-- 节点面板 -->
			<nodePanel v-model:visible="showPanel" :node="selectedNode" @close="handleClosePanel" />

			<!-- 更多菜单 -->
			<NodeMoreMenu v-model:visible="moreMenuVisible" :position="menuPosition" :node="moreMenuNode" />

			<!-- 连线操作按钮组 -->
			<div
				v-show="connectionActionVisible"
				class="connection-action"
				:style="{
					left: `${connectionActionPosition.x}px`,
					top: `${connectionActionPosition.y}px`,
				}"
				@mouseenter="connectionActionVisible = true"
				@mouseleave="connectionActionVisible = false"
			>
				<div class="connection-action-buttons">
					<el-button type="primary" circle icon="Plus" class="action-btn add-node-btn" @click.stop="handleConnectionAction"> </el-button>
					<el-button type="danger" circle icon="Delete" class="action-btn delete-node-btn" @click.stop="handleDeleteConnection"> </el-button>
				</div>
			</div>
		</div>
	</div>
</template>

<script>
import { i18n } from '/@/i18n';
import { jsPlumb } from 'jsplumb';
import { useDebounceFn, useEventListener } from '@vueuse/core';
import NodeItem from './NodeItem.vue';
import NodePanel from './NodePanel.vue';
import { getNodeConfig, isBranchNodeType } from './nodes/nodeTypes.ts';
import { canNodeBeSource, canNodeBeTarget, getAllowedNodeTypes } from './utils/nodeRules';
import { createDefaultStartNode, fillDefaultModel } from './utils/flowTemplates';
import { expandNodeOutputParams } from './utils/variableAggregator';
import NodeContextMenu from './NodeContextMenu.vue';
import Toolbar from './Toolbar.vue';
import NodeMoreMenu from './NodeMoreMenu.vue';
import BottomToolbar from './BottomToolbar.vue';
import ExecutionPanel from './ExecutionPanel.vue';
import NodeCommon from './mixins/Node';
import MiniMap from './MiniMap.vue';
import { EOrchestrationType, getObj } from '/@/api/knowledge/aiFlow';
import { NextLoading } from '/@/utils/loading';
import { generateUUID } from '/@/utils/other';
import { createWorkflowSavePayload, normalizeWorkflowState } from './utils/workflowPersistence';
import { flowDesignerContextKey } from './types/designer';
import { calculateCanvasSize, clampCanvasPosition as clampViewportPosition, findFreeNodePosition } from './utils/canvasViewport';

const SPACE_BETWEEN_NODES = 300;
const Y_THRESHOLD = 100;
const MENU_WIDTH = 150;
const MENU_HEIGHT = 100;
const NODE_WIDTH = 250;
const NEW_NODE_HEIGHT = 120;
const HISTORY_LIMIT = 30;
const NODE_PANEL_WIDTH = 520;
const EXECUTION_PANEL_WIDTH = 800;

export default {
	name: 'WorkflowDesigner',
	mixins: [NodeCommon],
	components: {
		NodeItem,
		NodePanel,
		NodeContextMenu,
		Toolbar,
		NodeMoreMenu,
		ExecutionPanel,
		BottomToolbar,
		MiniMap,
	},
	provide() {
		return {
			parent: this,
			[flowDesignerContextKey]: this,
		};
	},
	data() {
		return {
			loadStatus: 'idle',
			loadError: '',
			loadRequestId: 0,
			jsPlumbInstance: null,
			connectionListenerStops: [],
			stopZoomWatch: null,
			dsl: {},
			selectedNode: {},
			showPanel: false,
			position: { x: 0, y: 0 }, // 画布位置
			contextMenuVisible: false,
			contextMenuPosition: { x: 0, y: 0 },
			contextMenuNode: null,
			contextMenuAddPosition: '',
			contextMenuPortIndex: 0,
			moreMenuVisible: false,
			menuPosition: { x: 0, y: 0 },
			moreMenuNode: null,
			showExecutionPanel: false,
			executionNodes: [],
			executionResult: null,
			executionTime: 0,
			totalTokens: 0,
			connectionActionVisible: false,
			connectionActionPosition: { x: 0, y: 0 },
			activeConnection: null,
			tempConnection: null,
			isDragging: false,
			dragStart: { x: 0, y: 0 },
			zoom: 1,
			minZoom: 0.1,
			maxZoom: 3,
			zoomStep: 0.05,
			canvasWidth: 3000, // 初始画布宽度
			canvasHeight: 3000, // 初始画布高度
			startNodeParams: [], // 开始节点参数
			showMiniMap: true, // 缩略图显示状态
			validation: { errors: [], isValid: true }, // 工作流验证状态
			pendingConnection: null, // 记录拖拽连线时的端口信息 { sourceId, portIndex }
			undoStack: [], // 结构级撤销快照 { nodes, connections }
			redoStack: [],
			runtimeErrorNodeId: '', // 最近一次试运行失败的节点，仅用于画布标红，不写入 DSL
			stopHistoryKeydown: null,
			isRestoringHistory: false,
		};
	},
	created() {
		this.debouncedRepaint = useDebounceFn(() => {
			this.jsPlumbInstance?.repaintEverything();
		}, 0);
	},
	mounted() {
		this.stopHistoryKeydown = useEventListener(document, 'keydown', this.handleHistoryKeydown);
		this.initJsPlumb();
		this.$nextTick(() => {
			this.$refs.bottomToolbar?.calculateFitZoom();
		});
		NextLoading.done();
	},
	beforeUnmount() {
		this.teardownDesigner();
	},
	computed: {
		isWorkflowLoaded() {
			return this.loadStatus === 'loaded' || this.loadStatus === 'empty';
		},
		isChatFlow() {
			return this.form.type === 'chatflow' || this.form.type === EOrchestrationType.SIMPLE;
		},
		isFlow() {
			return this.form.type === 'flow' || this.form.type === EOrchestrationType.WORK_FLOW;
		},
		/** 运行失败节点；循环体内节点映射到画布上的所属循环节点（canvasId），名称显示为“循环 / 子节点”。 */
		runtimeErrorNode() {
			const node = this.findNodeOrLoopParent(this.runtimeErrorNodeId);
			if (!node) return null;
			const child = node.id === this.runtimeErrorNodeId ? null : node.loopParams?.childNodes?.find((item) => item.id === this.runtimeErrorNodeId);
			const nodeName = node.name || node.type;
			return { id: this.runtimeErrorNodeId, canvasId: node.id, name: child ? `${nodeName} / ${child.name || child.type}` : nodeName };
		},
		// 确保画布尺寸始终有效
		safeCanvasWidth() {
			return Math.max(1, this.canvasWidth || 3000);
		},
		safeCanvasHeight() {
			return Math.max(1, this.canvasHeight || 3000);
		},
	},
	methods: {
		clearConnectionListeners() {
			this.connectionListenerStops.forEach((stop) => stop?.());
			this.connectionListenerStops = [];
		},
		teardownDesigner() {
			this.stopHistoryKeydown?.();
			this.stopHistoryKeydown = null;
			this.loadRequestId += 1;
			this.clearConnectionListeners();
			this.debouncedRepaint?.cancel?.();
			this.stopZoomWatch?.();
			this.stopZoomWatch = null;
			this.safeCleanupSSE?.();
			this.jsPlumbInstance?.reset?.();
			this.jsPlumbInstance = null;
		},
		getWorkflowContainerEl() {
			return document.getElementById('workflow-container');
		},
		clampCanvasPosition(nextPosition) {
			const container = this.getWorkflowContainerEl();
			return clampViewportPosition(nextPosition || { x: 0, y: 0 }, {
				containerWidth: container?.clientWidth || 0,
				containerHeight: container?.clientHeight || 0,
				canvasWidth: this.safeCanvasWidth,
				canvasHeight: this.safeCanvasHeight,
				zoom: this.zoom,
			});
		},
		handleUpdateZoom(newZoom) {
			const nextZoom = Math.max(this.minZoom, Math.min(this.maxZoom, newZoom));
			if (!nextZoom || nextZoom <= 0) return;
			this.zoom = nextZoom;
			this.$nextTick(() => {
				this.updateCanvasSize();
				this.position = this.clampCanvasPosition(this.position);
			});
		},
		handleUpdatePosition(nextPosition) {
			this.position = this.clampCanvasPosition(nextPosition || { x: 0, y: 0 });
		},
		handleClosePanel() {
			this.showPanel = false;
			this.selectedNode = {};
			this.updateConnectionStyles();
		},
		// 初始化 jsPlumb
		initJsPlumb() {
			this.clearConnectionListeners();
			this.stopZoomWatch?.();
			this.stopZoomWatch = null;
			if (this.jsPlumbInstance) this.jsPlumbInstance.reset();

			this.jsPlumbInstance = jsPlumb.getInstance({
				// 连线配置为优化的贝塞尔曲线
				Connector: [
					'Bezier',
					{
						curviness: 20, // 减小曲线弧度，使连线更平缓
						stub: [40, 40], // 增加起始和结束点的直线部分
						gap: 5, // 连线与端点的间隙
					},
				],
				Endpoint: [
					'Dot',
					{
						radius: 4,
						fill: '#3B82F6',
						outlineColor: '#ffffff',
						outlineWidth: 2,
					},
				],
				// 锚点配置
				Anchors: [['Right'], ['Left']],
				// 连接样式
				PaintStyle: {
					stroke: '#6b7280',
					strokeWidth: 2,
					outlineColor: 'transparent',
					outlineWidth: 0,
				},
				// hover 样式
				HoverPaintStyle: {
					stroke: '#3B82F6',
					strokeWidth: 3,
				},
				// 端点样式
				EndpointStyle: {
					fill: '#3B82F6',
					stroke: '#ffffff',
					strokeWidth: 2,
				},
				// 端点 hover 样式
				EndpointHoverStyle: {
					fill: '#2563eb',
					stroke: '#ffffff',
					strokeWidth: 2,
				},
				// 连线配置
				ConnectionsDetachable: false,
				MaxConnections: -1,
				Container: document.querySelector('.workflow-canvas'),
				// 性能优化配置
				DoNotThrowErrors: true,
				LogEnabled: false,
				// 使用 SVG 渲染器
				RenderMode: 'svg',
			});
			// 在实例创建后绑定事件
			this.jsPlumbInstance.bind('beforeDrop', (params) => {
				let portIndex = 0;
				if (this.pendingConnection && this.pendingConnection.sourceId === params.sourceId) {
					portIndex = this.pendingConnection.portIndex || 0;
				}

				// 防止自己连接自己
				if (params.sourceId == params.targetId) {
					this.$message.warning(i18n.global.t('aiFlowMessages.aNodeCannotConnectToItself'));
					return false;
				}

				// 防止重复连接
				const existingConnection = this.connections.find(
					(conn) => conn.sourceId === params.sourceId && conn.targetId === params.targetId && (conn.portIndex || 0) === (portIndex || 0)
				);

				if (existingConnection) {
					this.$message.warning(i18n.global.t('aiFlowMessages.thisConnectionAlreadyExists'));
					return false;
				}

				// 检查源节点类型，非分支节点只能有一个子节点
				const sourceNode = this.nodes.find((node) => node.id === params.sourceId);
				if (sourceNode) {
					// 获取源节点已有的连接数量
					const existingConnections = this.connections.filter((conn) => conn.sourceId === params.sourceId);

					// 如果不是分支节点（switch 或 question），且已经有连接，则不允许创建新连接
					if (!isBranchNodeType(sourceNode.type) && existingConnections.length > 0) {
						this.$message.warning(i18n.global.t('aiFlowMessages.eachNodeCanHaveOnlyOneChildNodeExceptBranchNodes'));
						return false;
					}
				}

				// 使用我们自己的 createConnection 逻辑创建连线（避免 jsPlumb 自己再创建一次导致重复）
				if (this.hasConnectionOnPort(params.sourceId, portIndex)) {
					this.$message.warning(i18n.global.t('aiFlowMessages.eachBranchPortCanConnectToOnlyOneTargetNode'));
					this.pendingConnection = null;
					return false;
				}
				this.pendingConnection = null;
				const snapshot = this.snapshotCanvas();
				if (this.createConnection(params.sourceId, params.targetId, portIndex)) {
					this.pushHistory(snapshot);
				}

				// 返回 false，阻止 jsPlumb 默认创建连接，避免重复渲染
				return false;
			});

			// 连接建立的事件监听
			this.jsPlumbInstance.bind('connection', (info) => {
				this.bindConnectionEvents(info.connection);
			});

			// 清理可能残留的端口记录（拖拽未完成时）
			this.jsPlumbInstance.bind('connectionDragStop', () => {
				this.pendingConnection = null;
			});

			// 连接删除的事件监听
			this.jsPlumbInstance.bind('connectionDetached', (info) => {
				const portIndex = info.connection?.getParameter?.('portIndex') ?? 0;
				this.connections = this.connections.filter(
					(conn) => !(conn.sourceId === info.source.id && conn.targetId === info.target.id && (conn.portIndex || 0) === (portIndex || 0))
				);
			});

			// 在缩放变化时重绘连线
			this.stopZoomWatch = this.$watch('zoom', (newZoom) => {
				this.$nextTick(() => {
					// 确保缩放值有效
					if (newZoom > 0) {
						this.jsPlumbInstance.setZoom(newZoom);
						this.updateCanvasSize();
						this.position = this.clampCanvasPosition(this.position);
					}
				});
			});

			this.loadFromStorage();
		},

		// 绑定连接事件
		bindConnectionEvents(connection) {
			// 获取连线的 DOM 元素
			const connectorElement = connection.connector.canvas;

			if (connectorElement) {
				// 使用 useEventListener 自动管理事件（组件卸载时自动清理）
				const stopMouseEnter = useEventListener(connectorElement, 'mouseenter', () => {
					connection.setPaintStyle(this.getConnectionPaintStyle(connection.sourceId, connection.targetId, true));

					connectorElement.style.cursor = 'pointer';

					// 计算连线中点位置
					const sourceEl = document.getElementById(connection.sourceId);
					const targetEl = document.getElementById(connection.targetId);

					if (sourceEl && targetEl) {
						const sourceRect = sourceEl.getBoundingClientRect();
						const targetRect = targetEl.getBoundingClientRect();

						const midX = (sourceRect.right + targetRect.left) / 2;
						const midY = (sourceRect.top + sourceRect.bottom + targetRect.top + targetRect.bottom) / 4;

						this.connectionActionPosition = { x: midX, y: midY };
						this.activeConnection = connection;
						this.connectionActionVisible = true;
					}
				});

				const stopMouseLeave = useEventListener(connectorElement, 'mouseleave', () => {
					connection.setPaintStyle(this.getConnectionPaintStyle(connection.sourceId, connection.targetId, false));
					this.connectionActionVisible = false;
				});
				this.connectionListenerStops.push(stopMouseEnter, stopMouseLeave);
			}
		},
		// 初始化节点可拖拽
		initNodeDraggable(node) {
			const el = document.getElementById(node.id);
			if (!el) return;

			// makeSource/makeTarget 只注册端口定义；jsPlumb 会在用户从端口开始拖线时按需创建 .jtk-endpoint。
			this.jsPlumbInstance.makeSource(el, {
				filter: '.node-port-output',
				anchor: 'Right',
				maxConnections: -1,
			});

			this.jsPlumbInstance.makeTarget(el, {
				filter: '.node-port-input',
				anchor: 'Left',
				maxConnections: -1,
			});

			// 拖拽配置
			let dragSnapshot = null;
			this.jsPlumbInstance.draggable(el, {
				grid: [10, 10],
				containment: 'parent',
				scroll: true,
				start: () => {
					dragSnapshot = this.snapshotCanvas();
				},
				stop: (event) => {
					// 获取节点的实际位置（相对于画布）
					const nodeEl = event.el;
					const canvasEl = this.$refs.canvas;
					const canvasRect = canvasEl.getBoundingClientRect();
					const nodeRect = nodeEl.getBoundingClientRect();

					// 计算节点相对于画布的实际位置
					const x = (nodeRect.left - canvasRect.left) / this.zoom;
					const y = (nodeRect.top - canvasRect.top) / this.zoom;

					// 更新节点位置；位置确有变化时才记入撤销历史
					const before = dragSnapshot?.nodes.find((n) => n.id === node.id);
					if (dragSnapshot && (!before || Math.abs((before.x || 0) - x) > 0.5 || Math.abs((before.y || 0) - y) > 0.5)) {
						this.pushHistory(dragSnapshot);
					}
					dragSnapshot = null;
					const nodeIndex = this.nodes.findIndex((n) => n.id === node.id);
					if (nodeIndex !== -1) {
						this.nodes[nodeIndex] = {
							...this.nodes[nodeIndex],
							x,
							y,
						};
					}

					this.updateCanvasSize();
					this.position = this.clampCanvasPosition(this.position);
				},
			});

			// 防抖重绘
			this.debouncedRepaint();
		},
		// 初始化可拖拽节点
		initDraggable() {
			this.nodes.forEach((node) => {
				this.initNodeDraggable(node);
			});
		},

		// 显示菜单
		showMenu(event, node, position, portIndex = 0) {
			event.preventDefault(); // 阻止默认右键菜单
			event.stopPropagation();

			this.contextMenuVisible = true;
			this.contextMenuNode = node;
			this.contextMenuAddPosition = position;
			this.contextMenuPortIndex = portIndex; // 保存端口索引
			this.contextMenuPosition = {
				x: event.clientX,
				y: event.clientY,
			};
		},

		// 将同一水平线上、指定 x 右侧的节点向右移动
		shiftNodesRight(x, y) {
			this.nodes.forEach((node) => {
				if (Math.abs(node.y - y) <= Y_THRESHOLD && node.x >= x) {
					node.x += SPACE_BETWEEN_NODES;
				}
			});
		},

		// 创建新节点对象并初始化参数
		createNodeFromConfig(type, id, x, y) {
			const nodeConfig = getNodeConfig(type);
			const newNode = { ...nodeConfig, id, x, y };
			newNode.inputParams = newNode.inputParams || [];
			newNode.outputParams = newNode.outputParams || [];
			if (newNode.type === 'end') {
				newNode.inputParams = [{ name: 'result', disabled: true }];
			}
			return newNode;
		},
		duplicateNode(node) {
			if (!node) return null;
			if (node.type === 'start') {
				this.$message.warning(i18n.global.t('aiFlowMessages.startNodeCannotBeCopied'));
				return null;
			}
			this.recordHistory();
			const nodeCopy = this.deepClone(node);
			nodeCopy.id = `node_${generateUUID()}`;
			nodeCopy.x = node.x + 20;
			nodeCopy.y = node.y + 20;
			this.nodes = [...this.nodes, nodeCopy];
			this.$nextTick(() => this.initNodeDraggable(nodeCopy));
			return nodeCopy;
		},

		addNode(type) {
			const sourceNode = this.contextMenuNode;
			const isMiddle = this.contextMenuAddPosition === 'middle' && this.tempConnection;
			const mode = isMiddle ? 'middle' : sourceNode && ['right', 'left'].includes(this.contextMenuAddPosition) ? this.contextMenuAddPosition : 'free';
			if (!getAllowedNodeTypes({ mode, node: sourceNode, nodes: this.nodes, connections: this.connections }).includes(type)) {
				this.$message.warning(i18n.global.t('aiFlowMessages.nodeTypeNotAllowedHere'));
				this.contextMenuVisible = false;
				return;
			}

			// 向右添加时，检查单子节点限制
			if (mode === 'right') {
				const hasChildren = this.connections.some((conn) => conn.sourceId === sourceNode.id);
				if (!isBranchNodeType(sourceNode.type) && hasChildren) {
					this.$message.warning(i18n.global.t('aiFlowMessages.eachNodeCanHaveOnlyOneChildNodeExceptBranchNodes'));
					this.contextMenuVisible = false;
					return;
				}
				if (this.hasConnectionOnPort(sourceNode.id, this.contextMenuPortIndex || 0)) {
					this.$message.warning(i18n.global.t('aiFlowMessages.eachBranchPortCanConnectToOnlyOneTargetNode'));
					this.contextMenuVisible = false;
					return;
				}
			}

			this.recordHistory();
			const id = `node_${generateUUID()}`;
			let newNode;

			if (mode === 'middle') {
				const { source, target, connection, portIndex } = this.tempConnection;
				const midX = (source.x + target.x) / 2;
				const midY = (source.y + target.y) / 2;

				newNode = this.createNodeFromConfig(type, id, midX + SPACE_BETWEEN_NODES / 2, midY);
				this.shiftNodesRight(midX, midY);
				this.nodes.push(newNode);

				this.$nextTick(() => {
					this.jsPlumbInstance.deleteConnection(connection);
					this.createConnection(source.id, newNode.id, portIndex);
					this.createConnection(newNode.id, target.id);
					this.initNodeDraggable(newNode);
					this.tempConnection = null;
					this.afterNodeAdded(id);
				});
			} else if (mode === 'free') {
				// 从视口中心开始找第一个不重叠的位置，避免连续新增的节点叠在一起
				const container = this.getWorkflowContainerEl();
				const rect = container.getBoundingClientRect();
				const origin = {
					x: (rect.width / 2 - this.position.x) / this.zoom - NODE_WIDTH / 2,
					y: (rect.height / 2 - this.position.y) / this.zoom - NEW_NODE_HEIGHT / 2,
				};
				const { x, y } = findFreeNodePosition(this.getNodeBoxes(), origin, { width: NODE_WIDTH, height: NEW_NODE_HEIGHT });

				newNode = this.createNodeFromConfig(type, id, x, y);
				this.nodes.push(newNode);

				this.$nextTick(() => {
					this.initNodeDraggable(newNode);
					this.afterNodeAdded(id);
				});
			} else {
				const isRight = mode === 'right';
				const portIndex = this.contextMenuPortIndex || 0;
				const x = sourceNode.x + (isRight ? SPACE_BETWEEN_NODES : -SPACE_BETWEEN_NODES);
				const y = sourceNode.y;

				if (isRight) {
					this.shiftNodesRight(x, y);
				}

				newNode = this.createNodeFromConfig(type, id, x, y);
				this.nodes.push(newNode);

				this.$nextTick(() => {
					if (isRight) {
						this.createConnection(sourceNode.id, newNode.id, portIndex);
					} else {
						this.createConnection(newNode.id, sourceNode.id);
					}
					this.initNodeDraggable(newNode);
					const added = this.afterNodeAdded(id);
					if (isRight && added?.type === 'end') {
						this.autoMapEndNode(
							added,
							this.nodes.find((n) => n.id === sourceNode.id)
						);
					}
				});
			}
		},

		/** 新节点渲染后：选中、滚动到可见区域，并为模型类节点填默认模型。 */
		afterNodeAdded(id) {
			const node = this.nodes.find((n) => n.id === id);
			if (!node) return null;
			this.selectNode(node);
			this.updateCanvasSize();
			this.revealNode(node);
			fillDefaultModel(node, () => this.isNodeOnCanvas(node));
			return node;
		},

		/** 旧 DSL 中保留的非法连线（结束节点出边、开始节点入边）。 */
		isInvalidConnection(sourceId, targetId) {
			const source = this.nodes.find((node) => node.id === sourceId);
			const target = this.nodes.find((node) => node.id === targetId);
			return Boolean((source && !canNodeBeSource(source.type)) || (target && !canNodeBeTarget(target.type)));
		},

		/** 连线样式：非法连线始终显示为红色虚线，便于在旧图中发现；其他连线按悬停/选中高亮。 */
		getConnectionPaintStyle(sourceId, targetId, highlighted) {
			const base = { strokeWidth: highlighted ? 3 : 2, outlineColor: 'transparent', outlineWidth: 0 };
			if (this.isInvalidConnection(sourceId, targetId)) return { ...base, stroke: '#ef4444', dashstyle: '4 2' };
			return { ...base, stroke: highlighted ? '#3B82F6' : '#6b7280' };
		},

		/** 节点仍以同一 ID 和类型存在于画布（拖动会替换节点对象，但配置对象保持不变）。 */
		isNodeOnCanvas(node) {
			return this.nodes.some((n) => n.id === node.id && n.type === node.type);
		},

		getNodeBoxes() {
			return this.nodes.map((node) => {
				const el = document.getElementById(node.id);
				return { x: node.x || 0, y: node.y || 0, width: el?.offsetWidth || NODE_WIDTH, height: el?.offsetHeight || NEW_NODE_HEIGHT };
			});
		},

		/**
		 * 结束节点接在某个节点之后时：上游只有一个输出就自动映射 result；有多个候选时打开面板让用户选择。
		 */
		autoMapEndNode(endNode, sourceNode) {
			const resultParam = endNode?.inputParams?.find((param) => param.name === 'result');
			if (!resultParam || resultParam.type || !sourceNode) return;
			const outputs = expandNodeOutputParams(sourceNode).filter((output) => output.name);
			if (outputs.length === 1) {
				resultParam.type = `${sourceNode.id}.${outputs[0].name}`;
			} else if (outputs.length > 1) {
				this.$message.info(i18n.global.t('aiFlowMessages.selectEndNodeOutputSource'));
				this.showPanel = true;
			}
		},

		/** 让节点出现在可视区域；center 为 true 时总是居中。occludedRight 为右侧抽屉遮挡的宽度。 */
		revealNode(node, { center = false, occludedRight = 0 } = {}) {
			const container = this.getWorkflowContainerEl();
			if (!container || !node) return;
			const el = document.getElementById(node.id);
			const width = (el?.offsetWidth || NODE_WIDTH) * this.zoom;
			const height = (el?.offsetHeight || NEW_NODE_HEIGHT) * this.zoom;
			const visibleWidth = Math.max(200, container.clientWidth - occludedRight);
			const left = this.position.x + (node.x || 0) * this.zoom;
			const top = this.position.y + (node.y || 0) * this.zoom;
			const fullyVisible = left >= 0 && top >= 0 && left + width <= visibleWidth && top + height <= container.clientHeight;
			if (!center && fullyVisible) return;
			this.position = this.clampCanvasPosition({
				x: visibleWidth / 2 - (node.x || 0) * this.zoom - width / 2,
				y: container.clientHeight / 2 - (node.y || 0) * this.zoom - height / 2,
			});
		},

		findNodeOrLoopParent(nodeId) {
			if (!nodeId) return null;
			return (
				this.nodes.find((n) => n.id === nodeId) || this.nodes.find((n) => n.loopParams?.childNodes?.some((child) => child.id === nodeId)) || null
			);
		},

		/** 校验或运行错误定位：选中节点并居中，可选打开配置面板。循环体内节点定位到所属循环节点。 */
		locateNode(nodeId, { openPanel = true } = {}) {
			const node = this.findNodeOrLoopParent(nodeId);
			if (!node) return false;
			this.contextMenuVisible = false;
			this.moreMenuVisible = false;
			this.selectNode(node);
			const occludedRight = Math.max(openPanel ? NODE_PANEL_WIDTH : 0, this.showExecutionPanel ? EXECUTION_PANEL_WIDTH : 0);
			this.revealNode(node, { center: true, occludedRight });
			if (openPanel) this.showPanel = true;
			return true;
		},

		/** 当前画布的 DSL，试运行时随请求提交，不写库。 */
		getCanvasDsl() {
			return createWorkflowSavePayload({ id: this.id, nodes: this.nodes, connections: this.connections, env: this.env, dsl: this.dsl }).dsl;
		},

		// ==================== 结构级撤销 / 重做 ====================

		snapshotCanvas() {
			return this.deepClone({ nodes: this.nodes, connections: this.connections });
		},
		pushHistory(snapshot) {
			if (!this.isWorkflowLoaded || !snapshot) return;
			this.undoStack.push(snapshot);
			if (this.undoStack.length > HISTORY_LIMIT) this.undoStack.shift();
			this.redoStack = [];
		},
		recordHistory() {
			this.pushHistory(this.snapshotCanvas());
		},
		undo() {
			if (!this.undoStack.length || this.isRestoringHistory) return;
			this.redoStack.push(this.snapshotCanvas());
			this.restoreCanvas(this.undoStack.pop());
		},
		redo() {
			if (!this.redoStack.length || this.isRestoringHistory) return;
			this.undoStack.push(this.snapshotCanvas());
			this.restoreCanvas(this.redoStack.pop());
		},
		/**
		 * 恢复结构快照。仍存在且类型未变的节点保留当前配置，只恢复位置；
		 * 字段级修改不在撤销范围内，避免撤销结构操作时丢失面板中的编辑。
		 */
		async restoreCanvas(snapshot) {
			const instance = this.jsPlumbInstance;
			if (!instance || !snapshot) return;
			this.isRestoringHistory = true;
			try {
				this.contextMenuVisible = false;
				this.moreMenuVisible = false;
				this.connectionActionVisible = false;
				const currentById = new Map(this.nodes.map((node) => [node.id, node]));
				const snapshotIds = new Set(snapshot.nodes.map((node) => node.id));
				instance.deleteEveryConnection();
				this.nodes.filter((node) => !snapshotIds.has(node.id)).forEach((node) => this.releaseNodeElement(node.id));

				const addedIds = [];
				this.nodes = snapshot.nodes.map((saved) => {
					const current = currentById.get(saved.id);
					if (current && current.type === saved.type) {
						current.x = saved.x;
						current.y = saved.y;
						return current;
					}
					if (!current) addedIds.push(saved.id);
					return saved;
				});
				this.connections = [];

				const selected = this.selectedNode?.id ? this.nodes.find((node) => node.id === this.selectedNode.id) : null;
				if (this.selectedNode?.id && (!selected || selected.type !== this.selectedNode.type)) {
					this.handleClosePanel();
				}
				if (this.runtimeErrorNodeId && !this.findNodeOrLoopParent(this.runtimeErrorNodeId)) this.runtimeErrorNodeId = '';

				await this.$nextTick();
				snapshot.connections.forEach((conn) => this.createConnection(conn.sourceId, conn.targetId, conn.portIndex || 0, { restore: true }));
				addedIds.forEach((id) => {
					const node = this.nodes.find((n) => n.id === id);
					if (node) this.initNodeDraggable(node);
				});
				this.updateCanvasSize();
				this.updateConnectionStyles(this.selectedNode?.id);
				this.debouncedRepaint();
			} finally {
				this.isRestoringHistory = false;
			}
		},
		handleHistoryKeydown(event) {
			if (!(event.metaKey || event.ctrlKey) || event.altKey || !this.isWorkflowLoaded) return;
			const key = (event.key || '').toLowerCase();
			const isUndo = key === 'z' && !event.shiftKey;
			const isRedo = (key === 'z' && event.shiftKey) || (key === 'y' && !event.shiftKey);
			if (!isUndo && !isRedo) return;
			// 输入框、代码编辑器和弹窗内保留浏览器原生的文字撤销
			const target = event.target;
			if (
				target instanceof HTMLElement &&
				(target.isContentEditable ||
					['INPUT', 'TEXTAREA', 'SELECT'].includes(target.tagName) ||
					target.closest('.CodeMirror, .el-dialog, .el-message-box'))
			) {
				return;
			}
			event.preventDefault();
			if (isUndo) this.undo();
			else this.redo();
		},

		/** 节点从画布移除时释放 jsPlumb 端点和托管记录；撤销恢复同 ID 节点时才能重新绑定新元素。 */
		releaseNodeElement(nodeId) {
			this.jsPlumbInstance?.removeAllEndpoints(nodeId);
			this.jsPlumbInstance?.unmanage?.(nodeId);
		},

		removeNode(node) {
			if (!node || node.type === 'start') return;
			this.recordHistory();
			this.releaseNodeElement(node.id);
			this.nodes = this.nodes.filter((n) => n.id !== node.id);
			this.connections = this.connections.filter((conn) => conn.sourceId !== node.id && conn.targetId !== node.id);
			if (this.selectedNode?.id === node.id) this.handleClosePanel();
			if (this.runtimeErrorNodeId === node.id) this.runtimeErrorNodeId = '';
		},

		/** 更换类型：保留 ID 和位置，配置重置为新类型默认值；只允许保持已有连线合法的类型。 */
		replaceNodeType(node, newType) {
			if (!node || !getAllowedNodeTypes({ mode: 'replace', node, nodes: this.nodes, connections: this.connections }).includes(newType)) {
				this.$message.warning(i18n.global.t('aiFlowMessages.nodeTypeNotAllowedHere'));
				return;
			}
			const index = this.nodes.findIndex((n) => n.id === node.id);
			if (index === -1) return;
			this.recordHistory();
			const wasSelected = this.selectedNode?.id === node.id;
			this.nodes.splice(index, 1, this.createNodeFromConfig(newType, node.id, node.x, node.y));
			this.$nextTick(() => {
				const replaced = this.nodes[index];
				this.updateNodeConnections(replaced);
				if (wasSelected) this.selectedNode = replaced;
				fillDefaultModel(replaced, () => this.isNodeOnCanvas(replaced));
			});
		},

		firstFreePort(node) {
			const portCount =
				node.type === 'switch' ? node.switchParams?.cases?.length || 1 : node.type === 'question' ? node.questionParams?.categories?.length || 1 : 1;
			for (let port = 0; port < portCount; port++) {
				if (!this.hasConnectionOnPort(node.id, port)) return port;
			}
			return 0;
		},

		updateNodeConnections(node, removedCase = null) {
			if (!node || !this.jsPlumbInstance) return;

			const currentConnections = this.jsPlumbInstance.getConnections({ source: node.id });
			const existingTargets = currentConnections.map((conn) => ({
				targetId: conn.targetId,
				portIndex:
					conn.getParameter?.('portIndex') ?? this.connections.find((c) => c.sourceId === node.id && c.targetId === conn.targetId)?.portIndex ?? 0,
			}));

			currentConnections.forEach((conn) => {
				this.jsPlumbInstance.deleteConnection(conn);
			});

			existingTargets.forEach(({ targetId, portIndex }) => {
				if (removedCase != null) {
					// 跳过被删除分支的连接，大于删除索引的端口减1
					if (portIndex > removedCase) {
						this.createConnection(node.id, targetId, portIndex - 1);
					} else if (portIndex < removedCase) {
						this.createConnection(node.id, targetId, portIndex);
					}
				} else {
					this.createConnection(node.id, targetId, portIndex);
				}
			});
		},

		hasConnectionOnPort(sourceId, portIndex = 0) {
			return this.connections.some((conn) => conn.sourceId === sourceId && (conn.portIndex || 0) === (portIndex || 0));
		},

		// 创建连接
		createConnection(sourceId, targetId, portIndex = 0, options = {}) {
			// 防止重复创建：先检查数据层是否已存在
			const existingInState = this.connections.find(
				(conn) => conn.sourceId === sourceId && conn.targetId === targetId && (conn.portIndex || 0) === (portIndex || 0)
			);
			if (existingInState) return null;

			if (this.hasConnectionOnPort(sourceId, portIndex)) {
				return null;
			}

			// 获取源节点
			const sourceNode = this.nodes.find((node) => node.id === sourceId);
			if (!sourceNode) return null;

			// 结束节点不能作为源、开始节点不能作为目标；加载旧 DSL 和撤销恢复时原样保留，由校验列表提示
			const targetNode = this.nodes.find((node) => node.id === targetId);
			if (!options.restore && (!canNodeBeSource(sourceNode.type) || (targetNode && !canNodeBeTarget(targetNode.type)))) {
				return null;
			}

			// 计算端口位置
			let anchorPosition = [1, 0.5]; // 默认右侧中间
			// 判断是否为分支类型节点
			if (isBranchNodeType(sourceNode.type)) {
				// 获取分支数量
				let portCount = 1;
				if (sourceNode.type === 'switch' && sourceNode.switchParams?.cases) {
					portCount = sourceNode.switchParams?.cases.length;
				} else if (sourceNode.type === 'question' && sourceNode.questionParams?.categories) {
					portCount = sourceNode.questionParams?.categories.length;
				}
				// 计算每个端口的垂直位置
				const portPosition = portCount > 1 ? (1 / (portCount - 1)) * portIndex : 0.5;

				// 设置锚点位置
				anchorPosition = [1, portPosition];
			}

			const connection = this.jsPlumbInstance.connect({
				source: sourceId,
				target: targetId,
				anchors: [anchorPosition, ['Left']],
				connector: [
					'Bezier',
					{
						curviness: 20, // 与初始化配置保持一致
						stub: [40, 40], // 与初始化配置保持一致
						gap: 5, // 与初始化配置保持一致
					},
				],
				paintStyle: this.getConnectionPaintStyle(sourceId, targetId, false),
			});

			if (connection) {
				connection.setParameter?.('portIndex', portIndex || 0);
				this.connections.push({
					sourceId,
					targetId,
					portIndex,
				});
			}

			return connection;
		},
		mouseleave() {
			if (!this.showPanel) {
				this.updateConnectionStyles();
			}
		},
		mouseenter(node) {
			this.updateConnectionStyles(node.id);
		},
		// 选择节点
		selectNode(node, event) {
			this.selectedNode = node;
			this.contextMenuVisible = false;
			event && event.stopPropagation();

			// 更新连线样式
			this.updateConnectionStyles(node.id);
		},

		// 更新连线样式
		updateConnectionStyles(selectedNodeId) {
			const connections = this.jsPlumbInstance.getAllConnections();

			connections.forEach((connection) => {
				const isRelated = connection.sourceId === selectedNodeId || connection.targetId === selectedNodeId;

				connection.setPaintStyle(this.getConnectionPaintStyle(connection.sourceId, connection.targetId, isRelated));

				// 强制重绘当前连接
				connection.repaint();
			});
		},

		createDefaultStartNode() {
			return [createDefaultStartNode()];
		},

		async loadFromStorage() {
			const requestId = ++this.loadRequestId;
			this.loadStatus = 'loading';
			this.loadError = '';
			try {
				const res = await getObj(this.id);
				if (requestId !== this.loadRequestId) return;
				this.form = res.data || {};
				const state = normalizeWorkflowState(this.form.dsl);
				const isEmptyWorkflow = state.nodes.length === 0;
				this.dsl = state;
				this.nodes = isEmptyWorkflow ? this.createDefaultStartNode() : state.nodes;
				this.env = state.env;
				this.connections = [];
				this.undoStack = [];
				this.redoStack = [];
				this.runtimeErrorNodeId = '';

				await this.$nextTick();
				if (requestId !== this.loadRequestId) return;
				state.connections.forEach((conn) => {
					this.createConnection(conn.sourceId, conn.targetId, conn.portIndex, { restore: true });
				});
				this.initDraggable();
				this.updateCanvasSize();
				this.$refs.bottomToolbar?.calculateFitZoom();
				this.loadStatus = isEmptyWorkflow ? 'empty' : 'loaded';
			} catch (error) {
				if (requestId !== this.loadRequestId) return;
				this.form = {};
				this.dsl = {};
				this.nodes = [];
				this.connections = [];
				this.env = [];
				this.loadStatus = 'error';
				this.loadError = error instanceof Error ? error.message : i18n.global.t('aiFlowMessages.unknownError');
			}
		},
		retryLoad() {
			this.jsPlumbInstance?.deleteEveryConnection?.();
			this.jsPlumbInstance?.deleteEveryEndpoint?.();
			this.loadFromStorage();
		},

		showContextMenu(event, node) {
			event.preventDefault();
			event.stopPropagation();

			this.moreMenuNode = node;
			this.moreMenuVisible = true;

			const viewportWidth = window.innerWidth;
			const viewportHeight = window.innerHeight;
			let x = event.clientX;
			let y = event.clientY;

			if (x + MENU_WIDTH > viewportWidth) {
				x = viewportWidth - MENU_WIDTH;
			}
			if (y + MENU_HEIGHT > viewportHeight) {
				y = viewportHeight - MENU_HEIGHT;
			}

			this.menuPosition = { x, y };
			this.contextMenuVisible = false;
			this.connectionActionVisible = false;
		},

		handleConnectionAction() {
			if (!this.activeConnection) return;

			const sourceNode = this.nodes.find((node) => node.id === this.activeConnection.sourceId);
			const targetNode = this.nodes.find((node) => node.id === this.activeConnection.targetId);
			const portIndex =
				this.activeConnection.getParameter?.('portIndex') ??
				this.connections.find((conn) => conn.sourceId === this.activeConnection.sourceId && conn.targetId === this.activeConnection.targetId)
					?.portIndex ??
				0;

			if (sourceNode && targetNode) {
				const midX = (sourceNode.x + targetNode.x) / 2;
				const midY = (sourceNode.y + targetNode.y) / 2;

				this.contextMenuVisible = true;
				this.contextMenuPosition = { ...this.connectionActionPosition };
				this.contextMenuNode = { ...sourceNode, x: midX, y: midY };
				this.contextMenuAddPosition = 'middle';

				this.tempConnection = {
					source: sourceNode,
					target: targetNode,
					connection: this.activeConnection,
					portIndex,
				};
			}

			this.connectionActionVisible = false;
			this.activeConnection = null;
		},

		handleDeleteConnection() {
			if (!this.activeConnection) return;

			this.$confirm(i18n.global.t('aiFlowMessages.deleteThisConnection'), i18n.global.t('aiFlowMessages.notice'), {
				confirmButtonText: i18n.global.t('aiFlowMessages.ok'),
				cancelButtonText: i18n.global.t('aiFlowMessages.cancel'),
				type: 'warning',
			})
				.then(() => {
					this.recordHistory();
					this.jsPlumbInstance.deleteConnection(this.activeConnection);
					this.connectionActionVisible = false;
					this.activeConnection = null;
				})
				.catch(() => {});
		},

		// 开始拖拽
		startDrag(event) {
			// 只有当点击的是容器背景时才允许拖拽
			if (event.target === event.currentTarget || event.target.classList.contains('workflow-canvas')) {
				const rect = event.currentTarget.getBoundingClientRect();
				const mouseX = event.clientX - rect.left;
				const mouseY = event.clientY - rect.top;
				this.isDragging = true;
				this.dragStart = {
					x: mouseX - this.position.x,
					y: mouseY - this.position.y,
				};
				event.currentTarget.style.cursor = 'grabbing';
				event.preventDefault();
			}
		},

		// 拖拽中
		onDrag(event) {
			if (this.isDragging) {
				const rect = event.currentTarget.getBoundingClientRect();
				const mouseX = event.clientX - rect.left;
				const mouseY = event.clientY - rect.top;
				const newX = mouseX - this.dragStart.x;
				const newY = mouseY - this.dragStart.y;

				this.position = this.clampCanvasPosition({ x: newX, y: newY });

				event.preventDefault();
			}
		},

		// 停止拖拽
		stopDrag(event) {
			if (this.isDragging) {
				this.isDragging = false;
				if (event.currentTarget) {
					event.currentTarget.style.cursor = 'grab';
				}
			}
		},

		// 更新画布尺寸
		updateCanvasSize() {
			const container = this.getWorkflowContainerEl();
			const size = calculateCanvasSize(this.nodes, {
				containerWidth: container?.clientWidth || 0,
				containerHeight: container?.clientHeight || 0,
				zoom: this.zoom,
			});
			this.canvasWidth = size.width;
			this.canvasHeight = size.height;
		},

		// 处理滚轮缩放
		handleWheel(event) {
			if (event.ctrlKey || event.metaKey) {
				// 隐藏所有菜单
				this.connectionActionVisible = false;
				this.contextMenuVisible = false;
				this.moreMenuVisible = false;
				event.preventDefault();
				const delta = event.deltaY > 0 ? -this.zoomStep : this.zoomStep;
				const oldZoom = this.zoom;
				const newZoom = Math.max(this.minZoom, Math.min(this.maxZoom, oldZoom + delta));

				// 确保缩放值始终为正数，防止SVG高度计算出现-Infinity
				if (newZoom <= 0) return;

				// 计算以鼠标位置为中心的缩放
				const rect = event.currentTarget.getBoundingClientRect();
				const x = event.clientX - rect.left;
				const y = event.clientY - rect.top;

				// 以鼠标为锚点缩放：保持鼠标指向的世界坐标不变
				const worldX = (x - this.position.x) / oldZoom;
				const worldY = (y - this.position.y) / oldZoom;
				const nextPosition = {
					x: x - worldX * newZoom,
					y: y - worldY * newZoom,
				};

				this.zoom = newZoom;
				this.updateCanvasSize();
				this.position = this.clampCanvasPosition(nextPosition);
			}
		},

		handleNodeDblClick() {
			this.showPanel = true;
		},

		// 底部工具栏 - 添加节点
		handleBottomAddNode(type) {
			this.contextMenuNode = null;
			this.contextMenuAddPosition = 'center';
			this.contextMenuPortIndex = 0;
			this.addNode(type);
		},
	},
};
</script>

<style lang="scss" scoped>
.workflow-designer {
	position: relative;
	display: flex;
	width: 100%;
	height: 100vh;
	overflow: hidden;
	background: #f5f7fa;

	.workflow-main {
		position: relative;
		height: 100%;
		flex: 1;
		display: flex;
		flex-direction: column;
		overflow: hidden;
	}

	.workflow-load-error {
		position: absolute;
		inset: 0;
		z-index: 3000;
		display: grid;
		place-items: center;
		background: var(--next-bg-main, #f5f7fa);
	}
}

.workflow-container {
	width: 100%;
	height: 100%;
	position: relative;
	overflow: hidden;
	cursor: grab;
	background: #f8f9fc;
	background-image: linear-gradient(rgba(229, 231, 235, 0.3) 1px, transparent 1px),
		linear-gradient(90deg, rgba(229, 231, 235, 0.3) 1px, transparent 1px);
	background-size: 20px 20px;
	user-select: none;

	// 确保背景网格在缩放时保持固定大小
	&::before {
		content: '';
		position: absolute;
		top: 0;
		left: 0;
		right: 0;
		bottom: 0;
		pointer-events: none;
		background-image: inherit;
		background-size: inherit;
	}
}

.workflow-canvas {
	position: absolute;
	transform-origin: 0 0;
	will-change: transform;
	pointer-events: none; // 防止画布本身接收事件

	// 但是画布中的内容需要可以接收事件
	> * {
		pointer-events: auto;
	}
}

/* 确保节点在画布上方 */
.workflow-node {
	position: absolute;
	z-index: 2;
	transition: transform 0.1s ease-out; // 添加平滑过渡效果
}

/* 确保连线在节点下方 */
.jtk-connector {
	z-index: 1;
	pointer-events: all !important;
	cursor: pointer;
	transition: all 0.1s ease-out; // 连接线的过渡效果
}

.jtk-connector:hover {
	stroke: #3b82f6 !important;
	stroke-width: 3px !important;
}

/* 确保端点在最上层 */
.jtk-endpoint {
	z-index: 3;
	pointer-events: all !important;
}

.connection-action {
	position: fixed;
	transform: translate(-50%, -50%);
	z-index: 1000;
	pointer-events: auto;
	display: flex;
	gap: 4px;
	padding: 4px;
	border-radius: 4px;

	.connection-action-buttons {
		display: flex;
	}

	.action-btn {
		width: 20px;
		height: 20px;
		padding: 0;
		display: flex;
		align-items: center;
		justify-content: center;
		border-radius: 50%;
		transition: all 0.2s ease;
		border: none;
		cursor: pointer;
		font-size: 12px;

		&:hover {
			transform: scale(1.1);
		}

		&.add-node-btn {
			background-color: #3b82f6;

			&:hover {
				background-color: #2563eb;
			}
		}

		&.delete-node-btn {
			background-color: #ef4444;

			&:hover {
				background-color: #dc2626;
			}
		}
	}
}
</style>
<style lang="scss">
@use './styles/flow.scss';
</style>
