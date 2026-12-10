// src/views/knowledge/aiChat/ts/eventBus.ts
import type { EventBusKey } from '@vueuse/core';
import type { Dataset } from '/@/types/knowledge/chat';

/**
 * Knowledge 选中事件的 EventBus Key
 * payload 直接使用扁平的 Dataset 类型，包含完整信息：
 * - id, name, description
 * - avatarUrl, welcomeMsg, placeholder
 * - mcpId, skillId, flowId, dataId
 */
export const knowledgeSelectedKey: EventBusKey<Dataset> = Symbol('knowledge:selected');
