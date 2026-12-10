<template>
	<el-dialog v-model="visible" :title="t('knowledgeAiStorage.fileDetails')" width="800px" draggable @close="handleClose">
		<div v-loading="loading" class="space-y-4">
			<template v-if="fileDetail">
				<!-- 文件预览 -->
				<div class="flex justify-center p-4 rounded-lg bg-gray-50 dark:bg-gray-800">
					<el-image
						v-if="fileDetail.fileType === 'image'"
						:src="getImageUrl(fileDetail.fileUrl, baseURL)"
						fit="contain"
						class="max-h-[400px]"
						:preview-src-list="[getImageUrl(fileDetail.fileUrl, baseURL)]"
						preview-teleported
					/>
				</div>

				<!-- 文件信息 -->
				<el-descriptions :column="2" border>
					<el-descriptions-item :label="t('knowledgeAiStorage.fileName')">{{ fileDetail.fileName }}</el-descriptions-item>
					<el-descriptions-item :label="t('knowledgeAiStorage.fileType')">{{ fileDetail.fileType }}</el-descriptions-item>
					<el-descriptions-item :label="t('knowledgeAiStorage.fileSize')">{{ formatFileSize(fileDetail.fileSize) }}</el-descriptions-item>
					<el-descriptions-item :label="t('knowledgeAiStorage.uploadedAt')">{{ parseTime(fileDetail.createTime) }}</el-descriptions-item>
					<el-descriptions-item :label="t('knowledgeAiStorage.aiAnalysisStatus')">
						<el-tag :type="fileDetail.aiAnalyzed ? 'success' : 'info'">
							{{ fileDetail.aiAnalyzed === '1' ? t('knowledgeAiStorage.analyzed') : t('knowledgeAiStorage.notAnalyzed') }}
						</el-tag>
					</el-descriptions-item>
					<el-descriptions-item v-if="fileDetail.viewCount" :label="t('knowledgeAiStorage.viewCount')">
						{{ fileDetail.viewCount }}
					</el-descriptions-item>
					<el-descriptions-item v-if="fileDetail.width && fileDetail.height" :label="t('knowledgeAiStorage.dimensions')" :span="2">
						{{ fileDetail.width }} × {{ fileDetail.height }}
					</el-descriptions-item>
					<el-descriptions-item v-if="fileDetail.md5" label="MD5" :span="2">
						<span class="font-mono text-xs">{{ fileDetail.md5 }}</span>
					</el-descriptions-item>
				</el-descriptions>

				<!-- AI 内容描述 -->
				<div v-if="fileDetail.aiContent">
					<div class="mb-2 text-sm font-medium">{{ t('knowledgeAiStorage.aiContentDescription') }}</div>
					<div class="p-3 rounded-lg bg-gray-50 dark:bg-gray-800">
						{{ fileDetail.aiContent }}
					</div>
				</div>

				<!-- 扩展信息 -->
				<div v-if="fileDetail.extInfo">
					<div class="mb-2 text-sm font-medium">{{ t('knowledgeAiStorage.additionalInformation') }}</div>
					<div class="p-3 rounded-lg bg-gray-50 dark:bg-gray-800">
						<pre class="text-xs">{{ JSON.stringify(fileDetail.extInfo, null, 2) }}</pre>
					</div>
				</div>
			</template>

			<el-empty v-else :description="t('knowledgeAiStorage.fileInformationNotFound')" />
		</div>

		<template #footer>
			<el-button @click="handleClose"> {{ t('knowledgeAiStorage.close') }} </el-button>
			<el-button v-if="fileDetail" type="primary" icon="Download" @click="handleDownload"> {{ t('knowledgeAiStorage.download') }} </el-button>
		</template>
	</el-dialog>
</template>

<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { ref, watch } from 'vue';
import { ElMessage } from 'element-plus';
import { getFileDetail, type FileInfo } from '/@/api/knowledge/storage';
import { getImageUrl } from './simpleData';
import other from '/@/utils/other';

// Props
interface Props {
	modelValue: boolean;
	fileId?: string;
}

const props = withDefaults(defineProps<Props>(), {
	modelValue: false,
	fileId: undefined,
});

// Emits
const emit = defineEmits<{
	(e: 'update:modelValue', value: boolean): void;
}>();

// 状态
const visible = ref(false);
const loading = ref(false);
const fileDetail = ref<FileInfo | null>(null);

// 监听弹窗显示状态
watch(
	() => props.modelValue,
	(val) => {
		visible.value = val;
		if (val && props.fileId) {
			loadFileDetail(props.fileId);
		}
	},
	{ immediate: true }
);

// 监听 visible 变化同步到父组件
watch(visible, (val) => {
	emit('update:modelValue', val);
});

// 格式化文件大小
const formatFileSize = (bytes: number) => {
	if (bytes === 0) return '0 B';
	const k = 1024;
	const sizes = ['B', 'KB', 'MB', 'GB'];
	const i = Math.floor(Math.log(bytes) / Math.log(k));
	return (bytes / Math.pow(k, i)).toFixed(2) + ' ' + sizes[i];
};

// 加载文件详情
const loadFileDetail = async (fileId: string) => {
	loading.value = true;
	try {
		const { data } = await getFileDetail(fileId);
		fileDetail.value = data;
	} catch {
		ElMessage.error(t('knowledgeAiStorage.cannotLoadFileDetails'));
		fileDetail.value = null;
	} finally {
		loading.value = false;
	}
};

// 关闭弹窗
const handleClose = () => {
	visible.value = false;
	fileDetail.value = null;
};

// 下载文件
const handleDownload = () => {
	if (!fileDetail.value) return;
	other.downBlobFile(fileDetail.value.fileUrl, {}, fileDetail.value.fileName);
};

// 暴露方法供父组件调用
defineExpose({
	loadFileDetail,
});
</script>

<style scoped>
/* 文件详情对话框样式 */
.space-y-4 > * + * {
	margin-top: 1rem;
}
</style>
