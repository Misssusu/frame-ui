<template>
	<div class="flex flex-col w-full h-full">
		<!-- 标题栏 -->
		<div class="flex items-center justify-between px-5 py-4 border-b border-base-300/60 dark:border-base-content/10">
			<h3 class="text-base font-bold tracking-tight text-base-content">{{ title || $t('aiChatUi.generationHistory2') }}</h3>
			<slot name="header-actions">
				<button
					@click="refreshHistory"
					class="p-1.5 rounded-full hover:bg-base-200 dark:hover:bg-base-content/10 transition-colors text-base-content/40 hover:text-base-content"
					:class="{ 'animate-spin': loading }"
				>
					<el-icon><Refresh /></el-icon>
				</button>
			</slot>
		</div>

		<!-- 内容区 -->
		<div class="flex-1 px-4 py-3 overflow-y-auto">
			<!-- 加载中 -->
			<div v-if="loading && !historyItems.length" class="flex items-center justify-center py-12">
				<el-icon class="text-primary animate-spin" size="28"><Loading /></el-icon>
			</div>

			<!-- 空状态 -->
			<div v-else-if="!historyItems.length" class="flex flex-col items-center justify-center py-12 text-base-content/40">
				<el-icon size="32" class="mb-2"><DocumentRemove /></el-icon>
				<span class="text-sm">{{ emptyText || $t('aiChatUi.noHistory2') }}</span>
			</div>

			<!-- 历史列表 -->
			<div v-else class="space-y-1">
				<div
					v-for="row in historyItems"
					:key="row.id"
					@dblclick="handleItemClick(row)"
					class="flex items-center gap-3 px-3 py-3 transition-all cursor-pointer group rounded-xl hover:bg-base-200/60 dark:hover:bg-base-content/5"
				>
					<!-- 状态图标 -->
					<div
						class="flex items-center justify-center flex-shrink-0 rounded-lg w-7 h-7"
						:class="row.materialStatus === 'Succeed' || !row.materialStatus ? 'bg-primary/10 text-primary' : 'bg-base-200 text-base-content/30'"
					>
						<el-icon :size="14">
							<component :is="row.materialStatus === 'InProgress' || row.materialStatus === 'InQueue' ? Loading : Promotion" />
						</el-icon>
					</div>

					<!-- 内容 -->
					<div class="flex-1 min-w-0">
						<p class="text-sm font-medium truncate text-base-content">{{ row.prompt || $t('aiChatUi.noDescription') }}</p>
						<p v-if="showTimeColumn && row.createTime" class="text-xs text-base-content/40 mt-0.5">{{ row.createTime }}</p>
						<span v-if="showStatusColumn && row.materialStatus" class="text-[10px] text-base-content/40">{{ row.materialStatus }}</span>
					</div>

					<!-- 操作按钮（hover 显示） -->
					<div class="flex items-center flex-shrink-0 gap-1 transition-opacity opacity-0 group-hover:opacity-100">
						<button
							v-if="materialType === 'Video' && (row.materialStatus === 'InProgress' || row.materialStatus === 'InQueue')"
							@click.stop="handleRefreshStatus(row)"
							class="p-1 transition-colors rounded-lg hover:bg-primary/10 text-primary"
						>
							<el-icon :size="14" :class="{ 'animate-spin': row.refreshing }"><RefreshRight /></el-icon>
						</button>
						<button @click.stop="handleDelete(row)" class="p-1 transition-colors rounded-lg hover:bg-error/10 text-error/60 hover:text-error">
							<el-icon :size="14" :class="{ 'animate-spin': row.deleting }"><Delete /></el-icon>
						</button>
					</div>
				</div>
			</div>
		</div>

		<!-- 分页 -->
		<div
			v-if="showPagination && historyItems.length"
			class="px-4 py-3 border-t border-base-300/60 dark:border-base-content/10 bg-base-200/30 dark:bg-base-300/10"
		>
			<el-pagination
				v-model:current-page="currentPage"
				v-model:page-size="pageSize"
				:page-sizes="pageSizes"
				:total="total"
				:layout="paginationLayout"
				size="small"
				background
				@size-change="handleSizeChange"
				@current-change="handleCurrentChange"
				class="flex justify-center"
			/>
		</div>
	</div>
</template>

<script lang="ts" setup>
import { i18n } from '/@/i18n';

import { Loading, RefreshRight, Refresh, Delete, DocumentRemove, Promotion } from '@element-plus/icons-vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { fetchList, delObjs } from '/@/api/knowledge/aiMaterialLog';
import { getVideoCompletionStatus } from '/@/api/knowledge/aiGen';
import { AiModelType } from '/@/utils/aiModel';
import { Local } from '/@/utils/storage';

export interface HistoryItem {
	id?: string;
	url: string;
	thumbnail: string;
	prompt: string;
	localUrl?: string;
	createTime?: string;
	deleting?: boolean;
	refreshing?: boolean;
	materialStatus?: string;
	originalUrl?: string;
}

const props = defineProps({
	title: {
		type: String,
		default: '',
	},
	materialType: {
		type: String,
		default: 'Video',
		validator: (value: string) => ['Video', 'Image', 'Audio', 'Text', 'Voice'].includes(value),
	},
	externalItems: {
		type: Array as () => HistoryItem[],
		default: null,
	},
	thumbnailAlt: {
		type: String,
		default: 'Thumbnail',
	},
	emptyText: {
		type: String,
		default: '',
	},
	autoLoad: {
		type: Boolean,
		default: true,
	},
	showTimeColumn: {
		type: Boolean,
		default: true,
	},
	showStatusColumn: {
		type: Boolean,
		default: false,
	},
	showPagination: {
		type: Boolean,
		default: true,
	},
	pageSizes: {
		type: Array as () => number[],
		default: () => [10, 20, 30, 50],
	},
	paginationLayout: {
		type: String,
		default: 'total, sizes, prev, pager, next',
	},
	defaultPageSize: {
		type: Number,
		default: 10,
	},
});

const emit = defineEmits(['item-click', 'update:historyItems']);

// Data
const historyItems = ref<HistoryItem[]>([]);
const loading = ref(false);
const currentPage = ref(1);
const pageSize = ref(props.defaultPageSize);
const total = ref(0);

// Watch for external items
watch(
	() => props.externalItems,
	(newVal) => {
		if (newVal !== null) {
			historyItems.value = newVal;
			// For external items, set total to the length of the array
			total.value = newVal.length;
		}
	},
	{ immediate: true }
);

// Methods
const handleItemClick = (item: HistoryItem) => {
	emit('item-click', item);
};

const handleDelete = async (item: HistoryItem) => {
	if (!item.id) {
		ElMessage.error(i18n.global.t('aiChatUi.cannotDeleteRecordIDIsMissing'));
		return;
	}

	try {
		await ElMessageBox.confirm(i18n.global.t('aiChatUi.deleteThisGenerationRecord'), i18n.global.t('aiChatUi.notice'), {
			get confirmButtonText() {
				return i18n.global.t('aiChatUi.confirm');
			},
			get cancelButtonText() {
				return i18n.global.t('aiChatUi.cancel');
			},
			type: 'warning',
		});

		item.deleting = true;
		await handleDeleteItem(item.id);
	} catch (error) {
		if (error !== 'cancel') {
			ElMessage.error(i18n.global.t('aiChatUi.cannotDeleteTryAgainLater'));
		}
	} finally {
		item.deleting = false;
	}
};

const handleRefreshStatus = async (item: HistoryItem) => {
	if (!item.originalUrl) {
		ElMessage.warning(i18n.global.t('aiChatUi.cannotRefreshStatusTaskIDIsMissing'));
		return;
	}

	try {
		// Mark as refreshing to show loading state
		item.refreshing = true;

		const selectedModel = Local.get(`selectedAiModel:${AiModelType.Video}`);
		const { data } = await getVideoCompletionStatus(item.originalUrl, selectedModel?.name);

		if (data) {
			if (data.status === 'Succeed' && data.results && data.results.videos && data.results.videos.length > 0) {
				const firstVideo = data.results.videos[0];
				item.url = firstVideo.url;
				item.localUrl = firstVideo.url;
				item.materialStatus = 'Succeed';
				ElMessage.success(i18n.global.t('aiChatUi.videoStatusUpdated'));

				// 视频更新成功后，触发选中显示
				handleItemClick(item);
			} else if (data.status === 'Failed') {
				const reason = data.reason ? `: ${data.reason}` : '';
				item.materialStatus = 'Failed';
				ElMessage.error(i18n.global.t('aiChatUi.videoGenerationFailedP0', { p0: reason }));
			} else {
				item.materialStatus = data.status || item.materialStatus;
				ElMessage.info(i18n.global.t('aiChatUi.videoStatusP0', { p0: data.status || i18n.global.t('aiChatUi.unknown') }));
			}
		}

		refreshHistory();
	} catch (error) {
		ElMessage.error(i18n.global.t('aiChatUi.cannotRefreshStatusTryAgainLater'));
	} finally {
		item.refreshing = false;
	}
};

const refreshHistory = async () => {
	// Skip fetching if using external items
	if (props.externalItems !== null) return;

	loading.value = true;
	try {
		const { data } = await fetchList({
			materialType: props.materialType,
			size: pageSize.value,
			current: currentPage.value,
		});
		historyItems.value =
			data.records?.map((record: any) => ({
				id: record.id,
				url: record.localUrl || '',
				thumbnail: record.thumbnail || record.localUrl || '',
				prompt: record.prompt || '',
				localUrl: record.localUrl || '',
				createTime: record.createTime || '',
				materialStatus: record.materialStatus || record.status || '',
				deleting: false,
				refreshing: false,
				originalUrl: record.originalUrl || '',
			})) || [];
		total.value = Number(data?.total) || 0;
		emit('update:historyItems', historyItems.value);
	} catch (error) {
		ElMessage.error(i18n.global.t('aiChatUi.cannotLoadHistory'));
	} finally {
		loading.value = false;
	}
};

const handleDeleteItem = async (id: string) => {
	try {
		await delObjs([id]);
		ElMessage.success(i18n.global.t('aiChatUi.deleted'));
		refreshHistory();
	} catch (error) {
		ElMessage.error(i18n.global.t('aiChatUi.cannotDeleteTryAgainLater'));
		throw error; // Re-throw for the parent handler
	}
};

// Pagination handlers
const handleSizeChange = (newSize: number) => {
	pageSize.value = newSize;
	refreshHistory();
};

const handleCurrentChange = (newPage: number) => {
	currentPage.value = newPage;
	refreshHistory();
};

// Initialization
onMounted(() => {
	if (props.autoLoad && props.externalItems === null) {
		refreshHistory();
	}
});

// Expose methods and values for parent components
defineExpose({
	refreshHistory,
	handleDeleteItem,
	total,
	currentPage,
	pageSize,
});
</script>
