<template>
	<el-drawer v-model="visible" :title="t('aiSkillsUi.skillSupportFiles')" size="40%" direction="rtl" :before-close="handleClose">
		<!-- 文件列表 -->
		<div v-loading="loading">
			<div v-if="filesList.length === 0 && !loading" class="text-center py-12">
				<el-empty :description="t('aiSkillsUi.noSupportFiles')" />
			</div>

			<div v-else class="space-y-4">
				<div
					v-for="(file, index) in filesList"
					:key="index"
					class="p-4 border border-gray-200 rounded-lg transition-all duration-200 hover:shadow-md dark:border-gray-700 dark:bg-gray-800"
				>
					<div class="flex items-start justify-between mb-3">
						<div class="flex-1">
							<h4 class="text-base font-medium text-gray-900 dark:text-white">
								{{ file.fileName || t('aiSkillsUi.unnamedFile') }}
							</h4>
							<p class="mt-1 text-sm text-gray-600 dark:text-gray-400">
								{{ file.filePath }}
							</p>
						</div>
						<el-tag size="small" type="info">{{ file.fileType || t('aiSkillsUi.unknown') }}</el-tag>
					</div>

					<!-- 文件详细信息 -->
					<div class="space-y-3">
						<div class="flex items-center text-xs text-gray-500">
							<span>{{ t('aiSkillsUi.size') }} {{ formatFileSize(file.fileSize) }}</span>
						</div>

						<!-- 文件内容预览 -->
						<p v-if="file.contentEncoding === 'base64'" class="text-xs text-gray-500 dark:text-gray-400">
							{{ t('aiSkillsUi.binaryAttachmentTheOriginalFileIsRetainedDuringInstallation') }}
						</p>
						<div v-else-if="file.fileContent">
							<h5 class="text-sm font-medium text-gray-700 dark:text-gray-300 mb-2">{{ t('aiSkillsUi.contentPreview') }}</h5>
							<div class="p-3 bg-gray-50 rounded dark:bg-gray-700 max-h-48 overflow-auto">
								<pre class="text-xs text-gray-800 dark:text-gray-200 whitespace-pre-wrap">{{ truncateContent(file.fileContent) }}</pre>
							</div>
						</div>
					</div>
				</div>
			</div>
		</div>

		<template #footer>
			<div class="flex justify-end">
				<el-button @click="handleClose">{{ t('aiSkillsUi.close') }}</el-button>
			</div>
		</template>
	</el-drawer>
</template>

<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { getSkillFiles } from '/@/api/knowledge/aiSkills';
import { useMessage } from '/@/hooks/message';

// 响应式数据
const visible = ref(false);
const loading = ref(false);
const filesList = ref<any[]>([]);
const skillInfo = reactive<any>({});

// 打开抽屉
const openDrawer = async (skillData: any) => {
	Object.assign(skillInfo, skillData);
	visible.value = true;
	await loadFiles(skillData.skillId);
};

// 加载文件列表
const loadFiles = async (skillId: string) => {
	loading.value = true;
	try {
		const { data } = await getSkillFiles(skillId);
		filesList.value = data || [];
	} catch (error: any) {
		useMessage().error(error.msg || t('aiSkillsUi.failedToLoadTheFileList'));
		filesList.value = [];
	} finally {
		loading.value = false;
	}
};

// 格式化文件大小
const formatFileSize = (size: number) => {
	if (!size) return t('aiSkillsUi.unknown');
	if (size < 1024) return size + ' B';
	if (size < 1024 * 1024) return (size / 1024).toFixed(2) + ' KB';
	return (size / (1024 * 1024)).toFixed(2) + ' MB';
};

// 截断内容
const truncateContent = (content: string, maxLength: number = 500) => {
	if (!content) return '';
	if (content.length <= maxLength) return content;
	return content.substring(0, maxLength) + '...';
};

// 关闭抽屉
const handleClose = () => {
	visible.value = false;
	filesList.value = [];
	Object.keys(skillInfo).forEach((key) => delete skillInfo[key]);
};

// 暴露方法
defineExpose({
	openDrawer,
});
</script>
