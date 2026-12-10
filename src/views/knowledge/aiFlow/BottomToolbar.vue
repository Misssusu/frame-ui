<template>
	<div
		class="ai-flow-bottom-toolbar ai-flow-scope absolute bottom-16 left-0 right-0 mx-auto w-fit z-[100] flex items-center gap-3 px-4 py-2 bg-white dark:bg-gray-800 rounded-lg shadow-lg"
	>
		<!-- 缩放控制组 -->
		<div class="flex items-center gap-2">
			<!-- 缩放百分比下拉 -->
			<el-dropdown @command="handleZoomSelect" trigger="click">
				<span class="min-w-[52px] px-2 py-1 text-center cursor-pointer rounded hover:bg-gray-100 text-sm text-gray-600 flex items-center gap-1">
					{{ zoomPercent }}%
					<el-icon class="text-xs"><ArrowDown /></el-icon>
				</span>
				<template #dropdown>
					<el-dropdown-menu>
						<el-dropdown-item v-for="preset in zoomPresets" :key="preset" :command="preset"> {{ preset }}% </el-dropdown-item>
					</el-dropdown-menu>
				</template>
			</el-dropdown>

			<!-- 撤销 / 重做 -->
			<el-button-group>
				<el-button size="small" :disabled="!canUndo" :title="undoTitle" :aria-label="undoTitle" @click="$emit('undo')">
					<el-icon><RefreshLeft /></el-icon>
				</el-button>
				<el-button size="small" :disabled="!canRedo" :title="redoTitle" :aria-label="redoTitle" @click="$emit('redo')">
					<el-icon><RefreshRight /></el-icon>
				</el-button>
			</el-button-group>

			<!-- 工具按钮组 -->
			<el-button-group>
				<el-button @click="handleArrangeNodes" size="small" :title="$t('aiFlowMessages.arrangeNodes')">
					<el-icon><Grid /></el-icon>
				</el-button>
				<el-button @click="toggleMiniMap" size="small" :title="$t('aiFlowMessages.minimap')">
					<el-icon><PictureFilled /></el-icon>
				</el-button>
				<el-button @click="handleZoomIn" size="small" :title="$t('aiFlowMessages.zoomIn')">
					<el-icon><ZoomIn /></el-icon>
				</el-button>
				<el-button @click="handleZoomOut" size="small" :title="$t('aiFlowMessages.zoomOut')">
					<el-icon><ZoomOut /></el-icon>
				</el-button>
			</el-button-group>
		</div>

		<!-- 分隔线 -->
		<el-divider direction="vertical" class="!h-6 !mx-1" />

		<!-- 添加节点按钮 -->
		<el-popover
			v-model:visible="addNodePopoverVisible"
			placement="top"
			:width="520"
			trigger="click"
			:teleported="true"
			:show-arrow="false"
			popper-class="ai-flow-add-node-popper ai-flow-scope"
		>
			<template #reference>
				<el-button ref="addNodeBtn" type="primary" plain size="small" @click.stop>
					<el-icon class="mr-1"><Plus /></el-icon> {{ $t('aiFlowMessages.addNode') }}
				</el-button>
			</template>

			<NodeTypePicker
				ref="nodePicker"
				class="py-2"
				:allowed-types="allowedNodeTypes"
				:columns="2"
				max-height="520px"
				@select="handleSelectNodeType"
				@close="addNodePopoverVisible = false"
			/>
		</el-popover>

		<!-- 试运行按钮 -->
		<el-button type="success" size="small" @click="handleRun" :disabled="!canRun">
			<el-icon class="mr-1"><VideoPlay /></el-icon> {{ $t('aiFlowMessages.testRun') }}
		</el-button>
	</div>
</template>

<script>
import { useTimeoutFn } from '@vueuse/core';
import { Grid, PictureFilled, ZoomIn, ZoomOut, Plus, VideoPlay, ArrowDown, RefreshLeft, RefreshRight } from '@element-plus/icons-vue';
import NodeTypePicker from './components/NodeTypePicker.vue';
import { getAllowedNodeTypes } from './utils/nodeRules';

const isMacPlatform = typeof navigator !== 'undefined' && /Mac|iPhone|iPad/.test(navigator.platform);

export default {
	name: 'BottomToolbar',
	components: {
		Grid,
		PictureFilled,
		ZoomIn,
		ZoomOut,
		Plus,
		VideoPlay,
		ArrowDown,
		RefreshLeft,
		RefreshRight,
		NodeTypePicker,
	},
	inject: ['parent'],
	props: {
		zoom: {
			type: Number,
			default: 1,
		},
		minZoom: {
			type: Number,
			default: 0.1,
		},
		maxZoom: {
			type: Number,
			default: 3,
		},
		zoomStep: {
			type: Number,
			default: 0.1,
		},
		position: {
			type: Object,
			default: () => ({ x: 0, y: 0 }),
		},
		canRun: {
			type: Boolean,
			default: false,
		},
		showMiniMap: {
			type: Boolean,
			default: true,
		},
		canUndo: {
			type: Boolean,
			default: false,
		},
		canRedo: {
			type: Boolean,
			default: false,
		},
	},
	emits: ['update:zoom', 'update:position', 'update:showMiniMap', 'run', 'add-node', 'undo', 'redo'],
	created() {
		// useTimeoutFn 自动在组件卸载时清理
		const { start: startFitZoom } = useTimeoutFn(
			() => {
				this.calculateFitZoom();
			},
			100,
			{ immediate: false }
		);
		this._startFitZoom = startFitZoom;
	},
	data() {
		return {
			zoomPresets: [25, 50, 75, 100, 125, 150, 200],
			addNodePopoverVisible: false,
			arrangeAnimationFrame: 0,
			viewportAnimationFrame: 0,
		};
	},
	beforeUnmount() {
		cancelAnimationFrame(this.arrangeAnimationFrame);
		cancelAnimationFrame(this.viewportAnimationFrame);
	},
	computed: {
		zoomPercent() {
			return Math.round(this.zoom * 100);
		},
		allowedNodeTypes() {
			return getAllowedNodeTypes({ mode: 'free', nodes: this.parent?.nodes || [], connections: this.parent?.connections || [] });
		},
		undoTitle() {
			return `${this.$t('aiFlowMessages.undo')} (${isMacPlatform ? '⌘Z' : 'Ctrl+Z'})`;
		},
		redoTitle() {
			return `${this.$t('aiFlowMessages.redo')} (${isMacPlatform ? '⇧⌘Z' : 'Ctrl+Shift+Z'})`;
		},
	},
	watch: {
		addNodePopoverVisible(visible) {
			if (visible) {
				this.$nextTick(() => {
					this.$refs.nodePicker?.reset();
					this.$refs.nodePicker?.focus();
				});
			}
		},
	},
	methods: {
		// 选择预设缩放值
		handleZoomSelect(percent) {
			const newZoom = percent / 100;
			this.$emit('update:zoom', Math.max(this.minZoom, Math.min(this.maxZoom, newZoom)));
		},

		// 放大
		handleZoomIn() {
			const newZoom = Math.min(this.maxZoom, this.zoom + this.zoomStep);
			this.$emit('update:zoom', newZoom);
		},

		// 缩小
		handleZoomOut() {
			const newZoom = Math.max(this.minZoom, this.zoom - this.zoomStep);
			this.$emit('update:zoom', newZoom);
		},

		// 切换缩略图显示
		toggleMiniMap() {
			this.$emit('update:showMiniMap', !this.showMiniMap);
		},

		handleSelectNodeType(type) {
			this.$emit('add-node', type);
			this.addNodePopoverVisible = false;
		},

		// 试运行
		handleRun() {
			this.$emit('run');
		},

		/**
		 * 一键整理节点
		 * 按照工作流程图从左到右、从上到下的布局方式排列节点
		 */
		handleArrangeNodes() {
			if (!this.parent?.nodes?.length) return;
			cancelAnimationFrame(this.arrangeAnimationFrame);
			this.parent.recordHistory?.();

			const HORIZONTAL_GAP = 300;
			const VERTICAL_GAP = 250;
			const START_X = 200;
			const START_Y = 300;
			const visited = new Set();
			const levels = new Map();
			const positions = new Map();

			// 1. 找到所有起始节点（入度为0的节点）
			const startNodes = this.parent.nodes.filter((node) => !this.parent.connections.some((conn) => conn.targetId === node.id));

			// 2. 使用 BFS 计算每个节点的层级
			const queue = startNodes.map((node) => ({ node, level: 0 }));
			while (queue.length > 0) {
				const { node, level } = queue.shift();
				if (visited.has(node.id)) continue;

				visited.add(node.id);
				if (!levels.has(level)) {
					levels.set(level, []);
				}
				levels.get(level).push(node);

				// 获取当前节点的所有后继节点
				const nextNodes = this.parent.connections
					.filter((conn) => conn.sourceId === node.id)
					.map((conn) => this.parent.nodes.find((n) => n.id === conn.targetId))
					.filter(Boolean);

				nextNodes.forEach((nextNode) => {
					if (!visited.has(nextNode.id)) {
						queue.push({ node: nextNode, level: level + 1 });
					}
				});
			}

			// 3. 计算每个节点的新位置
			let maxNodesInLevel = 0;
			levels.forEach((nodes) => {
				maxNodesInLevel = Math.max(maxNodesInLevel, nodes.length);
			});

			// 4. 为每个层级的节点分配位置
			levels.forEach((nodes, level) => {
				const levelWidth = HORIZONTAL_GAP;
				const levelStartY = START_Y + (maxNodesInLevel * VERTICAL_GAP - nodes.length * VERTICAL_GAP) / 2;

				nodes.forEach((node, index) => {
					const x = START_X + level * levelWidth;
					const y = levelStartY + index * VERTICAL_GAP;
					positions.set(node.id, { x, y });
				});
			});

			// 5. 使用动画更新节点位置
			const duration = 500;
			const startTime = performance.now();
			const startPositions = new Map(this.parent.nodes.map((node) => [node.id, { x: node.x, y: node.y }]));

			const animate = (currentTime) => {
				const elapsed = currentTime - startTime;
				const progress = Math.min(elapsed / duration, 1);
				const easeProgress = this.easeInOutCubic(progress);

				this.parent.nodes.forEach((node) => {
					if (positions.has(node.id)) {
						const startPos = startPositions.get(node.id);
						const targetPos = positions.get(node.id);

						node.x = startPos.x + (targetPos.x - startPos.x) * easeProgress;
						node.y = startPos.y + (targetPos.y - startPos.y) * easeProgress;
					}
				});

				if (progress < 1) {
					this.arrangeAnimationFrame = requestAnimationFrame(animate);
				} else {
					this.arrangeAnimationFrame = 0;
					this.parent.jsPlumbInstance?.repaintEverything();
					// 等待连线重绘完成后再居中显示（useTimeoutFn 自动管理清理）
					this._startFitZoom();
				}
			};

			this.arrangeAnimationFrame = requestAnimationFrame(animate);
		},

		/**
		 * 缓动函数
		 */
		easeInOutCubic(t) {
			return t < 0.5 ? 4 * t * t * t : 1 - Math.pow(-2 * t + 2, 3) / 2;
		},

		/**
		 * 计算合适的缩放比例，使所有节点都在可视区域内
		 */
		calculateFitZoom() {
			if (!this.parent?.nodes?.length) return 1;
			cancelAnimationFrame(this.viewportAnimationFrame);

			const container = document.querySelector('.workflow-container');
			if (!container) return 1;

			let minX = Infinity;
			let minY = Infinity;
			let maxX = -Infinity;
			let maxY = -Infinity;

			this.parent.nodes.forEach((node) => {
				minX = Math.min(minX, node.x);
				minY = Math.min(minY, node.y);
				maxX = Math.max(maxX, node.x + 200);
				maxY = Math.max(maxY, node.y + 100);
			});

			const PADDING = 100;
			minX -= PADDING;
			minY -= PADDING;
			maxX += PADDING;
			maxY += PADDING;

			const contentWidth = maxX - minX;
			const contentHeight = maxY - minY;
			const containerWidth = container.clientWidth;
			const containerHeight = container.clientHeight;

			const scaleX = containerWidth / contentWidth;
			const scaleY = containerHeight / contentHeight;
			const scale = Math.min(scaleX, scaleY, 1);

			const centerX = (maxX + minX) / 2;
			const centerY = (maxY + minY) / 2;

			const translateX = containerWidth / 2 - centerX * scale;
			const translateY = containerHeight / 2 - centerY * scale;

			const duration = 500;
			const startTime = performance.now();
			const startZoom = this.zoom;
			const startPos = { ...this.position };
			const targetPos = {
				x: translateX,
				y: translateY,
			};

			const animateView = (currentTime) => {
				const elapsed = currentTime - startTime;
				const progress = Math.min(elapsed / duration, 1);
				const easeProgress = this.easeInOutCubic(progress);

				const currentZoom = startZoom + (scale - startZoom) * easeProgress;
				const currentX = startPos.x + (targetPos.x - startPos.x) * easeProgress;
				const currentY = startPos.y + (targetPos.y - startPos.y) * easeProgress;

				this.$emit('update:zoom', currentZoom);
				this.$emit('update:position', { x: currentX, y: currentY });

				if (progress < 1) {
					this.viewportAnimationFrame = requestAnimationFrame(animateView);
				} else {
					this.viewportAnimationFrame = 0;
				}
			};

			this.viewportAnimationFrame = requestAnimationFrame(animateView);
			return scale;
		},
	},
};
</script>

<style scoped>
:deep(.el-button-group .el-button) {
	border-radius: 0;
}
</style>

<style>
.ai-flow-add-node-popper {
	padding: 0 !important;
	border: 1px solid rgb(226 232 240);
	border-radius: 12px;
	box-shadow: 0 12px 30px rgba(15, 23, 42, 0.12);
}

[data-theme='dark'] .ai-flow-add-node-popper {
	color: #e5e7eb;
	background: #1f2937;
	border-color: #374151;
	box-shadow: 0 12px 30px rgba(0, 0, 0, 0.45);
}
</style>
