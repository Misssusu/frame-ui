<template>
	<div>
		<!-- 搜索和工具栏 -->
		<div class="flex items-center gap-3 flex-wrap mb-4">
			<el-input
				v-model="searchKeyword"
				:placeholder="t('knowledgeAiStorage.searchByKeywordOrTagOrUploadAnImageToSearchBy')"
				class="flex-1 min-w-[300px]"
				clearable
				@clear="handleSearch"
				@keyup.enter="handleSearch"
			>
				<template #prefix>
					<el-icon class="text-gray-400"><Search /></el-icon>
				</template>
				<template #append>
					<el-upload :action="uploadAction" :show-file-list="false" :before-upload="handleBeforeImageSearch" accept="image/*">
						<el-button icon="PictureFilled"> {{ t('knowledgeAiStorage.searchByImage') }} </el-button>
					</el-upload>
				</template>
			</el-input>

			<div class="flex items-center gap-2">
				<!-- 文件类型筛选 -->
				<el-select v-model="fileTypeFilter" :placeholder="t('knowledgeAiStorage.type')" clearable @change="handleSearch" class="w-[120px]">
					<el-option :label="t('knowledgeAiStorage.all')" value="" />
					<el-option :label="t('knowledgeAiStorage.image')" value="image">
						<el-icon class="mr-1"><Picture /></el-icon> {{ t('knowledgeAiStorage.image') }}
					</el-option>
					<el-option :label="t('knowledgeAiStorage.video')" value="video">
						<el-icon class="mr-1"><VideoCamera /></el-icon> {{ t('knowledgeAiStorage.video') }}
					</el-option>
					<el-option :label="t('knowledgeAiStorage.document')" value="document">
						<el-icon class="mr-1"><Document /></el-icon> {{ t('knowledgeAiStorage.document') }}
					</el-option>
					<el-option :label="t('knowledgeAiStorage.audio')" value="audio">
						<el-icon class="mr-1"><Headset /></el-icon> {{ t('knowledgeAiStorage.audio') }}
					</el-option>
				</el-select>

				<!-- 排序 -->
				<el-select v-model="sortBy" @change="handleSearch" class="w-[120px]">
					<el-option :label="t('knowledgeAiStorage.newest')" value="create_time" />
					<el-option :label="t('knowledgeAiStorage.name')" value="file_name" />
					<el-option :label="t('knowledgeAiStorage.size')" value="file_size" />
				</el-select>

				<!-- 批量操作 -->
				<el-button v-if="selectedCount > 0" icon="FolderOpened" @click="emit('batchMove')">
					{{ t('knowledgeAiStorage.moveCount', { count: selectedCount }) }}
				</el-button>
				<el-button v-if="selectedCount > 0" icon="Delete" type="danger" @click="emit('batchDelete')">
					{{ t('knowledgeAiStorage.deleteCount', { count: selectedCount }) }}
				</el-button>
			</div>
		</div>

		<!-- 选择提示 -->
		<div
			v-if="selectedCount > 0"
			class="flex items-center justify-between px-4 py-2.5 mb-4 bg-blue-50 dark:bg-[var(--next-color-disabled)] rounded-md"
		>
			<span class="text-sm text-blue-600 dark:text-[#1d9bf0]">
				<el-icon class="mr-1"><Select /></el-icon>
				<i18n-t keypath="knowledgeAiStorage.selectedFileCount" tag="span" scope="global"
					><template #count
						><strong>{{ selectedCount }}</strong></template
					></i18n-t
				>
			</span>
			<el-button link type="primary" @click="emit('cancelSelect')"> {{ t('knowledgeAiStorage.clearSelection') }} </el-button>
		</div>
	</div>
</template>

<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { ref, watch } from 'vue';

// Props
interface Props {
	selectedCount: number;
	uploadAction?: string;
}

withDefaults(defineProps<Props>(), {
	uploadAction: '/admin/sys-file/upload',
});

// Emits
const emit = defineEmits<{
	search: [params: { keyword: string; fileType: string; sortBy: string }];
	imageSearch: [file: File];
	batchMove: [];
	batchDelete: [];
	cancelSelect: [];
}>();

// 状态
const searchKeyword = ref('');
const fileTypeFilter = ref('');
const sortBy = ref('create_time');

// 搜索
const handleSearch = () => {
	emit('search', {
		keyword: searchKeyword.value,
		fileType: fileTypeFilter.value,
		sortBy: sortBy.value,
	});
};

// 以图搜图
const handleBeforeImageSearch = (file: File) => {
	emit('imageSearch', file);
	return false; // 阻止自动上传
};

// 监听排序变化
watch(sortBy, () => {
	handleSearch();
});
</script>
