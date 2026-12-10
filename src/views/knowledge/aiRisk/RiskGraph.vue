<template>
	<section ref="viewport" class="risk-canvas" :aria-label="t('aiRiskUi.chatRiskControlFlow')" @wheel.ctrl.prevent="onWheel">
		<div v-if="!enabled" class="paused-notice">
			<el-icon><Warning /></el-icon>{{ t('aiRiskUi.riskControlIsPausedYouCanStillEditThe') }}
		</div>
		<div class="graph-stage" :style="{ width: `${GRAPH_WIDTH * zoom}px`, height: `${GRAPH_HEIGHT * zoom}px` }">
			<div ref="canvas" class="graph-content" :style="{ transform: `scale(${zoom})` }">
				<button
					v-for="node in nodes"
					:id="`risk-${node.id}`"
					:key="node.id"
					type="button"
					class="risk-node"
					:class="{
						'is-selected': selected === node.id,
						'is-paused': (!enabled && !['request', 'allow'].includes(node.id)) || (node.id === 'sensitive' && !sensitiveEnabled),
						'is-traced': trace.includes(node.id),
						'is-blocked': blockedNode === node.id,
						'is-end': node.id === 'allow',
					}"
					:style="{ left: `${node.x}px`, top: `${node.y}px` }"
					:aria-label="node.title"
					:aria-pressed="selected === node.id"
					@click="emit('select', node.id)"
				>
					<el-icon class="node-icon" :style="{ backgroundColor: node.color }"><component :is="node.icon" /></el-icon>
					<span>{{ node.title }}</span>
				</button>
			</div>
		</div>
		<div class="canvas-footer">
			<div class="zoom-controls" :aria-label="t('aiRiskUi.canvasZoom')">
				<el-button text :icon="Minus" :aria-label="t('aiRiskUi.zoomOut')" :disabled="zoom <= 0.45" @click="changeZoom(-0.1)" />
				<span class="zoom-value">{{ Math.round(zoom * 100) }}%</span>
				<el-button text :icon="Plus" :aria-label="t('aiRiskUi.zoomIn')" :disabled="zoom >= 1.5" @click="changeZoom(0.1)" />
				<span class="toolbar-divider"></span>
				<el-button text :icon="FullScreen" @click="fit">{{ t('aiRiskUi.fitCanvas') }}</el-button>
			</div>
			<p class="canvas-caption">
				<span>{{ t('aiRiskUi.forRequestsOutsideTheAllowlistASensitiveWordOr') }}</span
				>{{ t('aiRiskUi.returnsTheBlockMessage') }}
			</p>
		</div>
	</section>
</template>

<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t, locale } = useI18n();

import { ref, watch, nextTick, onMounted, onBeforeUnmount } from 'vue';
import { useResizeObserver } from '@vueuse/core';
import { jsPlumb } from 'jsplumb';
import { ChatDotRound, DocumentChecked, UserFilled, User, Connection, Place, Check, Plus, Minus, FullScreen, Warning } from '@element-plus/icons-vue';
import type { RiskNodeId } from '/@/types/knowledge/chatRisk';

const props = defineProps<{
	selected: RiskNodeId | null;
	enabled: boolean;
	sensitiveEnabled: boolean;
	dark: boolean;
	trace: RiskNodeId[];
	blockedNode?: RiskNodeId;
}>();
const emit = defineEmits<{ select: [id: RiskNodeId] }>();
const GRAPH_WIDTH = 1050;
const GRAPH_HEIGHT = 320;
const nodes = [
	{
		id: 'request',
		get title() {
			return t('aiRiskUi.incomingRequest');
		},
		icon: ChatDotRound,
		color: '#3b82f6',
		x: 8,
		y: 156,
	},
	{
		id: 'whitelist',
		get title() {
			return t('aiRiskUi.allowlistCheck');
		},
		icon: UserFilled,
		color: '#8b5cf6',
		x: 184,
		y: 156,
	},
	{
		id: 'sensitive',
		get title() {
			return t('aiRiskUi.sensitiveWordCheck');
		},
		icon: DocumentChecked,
		color: '#3b82f6',
		x: 360,
		y: 156,
	},
	{
		id: 'source',
		get title() {
			return t('aiRiskUi.internalOrExternal');
		},
		icon: Connection,
		color: '#f97316',
		x: 536,
		y: 156,
	},
	{
		id: 'user',
		get title() {
			return t('aiRiskUi.userCount');
		},
		icon: User,
		color: '#3b82f6',
		x: 714,
		y: 94,
	},
	{
		id: 'ip',
		get title() {
			return t('aiRiskUi.ipCount');
		},
		icon: Place,
		color: '#14b8a6',
		x: 714,
		y: 220,
	},
	{
		id: 'allow',
		get title() {
			return t('aiRiskUi.allowCall');
		},
		icon: Check,
		color: '#34bf95',
		x: 898,
		y: 156,
	},
] as const;

const edges: { from: RiskNodeId; to: RiskNodeId; label?: string; bypass?: boolean }[] = [
	{ from: 'request', to: 'whitelist' },
	{
		from: 'whitelist',
		to: 'sensitive',
		get label() {
			return t('aiRiskUi.no');
		},
	},
	{ from: 'sensitive', to: 'source' },
	{
		from: 'whitelist',
		to: 'allow',
		get label() {
			return t('aiRiskUi.yes');
		},
		bypass: true,
	},
	{
		from: 'source',
		to: 'user',
		get label() {
			return t('aiRiskUi.internal');
		},
	},
	{
		from: 'source',
		to: 'ip',
		get label() {
			return t('aiRiskUi.external');
		},
	},
	{ from: 'user', to: 'allow' },
	{ from: 'ip', to: 'allow' },
];
const viewport = ref<HTMLElement>();
const canvas = ref<HTMLElement>();
const zoom = ref(1);
let instance: ReturnType<typeof jsPlumb.getInstance> | undefined;

function fit() {
	if (!viewport.value) return;
	zoom.value = Math.max(0.45, Math.min(1, (viewport.value.clientWidth - 40) / GRAPH_WIDTH));
}

function changeZoom(delta: number) {
	zoom.value = Math.max(0.45, Math.min(1.5, Number((zoom.value + delta).toFixed(2))));
}

function onWheel(event: WheelEvent) {
	changeZoom(event.deltaY < 0 ? 0.05 : -0.05);
}

async function draw() {
	await nextTick();
	if (!instance || !canvas.value) return;
	instance.reset();
	instance.setContainer(canvas.value);
	instance.setZoom(zoom.value);
	for (const edge of edges) {
		const fromIndex = props.trace.indexOf(edge.from);
		const active = fromIndex >= 0 && props.trace[fromIndex + 1] === edge.to;
		const color = !props.enabled ? (props.dark ? '#445365' : '#ccd7e4') : active ? '#2563eb' : props.dark ? '#8b9db2' : '#8297b1';
		instance.connect({
			source: `risk-${edge.from}`,
			target: `risk-${edge.to}`,
			anchors: edge.bypass ? ['Top', 'Top'] : ['Right', 'Left'],
			endpoint: 'Blank',
			connector: edge.bypass
				? ['Flowchart', { stub: [110, 110], cornerRadius: 12, alwaysRespectStubs: true }]
				: ['Flowchart', { stub: [10, 10], cornerRadius: 10 }],
			paintStyle: { stroke: color, strokeWidth: active ? 2.4 : 1.4 },
			detachable: false,
			overlays: [
				['Arrow', { location: 1, width: 8, length: 8, foldback: 1 }],
				...(edge.label ? [['Label', { label: edge.label, location: 0.5, cssClass: 'risk-edge-label' }] as ['Label', object]] : []),
			],
		});
	}
	instance.repaintEverything();
}

onMounted(() => {
	fit();
	if (canvas.value) instance = jsPlumb.getInstance({ Container: canvas.value, ConnectionsDetachable: false });
	draw();
});
useResizeObserver(viewport, fit);
watch(zoom, async () => {
	await nextTick();
	instance?.setZoom(zoom.value, true);
});
watch(() => [props.enabled, props.dark, props.trace, locale.value], draw, { deep: true });
onBeforeUnmount(() => instance?.reset());
</script>

<style scoped lang="scss">
.risk-canvas {
	position: relative;
	flex: 1;
	min-height: 430px;
	min-width: 0;
	overflow: auto;
	background-color: var(--risk-canvas);
	background-image: radial-gradient(var(--risk-dot) 0.8px, transparent 0.8px);
	background-size: 22px 22px;
}
.graph-stage {
	position: relative;
	margin: 0 auto;
	top: 39%;
	transform: translateY(-50%);
}
.graph-content {
	position: relative;
	width: 1050px;
	height: 320px;
	transform-origin: top left;
}
.risk-node {
	position: absolute;
	z-index: 2;
	width: 144px;
	height: 62px;
	display: flex;
	align-items: center;
	justify-content: flex-start;
	gap: 12px;
	padding: 12px;
	border: 1px solid var(--risk-node-border);
	border-radius: 8px;
	background: var(--risk-surface);
	color: var(--risk-text);
	font-size: 15px;
	font-weight: 600;
	white-space: nowrap;
	cursor: pointer;
	transition: border-color 0.15s, box-shadow 0.15s, opacity 0.15s;
	&:hover {
		border-color: #3b82f6;
		box-shadow: 0 2px 8px #2563eb14;
	}
	&:focus-visible {
		outline: 3px solid #60a5fa;
		outline-offset: 4px;
	}
	&.is-selected {
		border: 2px solid #1677ff;
		padding: 11px;
		background: var(--risk-selected);
		box-shadow: 0 0 0 3px #3b82f610;
	}
	&.is-end {
		border-color: #a4e5d0;
		background: var(--risk-success-bg);
	}
	&.is-paused {
		opacity: 0.5;
	}
	&.is-traced {
		border-color: #3b82f6;
	}
	&.is-blocked {
		border-color: #ef4444;
		box-shadow: 0 0 0 3px #ef444414;
	}
}
.node-icon {
	width: 32px;
	height: 32px;
	flex-shrink: 0;
	border-radius: 5px;
	color: #fff;
	font-size: 21px;
}
.risk-canvas :deep(.jtk-connector) {
	z-index: 1;
}
.risk-canvas :deep(.risk-edge-label) {
	background: var(--risk-canvas);
	padding: 2px 4px;
	color: var(--risk-text);
	font-size: 12px;
	transform: translateY(-17px);
	z-index: 3;
}
.canvas-footer {
	position: sticky;
	top: calc(100% - 94px);
	left: 0;
	display: flex;
	align-items: center;
	gap: 26px;
	padding: 16px 20px;
	width: 100%;
	box-sizing: border-box;
	pointer-events: none;
}
.zoom-controls {
	display: flex;
	align-items: center;
	gap: 1px;
	border: 1px solid var(--risk-border);
	border-radius: 8px;
	padding: 4px 7px;
	background: var(--risk-surface);
	box-shadow: 0 2px 6px #182b4510;
	white-space: nowrap;
	pointer-events: auto;
}
.zoom-controls .el-button {
	margin: 0;
	padding: 8px;
	color: var(--risk-text);
}
.zoom-value {
	min-width: 42px;
	text-align: center;
	font-size: 13px;
	font-variant-numeric: tabular-nums;
}
.toolbar-divider {
	height: 20px;
	width: 1px;
	background: var(--risk-border);
	margin: 0 5px;
}
.canvas-caption {
	font-size: 12px;
	color: var(--risk-muted);
	margin: 0;
	line-height: 1.6;
	span {
		color: #ef5962;
	}
}
.paused-notice {
	position: absolute;
	top: 20px;
	left: 24px;
	display: flex;
	align-items: center;
	gap: 8px;
	color: var(--risk-muted);
	font-size: 13px;
}
@media (max-width: 1250px) {
	.canvas-footer {
		gap: 12px;
	}
	.canvas-caption {
		max-width: 175px;
	}
}
@media (max-width: 850px) {
	.canvas-caption {
		display: none;
	}
	.graph-stage {
		margin-left: 20px;
	}
}
</style>
