<template>
  <el-drawer
    v-model="visible"
    :title="documentName"
    direction="rtl"
    size="60%"
    :before-close="handleClose"
    destroy-on-close
  >
    <div class="h-full flex flex-col bg-gray-50 dark:bg-gray-900">
      <!-- 图谱内容 -->
      <div class="flex-1 flex flex-col overflow-hidden">
        <!-- 图谱容器 -->
        <div class="flex-1 bg-white dark:bg-gray-800 relative overflow-hidden">
          <knowledge-graph-component
            :data="graphData"
            :loading="loading"
            class="w-full h-full"
          />
        </div>
      </div>
    </div>
  </el-drawer>
</template>

<script setup lang="ts">
import { useI18n } from 'vue-i18n';
import { whenever, useTimeoutFn } from '@vueuse/core';
import { useMessage } from '/@/hooks/message';
import { getKnowledgeGraph } from '/@/api/knowledge/aiDocument';
import KnowledgeGraphComponent from './KnowledgeGraphComponent.vue';
import { createSampleData, type GraphData } from './simpleData';
import { useGraphMock, transformGraphData, isValidGraphData, GRAPH_CONFIG } from './useGraphConfig';

const props = defineProps<{
  modelValue: boolean;
  documentId?: string;
  documentName?: string;
}>();

const emit = defineEmits<{
  'update:modelValue': [value: boolean];
}>();

const { t } = useI18n();
const { isMockEnabled } = useGraphMock();

const visible = computed({
  get: () => props.modelValue,
  set: (value) => emit('update:modelValue', value)
});

const loading = ref(false);
const error = ref('');
const graphData = ref<GraphData | null>(null);

const handleClose = () => {
  visible.value = false;
};

const loadGraphData = async () => {
  if (!props.documentId) {
    error.value = t('knowledgeGraph.invalidDocumentId');
    return;
  }

  loading.value = true;
  error.value = '';
  graphData.value = null;

  try {
    // 使用 Mock 数据
    if (isMockEnabled.value) {
      graphData.value = createSampleData();
      return;
    }

    // 调用真实 API
    const { data } = await getKnowledgeGraph(props.documentId);

    // 转换数据格式
    graphData.value = isValidGraphData(data)
      ? transformGraphData(data)
      : createSampleData();
  } catch (err: any) {
    error.value = err.message || t('knowledgeGraph.loadFailure');
    useMessage().error(t('knowledgeGraph.loadFailure'));
  } finally {
    loading.value = false;
  }
};

// 当抽屉打开且有文档 ID 时自动加载数据
const shouldLoadData = computed(() => props.modelValue && !!props.documentId);

whenever(shouldLoadData, () => {
  // 延迟加载，确保抽屉完全打开后再初始化图谱
  useTimeoutFn(() => {
    loadGraphData();
  }, GRAPH_CONFIG.DELAYS.DRAWER_OPEN);
});
</script>
