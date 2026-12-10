<template>
	<div class="layout-padding-auto layout-padding-view">
		<!-- 上传按钮区域 -->
		<el-row class="mb8">
			<el-button type="primary" icon="Upload" @click="handleUpload" class="w-full"> {{ t('knowledgeAiStorage.uploadImage') }} </el-button>
		</el-row>

		<el-scrollbar class="h-[calc(100%-60px)]">
			<!-- 系统分组 -->
			<div class="mb-5">
				<div class="flex items-center justify-between px-3 py-2 text-sm font-semibold">{{ t('knowledgeAiStorage.systemGroups') }}</div>
				<div
					class="flex items-center gap-2 px-3 py-2.5 my-1 cursor-pointer rounded-md transition-all duration-200 hover:bg-gray-100 dark:hover:bg-[var(--next-color-hover)]"
					:class="currentGroupId === undefined ? 'bg-blue-50 text-blue-600 dark:bg-[var(--next-color-disabled)] dark:text-[#1d9bf0]' : ''"
					@click="handleGroupClick(undefined)"
				>
					<el-icon><Folder /></el-icon>
					<span class="flex-1"> {{ t('knowledgeAiStorage.allFiles') }} </span>
					<el-tag v-if="stats.total" size="small" type="info" round>{{ stats.total }}</el-tag>
				</div>
				<div
					class="flex items-center gap-2 px-3 py-2.5 my-1 cursor-pointer rounded-md transition-all duration-200 hover:bg-gray-100 dark:hover:bg-[var(--next-color-hover)]"
					:class="currentGroupId === 'recent' ? 'bg-blue-50 text-blue-600 dark:bg-[var(--next-color-disabled)] dark:text-[#1d9bf0]' : ''"
					@click="handleGroupClick('recent')"
				>
					<el-icon><Clock /></el-icon>
					<span class="flex-1"> {{ t('knowledgeAiStorage.recentUploads') }} </span>
				</div>
			</div>

			<!-- 自定义分组 -->
			<div class="mb-5">
				<div class="flex items-center justify-between px-3 py-2 text-sm font-semibold">
					{{ t('knowledgeAiStorage.myGroups') }} <el-button link icon="Plus" size="small" @click="handleAddGroup" />
				</div>
				<el-tree
					:data="groupList"
					:props="{ label: 'groupName', children: 'children' }"
					node-key="id"
					:expand-on-click-node="false"
					:current-node-key="currentGroupId"
					@node-click="handleCustomGroupClick"
				>
					<template #default="{ node, data }">
						<span class="flex items-center justify-between flex-1 pr-2 group">
							<span class="flex items-center gap-1.5">
								<el-icon><FolderOpened /></el-icon>
								{{ node.label }}
							</span>
							<span class="hidden group-hover:inline-block" @click.stop>
								<el-button-group>
									<el-button link icon="Edit" size="small" @click.stop="handleEditGroup(data)"></el-button>
									<el-button link icon="Delete" size="small" v-if="!data.isSystem" @click.stop="handleDeleteGroup(data)"></el-button>
								</el-button-group>
							</span>
						</span>
					</template>
				</el-tree>
			</div>
		</el-scrollbar>
	</div>
</template>

<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { type GroupInfo } from '/@/api/knowledge/storageGroup';

// Props
interface Props {
	groupList: GroupInfo[];
	currentGroupId?: string;
	stats: {
		total: number;
	};
}

defineProps<Props>();

// Emits
const emit = defineEmits<{
	upload: [];
	groupClick: [groupId: string | undefined];
	addGroup: [];
	editGroup: [data: GroupInfo];
	deleteGroup: [data: GroupInfo];
}>();

// 事件处理
const handleUpload = () => {
	emit('upload');
};

const handleGroupClick = (groupId: string | undefined) => {
	emit('groupClick', groupId);
};

const handleCustomGroupClick = (data: GroupInfo) => {
	emit('groupClick', data.id);
};

const handleAddGroup = () => {
	emit('addGroup');
};

const handleEditGroup = (data: GroupInfo) => {
	emit('editGroup', data);
};

const handleDeleteGroup = (data: GroupInfo) => {
	emit('deleteGroup', data);
};
</script>
