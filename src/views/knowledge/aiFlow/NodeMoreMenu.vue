<template>
	<div>
		<div v-if="visible && hasActions" class="more-menu" :style="menuStyle">
			<!-- 拷贝：开始节点只能有一个 -->
			<div class="menu-item" @click="copyNode" v-if="node.type !== 'start'">
				<span> {{ $t('aiFlowMessages.copy') }} </span>
			</div>

			<!-- 新增子节点 -->
			<div class="menu-item" @click="handleShowAddChild" v-if="canAddChild">
				<span> {{ $t('aiFlowMessages.addChildNode') }} </span>
				<el-icon class="arrow-icon"><ArrowRight /></el-icon>
			</div>

			<!-- 更换类型：开始节点不可更换 -->
			<div class="menu-item" @click="handleShowChangeType" v-if="node.type !== 'start'">
				<span> {{ $t('aiFlowMessages.changeType') }} </span>
				<el-icon class="arrow-icon"><ArrowRight /></el-icon>
			</div>

			<!-- 删除 -->
			<div class="menu-item" @click="deleteNode" v-if="node.type !== 'start'">
				<span> {{ $t('aiFlowMessages.delete') }} </span>
			</div>
		</div>

		<!-- 使用 NodeContextMenu 组件 - 更换类型 -->
		<NodeContextMenu
			v-model:visible="showChangeType"
			:position="changeTypeMenuPosition"
			:node="node"
			add-position="replace"
			@add="handleChangeType"
		/>

		<!-- 使用 NodeContextMenu 组件 - 新增子节点 -->
		<NodeContextMenu v-model:visible="showAddChild" :position="addChildMenuPosition" :node="node" add-position="right" @add="handleAddChild" />
	</div>
</template>

<script>
import NodeContextMenu from './NodeContextMenu.vue';
import { isBranchNodeType } from './nodes/nodeTypes.ts';
import { useEventListener } from '@vueuse/core';

export default {
	name: 'NodeMoreMenu',
	inject: ['parent'],
	components: {
		NodeContextMenu,
	},
	props: {
		visible: {
			type: Boolean,
			default: false,
		},
		position: {
			type: Object,
			default: () => ({ x: 0, y: 0 }),
		},
		node: {
			type: Object,
			default: null,
		},
	},
	emits: ['update:visible'],
	data() {
		return {
			showChangeType: false,
			changeTypeMenuPosition: { x: 0, y: 0 },
			showAddChild: false,
			addChildMenuPosition: { x: 0, y: 0 },
			stopClickOutside: null,
		};
	},
	computed: {
		menuStyle() {
			return {
				left: `${this.position.x}px`,
				top: `${this.position.y}px`,
			};
		},

		// 开始节点只保留"新增子节点"；已有下游时没有可用操作，不弹出空菜单
		hasActions() {
			return Boolean(this.node) && (this.node.type !== 'start' || this.canAddChild);
		},

		// 判断是否可以添加子节点
		canAddChild() {
			if (!this.node || !this.parent) return false;

			// 结束节点不能添加子节点
			if (this.node.type === 'end') {
				return false;
			}

			// 获取当前节点已有的连接数量
			const existingConnections = this.parent.connections?.filter((conn) => conn.sourceId === this.node.id) || [];

			// 如果是分支节点（switch 或 question），可以添加子节点
			if (isBranchNodeType(this.node.type)) {
				return true;
			}

			// 如果不是分支节点且已经有连接，则不能添加子节点
			if (existingConnections.length > 0) {
				return false;
			}

			return true;
		},
	},
	methods: {
		// 复制节点
		copyNode() {
			if (!this.node) return;

			this.parent.duplicateNode(this.node);

			// 关闭菜单
			this.$emit('update:visible', false);
		},

		// 删除节点（可撤销）
		deleteNode() {
			if (!this.node) return;
			this.parent.removeNode(this.node);
			this.$emit('update:visible', false);
		},

		// 更换节点类型（可撤销，只列出保持连线合法的类型）
		changeNodeType(newType) {
			if (!this.node || !newType) return;
			this.parent.replaceNodeType(this.node, newType);
			this.$emit('update:visible', false);
			this.showChangeType = false;
		},

		handleShowChangeType(event) {
			// 计算子菜单位置，在父菜单右侧显示
			const menuEl = this.$el.querySelector('.more-menu');
			if (menuEl) {
				const rect = menuEl.getBoundingClientRect();
				// 检查右侧空间是否足够
				const rightSpace = window.innerWidth - rect.right;
				const leftSpace = rect.left;

				// 如果右侧空间不足，且左侧空间足够，则显示在左侧
				if (rightSpace < 200 && leftSpace > 200) {
					this.changeTypeMenuPosition = {
						x: rect.left - 5, // 左侧偏移5px
						y: rect.top,
					};
				} else {
					this.changeTypeMenuPosition = {
						x: rect.right + 5, // 右侧偏移5px
						y: rect.top,
					};
				}
			}
			this.showChangeType = true;
			// 阻止事件冒泡，防止触发外部点击事件
			event?.stopPropagation();
		},

		handleChangeType(type) {
			this.changeNodeType(type);
		},

		// 显示新增子节点菜单
		handleShowAddChild(event) {
			// 计算子菜单位置，在父菜单右侧显示
			const menuEl = this.$el.querySelector('.more-menu');
			if (menuEl) {
				const rect = menuEl.getBoundingClientRect();
				// 检查右侧空间是否足够
				const rightSpace = window.innerWidth - rect.right;
				const leftSpace = rect.left;

				// 如果右侧空间不足，且左侧空间足够，则显示在左侧
				if (rightSpace < 200 && leftSpace > 200) {
					this.addChildMenuPosition = {
						x: rect.left - 5, // 左侧偏移5px
						y: rect.top,
					};
				} else {
					this.addChildMenuPosition = {
						x: rect.right + 5, // 右侧偏移5px
						y: rect.top,
					};
				}
			}
			this.showAddChild = true;
			// 阻止事件冒泡，防止触发外部点击事件
			event?.stopPropagation();
		},

		// 处理新增子节点
		handleAddChild(type) {
			if (!this.node || !this.parent || typeof this.parent.addNode !== 'function') return;

			// 模拟右键添加节点的流程
			this.parent.contextMenuNode = this.node;
			this.parent.contextMenuAddPosition = 'right';
			this.parent.contextMenuPortIndex = this.parent.firstFreePort?.(this.node) ?? 0;

			// 调用父组件的 addNode 方法
			this.parent.addNode(type);

			// 关闭菜单
			this.$emit('update:visible', false);
			this.showAddChild = false;
		},
	},
	mounted() {
		this.stopClickOutside = useEventListener(document, 'click', (e) => {
			if (!this.$el.contains(e.target)) {
				this.$emit('update:visible', false);
				this.showChangeType = false;
				this.showAddChild = false;
			}
		});
	},
	beforeUnmount() {
		this.stopClickOutside?.();
	},
};
</script>

<style scoped>
.more-menu {
	opacity: 0.9;
	position: fixed;
	background: white;
	border-radius: 10px;
	box-shadow: 0 2px 8px rgba(0, 0, 0, 0.15);
	padding: 4px 0;
	min-width: 160px;
	z-index: 1000;
}

.menu-item {
	padding: 8px 16px;
	display: flex;
	align-items: center;
	justify-content: space-between;
	cursor: pointer;
	font-size: 13px;
	color: rgb(71 84 103 / 1);
	transition: all 0.2s;
	position: relative;
}

.menu-item:hover {
	background-color: #f5f5f5;
}

.arrow-icon {
	font-size: 12px;
	color: #909399;
}
</style>
