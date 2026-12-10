<template>
	<el-drawer v-model="visible" :title="t('knowledgeAiDocument.documentTagsSelectToAdd')" size="40%" @close="handleClose">
		<div v-loading="loading" class="px-4">
			<!-- 标签选择区域 -->
			<div v-if="recommendTags.length > 0" class="mb-6">
				<div class="flex flex-wrap gap-2">
					<el-tag
						v-for="tag in recommendTags"
						:key="tag"
						:type="isTagSelected(tag) ? 'primary' : 'info'"
						:effect="isTagSelected(tag) ? 'dark' : 'plain'"
						class="cursor-pointer hover:opacity-80"
						@click="toggleTag(tag)"
					>
						<el-icon v-if="isTagSelected(tag)" class="mr-1"><CircleCheck /></el-icon>
						{{ tag }}
					</el-tag>
				</div>
				<div class="mt-2 text-sm text-gray-400">{{ t('knowledgeAiDocument.selectedTagCount', { count: localTags.length }) }}</div>
			</div>
			<div v-else class="mb-6">
				<el-divider content-position="left"> {{ t('knowledgeAiDocument.documentTags') }} </el-divider>
				<span class="text-gray-400"> {{ t('knowledgeAiDocument.thisKnowledgeBaseHasNoTags') }} </span>
			</div>
		</div>

		<template #footer>
			<div class="dialog-footer">
				<el-button @click="handleClose"> {{ t('knowledgeAiDocument.cancel') }} </el-button>
				<el-button type="primary" @click="handleConfirm" :loading="loading"> {{ t('knowledgeAiDocument.confirm') }} </el-button>
			</div>
		</template>
	</el-drawer>
</template>

<script setup lang="ts" name="TagDrawer">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { ref, watch } from 'vue';
import { useMessage } from '/@/hooks/message';
import { getObj as getDocumentDetails, putObj as updateDocument } from '/@/api/knowledge/aiDocument';
import { getDetails as getDatasetDetails } from '/@/api/knowledge/aiDataset';
import { CircleCheck } from '@element-plus/icons-vue';

const props = defineProps({
	modelValue: {
		type: Boolean,
		default: false,
	},
	documentId: {
		type: [String, Number],
		default: '',
	},
});

const emit = defineEmits(['update:modelValue', 'refresh']);

const visible = ref(false);
const loading = ref(false);
const localTags = ref<string[]>([]);
const recommendTags = ref<string[]>([]);
const documentData = ref<any>(null);

// 监听 modelValue 变化
watch(
	() => props.modelValue,
	(val) => {
		visible.value = val;
		if (val && props.documentId) {
			loadDocumentTags();
		}
	},
	{ immediate: true }
);

// 监听 visible 变化，同步到父组件
watch(visible, (val) => {
	emit('update:modelValue', val);
});

// 加载文档标签和推荐标签
const loadDocumentTags = async () => {
	loading.value = true;
	try {
		// 获取文档详情
		const docRes: any = await getDocumentDetails(props.documentId);
		documentData.value = docRes.data;
		localTags.value = docRes.data.tags || [];

		// 获取所属知识库的标签作为推荐
		if (docRes.data.datasetId) {
			const datasetRes: any = await getDatasetDetails({ id: docRes.data.datasetId });
			recommendTags.value = datasetRes.data.tags || [];
		}
	} catch (error) {
		useMessage().error(t('knowledgeAiDocument.cannotLoadTags'));
	} finally {
		loading.value = false;
	}
};

// 判断标签是否被选中
const isTagSelected = (tag: string) => {
	return localTags.value.includes(tag);
};

// 切换标签选中状态
const toggleTag = (tag: string) => {
	const index = localTags.value.indexOf(tag);
	if (index > -1) {
		// 已选中，移除
		localTags.value.splice(index, 1);
	} else {
		// 未选中，添加
		localTags.value.push(tag);
	}
};

// 关闭抽屉
const handleClose = () => {
	visible.value = false;
	localTags.value = [];
	recommendTags.value = [];
	documentData.value = null;
};

// 确认保存
const handleConfirm = async () => {
	loading.value = true;
	try {
		await updateDocument({
			...documentData.value,
			tags: localTags.value,
		});
		useMessage().success(t('knowledgeAiDocument.tagsSaved'));
		emit('refresh');
		handleClose();
	} catch (error) {
		useMessage().error(t('knowledgeAiDocument.cannotSaveTags'));
	} finally {
		loading.value = false;
	}
};
</script>
