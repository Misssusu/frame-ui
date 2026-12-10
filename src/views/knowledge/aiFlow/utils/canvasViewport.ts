export interface CanvasPosition {
	x: number;
	y: number;
}

export interface CanvasViewportMetrics {
	containerWidth: number;
	containerHeight: number;
	canvasWidth: number;
	canvasHeight: number;
	zoom: number;
}

export interface CanvasNodePosition {
	x: number;
	y: number;
}

export interface CanvasContainerMetrics {
	containerWidth: number;
	containerHeight: number;
	zoom: number;
}

function finiteOrZero(value: number): number {
	return Number.isFinite(value) ? value : 0;
}

export function clampCanvasPosition(position: CanvasPosition, metrics: CanvasViewportMetrics): CanvasPosition {
	const x = finiteOrZero(position.x);
	const y = finiteOrZero(position.y);
	const zoom = finiteOrZero(metrics.zoom);
	if (zoom <= 0) return { x, y };

	const containerWidth = Math.max(0, finiteOrZero(metrics.containerWidth));
	const containerHeight = Math.max(0, finiteOrZero(metrics.containerHeight));
	const scaledWidth = Math.max(0, finiteOrZero(metrics.canvasWidth)) * zoom;
	const scaledHeight = Math.max(0, finiteOrZero(metrics.canvasHeight)) * zoom;
	const minX = Math.min(0, containerWidth - scaledWidth);
	const minY = Math.min(0, containerHeight - scaledHeight);

	return {
		x: Math.min(0, Math.max(minX, x)),
		y: Math.min(0, Math.max(minY, y)),
	};
}

export function calculateCanvasSize(nodes: readonly CanvasNodePosition[], metrics: CanvasContainerMetrics): { width: number; height: number } {
	const padding = 500;
	const zoom = finiteOrZero(metrics.zoom);
	const maxX = nodes.reduce((value, node) => Math.max(value, finiteOrZero(node.x) + 300), 0);
	const maxY = nodes.reduce((value, node) => Math.max(value, finiteOrZero(node.y) + 200), 0);
	const viewportWidth = zoom > 0 ? Math.ceil(Math.max(0, finiteOrZero(metrics.containerWidth)) / zoom) + padding : 0;
	const viewportHeight = zoom > 0 ? Math.ceil(Math.max(0, finiteOrZero(metrics.containerHeight)) / zoom) + padding : 0;

	return {
		width: Math.max(3000, maxX + padding, viewportWidth),
		height: Math.max(3000, maxY + padding, viewportHeight),
	};
}

export interface CanvasNodeBox extends CanvasNodePosition {
	width: number;
	height: number;
}

/**
 * 从 origin 开始按距离由近到远查找不与已有节点重叠的位置（左上角坐标）。
 * 找不到时返回 origin，保证不会阻断新增。
 */
export function findFreeNodePosition(
	boxes: readonly CanvasNodeBox[],
	origin: CanvasNodePosition,
	size: { width: number; height: number },
	gap = 40,
	maxRing = 12
): CanvasNodePosition {
	const stepX = size.width + gap;
	const stepY = size.height + gap;
	const overlaps = (x: number, y: number) =>
		boxes.some((box) => x < box.x + box.width + gap && x + size.width + gap > box.x && y < box.y + box.height + gap && y + size.height + gap > box.y);

	for (let ring = 0; ring <= maxRing; ring++) {
		const candidates: Array<CanvasNodePosition & { distance: number }> = [];
		for (let dy = -ring; dy <= ring; dy++) {
			for (let dx = -ring; dx <= ring; dx++) {
				if (Math.max(Math.abs(dx), Math.abs(dy)) !== ring) continue;
				const x = origin.x + dx * stepX;
				const y = origin.y + dy * stepY;
				if (x < 0 || y < 0) continue;
				// 同距离时优先右侧、下方，符合从左到右的流程阅读方向
				candidates.push({ x, y, distance: Math.hypot(dx, dy) - (dx > 0 ? 0.01 : 0) - (dy > 0 ? 0.005 : 0) });
			}
		}
		candidates.sort((a, b) => a.distance - b.distance);
		const free = candidates.find((candidate) => !overlaps(candidate.x, candidate.y));
		if (free) return { x: free.x, y: free.y };
	}
	return { x: Math.max(0, origin.x), y: Math.max(0, origin.y) };
}
