<template>
	<div
		v-if="visible"
		:style="menuStyle"
		class="fixed bg-white dark:bg-gray-800 rounded-lg shadow-lg border border-slate-200 dark:border-gray-700 py-2 w-[240px] z-[1000] animate-[menuFadeIn_0.15s_ease-out] overflow-hidden flex flex-col"
	>
		<!-- 禁用状态提示 -->
		<div
			v-if="!canAddRight && addPosition === 'right'"
			class="flex items-center gap-2 px-4 py-3 text-sm bg-slate-50 text-slate-500 dark:bg-gray-700 dark:text-gray-300"
		>
			<el-icon class="w-4 h-4"><WarningFilled /></el-icon>
			<span> {{ $t('aiFlowMessages.thisNodeAlreadyHasAChildNode') }} </span>
		</div>

		<NodeTypePicker v-else ref="picker" :allowed-types="allowedTypes" :max-height="listMaxHeight" @select="handleAddNode" @close="close" />
	</div>
</template>

<script>
import { isBranchNodeType } from './nodes/nodeTypes.ts';
import { getAllowedNodeTypes } from './utils/nodeRules';
import NodeTypePicker from './components/NodeTypePicker.vue';
import { WarningFilled } from '@element-plus/icons-vue';
import { useEventListener } from '@vueuse/core';

const MENU_ADD_MODES = ['right', 'left', 'middle', 'replace'];

export default {
	name: 'NodeContextMenu',
	emits: ['add', 'update:visible'],
	components: {
		WarningFilled,
		NodeTypePicker,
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
		addPosition: {
			type: String,
			default: '',
		},
		portIndex: {
			type: Number,
			default: 0,
		},
	},
	inject: ['parent'],
	data() {
		return {
			stopClickOutside: null,
		};
	},
	computed: {
		menuLayout() {
			const viewportHeight = window.innerHeight;
			const viewportWidth = window.innerWidth;
			const menuMinHeight = 260; // 菜单最小高度
			const menuWidth = 240; // 菜单宽度
			const padding = 16; // 距离视口边缘的安全距离

			let top = this.position.y;
			let left = this.position.x;
			let maxHeight = viewportHeight - top - padding;

			// 如果剩余空间不足，向上显示
			if (maxHeight < menuMinHeight) {
				top = Math.max(padding, this.position.y - menuMinHeight);
				maxHeight = viewportHeight - top - padding;
			}

			if (left + menuWidth > viewportWidth - padding) {
				left = viewportWidth - menuWidth - padding;
			}

			maxHeight = Math.min(maxHeight, viewportHeight - 2 * padding, 480);
			return { top, left, maxHeight };
		},
		menuStyle() {
			return {
				left: `${this.menuLayout.left}px`,
				top: `${this.menuLayout.top}px`,
				maxHeight: `${this.menuLayout.maxHeight}px`,
			};
		},
		listMaxHeight() {
			// 扣除搜索框与上下内边距
			return `${Math.max(120, this.menuLayout.maxHeight - 64)}px`;
		},
		// 检查是否可以向右添加节点
		canAddRight() {
			if (this.addPosition !== 'right' || !this.node || !this.parent) {
				return true;
			}

			const existingConnections = this.parent.connections?.filter((conn) => conn.sourceId === this.node.id) || [];

			// 如果不是分支节点且已经有连接，则不能向右添加
			if (!isBranchNodeType(this.node.type) && existingConnections.length > 0) {
				return false;
			}

			return true;
		},
		allowedTypes() {
			return getAllowedNodeTypes({
				mode: MENU_ADD_MODES.includes(this.addPosition) ? this.addPosition : 'free',
				node: this.node,
				nodes: this.parent?.nodes || [],
				connections: this.parent?.connections || [],
			});
		},
	},
	watch: {
		visible: {
			immediate: true,
			handler(visible) {
				if (!visible) return;
				this.$nextTick(() => {
					this.$refs.picker?.reset();
					this.$refs.picker?.focus();
				});
			},
		},
	},
	methods: {
		handleAddNode(type) {
			this.$emit('add', type);
			this.close();
		},
		close() {
			this.$emit('update:visible', false);
		},
		handleClickOutside(e) {
			if (this.visible && this.$el && !this.$el.contains?.(e.target)) {
				this.close();
			}
		},
	},
	mounted() {
		this.stopClickOutside = useEventListener(document, 'click', this.handleClickOutside);
	},
	beforeUnmount() {
		this.stopClickOutside?.();
	},
};
</script>

<style scoped>
@keyframes menuFadeIn {
	from {
		opacity: 0;
		transform: scale(0.95);
	}
	to {
		opacity: 1;
		transform: scale(1);
	}
}

/* 自定义滚动条 */
.scrollbar-thin::-webkit-scrollbar {
	width: 6px;
}
.scrollbar-thin::-webkit-scrollbar-track {
	background: transparent;
}
.scrollbar-thin::-webkit-scrollbar-thumb {
	background-color: #d1d5db;
	border-radius: 3px;
}
.scrollbar-thin::-webkit-scrollbar-thumb:hover {
	background-color: #9ca3af;
}
</style>
