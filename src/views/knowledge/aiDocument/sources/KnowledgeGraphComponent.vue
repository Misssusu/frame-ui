<template>
	<div class="flex flex-col w-full h-full bg-white dark:bg-slate-900">
		<div class="flex items-center justify-between px-5 py-4 border-b border-gray-200 dark:border-gray-700 bg-gray-50 dark:bg-slate-800">
			<h3 class="m-0 text-lg font-semibold text-gray-800 dark:text-white">{{ t('knowledgeGraph.title') }}</h3>
			<div class="flex flex-col gap-1 md:flex-row md:gap-2">
				<el-button-group>
					<el-button size="small" @click="resetGraph" class="!border-gray-300 hover:!border-blue-400">
						<el-icon><Refresh /></el-icon>
						{{ t('knowledgeGraph.reset') }}
					</el-button>
					<el-button size="small" @click="centerGraph" class="!border-gray-300 hover:!border-blue-400">
						<el-icon><Aim /></el-icon>
						{{ t('knowledgeGraph.center') }}
					</el-button>
					<el-button size="small" @click="exportGraph" class="!border-gray-300 hover:!border-blue-400">
						<el-icon><Download /></el-icon>
						{{ t('knowledgeGraph.export') }}
					</el-button>
				</el-button-group>
			</div>
		</div>

		<div class="flex gap-5 px-5 py-3 border-b border-gray-200 bg-gray-25 dark:bg-slate-750 dark:border-gray-700" v-if="graphStats">
			<div class="flex items-center gap-2">
				<span class="text-sm text-gray-500 dark:text-gray-400">{{ t('knowledgeGraph.nodes') }}:</span>
				<span class="text-base font-semibold text-blue-500 dark:text-blue-400">{{ graphStats.nodeCount }}</span>
			</div>
			<div class="flex items-center gap-2">
				<span class="text-sm text-gray-500 dark:text-gray-400">{{ t('knowledgeGraph.relationships') }}:</span>
				<span class="text-base font-semibold text-blue-500 dark:text-blue-400">{{ graphStats.linkCount }}</span>
			</div>
		</div>

		<div
			ref="graphContainer"
			class="relative flex-1 w-full h-full overflow-hidden border border-gray-200 rounded min-h-96 bg-gray-50 dark:bg-slate-800 dark:border-gray-700"
			v-loading="loading"
			:element-loading-text="t('knowledgeGraph.loading')"
		></div>

		<!-- 节点详情弹窗 -->
		<el-dialog
			v-model="nodeDetailVisible"
			:title="t('knowledgeGraph.nodeDetail') + ' ID: ' + selectedNode?.id"
			width="700px"
			:append-to-body="true"
			:z-index="10000"
		>
			<div v-loading="nodeDetailLoading" class="py-3">
				<!-- 基本节点信息 -->
				<div v-if="selectedNode" class="mb-6">
					<div class="mb-4 leading-relaxed" v-if="selectedNode.labels && selectedNode.labels.length">
						<strong class="mr-2 text-gray-800 dark:text-white">{{ t('knowledgeGraph.labels') }}:</strong>
						<el-tag v-for="label in selectedNode.labels" :key="label" size="small" class="ml-1">{{ label }}</el-tag>
					</div>
				</div>

				<!-- API获取的详细信息 -->
				<div v-if="nodeDetailData" class="space-y-4">
					<!-- Labels -->
					<div class="mb-4 leading-relaxed" v-if="nodeDetailData.labels && nodeDetailData.labels.length">
						<strong class="mr-2 text-gray-800 dark:text-white">{{ t('knowledgeGraph.labels') }}:</strong>
						<el-tag v-for="label in nodeDetailData.labels" :key="label" size="small" class="ml-1" type="success">{{ label }}</el-tag>
					</div>

					<!-- Properties -->
					<div v-if="nodeDetailData.properties" class="mb-4">
						<strong class="block mb-2 mr-2 text-gray-800 dark:text-white">{{ t('knowledgeGraph.properties') }}:</strong>
						<div class="p-4 border border-gray-200 rounded-md bg-gray-50 dark:bg-gray-800 dark:border-gray-600">
							<div v-for="(value, key) in nodeDetailData.properties" :key="key" class="mb-3 last:mb-0">
								<div class="flex flex-col gap-1 sm:flex-row sm:items-start sm:gap-3">
									<span class="text-sm font-medium text-gray-500 dark:text-gray-400 min-w-32">{{ key }}:</span>
									<div class="flex-1">
										<!-- 特殊处理文本内容 -->
										<div
											v-if="String(key) === 'text'"
											class="p-3 overflow-y-auto text-sm leading-relaxed text-gray-800 bg-white border border-gray-200 rounded dark:text-white dark:bg-gray-700 dark:border-gray-500 max-h-40"
										>
											{{ value }}
										</div>
										<!-- 普通属性 -->
										<span v-else class="text-sm text-gray-800 break-all dark:text-white">{{ value }}</span>
									</div>
								</div>
							</div>
						</div>
					</div>
				</div>

				<!-- 无数据提示 -->
				<div v-else-if="!nodeDetailLoading" class="py-8 text-center text-gray-500 dark:text-gray-400">
					<el-icon class="mb-2 text-2xl"><Warning /></el-icon>
					<p>{{ t('knowledgeGraph.noDetailData') }}</p>
				</div>
			</div>
		</el-dialog>
	</div>
</template>

<script setup lang="ts">
import { useI18n } from 'vue-i18n';
import { whenever, useElementSize, useMutationObserver, useMediaQuery, useThrottleFn, useTimeoutFn } from '@vueuse/core';
import { Refresh, Aim, Download, Warning } from '@element-plus/icons-vue';
import * as d3 from 'd3';
import { getNodeText } from '/@/api/knowledge/aiDocument';
import { createMockNodeDetail, type GraphNode, type GraphLink, type GraphData } from './simpleData';
import { useGraphMock, createColorScale, getNodesBounds, calculateCenterTransform, getNodeDisplayText, GRAPH_CONFIG } from './useGraphConfig';

const props = defineProps<{
	data: GraphData | null;
	loading?: boolean;
}>();

const emit = defineEmits<{
	nodeClick: [node: GraphNode];
	linkClick: [link: GraphLink];
}>();

const { t, locale } = useI18n();
const { isMockEnabled } = useGraphMock();

const graphContainer = ref<HTMLElement>();
const nodeDetailVisible = ref(false);
const selectedNode = ref<GraphNode | null>(null);
const nodeDetailData = ref<any>(null);
const nodeDetailLoading = ref(false);

// 获取节点详情数据
const fetchNodeDetail = async (node: GraphNode) => {
	const nodeId = node.id;
	const datasetId = node.properties?.datasetId;

	try {
		nodeDetailLoading.value = true;

		// 如果启用了 Mock 数据
		if (isMockEnabled.value) {
			await new Promise((resolve) => setTimeout(resolve, GRAPH_CONFIG.DELAYS.MOCK_API));
			nodeDetailData.value = createMockNodeDetail(nodeId);
			return;
		}

		// 检查必要参数
		if (!nodeId || !datasetId) {
			nodeDetailData.value = null;
			return;
		}

		// 调用真实 API
		const response = await getNodeText(datasetId, nodeId);
		nodeDetailData.value = response.data || null;
	} catch (error) {
		// 静默处理错误
		nodeDetailData.value = null;
	} finally {
		nodeDetailLoading.value = false;
	}
};

const graphStats = computed(() => {
	if (!props.data) return null;
	return {
		nodeCount: props.data.nodes.length,
		linkCount: props.data.links.length,
	};
});

let svg: d3.Selection<SVGSVGElement, unknown, null, undefined>;
let simulation: d3.Simulation<GraphNode, GraphLink>;
let zoom: d3.ZoomBehavior<SVGSVGElement, unknown>;
let g: d3.Selection<SVGGElement, unknown, null, undefined>;

// 使用 VueUse 监听容器尺寸
const { width, height } = useElementSize(graphContainer);

// 响应式媒体查询
const isMobile = useMediaQuery('(max-width: 768px)');

// 颜色配置
const colors = createColorScale();

// 检查是否为深色模式
const isDarkMode = () => document.documentElement.classList.contains('dark');

// 统一更新图谱样式（深色模式 + 响应式）
const updateGraphStyles = useThrottleFn(() => {
	if (!svg) return;

	const dark = isDarkMode();
	const mobile = isMobile.value;
	const nodeRadius = mobile ? GRAPH_CONFIG.NODE.MOBILE_RADIUS : GRAPH_CONFIG.NODE.RADIUS;
	const fontSize = mobile ? GRAPH_CONFIG.TEXT.MOBILE_FONT_SIZE : GRAPH_CONFIG.TEXT.FONT_SIZE;

	// 更新 SVG 背景
	svg.style('background', dark ? '#1f2937' : '#f9fafb');

	// 更新连线样式
	svg.selectAll('.link').attr('stroke', dark ? '#6b7280' : '#9ca3af');

	// 更新连线标签样式
	svg
		.selectAll('.link-label')
		.attr('fill', dark ? '#9ca3af' : '#4b5563')
		.attr('font-size', fontSize)
		.style('text-shadow', dark ? '1px 1px 2px rgba(0, 0, 0, 0.8)' : '1px 1px 2px rgba(255, 255, 255, 0.8)');

	// 更新节点大小
	svg.selectAll('.node').attr('r', nodeRadius);

	// 更新节点标签字体大小
	svg.selectAll('.node-label').attr('font-size', fontSize);
}, 100);

// 初始化 SVG 容器
const initSvgContainer = (container: HTMLElement) => {
	// 清空之前的图形
	d3.select(container).selectAll('*').remove();

	const svgWidth = width.value || GRAPH_CONFIG.DEFAULT.WIDTH;
	const svgHeight = height.value || GRAPH_CONFIG.DEFAULT.HEIGHT;

	// 创建 SVG
	svg = d3
		.select(container)
		.append('svg')
		.attr('width', svgWidth)
		.attr('height', svgHeight)
		.attr('viewBox', `0 0 ${svgWidth} ${svgHeight}`)
		.style('background', isDarkMode() ? '#1f2937' : '#f9fafb');

	// 创建缩放行为
	zoom = d3.zoom<SVGSVGElement, unknown>().scaleExtent(GRAPH_CONFIG.ZOOM.SCALE_EXTENT).on('zoom', handleZoom);

	svg.call(zoom);

	// 创建容器组
	g = svg.append('g').attr('class', 'graph-group');

	// 创建箭头标记
	svg
		.append('defs')
		.selectAll('marker')
		.data(['end'])
		.enter()
		.append('marker')
		.attr('id', 'arrowhead')
		.attr('viewBox', '0 -5 10 10')
		.attr('refX', 30)
		.attr('refY', 0)
		.attr('orient', 'auto')
		.attr('markerWidth', 6)
		.attr('markerHeight', 6)
		.append('path')
		.attr('d', 'M0,-5L10,0L0,5')
		.attr('fill', '#6b7280');
};

// 创建力导向仿真
const createForceSimulation = (graphData: GraphData) => {
	const svgWidth = width.value || GRAPH_CONFIG.DEFAULT.WIDTH;
	const svgHeight = height.value || GRAPH_CONFIG.DEFAULT.HEIGHT;

	simulation = d3
		.forceSimulation<GraphNode>(graphData.nodes)
		.force(
			'link',
			d3
				.forceLink<GraphNode, GraphLink>(graphData.links)
				.id((d) => d.id)
				.distance(GRAPH_CONFIG.FORCE.LINK_DISTANCE)
				.strength(GRAPH_CONFIG.FORCE.LINK_STRENGTH)
		)
		.force('charge', d3.forceManyBody().strength(GRAPH_CONFIG.FORCE.CHARGE_STRENGTH))
		.force('center', d3.forceCenter(svgWidth / 2, svgHeight / 2))
		.force('collision', d3.forceCollide().radius(GRAPH_CONFIG.FORCE.COLLISION_RADIUS))
		.force('x', d3.forceX(svgWidth / 2).strength(GRAPH_CONFIG.FORCE.CENTER_STRENGTH))
		.force('y', d3.forceY(svgHeight / 2).strength(GRAPH_CONFIG.FORCE.CENTER_STRENGTH))
		.alpha(GRAPH_CONFIG.FORCE.ALPHA)
		.alphaDecay(GRAPH_CONFIG.FORCE.ALPHA_DECAY);

	return simulation;
};

// 渲染连线
const renderLinks = (graphData: GraphData) => {
	const linkGroup = g.append('g').attr('class', 'links').selectAll('g').data(graphData.links).enter().append('g').attr('class', 'link-group');

	const dark = isDarkMode();

	// 连线路径
	const links = linkGroup
		.append('line')
		.attr('class', 'link')
		.attr('stroke', dark ? '#6b7280' : '#9ca3af')
		.attr('stroke-opacity', 0.8)
		.attr('stroke-width', 2)
		.attr('marker-end', 'url(#arrowhead)')
		.style('cursor', 'pointer')
		.style('transition', 'all 0.2s ease')
		.on('click', (event, d) => {
			event.stopPropagation();
			emit('linkClick', d);
		})
		.on('mouseover', function () {
			d3.select(this).attr('stroke', '#3b82f6').attr('stroke-width', 3);
		})
		.on('mouseout', function () {
			d3.select(this)
				.attr('stroke', dark ? '#6b7280' : '#9ca3af')
				.attr('stroke-width', 2);
		});

	// 连线标签
	const linkLabels = linkGroup
		.append('text')
		.attr('class', 'link-label')
		.attr('font-family', 'system-ui, -apple-system, sans-serif')
		.attr('font-size', GRAPH_CONFIG.TEXT.FONT_SIZE)
		.attr('font-weight', '500')
		.attr('fill', dark ? '#9ca3af' : '#4b5563')
		.attr('text-anchor', 'middle')
		.attr('pointer-events', 'none')
		.attr('dy', GRAPH_CONFIG.TEXT.LINK_LABEL_OFFSET)
		.style('text-shadow', dark ? '1px 1px 2px rgba(0, 0, 0, 0.8)' : '1px 1px 2px rgba(255, 255, 255, 0.8)')
		.text((d) => d.type || t('knowledgeAiDocument.relationship'));

	return { links, linkLabels };
};

// 渲染节点
const renderNodes = (graphData: GraphData) => {
	const nodeGroup = g
		.append('g')
		.attr('class', 'nodes')
		.selectAll('g')
		.data(graphData.nodes)
		.enter()
		.append('g')
		.attr('class', 'node-group')
		.style('cursor', 'pointer')
		.call(d3.drag<SVGGElement, GraphNode>().on('start', dragstarted).on('drag', dragged).on('end', dragended));

	// 节点外圈（阴影效果）
	nodeGroup
		.append('circle')
		.attr('class', 'node-shadow')
		.attr('r', GRAPH_CONFIG.NODE.SHADOW_RADIUS)
		.attr('fill', 'rgba(0, 0, 0, 0.1)')
		.attr('cx', 2)
		.attr('cy', 2);

	// 节点圆圈
	nodeGroup
		.append('circle')
		.attr('class', 'node')
		.attr('r', GRAPH_CONFIG.NODE.RADIUS)
		.attr('fill', (d) => {
			const label = d.labels?.[0] || d.id;
			return colors(label);
		})
		.attr('stroke', '#ffffff')
		.attr('stroke-width', GRAPH_CONFIG.NODE.STROKE_WIDTH)
		.style('transition', 'all 0.3s ease')
		.on('click', async (event, d) => {
			event.stopPropagation();
			selectedNode.value = d;
			nodeDetailVisible.value = true;
			await fetchNodeDetail(d);
			emit('nodeClick', d);
		})
		.on('mouseover', function (event, d) {
			d3.select(this).attr('r', GRAPH_CONFIG.NODE.HOVER_RADIUS).attr('stroke-width', GRAPH_CONFIG.NODE.HOVER_STROKE_WIDTH);
			showTooltip(event, d);
		})
		.on('mouseout', function () {
			d3.select(this).attr('r', GRAPH_CONFIG.NODE.RADIUS).attr('stroke-width', GRAPH_CONFIG.NODE.STROKE_WIDTH);
			hideTooltip();
		});

	// 节点标签
	nodeGroup
		.append('text')
		.attr('class', 'node-label')
		.attr('dy', '.35em')
		.attr('text-anchor', 'middle')
		.attr('font-family', 'system-ui, -apple-system, sans-serif')
		.attr('font-size', GRAPH_CONFIG.TEXT.FONT_SIZE)
		.attr('font-weight', '600')
		.attr('fill', '#ffffff')
		.attr('pointer-events', 'none')
		.style('text-shadow', '1px 1px 1px rgba(0, 0, 0, 0.5)')
		.style('user-select', 'none')
		.style('-webkit-user-select', 'none')
		.text((d) => getNodeDisplayText(d));

	return nodeGroup;
};

// 主初始化函数
const initGraph = async () => {
	if (!graphContainer.value || !props.data) return;

	// 深拷贝数据避免修改原始数据
	const graphData = {
		nodes: props.data.nodes.map((d) => ({ ...d })),
		links: props.data.links.map((d) => ({ ...d })),
	};

	// 如果没有节点，显示提示
	if (graphData.nodes.length === 0) {
		d3.select(graphContainer.value).selectAll('*').remove();
		const svgWidth = width.value || GRAPH_CONFIG.DEFAULT.WIDTH;
		const svgHeight = height.value || GRAPH_CONFIG.DEFAULT.HEIGHT;
		const tempSvg = d3.select(graphContainer.value).append('svg').attr('width', svgWidth).attr('height', svgHeight);
		tempSvg
			.append('text')
			.attr('x', svgWidth / 2)
			.attr('y', svgHeight / 2)
			.attr('text-anchor', 'middle')
			.attr('fill', '#6b7280')
			.attr('font-size', '16px')
			.text(t('knowledgeGraph.empty'));
		return;
	}

	// 初始化 SVG 容器
	initSvgContainer(graphContainer.value);

	// 创建力导向仿真
	createForceSimulation(graphData);

	// 渲染连线和节点
	const { links, linkLabels } = renderLinks(graphData);
	const nodeGroup = renderNodes(graphData);

	// 仿真更新
	simulation.on('tick', () => {
		links
			.attr('x1', (d: any) => (d.source as GraphNode).x!)
			.attr('y1', (d: any) => (d.source as GraphNode).y!)
			.attr('x2', (d: any) => (d.target as GraphNode).x!)
			.attr('y2', (d: any) => (d.target as GraphNode).y!);

		linkLabels
			.attr('x', (d: any) => ((d.source as GraphNode).x! + (d.target as GraphNode).x!) / 2)
			.attr('y', (d: any) => ((d.source as GraphNode).y! + (d.target as GraphNode).y!) / 2);

		nodeGroup.attr('transform', (d: any) => `translate(${d.x},${d.y})`);
	});

	// 仿真运行后自动居中并更新样式
	useTimeoutFn(() => {
		centerGraph();
		updateGraphStyles();
	}, GRAPH_CONFIG.DELAYS.AUTO_CENTER);

	simulation.on('end', () => {
		useTimeoutFn(() => {
			centerGraph();
			updateGraphStyles();
		}, GRAPH_CONFIG.DELAYS.SIMULATION_END);
	});
};

const showTooltip = (event: MouseEvent, d: GraphNode) => {
	// 移除现有tooltip
	d3.selectAll('.node-tooltip').remove();

	const tooltip = d3
		.select('body')
		.append('div')
		.attr('class', 'node-tooltip')
		.style('position', 'absolute')
		.style('background', 'rgba(17, 24, 39, 0.95)')
		.style('color', 'white')
		.style('padding', '12px 16px')
		.style('border-radius', '8px')
		.style('font-size', '13px')
		.style('font-family', 'system-ui, -apple-system, sans-serif')
		.style('box-shadow', '0 10px 15px -3px rgba(0, 0, 0, 0.1), 0 4px 6px -2px rgba(0, 0, 0, 0.05)')
		.style('pointer-events', 'none')
		.style('z-index', '1000')
		.style('max-width', '300px')
		.style('opacity', '0')
		.style('backdrop-filter', 'blur(8px)')
		.style('transition', 'all 0.2s ease');

	let tooltipContent = `<div style="font-weight: 600; margin-bottom: 4px;">${d.id}</div>`;

	if (d.labels && d.labels.length > 0) {
		tooltipContent += `<div style="color: #d1d5db; font-size: 12px; margin-bottom: 4px;">${t('knowledgeGraph.labels')}: ${d.labels.join(', ')}</div>`;
	}

	if (d.properties) {
		const props = Object.entries(d.properties).slice(0, 3); // 只显示前3个属性
		if (props.length > 0) {
			tooltipContent += `<div style="color: #d1d5db; font-size: 12px;">`;
			props.forEach(([key, value]) => {
				tooltipContent += `<div>${key}: ${String(value).substring(0, 50)}${String(value).length > 50 ? '...' : ''}</div>`;
			});
			tooltipContent += `</div>`;
		}
	}

	tooltip.html(tooltipContent);

	// 计算tooltip位置
	const tooltipNode = tooltip.node() as HTMLElement;
	const tooltipRect = tooltipNode.getBoundingClientRect();
	const x = Math.min(event.pageX + 15, window.innerWidth - tooltipRect.width - 20);
	const y = Math.max(event.pageY - tooltipRect.height - 10, 10);

	tooltip
		.style('left', x + 'px')
		.style('top', y + 'px')
		.transition()
		.duration(200)
		.style('opacity', '1');
};

const hideTooltip = () => {
	d3.selectAll('.node-tooltip').transition().duration(200).style('opacity', '0').remove();
};

const handleZoom = (event: d3.D3ZoomEvent<SVGSVGElement, unknown>) => {
	if (g) {
		g.attr('transform', event.transform.toString());
	}
};

const dragstarted = (event: d3.D3DragEvent<SVGGElement, GraphNode, unknown>, d: GraphNode) => {
	if (!event.active) simulation.alphaTarget(0.3).restart();
	d.fx = d.x;
	d.fy = d.y;
};

const dragged = (event: d3.D3DragEvent<SVGGElement, GraphNode, unknown>, d: GraphNode) => {
	d.fx = event.x;
	d.fy = event.y;
};

const dragended = (event: d3.D3DragEvent<SVGGElement, GraphNode, unknown>, d: GraphNode) => {
	if (!event.active) simulation.alphaTarget(0);
	d.fx = null;
	d.fy = null;
};

const resetGraph = () => {
	if (simulation) {
		simulation.alpha(GRAPH_CONFIG.FORCE.ALPHA).restart();
	}
	if (svg && zoom) {
		svg.transition().duration(GRAPH_CONFIG.ZOOM.TRANSITION_DURATION).call(zoom.transform, d3.zoomIdentity);
	}
};

const centerGraph = () => {
	if (!svg || !zoom || !props.data) return;

	const bounds = getNodesBounds(props.data.nodes);
	const svgWidth = width.value || GRAPH_CONFIG.DEFAULT.WIDTH;
	const svgHeight = height.value || GRAPH_CONFIG.DEFAULT.HEIGHT;

	if (bounds) {
		const transform = calculateCenterTransform(bounds, svgWidth, svgHeight);
		if (transform) {
			svg
				.transition()
				.duration(GRAPH_CONFIG.ZOOM.TRANSITION_DURATION)
				.call(zoom.transform, d3.zoomIdentity.translate(transform.translateX, transform.translateY).scale(transform.scale));
			return;
		}
	}

	// 默认居中
	svg.transition().duration(GRAPH_CONFIG.ZOOM.TRANSITION_DURATION).call(zoom.transform, d3.zoomIdentity.translate(0, 0).scale(1));
};

const exportGraph = () => {
	if (!svg) return;

	try {
		const svgData = new XMLSerializer().serializeToString(svg.node()!);
		const canvas = document.createElement('canvas');
		const ctx = canvas.getContext('2d')!;
		const img = new Image();

		canvas.width = width.value;
		canvas.height = height.value;

		img.onload = () => {
			ctx.fillStyle = '#ffffff';
			ctx.fillRect(0, 0, canvas.width, canvas.height);
			ctx.drawImage(img, 0, 0);

			const link = document.createElement('a');
			link.download = 'knowledge-graph.png';
			link.href = canvas.toDataURL();
			link.click();
		};

		img.onerror = () => {
			// 静默处理错误
		};

		img.src = 'data:image/svg+xml;base64,' + btoa(unescape(encodeURIComponent(svgData)));
	} catch (error) {
		// 静默处理错误
	}
};

// 使用 VueUse 的 useElementSize 自动响应尺寸变化
const handleResize = useThrottleFn(() => {
	if (!svg || !simulation) return;

	const svgWidth = width.value || GRAPH_CONFIG.DEFAULT.WIDTH;
	const svgHeight = height.value || GRAPH_CONFIG.DEFAULT.HEIGHT;

	svg.attr('width', svgWidth).attr('height', svgHeight);
	simulation.force('center', d3.forceCenter(svgWidth / 2, svgHeight / 2));
	simulation.alpha(0.3).restart();
	updateGraphStyles();
}, 300);

// 当数据准备好且不在加载中时初始化图谱
const shouldInitGraph = computed(() => !props.loading && !!props.data);

whenever(shouldInitGraph, () => {
	// 停止旧的仿真
	if (simulation) {
		simulation.stop();
	}

	// 延迟初始化以确保容器有正确尺寸
	useTimeoutFn(() => {
		initGraph();
	}, GRAPH_CONFIG.DELAYS.DRAWER_OPEN);
});

watch(locale, () => {
	hideTooltip();
	if (props.data && !props.loading) {
		simulation?.stop();
		initGraph();
	}
});

// 监听容器尺寸变化
watch([width, height], () => {
	handleResize();
});

// 使用 VueUse 监听主题变化
useMutationObserver(
	document.documentElement,
	() => {
		updateGraphStyles();
	},
	{
		attributes: true,
		attributeFilter: ['class'],
	}
);

// 组件挂载时初始化
onMounted(() => {
	if (props.data && !props.loading) {
		nextTick(() => {
			useTimeoutFn(() => {
				initGraph();
			}, GRAPH_CONFIG.DELAYS.GRAPH_INIT);
		});
	}
});

// 组件卸载时清理
onUnmounted(() => {
	if (simulation) {
		simulation.stop();
	}
	hideTooltip();
});
</script>
