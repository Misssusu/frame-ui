// src/views/knowledge/aiChat/ts/useKnowledgeEvent.ts
import { ref, onUnmounted } from 'vue';
import { useEventBus } from '@vueuse/core';
import { knowledgeSelectedKey } from './eventBus';
import type { Dataset } from '/@/types/knowledge/chat';

// 共享的最新 Dataset 状态，确保后订阅的组件也能获取到值
const latestKnowledge = ref<Dataset | undefined>(undefined);

/**
 * 发布 knowledge 选中事件的 composable
 * 用于 index.vue 等入口组件
 */
export function useKnowledgeEmitter() {
  const bus = useEventBus(knowledgeSelectedKey);

  /**
   * 发布完整的 Dataset 对象
   * @param dataset 完整的知识库数据（包含 welcomeMsg, avatarUrl 等）
   */
  const emitKnowledgeSelected = (dataset: Dataset) => {
    // 同时更新共享状态和发布事件
    latestKnowledge.value = dataset;
    bus.emit(dataset);
  };

  return {
    emitKnowledgeSelected,
  };
}

/**
 * 订阅 knowledge 选中事件的 composable
 * 用于需要响应 knowledge 变化的子组件
 */
export function useKnowledgeListener() {
  const bus = useEventBus(knowledgeSelectedKey);

  // 使用共享状态作为初始值，确保后订阅的组件也能获取到值
  const selectedKnowledge = ref<Dataset | undefined>(latestKnowledge.value);

  const unsubscribe = bus.on((dataset: Dataset) => {
    selectedKnowledge.value = dataset;
  });

  // 组件卸载时自动清理监听器
  onUnmounted(() => {
    unsubscribe();
  });

  return {
    selectedKnowledge,
  };
}
