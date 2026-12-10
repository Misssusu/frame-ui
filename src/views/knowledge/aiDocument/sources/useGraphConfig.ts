import { computed } from 'vue';
import * as d3 from 'd3';

export interface GraphNode {
    id: string;
    label: string;
    properties: {
        datasetId: string;
        index: string;
        id: string;
        title: string;
        type: string;
        parentId?: string;
    };
    group: string;
    x?: number;
    y?: number;
}

export interface GraphLink {
    source: string;
    id: string;
    type: string;
    properties: Record<string, any>;
    target: string;
}

export interface GraphData {
    nodes: GraphNode[];
    links: GraphLink[];
}

// 图谱配置常量
export const GRAPH_CONFIG = {
  // 延迟配置
  DELAYS: {
    DRAWER_OPEN: 300,      // 抽屉打开延迟
    GRAPH_INIT: 500,       // 图谱初始化延迟
    AUTO_CENTER: 1000,     // 自动居中延迟
    SIMULATION_END: 100,   // 仿真结束延迟
    MOCK_API: 500,         // Mock API 延迟
  },

  // 节点配置
  NODE: {
    RADIUS: 24,
    SHADOW_RADIUS: 26,
    HOVER_RADIUS: 28,
    MOBILE_RADIUS: 20,
    STROKE_WIDTH: 3,
    HOVER_STROKE_WIDTH: 4,
  },

  // 文本配置
  TEXT: {
    FONT_SIZE: '12px',
    MOBILE_FONT_SIZE: '10px',
    LINK_LABEL_OFFSET: -2,
  },

  // 力导向配置
  FORCE: {
    LINK_DISTANCE: 150,
    LINK_STRENGTH: 0.3,
    CHARGE_STRENGTH: -800,
    COLLISION_RADIUS: 50,
    CENTER_STRENGTH: 0.05,
    ALPHA: 1,
    ALPHA_DECAY: 0.01,
  },

  // 缩放配置
  ZOOM: {
    SCALE_EXTENT: [0.1, 4] as [number, number],
    TRANSITION_DURATION: 750,
    MAX_SCALE: 1.5,
    PADDING: 100,
  },

  // 默认尺寸
  DEFAULT: {
    WIDTH: 800,
    HEIGHT: 600,
    MIN_WIDTH: 600,
    MIN_HEIGHT: 400,
  },

  // 颜色方案
  COLORS: [
    '#3b82f6', '#10b981', '#f59e0b', '#ef4444', '#8b5cf6',
    '#06b6d4', '#84cc16', '#f97316', '#ec4899', '#6366f1'
  ],
};

// 颜色比例尺
export const createColorScale = () => {
  return d3.scaleOrdinal(GRAPH_CONFIG.COLORS);
};

// Mock 数据判断 composable
export const useGraphMock = () => {
  const isMockEnabled = computed(() => import.meta.env.VITE_PREVIEW_MODEL === 'true');

  return {
    isMockEnabled,
  };
};

// 数据转换工具
export const transformGraphData = (data: any): GraphData => {
  if (!data?.nodes || !data?.links) {
    throw new Error('Invalid graph data structure');
  }

  return {
    nodes: data.nodes.map((node: any) => ({
      id: node.id || node.identity?.toString() || Math.random().toString(),
      labels: node.labels || [],
      properties: node.properties || {}
    })),
    links: data.links.map((link: any) => ({
      source: link.source || link.start?.toString(),
      target: link.target || link.end?.toString(),
      type: link.type || link.relationship || 'RELATED',
      properties: link.properties || {}
    }))
  };
};

// 检查数据是否有效
export const isValidGraphData = (data: any): boolean => {
  return !!(data && Array.isArray(data.nodes) && Array.isArray(data.links));
};

// 获取节点位置边界
export const getNodesBounds = (nodes: GraphNode[]) => {
  let minX = Infinity, maxX = -Infinity;
  let minY = Infinity, maxY = -Infinity;
  let hasValidPositions = false;

  nodes.forEach(node => {
    if (node.x !== undefined && node.y !== undefined && isFinite(node.x) && isFinite(node.y)) {
      minX = Math.min(minX, node.x);
      maxX = Math.max(maxX, node.x);
      minY = Math.min(minY, node.y);
      maxY = Math.max(maxY, node.y);
      hasValidPositions = true;
    }
  });

  return hasValidPositions && isFinite(minX) && isFinite(maxX) && isFinite(minY) && isFinite(maxY)
    ? { minX, maxX, minY, maxY, centerX: (minX + maxX) / 2, centerY: (minY + maxY) / 2 }
    : null;
};

// 计算居中变换参数
export const calculateCenterTransform = (
  bounds: ReturnType<typeof getNodesBounds>,
  width: number,
  height: number
) => {
  if (!bounds) return null;

  const graphWidth = Math.max(bounds.maxX - bounds.minX, 200);
  const graphHeight = Math.max(bounds.maxY - bounds.minY, 200);

  const scale = Math.min(
    (width - GRAPH_CONFIG.ZOOM.PADDING * 2) / graphWidth,
    (height - GRAPH_CONFIG.ZOOM.PADDING * 2) / graphHeight,
    GRAPH_CONFIG.ZOOM.MAX_SCALE
  );

  const translateX = width / 2 - bounds.centerX * scale;
  const translateY = height / 2 - bounds.centerY * scale;

  return { scale, translateX, translateY };
};

// 获取节点显示文本
export const getNodeDisplayText = (node: GraphNode): string => {
  const title = node.properties?.title || node.id;
  const index = Number(node.properties?.index) + 1;
  const truncatedTitle = title.length > 8 ? `${title.substring(0, 6)}...` : title;
  return `#${index}${truncatedTitle}`;
};
