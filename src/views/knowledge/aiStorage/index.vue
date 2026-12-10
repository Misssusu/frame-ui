<template>
	<div class="layout-padding">
		<splitpanes class="h-[calc(100vh-20px)]">
			<!-- 左侧分组面板 -->
			<pane size="25" class="ml2">
				<GroupPanel
					:group-list="groupList"
					:current-group-id="currentGroupId"
					:stats="stats"
					@upload="uploadDialogVisible = true"
					@group-click="handleGroupClick"
					@add-group="handleAddGroup"
					@edit-group="handleEditGroup"
					@delete-group="handleDeleteGroup"
				/>
			</pane>

			<!-- 右侧主内容区 -->
			<pane class="ml2">
				<div class="layout-padding-auto layout-padding-view">
					<!-- 搜索工具栏 -->
					<SearchToolbar
						:selected-count="selectedFiles.length"
						@search="handleSearch"
						@image-search="handleImageSearch"
						@batch-move="batchMoveDialogVisible = true"
						@batch-delete="handleBatchDelete"
						@cancel-select="selectedFiles = []"
					/>

					<!-- 文件网格展示 -->
					<el-scrollbar class="h-[calc(100%-120px)]" v-loading="loading">
						<el-empty v-if="fileList.length === 0 && !loading" :description="t('knowledgeAiStorage.noData')" />

						<div v-else class="grid grid-cols-1 gap-4 px-1 pb-5 md:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
							<el-card
								v-for="file in fileList"
								:key="file.fileId"
								:body-style="{ padding: '0' }"
								shadow="hover"
								class="group relative cursor-pointer transition-all duration-300 rounded-lg overflow-hidden hover:-translate-y-1 hover:shadow-lg dark:bg-[var(--next-color-disabled)] dark:border-[var(--next-border-color)] dark:hover:bg-[var(--next-color-hover)]"
								:class="selectedFiles.includes(file.fileId) ? 'border-blue-500 ring-2 ring-blue-100 dark:ring-blue-900' : ''"
							>
								<!-- 选择框 -->
								<el-checkbox
									class="absolute top-2 left-2 z-10 bg-white/90 dark:bg-black/60 rounded p-0.5"
									:model-value="selectedFiles.includes(file.fileId)"
									@change="handleSelectFile(file.fileId)"
								/>

								<!-- 图片预览 -->
								<el-image
									:src="getImageUrl(file.fileUrl, baseURL)"
									fit="cover"
									class="w-full h-[200px] block"
									:preview-src-list="[getImageUrl(file.fileUrl, baseURL)]"
									:initial-index="0"
									preview-teleported
									@click.stop="handlePreview(file)"
								>
									<template #error>
										<div class="flex items-center justify-center w-full h-full text-gray-400 bg-gray-100 dark:bg-gray-800">
											<el-icon :size="40">
												<Picture />
											</el-icon>
										</div>
									</template>
								</el-image>

								<!-- 文件信息 -->
								<div class="p-3">
									<div class="text-sm font-medium mb-1.5 overflow-hidden text-ellipsis whitespace-nowrap" :title="file.fileName">
										{{ file.fileName }}
									</div>
									<div class="flex items-center gap-1.5 text-xs text-gray-500">
										<span>{{ formatFileSize(file.fileSize) }}</span>
										<span class="font-bold">•</span>
										<span>{{ parseTime(file.createTime) }}</span>
									</div>
								</div>

								<!-- 操作按钮 -->
								<div
									class="absolute p-1 transition-opacity duration-300 rounded-md opacity-0 bottom-3 right-3 group-hover:opacity-100 bg-white/95 dark:bg-black/80"
								>
									<el-button-group>
										<el-button icon="View" size="small" @click.stop="handleViewDetail(file)" :title="t('knowledgeAiStorage.previewDetails')" />
										<el-button icon="Download" size="small" @click.stop="handleDownload(file)" :title="t('knowledgeAiStorage.download')" />
										<el-button icon="FolderOpened" size="small" @click.stop="handleMoveFile(file)" :title="t('knowledgeAiStorage.move')" />
										<el-button icon="Delete" size="small" type="danger" @click.stop="handleDelete(file)" :title="t('knowledgeAiStorage.delete')" />
									</el-button-group>
								</div>
							</el-card>
						</div>

						<!-- 分页 -->
						<div v-if="total > 0" class="flex justify-center py-5">
							<el-pagination
								v-model:current-page="currentPage"
								v-model:page-size="pageSize"
								:total="total"
								:page-sizes="[12, 24, 48, 96]"
								layout="total, sizes, prev, pager, next, jumper"
								@current-change="handlePageChange"
								@size-change="handleSizeChange"
							/>
						</div>
					</el-scrollbar>
				</div>
			</pane>
		</splitpanes>

		<!-- 上传对话框 -->
		<el-dialog v-model="uploadDialogVisible" :title="t('knowledgeAiStorage.uploadImage')" width="600px" draggable @close="handleDialogClose">
			<upload-file
				v-model="uploadFileList"
				:limit="20"
				:file-size="2"
				:file-type="['png', 'jpg', 'jpeg']"
				type="default"
				@change="handleUploadChange"
			/>

			<template #footer>
				<el-button @click="uploadDialogVisible = false"> {{ t('knowledgeAiStorage.close') }} </el-button>
			</template>
		</el-dialog>

		<!-- 分组管理对话框 -->
		<el-dialog
			v-model="groupDialogVisible"
			:title="groupForm.id ? t('knowledgeAiStorage.editGroup') : t('knowledgeAiStorage.createGroup')"
			width="500px"
			draggable
		>
			<el-form :model="groupForm" :rules="groupRules" ref="groupFormRef" label-width="100px">
				<el-form-item :label="t('knowledgeAiStorage.groupName')" prop="groupName">
					<el-input v-model="groupForm.groupName" :placeholder="t('knowledgeAiStorage.enterAGroupName')" />
				</el-form-item>
				<el-form-item :label="t('knowledgeAiStorage.parentGroup')" prop="parentId">
					<el-tree-select
						v-model="groupForm.parentId"
						:data="groupList"
						:props="{ label: 'groupName', value: 'id', children: 'children' }"
						check-strictly
						:render-after-expand="false"
						clearable
						style="width: 100%"
					/>
				</el-form-item>
				<el-form-item :label="t('knowledgeAiStorage.groupDescription')" prop="description">
					<el-input v-model="groupForm.description" type="textarea" :placeholder="t('knowledgeAiStorage.enterAGroupDescription')" :rows="3" />
				</el-form-item>
			</el-form>

			<template #footer>
				<el-button @click="groupDialogVisible = false"> {{ t('knowledgeAiStorage.cancel') }} </el-button>
				<el-button type="primary" @click="handleSaveGroup"> {{ t('knowledgeAiStorage.confirm') }} </el-button>
			</template>
		</el-dialog>

		<!-- 批量移动对话框 -->
		<el-dialog v-model="batchMoveDialogVisible" :title="t('knowledgeAiStorage.moveTo')" width="400px" draggable>
			<el-tree-select
				v-model="moveToGroupId"
				:data="groupList"
				:props="{ label: 'groupName', value: 'id', children: 'children' }"
				check-strictly
				:render-after-expand="false"
				clearable
				style="width: 100%"
			/>

			<template #footer>
				<el-button @click="batchMoveDialogVisible = false"> {{ t('knowledgeAiStorage.cancel') }} </el-button>
				<el-button type="primary" @click="handleConfirmBatchMove"> {{ t('knowledgeAiStorage.confirm') }} </el-button>
			</template>
		</el-dialog>

		<!-- 移动单个文件对话框 -->
		<el-dialog v-model="moveDialogVisible" :title="t('knowledgeAiStorage.moveTo')" width="400px" draggable>
			<el-tree-select
				v-model="moveToGroupId"
				:data="groupList"
				:props="{ label: 'groupName', value: 'id', children: 'children' }"
				check-strictly
				:render-after-expand="false"
				clearable
				style="width: 100%"
			/>

			<template #footer>
				<el-button @click="moveDialogVisible = false"> {{ t('knowledgeAiStorage.cancel') }} </el-button>
				<el-button type="primary" @click="handleConfirmMove"> {{ t('knowledgeAiStorage.confirm') }} </el-button>
			</template>
		</el-dialog>

		<!-- 文件详情对话框 -->
		<FileDetail v-model="detailDialogVisible" :file-id="currentFileId" />
	</div>
</template>

<script setup lang="ts" name="aiStorage">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { ref, reactive, onMounted } from 'vue';
import { Splitpanes, Pane } from 'splitpanes';
import 'splitpanes/dist/splitpanes.css';
import { ElMessage, ElMessageBox } from 'element-plus';
import type { FormInstance, FormRules } from 'element-plus';
import UploadFile from '/@/components/Upload/index.vue';
import GroupPanel from './group.vue';
import SearchToolbar from './search.vue';
import FileDetail from './detail.vue';
import other from '/@/utils/other';

// API
import { saveFileInfo, delFile, batchDelFile, moveFile, batchMoveFile, type FileInfo } from '/@/api/knowledge/storage';
import { addGroup, updateGroup, delGroup, type GroupInfo } from '/@/api/knowledge/storageGroup';
// 包装函数
import {
	loadGroupsWrapper,
	loadStatsWrapper,
	loadFilesWrapper,
	searchFilesWrapper,
	searchByImageWrapper,
	checkModifyPermission,
	getImageUrl,
} from './simpleData';

// 状态定义
const uploadDialogVisible = ref(false);
const groupDialogVisible = ref(false);
const batchMoveDialogVisible = ref(false);
const moveDialogVisible = ref(false);
const detailDialogVisible = ref(false);
const uploadFileList = ref<string>('');
const groupList = ref<GroupInfo[]>([]);
const fileList = ref<FileInfo[]>([]);
const selectedFiles = ref<string[]>([]);
const currentGroupId = ref<string | undefined>(undefined);
const currentPage = ref(1);
const pageSize = ref(12);
const total = ref(0);
const loading = ref(false);
const currentFile = ref<FileInfo | null>(null);
const currentFileId = ref<string | undefined>(undefined);
const moveToGroupId = ref<string | undefined>();
const groupFormRef = ref<FormInstance>();
const stats = ref({
	total: 0,
});

// 分组表单
const groupForm = reactive<Partial<GroupInfo>>({
	id: undefined,
	groupName: '',
	parentId: undefined,
	description: '',
});

// 分组表单验证规则
const groupRules = computed<FormRules>(() => ({
	groupName: [{ required: true, message: t('knowledgeAiStorage.enterAGroupName'), trigger: 'blur' }],
}));

// 格式化文件大小 (使用 computed 缓存)
const formatFileSize = (bytes: number) => {
	if (bytes === 0) return '0 B';
	const k = 1024;
	const sizes = ['B', 'KB', 'MB', 'GB'];
	const i = Math.floor(Math.log(bytes) / Math.log(k));
	return (bytes / Math.pow(k, i)).toFixed(2) + ' ' + sizes[i];
};

// 加载分组列表
const loadGroups = async () => {
	groupList.value = await loadGroupsWrapper();
};

// 加载统计信息
const loadStats = async () => {
	stats.value = await loadStatsWrapper();
};

// 加载文件列表
const loadFiles = async (groupId?: number | string) => {
	loading.value = true;
	try {
		const { records, total: totalCount } = await loadFilesWrapper(groupId, currentPage.value, pageSize.value);
		fileList.value = records;
		total.value = totalCount;
	} catch {
		ElMessage.error(t('knowledgeAiStorage.cannotLoad'));
	} finally {
		loading.value = false;
	}
};

// 分组点击
const handleGroupClick = (groupId: string | undefined) => {
	currentGroupId.value = groupId;
	currentPage.value = 1;
	selectedFiles.value = [];
	loadFiles(groupId);
};

// 文本搜索 - 调用 AI 语义搜索接口
const handleSearch = async (params: { keyword: string; fileType: string; sortBy: string }) => {
	// 如果没有关键字,则加载当前分组的文件列表
	if (!params.keyword.trim()) {
		loadFiles(currentGroupId.value);
		return;
	}

	loading.value = true;
	try {
		const { records, total: totalCount } = await searchFilesWrapper(params, currentPage.value, pageSize.value);
		fileList.value = records;
		total.value = totalCount;
	} catch {
		ElMessage.error(t('knowledgeAiStorage.searchFailed'));
	} finally {
		loading.value = false;
	}
};

// 以图搜图 - 调用 AI 图片搜索接口
const handleImageSearch = async (file: File) => {
	loading.value = true;
	try {
		const { records, total: totalCount } = await searchByImageWrapper(file, currentPage.value, pageSize.value);
		fileList.value = records;
		total.value = totalCount;
		ElMessage.success(t('knowledgeAiStorage.foundCountSimilarImages', { count: totalCount }));
	} catch {
		ElMessage.error(t('knowledgeAiStorage.imageSearchFailed'));
	} finally {
		loading.value = false;
	}
};

// 获取文件类型
const getFileType = (fileName: string): string => {
	const ext = fileName.split('.').pop()?.toLowerCase() || '';
	const imageExts = ['png', 'jpg', 'jpeg', 'gif', 'webp', 'bmp', 'svg'];
	const videoExts = ['mp4', 'avi', 'mov', 'wmv', 'flv', 'mkv'];
	const audioExts = ['mp3', 'wav', 'flac', 'aac', 'ogg'];
	const docExts = ['pdf', 'doc', 'docx', 'xls', 'xlsx', 'ppt', 'pptx', 'txt'];

	if (imageExts.includes(ext)) return 'image';
	if (videoExts.includes(ext)) return 'video';
	if (audioExts.includes(ext)) return 'audio';
	if (docExts.includes(ext)) return 'document';
	return 'other';
};

// 上传变更回调 - 自动保存文件信息
const handleUploadChange = async (value: string, files: any[]) => {
	uploadFileList.value = value;

	// 检查修改权限
	if (!checkModifyPermission(t('knowledgeAiStorage.upload'))) {
		return;
	}

	// 只在有新文件上传时处理(文件数量增加)
	if (files && files.length > 0) {
		try {
			// 获取最新上传的文件(最后一个)
			const latestFile = files[files.length - 1];

			// 构建文件信息对象,使用上传组件返回的完整信息
			const fileInfo = {
				fileName: latestFile.fileName || latestFile.name,
				fileType: getFileType(latestFile.fileName || latestFile.name),
				fileSize: latestFile.fileSize || 0,
				fileUrl: latestFile.url, // 使用完整的URL(包含参数)
				storagePath: latestFile.fileUrl, // 存储路径
				groupId: currentGroupId.value !== 'recent' ? currentGroupId.value : undefined,
				autoAnalyze: true,
			};

			// 调用API保存文件信息
			await saveFileInfo(fileInfo);
			ElMessage.success(t('knowledgeAiStorage.fileNameUploaded', { name: fileInfo.fileName }));

			// 刷新文件列表和统计
			await loadFiles(currentGroupId.value);
			await loadStats();
		} catch {
			ElMessage.error(t('knowledgeAiStorage.cannotSaveFileInformation'));
		}
	}
};

// 对话框关闭回调
const handleDialogClose = () => {
	uploadFileList.value = '';
};

// 添加分组
const handleAddGroup = () => {
	Object.assign(groupForm, {
		id: undefined,
		groupName: '',
		parentId: undefined,
		description: '',
	});
	groupDialogVisible.value = true;
};

// 编辑分组
const handleEditGroup = (data: GroupInfo) => {
	Object.assign(groupForm, data);
	groupDialogVisible.value = true;
};

// 保存分组
const handleSaveGroup = async () => {
	if (!groupFormRef.value) return;

	// 检查修改权限
	if (!checkModifyPermission(t('knowledgeAiStorage.manageGroups'))) {
		return;
	}

	await groupFormRef.value.validate(async (valid) => {
		if (valid) {
			try {
				if (groupForm.id) {
					await updateGroup(groupForm);
					ElMessage.success(t('knowledgeAiStorage.changesSaved'));
				} else {
					await addGroup(groupForm);
					ElMessage.success(t('knowledgeAiStorage.added'));
				}

				groupDialogVisible.value = false;
				await loadGroups();
			} catch {
				ElMessage.error(t('knowledgeAiStorage.cannotSave'));
			}
		}
	});
};

// 删除分组
const handleDeleteGroup = async (data: GroupInfo) => {
	// 检查修改权限
	if (!checkModifyPermission(t('knowledgeAiStorage.manageGroups'))) {
		return;
	}

	try {
		await ElMessageBox.confirm(t('knowledgeAiStorage.deleteThisGroup'), t('knowledgeAiStorage.message'), {
			confirmButtonText: t('knowledgeAiStorage.confirm'),
			cancelButtonText: t('knowledgeAiStorage.cancel'),
			type: 'warning',
		});

		await delGroup(data.id);
		ElMessage.success(t('knowledgeAiStorage.deleted'));
		await loadGroups();

		if (currentGroupId.value === data.id) {
			handleGroupClick(undefined);
		}
	} catch (error) {
		if (error !== 'cancel') {
			ElMessage.error(t('knowledgeAiStorage.cannotDelete'));
		}
	}
};

// 选择文件
const handleSelectFile = (fileId: string) => {
	const index = selectedFiles.value.indexOf(fileId);
	if (index > -1) {
		selectedFiles.value.splice(index, 1);
	} else {
		selectedFiles.value.push(fileId);
	}
};

// 预览 - 点击图片时触发
const handlePreview = () => {
	// Element Plus 的 el-image 组件已经内置了预览功能
};

// 查看详情
const handleViewDetail = (file: FileInfo) => {
	currentFileId.value = file.fileId;
	detailDialogVisible.value = true;
};

// 下载
const handleDownload = (file: FileInfo) => {
	// 使用 other.ts 中的 downBlobFile 工具类下载文件
	other.downBlobFile(file.fileUrl, {}, file.fileName);
};

// 移动文件
const handleMoveFile = (file: FileInfo) => {
	currentFile.value = file;
	moveToGroupId.value = file.groupId;
	moveDialogVisible.value = true;
};

// 确认移动
const handleConfirmMove = async () => {
	if (!currentFile.value) return;

	// 检查修改权限
	if (!checkModifyPermission(t('knowledgeAiStorage.move'))) {
		return;
	}

	try {
		await moveFile(currentFile.value.fileId, moveToGroupId.value!);
		ElMessage.success(t('knowledgeAiStorage.moved'));
		moveDialogVisible.value = false;
		await loadFiles(currentGroupId.value);
	} catch {
		ElMessage.error(t('knowledgeAiStorage.operationFailed'));
	}
};

// 批量移动
const handleConfirmBatchMove = async () => {
	if (selectedFiles.value.length === 0) return;

	// 检查修改权限
	if (!checkModifyPermission(t('knowledgeAiStorage.moveSelectedFiles'))) {
		return;
	}

	try {
		await batchMoveFile(selectedFiles.value, moveToGroupId.value!);
		ElMessage.success(t('knowledgeAiStorage.moved'));
		batchMoveDialogVisible.value = false;
		selectedFiles.value = [];
		await loadFiles(currentGroupId.value);
	} catch {
		ElMessage.error(t('knowledgeAiStorage.operationFailed'));
	}
};

// 删除文件
const handleDelete = async (file: FileInfo) => {
	// 检查修改权限
	if (!checkModifyPermission(t('knowledgeAiStorage.delete'))) {
		return;
	}

	try {
		await ElMessageBox.confirm(t('knowledgeAiStorage.deleteThisFile'), t('knowledgeAiStorage.message'), {
			confirmButtonText: t('knowledgeAiStorage.confirm'),
			cancelButtonText: t('knowledgeAiStorage.cancel'),
			type: 'warning',
		});

		await delFile(file.fileId);
		ElMessage.success(t('knowledgeAiStorage.deleted'));
		await loadFiles(currentGroupId.value);
		await loadStats();
	} catch (error) {
		if (error !== 'cancel') {
			ElMessage.error(t('knowledgeAiStorage.cannotDelete'));
		}
	}
};

// 批量删除
const handleBatchDelete = async () => {
	if (selectedFiles.value.length === 0) return;

	// 检查修改权限
	if (!checkModifyPermission(t('knowledgeAiStorage.deleteSelectedFiles'))) {
		return;
	}

	try {
		await ElMessageBox.confirm(
			t('knowledgeAiStorage.deleteTheCountSelectedFiles', { count: selectedFiles.value.length }),
			t('knowledgeAiStorage.message'),
			{
				confirmButtonText: t('knowledgeAiStorage.confirm'),
				cancelButtonText: t('knowledgeAiStorage.cancel'),
				type: 'warning',
			}
		);

		await batchDelFile(selectedFiles.value);
		ElMessage.success(t('knowledgeAiStorage.deleted'));
		selectedFiles.value = [];
		await loadFiles(currentGroupId.value);
		await loadStats();
	} catch (error) {
		if (error !== 'cancel') {
			ElMessage.error(t('knowledgeAiStorage.cannotDelete'));
		}
	}
};

// 分页变化
const handlePageChange = (page: number) => {
	currentPage.value = page;
	loadFiles(currentGroupId.value);
};

const handleSizeChange = (size: number) => {
	pageSize.value = size;
	currentPage.value = 1;
	loadFiles(currentGroupId.value);
};

// 初始化
onMounted(async () => {
	await loadGroups();
	await loadStats();
	await loadFiles();
});
</script>

<style scoped>
/* 文件详情对话框样式 */
.space-y-4 > * + * {
	margin-top: 1rem;
}
</style>
