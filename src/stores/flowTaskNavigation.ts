import { shallowRef } from 'vue';

// 消息点击的一次性打开请求，不写入 URL、标签页或持久化存储。
export const flowTaskRequest = shallowRef<{ taskId: string } | null>(null);
