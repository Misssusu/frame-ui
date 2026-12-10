import { i18n } from '/@/i18n';
const t = (key: string, params?: Record<string, unknown>) => i18n.global.t(key, params ?? {});
import PptxGenJS from 'pptxgenjs';
import type { AipptSlide, AipptTemplate, AipptPageType, AipptVisualData, AipptVisualKind } from '/@/types/aippt';
import { downloadAipptTemplate } from '/@/api/knowledge/aippt';
import { isAipptChart, isAipptFlow, isAipptInfographic } from './visualPlan';
import type { AipptVisualTheme } from './visualPlan';

const NORMALIZED_UNITS_PER_INCH = 75;

interface TemplateElement {
	type: 'text' | 'shape' | 'line' | 'image' | 'visual';
	binding?: string;
	x: number;
	y: number;
	w: number;
	h: number;
	fill?: string;
	color?: string;
	fontSize?: number;
	maxChars?: number;
	minFontSize?: number;
	align?: 'left' | 'center' | 'right';
	src?: string;
}
interface TemplateLayout {
	id: string;
	type: AipptPageType;
	capacity: number;
	variant: 'STANDARD' | 'TEXT' | 'VISUAL';
	elements: TemplateElement[];
}
interface PlatformTemplate {
	schemaVersion: number;
	width: number;
	height: number;
	palette: { background: string; primary: string; accent: string; text: string; muted: string };
	layouts: TemplateLayout[];
}

export async function compileAipptPptx(slides: AipptSlide[], template: AipptTemplate): Promise<Blob> {
	if (!slides.length) throw new Error(t('aippt.noSlideContentToGenerate'));
	const response = await downloadAipptTemplate(template.fileUrl);
	const document = parseTemplate(response.data);
	const pptx = new PptxGenJS();
	pptx.layout = 'LAYOUT_WIDE';
	pptx.author = 'PIGX AI';
	pptx.subject = 'AI 演示文稿';
	pptx.title = slides[0]?.title || 'AI 演示文稿';
	pptx.company = 'PIGX';

	for (const model of slides) {
		const layout = selectLayout(document.layouts, model);
		const slide = pptx.addSlide();
		slide.background = { color: color(document.palette.background) };
		for (const element of layout.elements) {
			const box = { x: inch(element.x), y: inch(element.y), w: inch(element.w), h: inch(element.h) };
			if (element.type === 'text') {
				const value = resolveBinding(model, element.binding);
				if (!value) continue;
				const fontSize = resolveFontSize(model.index, element, value);
				slide.addText(value, {
					...box,
					fontFace: 'Microsoft YaHei',
					fontSize,
					bold: element.binding === 'title' || element.binding?.endsWith('.title'),
					color: color(element.color ?? bindingColor(element.binding, document)),
					align: element.align ?? 'left',
					valign: 'middle',
					margin: 0.06,
				});
			} else if (element.type === 'shape') {
				slide.addShape(pptx.ShapeType.rect, {
					...box,
					fill: { color: color(element.fill ?? document.palette.primary) },
					line: { color: color(element.color ?? element.fill ?? document.palette.primary), transparency: 100 },
				});
			} else if (element.type === 'line') {
				slide.addShape(pptx.ShapeType.line, { ...box, line: { color: color(element.color ?? document.palette.accent), width: 1.5 } });
			} else if (element.type === 'image') {
				if (!element.src) throw new Error(t('aippt.templateImageHasNoSrcOnSlide', { value0: model.index }));
				slide.addImage({ ...box, data: await fetchImageData(element.src) });
			} else {
				addVisual(pptx, slide, model, box, document.palette);
			}
		}
	}
	return (await pptx.write({ outputType: 'blob' })) as Blob;
}

export async function loadAipptTemplateTheme(template: AipptTemplate): Promise<AipptVisualTheme> {
	const response = await downloadAipptTemplate(template.fileUrl);
	return { ...parseTemplate(response.data).palette };
}

function resolveFontSize(pageNumber: number, element: TemplateElement, value: string): number {
	const fontSize = element.fontSize ?? 18;
	if (!element.binding || !element.maxChars || !element.minFontSize) {
		throw new Error(t('aippt.templateDynamicTextHasNoCapacityLimitSlide', { value0: pageNumber, value1: element.binding || 'binding' }));
	}
	if (value.length <= element.maxChars) return fontSize;
	const resized = Math.floor((fontSize * element.maxChars * 10) / value.length) / 10;
	if (resized < element.minFontSize) {
		throw new Error(
			t('aippt.textExceedsTemplateCapacitySlideMaximumCharacters', { value0: pageNumber, value1: element.binding, value2: element.maxChars })
		);
	}
	return resized;
}

async function fetchImageData(source: string): Promise<string> {
	const response = await fetch(source, { credentials: 'include' });
	if (!response.ok) throw new Error(t('aippt.failedToLoadStaticTemplateImage', { value0: source }));
	const blob = await response.blob();
	return await new Promise<string>((resolve, reject) => {
		const reader = new FileReader();
		reader.onload = () => resolve(String(reader.result));
		reader.onerror = () => reject(new Error(t('aippt.failedToReadStaticTemplateImage', { value0: source })));
		reader.readAsDataURL(blob);
	});
}

function parseTemplate(buffer: ArrayBuffer): PlatformTemplate {
	let value: PlatformTemplate;
	try {
		value = JSON.parse(new TextDecoder().decode(buffer)) as PlatformTemplate;
	} catch {
		throw new Error(t('aippt.theTemplateFileIsNotValidPlatformJson'));
	}
	if (value.schemaVersion !== 2 || value.width !== 1000 || value.height !== 562.5 || !Array.isArray(value.layouts) || value.layouts.length !== 9) {
		throw new Error(t('aippt.theTemplateStructureOrCanvasDimensionsDoNotMeet'));
	}
	return value;
}

function selectLayout(layouts: TemplateLayout[], slide: AipptSlide): TemplateLayout {
	const capacity = slide.type === 'CONTENT' ? Math.max(1, Math.min(4, slide.items?.length ?? 1)) : 0;
	const hasVisual = slide.type === 'CONTENT' && slide.visual?.kind && slide.visual.kind !== 'TEXT';
	const variant = slide.type === 'CONTENT' ? (hasVisual ? 'VISUAL' : 'TEXT') : 'STANDARD';
	const layout = layouts.find(
		(candidate) => candidate.type === slide.type && candidate.capacity === (hasVisual ? 0 : capacity) && candidate.variant === variant
	);
	if (!layout) throw new Error(t('aippt.theTemplateHasNoLayoutWithCapacity', { value0: slide.type, value1: capacity }));
	return layout;
}

function addVisual(
	pptx: PptxGenJS,
	slide: PptxGenJS.Slide,
	model: AipptSlide,
	box: { x: number; y: number; w: number; h: number },
	palette: PlatformTemplate['palette']
): void {
	const visual = model.visual;
	if (!visual || visual.kind === 'TEXT' || !visual.data) throw new Error(t('aippt.slideHasNoMainVisualizationData', { value0: model.index }));
	if (isAipptChart(visual.kind)) {
		addNativeChart(pptx, slide, visual.kind, visual.data, box, palette);
		return;
	}
	if (isAipptFlow(visual.kind)) {
		addNativeFlow(pptx, slide, visual.kind, visual.data, box, palette);
		return;
	}
	if (!isAipptInfographic(visual.kind) || visual.reviewStatus !== 'APPROVED' || !visual.syntax || !visual.renderedSvg) {
		throw new Error(t('aippt.theInfographicOnSlideStillNeedsVisualReview', { value0: model.index }));
	}
	slide.addImage({ ...box, data: svgDataUri(visual.renderedSvg) });
}

function addNativeChart(
	pptx: PptxGenJS,
	slide: PptxGenJS.Slide,
	kind: AipptVisualKind,
	data: AipptVisualData,
	box: { x: number; y: number; w: number; h: number },
	palette: PlatformTemplate['palette']
): void {
	const categories = data.categories?.map((item) => item.label) ?? [];
	const series = data.series?.map((item) => ({ name: item.name, labels: categories, values: item.values })) ?? [];
	if (!categories.length || !series.length) throw new Error(t('aippt.theNativeChartHasNoCategoriesOrSeries'));
	const chartType = kind === 'TREND' ? pptx.ChartType.line : kind === 'PROPORTION' ? pptx.ChartType.doughnut : pptx.ChartType.bar;
	const borderColor = blendHex(palette.muted, 'FFFFFF', 0.76);
	const gridColor = blendHex(palette.muted, 'FFFFFF', 0.82);
	const chartBox = { x: box.x + 0.12, y: box.y + 0.08, w: Math.max(0.5, box.w - 0.24), h: Math.max(0.5, box.h - 0.16) };
	slide.addShape(pptx.ShapeType.roundRect, {
		...box,
		objectName: '原生图表背景',
		fill: { color: 'FFFFFF' },
		line: { color: borderColor, width: 1 },
		shadow: { type: 'outer', color: borderColor, opacity: 0.18, blur: 1.5, angle: 45, offset: 1 },
	});
	slide.addChart(chartType, series, {
		...chartBox,
		objectName: '原生数据图表',
		barDir: kind === 'CATEGORY_COMPARISON' ? 'col' : undefined,
		barGrouping: kind === 'CATEGORY_COMPARISON' ? 'clustered' : undefined,
		barGapWidthPct: kind === 'CATEGORY_COMPARISON' ? 54 : undefined,
		showTitle: false,
		showLegend: kind === 'PROPORTION' || series.length > 1,
		showPercent: kind === 'PROPORTION',
		showLabel: kind === 'PROPORTION',
		showValue: kind !== 'PROPORTION' && series.length === 1,
		showLeaderLines: kind === 'PROPORTION',
		legendPos: kind === 'PROPORTION' && box.w >= 6 ? 'r' : 't',
		legendColor: color(palette.text),
		legendFontFace: 'Microsoft YaHei',
		legendFontSize: 11,
		chartColors: chartPalette(palette),
		chartArea: { fill: { color: 'FFFFFF', transparency: 100 }, border: { type: 'none', color: 'FFFFFF', pt: 0 } },
		plotArea: { fill: { color: 'FFFFFF', transparency: 100 }, border: { type: 'none', color: 'FFFFFF', pt: 0 } },
		catAxisHidden: kind === 'PROPORTION',
		catAxisMultiLevelLabels: kind !== 'PROPORTION',
		catAxisLabelColor: color(palette.text),
		catAxisLabelFontFace: 'Microsoft YaHei',
		catAxisLabelFontSize: 10,
		catAxisLabelPos: kind === 'TREND' ? 'none' : 'low',
		catAxisLineColor: borderColor,
		catAxisLineShow: kind !== 'PROPORTION',
		catAxisMajorTickMark: 'none',
		catGridLine: { style: 'none' },
		valAxisHidden: kind === 'PROPORTION',
		valAxisLabelColor: color(palette.text),
		valAxisLabelFontFace: 'Microsoft YaHei',
		valAxisLabelFontSize: 9,
		valAxisLineShow: false,
		valAxisMajorTickMark: 'none',
		valAxisMinVal: kind === 'PROPORTION' ? undefined : 0,
		valGridLine: kind === 'PROPORTION' ? { style: 'none' } : { color: gridColor, size: 1, style: 'solid' },
		dataLabelColor: kind === 'PROPORTION' ? 'FFFFFF' : color(palette.text),
		dataLabelFontBold: true,
		dataLabelFontFace: 'Microsoft YaHei',
		dataLabelFontSize: kind === 'PROPORTION' ? 10 : 9,
		dataLabelPosition: kind === 'PROPORTION' ? 'outEnd' : kind === 'TREND' ? 't' : 'outEnd',
		holeSize: kind === 'PROPORTION' ? 64 : undefined,
		firstSliceAng: kind === 'PROPORTION' ? 270 : undefined,
		lineCap: kind === 'TREND' ? 'round' : undefined,
		lineDataSymbol: kind === 'TREND' ? 'circle' : undefined,
		lineDataSymbolSize: kind === 'TREND' ? 7 : undefined,
		lineSize: kind === 'TREND' ? 2.5 : undefined,
	});
	if (kind === 'TREND') addTrendCategoryLabels(slide, categories, box, palette);
}

function addTrendCategoryLabels(
	slide: PptxGenJS.Slide,
	categories: string[],
	box: { x: number; y: number; w: number; h: number },
	palette: PlatformTemplate['palette']
): void {
	const slotWidth = box.w / categories.length;
	categories.forEach((category, index) => {
		slide.addText(category, {
			x: box.x + index * slotWidth,
			y: box.y + box.h - 0.34,
			w: slotWidth,
			h: 0.24,
			objectName: `趋势图类别-${index + 1}`,
			fontFace: 'Microsoft YaHei',
			fontSize: 10,
			color: color(palette.text),
			align: 'center',
			valign: 'middle',
			margin: 0,
			fit: 'shrink',
		});
	});
}

function addNativeFlow(
	pptx: PptxGenJS,
	slide: PptxGenJS.Slide,
	kind: AipptVisualKind,
	data: AipptVisualData,
	box: { x: number; y: number; w: number; h: number },
	palette: PlatformTemplate['palette']
): void {
	const nodes = data.nodes ?? [];
	const edges = data.edges ?? [];
	if (!nodes.length) throw new Error(t('aippt.theNativeFlowchartHasNoNodes'));
	const positions = flowPositions(kind, nodes, edges, box);
	const decisionIds = new Set(
		kind === 'BRANCH_FLOW' ? nodes.filter((node) => edges.filter((edge) => edge.from === node.id).length > 1).map((node) => node.id) : []
	);
	const incomingIds = new Set(edges.map((edge) => edge.to));
	const outgoingIds = new Set(edges.map((edge) => edge.from));
	const startIds = new Set(kind === 'CYCLE_FLOW' ? [] : nodes.filter((node) => !incomingIds.has(node.id)).map((node) => node.id));
	const endIds = new Set(kind === 'CYCLE_FLOW' ? [] : nodes.filter((node) => !outgoingIds.has(node.id)).map((node) => node.id));
	for (const edge of edges) {
		const from = positions.get(edge.from);
		const to = positions.get(edge.to);
		if (!from || !to) throw new Error(t('aippt.aFlowchartConnectionReferencesANonexistentNode'));
		const connector = flowConnector(from, to, decisionIds.has(edge.from), decisionIds.has(edge.to));
		addFlowConnector(pptx, slide, connector, palette);
		if (edge.label) {
			slide.addText(edge.label, {
				x: (connector.x1 + connector.x2) / 2 - 0.65,
				y: (connector.y1 + connector.y2) / 2 - 0.14,
				w: 1.3,
				h: 0.28,
				fontFace: 'Microsoft YaHei',
				fontSize: 9.5,
				bold: true,
				color: color(palette.muted),
				align: 'center',
				valign: 'middle',
				margin: 0,
				fill: { color: 'FFFFFF', transparency: 8 },
				line: { color: 'FFFFFF', transparency: 100 },
			});
		}
	}
	nodes.forEach((node, index) => {
		const position = positions.get(node.id)!;
		const isDecision = decisionIds.has(node.id);
		const isTerminal = startIds.has(node.id) || endIds.has(node.id);
		const isPrimary = startIds.has(node.id) || (!startIds.size && index === 0);
		const nodeFill = isPrimary ? color(palette.primary) : isDecision ? blendHex(palette.accent, 'FFFFFF', 0.84) : 'FFFFFF';
		const nodeLine = isPrimary ? color(palette.primary) : isDecision ? color(palette.accent) : blendHex(palette.accent, 'FFFFFF', 0.34);
		const shapeType = isDecision ? pptx.ShapeType.flowChartDecision : isTerminal ? pptx.ShapeType.flowChartTerminator : pptx.ShapeType.roundRect;
		slide.addShape(shapeType, {
			...position,
			objectName: `流程节点-${node.id}`,
			fill: { color: nodeFill },
			line: { color: nodeLine, width: isPrimary ? 1.2 : 1.5 },
			shadow: { type: 'outer', color: blendHex(palette.muted, 'FFFFFF', 0.5), opacity: 0.2, blur: 1.5, angle: 45, offset: 1 },
		});
		addFlowNodeText(slide, node.label, node.detail, position, isPrimary, isDecision, palette);
	});
}

function flowPositions(
	kind: AipptVisualKind,
	nodes: NonNullable<AipptVisualData['nodes']>,
	edges: NonNullable<AipptVisualData['edges']>,
	box: { x: number; y: number; w: number; h: number }
): Map<string, { x: number; y: number; w: number; h: number }> {
	const result = new Map<string, { x: number; y: number; w: number; h: number }>();
	const hasDetails = nodes.some((node) => Boolean(node.detail));
	const nodeH = hasDetails ? 0.88 : 0.74;
	if (kind === 'CYCLE_FLOW') {
		const nodeW = Math.min(1.9, Math.max(1.5, box.w * 0.2));
		const radiusX = Math.max(1.2, (box.w - nodeW) * 0.32);
		const radiusY = Math.max(0.72, (box.h - nodeH) * 0.34);
		nodes.forEach((node, index) => {
			const angle = -Math.PI / 2 + (Math.PI * 2 * index) / nodes.length;
			result.set(node.id, {
				x: box.x + box.w / 2 + Math.cos(angle) * radiusX - nodeW / 2,
				y: box.y + box.h / 2 + Math.sin(angle) * radiusY - nodeH / 2,
				w: nodeW,
				h: nodeH,
			});
		});
		return result;
	}
	if (kind === 'BRANCH_FLOW') {
		const nodeW = Math.min(1.9, Math.max(1.45, box.w / Math.max(3, nodes.length - 1) - 0.25));
		const layers = branchLayers(nodes, edges);
		const layerCount = Math.max(layers.size, 1);
		for (const [depth, layerNodes] of layers) {
			const slotWidth = box.w / layerNodes.length;
			layerNodes.forEach((node, index) => {
				result.set(node.id, {
					x: box.x + index * slotWidth + (slotWidth - nodeW) / 2,
					y: box.y + (layerCount === 1 ? (box.h - nodeH) / 2 : (depth * (box.h - nodeH)) / (layerCount - 1)),
					w: nodeW,
					h: nodeH,
				});
			});
		}
		return result;
	}
	const nodeW = Math.min(1.8, Math.max(1.1, (box.w - Math.max(0, nodes.length - 1) * 0.42) / Math.max(nodes.length, 1)));
	const gap = nodes.length === 1 ? 0 : (box.w - nodeW * nodes.length) / (nodes.length - 1);
	nodes.forEach((node, index) => {
		result.set(node.id, {
			x: box.x + index * (nodeW + gap),
			y: box.y + (box.h - nodeH) / 2,
			w: nodeW,
			h: nodeH,
		});
	});
	return result;
}

function branchLayers(
	nodes: NonNullable<AipptVisualData['nodes']>,
	edges: NonNullable<AipptVisualData['edges']>
): Map<number, NonNullable<AipptVisualData['nodes']>> {
	const incoming = new Set(edges.map((edge) => edge.to));
	const roots = nodes.filter((node) => !incoming.has(node.id));
	const queue = (roots.length ? roots : nodes.slice(0, 1)).map((node) => ({ node, depth: 0 }));
	const depths = new Map<string, number>();
	while (queue.length) {
		const current = queue.shift()!;
		if (depths.has(current.node.id)) continue;
		depths.set(current.node.id, current.depth);
		for (const edge of edges.filter((item) => item.from === current.node.id)) {
			const child = nodes.find((node) => node.id === edge.to);
			if (child && !depths.has(child.id)) queue.push({ node: child, depth: current.depth + 1 });
		}
	}
	const result = new Map<number, NonNullable<AipptVisualData['nodes']>>();
	for (const node of nodes) {
		const depth = depths.get(node.id) ?? 0;
		result.set(depth, [...(result.get(depth) ?? []), node]);
	}
	return new Map([...result.entries()].sort(([left], [right]) => left - right));
}

function flowConnector(
	from: { x: number; y: number; w: number; h: number },
	to: { x: number; y: number; w: number; h: number },
	fromDecision: boolean,
	toDecision: boolean
): { x1: number; y1: number; x2: number; y2: number } {
	const fromCenter = { x: from.x + from.w / 2, y: from.y + from.h / 2 };
	const toCenter = { x: to.x + to.w / 2, y: to.y + to.h / 2 };
	const start = shapeBoundary(from, toCenter, fromDecision);
	const end = shapeBoundary(to, fromCenter, toDecision);
	return { x1: start.x, y1: start.y, x2: end.x, y2: end.y };
}

function shapeBoundary(
	shape: { x: number; y: number; w: number; h: number },
	target: { x: number; y: number },
	isDecision: boolean
): { x: number; y: number } {
	const centerX = shape.x + shape.w / 2;
	const centerY = shape.y + shape.h / 2;
	const dx = target.x - centerX;
	const dy = target.y - centerY;
	if (dx === 0 && dy === 0) return { x: centerX, y: centerY };
	const halfW = shape.w / 2;
	const halfH = shape.h / 2;
	const scale = isDecision
		? 1 / (Math.abs(dx) / halfW + Math.abs(dy) / halfH)
		: Math.min(dx === 0 ? Number.POSITIVE_INFINITY : halfW / Math.abs(dx), dy === 0 ? Number.POSITIVE_INFINITY : halfH / Math.abs(dy));
	return { x: centerX + dx * scale, y: centerY + dy * scale };
}

function addFlowConnector(
	pptx: PptxGenJS,
	slide: PptxGenJS.Slide,
	connector: { x1: number; y1: number; x2: number; y2: number },
	palette: PlatformTemplate['palette']
): void {
	const leftToRight = connector.x2 >= connector.x1;
	const topToBottom = connector.y2 >= connector.y1;
	slide.addShape(pptx.ShapeType.line, {
		x: Math.min(connector.x1, connector.x2),
		y: Math.min(connector.y1, connector.y2),
		w: Math.abs(connector.x2 - connector.x1),
		h: Math.abs(connector.y2 - connector.y1),
		flipH: !leftToRight,
		flipV: !topToBottom,
		objectName: '流程连线',
		line: { color: color(palette.accent), width: 2.25, endArrowType: 'triangle' },
	});
}

function addFlowNodeText(
	slide: PptxGenJS.Slide,
	label: string,
	detail: string | null | undefined,
	position: { x: number; y: number; w: number; h: number },
	isPrimary: boolean,
	isDecision: boolean,
	palette: PlatformTemplate['palette']
): void {
	const labelColor = color(isPrimary ? palette.background : palette.text);
	if (!detail) {
		slide.addText(label, {
			...position,
			fontFace: 'Microsoft YaHei',
			fontSize: isDecision ? 11.5 : 13,
			bold: true,
			color: labelColor,
			align: 'center',
			valign: 'middle',
			margin: isDecision ? 0.14 : 0.1,
			fit: 'shrink',
		});
		return;
	}
	slide.addText(label, {
		x: position.x + 0.08,
		y: position.y + 0.1,
		w: position.w - 0.16,
		h: 0.28,
		fontFace: 'Microsoft YaHei',
		fontSize: isDecision ? 10.5 : 12,
		bold: true,
		color: labelColor,
		align: 'center',
		valign: 'middle',
		margin: 0,
		fit: 'shrink',
	});
	slide.addText(detail, {
		x: position.x + 0.1,
		y: position.y + 0.43,
		w: position.w - 0.2,
		h: Math.max(0.22, position.h - 0.51),
		fontFace: 'Microsoft YaHei',
		fontSize: 9.5,
		color: color(isPrimary ? palette.background : palette.muted),
		align: 'center',
		valign: 'top',
		margin: 0,
		fit: 'shrink',
	});
}

function chartPalette(palette: PlatformTemplate['palette']): string[] {
	return [
		color(palette.primary),
		color(palette.accent),
		color(palette.muted),
		blendHex(palette.primary, palette.accent, 0.55),
		blendHex(palette.accent, palette.muted, 0.5),
	];
}

function blendHex(from: string, to: string, ratio: number): string {
	const source = color(from);
	const target = color(to);
	const amount = Math.max(0, Math.min(1, ratio));
	return [0, 2, 4]
		.map((offset) => {
			const sourceChannel = Number.parseInt(source.slice(offset, offset + 2), 16);
			const targetChannel = Number.parseInt(target.slice(offset, offset + 2), 16);
			return Math.round(sourceChannel + (targetChannel - sourceChannel) * amount)
				.toString(16)
				.padStart(2, '0');
		})
		.join('')
		.toUpperCase();
}

function svgDataUri(svg: string): string {
	const bytes = new TextEncoder().encode(svg);
	let binary = '';
	for (let index = 0; index < bytes.length; index += 0x8000) binary += String.fromCharCode(...bytes.subarray(index, index + 0x8000));
	return `data:image/svg+xml;base64,${btoa(binary)}`;
}

function resolveBinding(slide: AipptSlide, binding?: string): string {
	if (!binding) return '';
	if (binding === 'title') return slide.title;
	if (binding === 'text') return slide.text ?? '';
	if (binding === 'pageNumber') return String(slide.index);
	if (binding === 'itemsSummary') {
		return (slide.items ?? []).map((item) => `• ${item.title}：${item.text}`).join('\n\n');
	}
	const match = /^items\[(\d+)]\.(title|text)$/.exec(binding);
	if (!match) return '';
	const item = slide.items?.[Number(match[1])];
	return item?.[match[2] as 'title' | 'text'] ?? '';
}

function bindingColor(binding: string | undefined, document: PlatformTemplate): string {
	if (binding === 'title') return document.palette.primary;
	if (binding?.endsWith('.title')) return document.palette.accent;
	if (binding === 'pageNumber') return document.palette.muted;
	return document.palette.text;
}

function inch(value: number): number {
	return value / NORMALIZED_UNITS_PER_INCH;
}

function color(value: string): string {
	return value.replace('#', '').toUpperCase();
}
