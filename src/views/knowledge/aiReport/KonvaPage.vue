<template>
	<div class="layout-padding">
		<div class="layout-padding-auto layout-padding-view">
			<div class="flex gap-4 h-[calc(100vh-140px)] relative">
				<!-- 左侧文档区域 60% -->
				<div class="flex-none w-[60%] min-w-0">
					<div class="flex flex-col h-full overflow-hidden bg-base-100 border border-base-300/70 rounded-lg">
						<!-- 文档展示区域 -->
						<div class="flex items-center justify-center flex-1 overflow-hidden bg-base-200/40">
							<div v-if="docxUrl" class="w-full h-full overflow-y-auto" style="max-height: calc(100vh - 160px)">
								<vue-office-docx :src="baseURL + docxUrl" class="w-full border border-gray-100 rounded-md shadow-sm" @error="handleDocError" />
							</div>
							<!-- 上传区域 -->
							<div v-else class="flex flex-col items-center justify-center w-full h-full">
								<el-upload
									class="docx-upload-wrapper"
									drag
									:action="baseURL + '/admin/sys-file/upload'"
									:headers="uploadHeaders"
									:before-upload="handleBeforeUpload"
									:on-success="handleUploadSuccess"
									:on-error="handleUploadError"
									:show-file-list="false"
									accept=".docx"
								>
									<div class="p-10 text-center">
										<div
											class="w-16 h-16 mx-auto mb-5 flex items-center justify-center text-base-content/30 text-[28px] transition-colors duration-300 hover:text-base-content/60"
										>
											<el-icon><Upload /></el-icon>
										</div>
										<p class="mb-2 text-base font-medium text-base-content/80">{{ t('knowledgeAiReport.dropAFileHereToUpload') }}</p>
										<p class="mb-4 text-sm text-base-content/45">{{ t('knowledgeAiReport.orSelectAFile') }}</p>
										<p class="m-0 text-xs text-base-content/30">{{ t('knowledgeAiReport.docxFilesAreSupported') }}</p>
									</div>
								</el-upload>
							</div>
						</div>
					</div>
				</div>

				<!-- 右侧控制面板 40% -->
				<div class="flex-none w-[40%] min-w-0 flex flex-col gap-4">
					<!-- 操作按钮区域 -->
					<div class="p-4 bg-base-100 border border-base-300/70 rounded-lg">
						<ControlPanel @clearAll="clearDoc" @saveData="saveData" :hasDocument="!!docxUrl" />
					</div>

					<!-- 标记列表区域 -->
					<div class="flex flex-col flex-1 p-4 overflow-hidden bg-base-100 border border-base-300/70 rounded-lg">
						<DataDisplay :markerList="markerList" @addMarker="handleAddMarker" @removeMarker="handleRemoveMarker" @editMarker="handleEditMarker" />
					</div>
				</div>
			</div>
		</div>
	</div>
</template>

<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { isBlankText } from '/@/utils/validate';
import { ref, onMounted, computed } from 'vue';
import { useRoute } from 'vue-router';
import { Upload } from '@element-plus/icons-vue';
import { ElMessage } from 'element-plus';
import ControlPanel from './components/ControlPanel.vue';
import DataDisplay from './components/DataDisplay.vue';
import { putObj, getObj, parseDoc } from '/@/api/knowledge/aiReportConf';
// @ts-ignore
import VueOfficeDocx from '@vue-office/docx/lib/v3/vue-office-docx.mjs';
import '@vue-office/docx/lib/v3/index.css';
import other from '/@/utils/other';
import { Session } from '/@/utils/storage';

const route = useRoute();
const id = ref(route.query.id);

const docxUrl = ref<string | null>(null);
const markerList = ref<any[]>([]);

// 上传请求头
const uploadHeaders = computed(() => ({
	Authorization: 'Bearer ' + Session.get('token'),
	'TENANT-ID': Session.getTenant(),
}));

// 上传前校验
function handleBeforeUpload(file: File) {
	if (file.size <= 0) {
		ElMessage.error(t('knowledgeAiReport.cannotUploadAnEmptyFile'));
		return false;
	}
	const isDocx = file.name.toLowerCase().endsWith('.docx');
	if (!isDocx) {
		ElMessage.error(t('knowledgeAiReport.onlyDocxFilesAreSupported'));
		return false;
	}
	const isLt5M = file.size / 1024 / 1024 < 5;
	if (!isLt5M) {
		ElMessage.error(t('knowledgeAiReport.theFileCannotExceed5Mb'));
		return false;
	}
	return true;
}

// 上传成功回调
function handleUploadSuccess(res: any) {
	if (res.code === 0) {
		docxUrl.value = res.data.url;
		handleDocRendered();
	} else {
		ElMessage.error(res.msg || t('knowledgeAiReport.uploadFailed'));
	}
}

// 上传失败回调
function handleUploadError() {
	ElMessage.error(t('knowledgeAiReport.cannotUploadTheFile'));
}

function clearDoc() {
	docxUrl.value = null;
	markerList.value = [];
}

function handleAddMarker(marker: any) {
	markerList.value.push(marker);
}

function handleRemoveMarker(id: number) {
	const index = markerList.value.findIndex((marker) => marker.id === id);
	if (index !== -1) {
		markerList.value.splice(index, 1);

		// 重新编号
		markerList.value = markerList.value.map((marker, idx) => ({
			...marker,
			label: (idx + 1).toString(),
		}));
	}
}

// DOCX 文档加载事件处理
async function handleDocRendered() {
	// Document rendered successfully
	if (docxUrl.value) {
		try {
			const fileName = other.getQueryString(docxUrl.value, 'fileName');

			// 调用后台接口解析文档
			const { data } = await parseDoc({ id: id.value, reportResource: fileName });
			if (data) {
				// 更新标记列表
				markerList.value = data;
				ElMessage.success(t('knowledgeAiReport.documentParsed'));
			}
		} catch (error) {
			ElMessage.error(t('knowledgeAiReport.cannotParseTheDocument'));
		}
	}
}

function handleDocError() {
	ElMessage.error(t('knowledgeAiReport.cannotLoadTheDocument'));
}

async function saveData() {
	// 检查底图是否存在
	if (!docxUrl.value) {
		ElMessage.warning(t('knowledgeAiReport.uploadADocumentFirst'));
		return;
	}

	// 检查是否有标记点
	if (markerList.value.length === 0) {
		ElMessage.warning(t('knowledgeAiReport.addAtLeastOneMarker'));
		return;
	}

	// 检查所有标记点是否都有名称和描述
	const incompleteMarker = markerList.value.find((marker) => isBlankText(marker.name) || isBlankText(marker.description));
	if (incompleteMarker) {
		ElMessage.warning(t('knowledgeAiReport.completeTheInformationForMarkerName', { name: incompleteMarker.name }));
		return;
	}

	try {
		await putObj({
			id: id.value,
			reportResource: docxUrl.value,
			reportMarked: JSON.stringify({
				markerList: markerList.value,
			}),
		});
		ElMessage.success(t('knowledgeAiReport.saved'));
	} catch (error) {
		ElMessage.error(t('knowledgeAiReport.cannotSaveData'));
	}
}

// 加载数据
async function loadData() {
	if (!id.value) {
		// 如果没有 id，清空所有数据
		clearAll();
		return;
	}

	try {
		const { data } = await getObj(id.value as string);

		// 加载数据
		if (data.reportResource) {
			docxUrl.value = data.reportResource;
		}
		if (data.reportMarked) {
			const reportMarked = JSON.parse(data.reportMarked);
			if (reportMarked.markerList) {
				markerList.value = reportMarked.markerList;
			}
		}
	} catch (error) {
		ElMessage.error(t('knowledgeAiReport.cannotLoadData'));
		// 加载失败时也清空所有数据
		clearAll();
	}
}

// 添加清空所有数据的函数
function clearAll() {
	docxUrl.value = null;
	markerList.value = [];
}

// 处理编辑标记
function handleEditMarker(updatedMarker: any) {
	const index = markerList.value.findIndex((marker) => marker.id === updatedMarker.id);
	if (index !== -1) {
		// 保持原有的其他属性（如果有的话）
		markerList.value[index] = {
			...markerList.value[index],
			name: updatedMarker.name,
			description: updatedMarker.description,
		};
	}
}

// 在组件挂载时加载数据
onMounted(() => {
	loadData();
});
</script>

<style scoped lang="scss">
/* Deep selectors for Element Plus Upload component */
:deep(.docx-upload-wrapper .el-upload) {
	width: 100%;
	height: 100%;
	display: flex;
	align-items: center;
	justify-content: center;
}

:deep(.docx-upload-wrapper .el-upload-dragger) {
	width: 100%;
	height: 100%;
	border: 2px dashed var(--el-border-color);
	border-radius: 8px;
	background: var(--el-fill-color-lighter);
	display: flex;
	align-items: center;
	justify-content: center;
	transition: all 0.3s ease;
}

:deep(.docx-upload-wrapper .el-upload-dragger:hover) {
	border-color: var(--el-color-primary);
	background: var(--el-fill-color-light);
}
</style>
