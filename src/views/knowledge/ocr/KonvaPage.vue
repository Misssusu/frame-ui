<template>
	<div class="layout-padding">
		<div class="layout-padding-auto layout-padding-view">
			<div class="flex gap-4 h-[calc(100vh-140px)] relative">
				<!-- 左侧图片区域 60% -->
				<div class="flex-none w-[60%] min-w-0">
					<div class="flex flex-col h-full overflow-hidden bg-white border border-gray-200 rounded-lg">
						<!-- 有图片时显示工具栏 -->
						<div v-if="imageUrl" class="flex items-center justify-between px-4 py-3 border-b border-gray-100 bg-gray-50">
							<div class="flex gap-1">
								<button
									class="flex items-center justify-center w-8 h-8 text-gray-600 transition-all duration-200 bg-white border border-gray-200 rounded-md cursor-pointer hover:bg-gray-100 hover:border-gray-300 hover:text-gray-700"
									@click="rotateImage(-90)"
									:title="t('knowledgeOcr.rotate')"
								>
									<el-icon><Refresh /></el-icon>
								</button>
								<button
									class="flex items-center justify-center w-8 h-8 text-gray-600 transition-all duration-200 bg-white border border-gray-200 rounded-md cursor-pointer hover:bg-gray-100 hover:border-gray-300 hover:text-gray-700"
									@click="zoomIn"
									:title="t('knowledgeOcr.zoomIn')"
								>
									<el-icon><ZoomIn /></el-icon>
								</button>
								<button
									class="flex items-center justify-center w-8 h-8 text-gray-600 transition-all duration-200 bg-white border border-gray-200 rounded-md cursor-pointer hover:bg-gray-100 hover:border-gray-300 hover:text-gray-700"
									@click="zoomOut"
									:title="t('knowledgeOcr.zoomOut')"
								>
									<el-icon><ZoomOut /></el-icon>
								</button>
							</div>
							<span class="font-mono text-xs text-gray-400">{{ Math.round(scale * 100) }}%</span>
						</div>

						<!-- 图片展示区域 -->
						<div class="flex items-center justify-center flex-1 overflow-hidden bg-gray-50" @wheel.prevent="handleWheel">
							<img
								v-if="imageUrl"
								:src="baseURL + imageUrl"
								class="object-contain max-w-full max-h-full transition-transform duration-200 origin-center"
								:style="{
									transform: `rotate(${rotation}deg) scale(${scale})`,
								}"
							/>
							<!-- 大面积拖拽上传区域 -->
							<div v-else class="flex flex-col items-center justify-center w-full h-full">
								<upload-img v-model:imageUrl="imageUrl" :fileType="['image/png']" class="ocr-upload-wrapper">
									<template #empty>
										<div class="p-10 text-center">
											<div
												class="w-16 h-16 mx-auto mb-5 flex items-center justify-center text-gray-300 text-[28px] transition-colors duration-300 group-hover:text-gray-500 ocr-upload-icon"
											>
												<el-icon><Upload /></el-icon>
											</div>
											<p class="mb-2 text-base font-medium text-gray-700">{{ t('knowledgeOcr.dropAnImageHereToUpload') }}</p>
											<p class="mb-4 text-sm text-gray-400">{{ t('knowledgeOcr.orSelectAFile') }}</p>
											<p class="m-0 text-xs text-gray-300">{{ t('knowledgeOcr.pngFilesAreSupported') }}</p>
										</div>
									</template>
								</upload-img>
								<a
									v-if="isPreview"
									class="mt-4 text-sm text-gray-600 underline transition-colors duration-200 hover:text-gray-700"
									href="https://minio.frame.vip/oss/202412/1735479611.zip"
									target="_blank"
								>
									{{ t('knowledgeOcr.downloadSampleImage') }}
								</a>
							</div>
						</div>
					</div>
				</div>

				<!-- 右侧控制面板 40% -->
				<div class="flex-none w-[40%] min-w-0 flex flex-col gap-4">
					<!-- 操作按钮区域 -->
					<div class="p-4 bg-white border border-gray-200 rounded-lg">
						<ControlPanel
							@clearAll="clearImage"
							@saveData="saveData"
							@parseData="parseData"
							:isPreview="isPreview"
							:isParsing="isParsing"
							:hasImage="!!imageUrl"
						/>
					</div>

					<!-- 标记列表区域 -->
					<div class="flex flex-col flex-1 p-4 overflow-hidden bg-white border border-gray-200 rounded-lg">
						<DataDisplay
							:markerList="markerList"
							:isPreview="isPreview"
							@addMarker="handleAddMarker"
							@removeMarker="handleRemoveMarker"
							@editMarker="handleEditMarker"
							@higherAnalyzeChange="handleHigherAnalyzeChange"
						/>
					</div>
				</div>

				<!-- Loading 遮罩 -->
				<div v-if="isParsing" class="absolute inset-0 bg-white/90 flex items-center justify-center z-[100] rounded-lg">
					<div class="text-center">
						<div class="w-10 h-10 mx-auto mb-4 border-3 border-gray-200 border-t-gray-700 rounded-full animate-spin"></div>
						<p class="m-0 text-sm text-gray-600">{{ t('knowledgeOcr.parsing') }}</p>
					</div>
				</div>
			</div>
		</div>
	</div>
</template>

<script setup lang="ts">
import { useI18n } from 'vue-i18n';
const { t } = useI18n();

import { trimText } from '/@/utils/validate';
import { ref, computed, onMounted } from 'vue';
import { useRoute } from 'vue-router';
import { Refresh, ZoomIn, ZoomOut, Upload } from '@element-plus/icons-vue';
import { ElMessage } from 'element-plus';
import ControlPanel from './components/ControlPanel.vue';
import DataDisplay from './components/DataDisplay.vue';
import { putObj, getObj, parseObj } from '/@/api/knowledge/ocr';
import { Local } from '/@/utils/storage';
import { AiModelType } from '/@/utils/aiModel';
import other from '/@/utils/other';

const route = useRoute();
const id = ref(route.query.id);
const isPreview = computed(() => route.query.preview === '1');

const imageUrl = ref<string | null>(null);
const rotation = ref(0);
const scale = ref(1);
const isParsing = ref(false);
const markerList = ref<any[]>([]);
const markerTemplate = ref<any[]>([]); // 存储标记模板

const MIN_SCALE = 0.1;
const MAX_SCALE = 10;
const SCALE_FACTOR = 0.1;

// 添加模型选择的响应式变量
const selectedVisionModel = ref<any>(null);
const selectedChatModel = ref<any>(null);

// 高级解析开关状态
const higherAnalyze = ref('0');

function rotateImage(angle: number) {
	rotation.value = (rotation.value + angle + 360) % 360;
}

function handleWheel(event: WheelEvent) {
	if (!imageUrl.value) return;

	// deltaY 小于 0 表示向上滚动（放大），大于 0 表示向下滚动（缩小）
	const delta = -Math.sign(event.deltaY) * SCALE_FACTOR;
	const newScale = scale.value + delta;

	// 限制缩放范围
	if (newScale >= MIN_SCALE && newScale <= MAX_SCALE) {
		scale.value = newScale;
	}
}

function zoomIn() {
	const newScale = scale.value * 1.1;
	if (newScale <= MAX_SCALE) {
		scale.value = newScale;
	}
}

function zoomOut() {
	const newScale = scale.value / 1.1;
	if (newScale >= MIN_SCALE) {
		scale.value = newScale;
	}
}

function clearImage() {
	imageUrl.value = null;
	rotation.value = 0;
	scale.value = 1;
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

async function saveData() {
	// 检查底图是否存在
	if (!imageUrl.value) {
		ElMessage.warning(t('knowledgeOcr.uploadABaseImageFirst'));
		return;
	}

	// 检查是否有标记点
	if (markerList.value.length === 0) {
		ElMessage.warning(t('knowledgeOcr.addAtLeastOneMarker'));
		return;
	}

	// 检查所有标记点是否都有名称和描述
	const incompleteMarker = markerList.value.find((marker) => {
		const name = trimText(marker.name);
		const description = trimText(marker.description);
		return !name || name.length > 255 || !description || description.length > 255;
	});
	if (incompleteMarker) {
		ElMessage.warning(t('knowledgeOcr.completeTheInformationForMarkerName', { name: incompleteMarker.label }));
		return;
	}

	try {
		await putObj({
			id: id.value,
			imageResource: imageUrl.value,
			ocrMarked: JSON.stringify({
				markerList: markerList.value,
			}),
		});
		ElMessage.success(t('knowledgeOcr.saved'));
	} catch (error) {
		ElMessage.error(t('knowledgeOcr.cannotSaveData'));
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
		const response = await getObj({ id: id.value });
		if (!response?.data?.[0]) {
			// 如果没有数据，清空所有数据
			clearAll();
			return;
		}

		const data = response.data[0];

		// 预览模式下只加载标记模板，不加载图片
		if (isPreview.value) {
			if (data.ocrMarked) {
				const ocrMarked = JSON.parse(data.ocrMarked);
				if (ocrMarked.markerList) {
					markerTemplate.value = ocrMarked.markerList;
					// 清空标记值，只保留结构
					markerList.value = ocrMarked.markerList.map((marker: any) => ({
						...marker,
						markedValue: '', // 清空标记值
					}));
				}
			}
		} else {
			// 非预览模式下加载完整数据
			if (data.imageResource) {
				imageUrl.value = data.imageResource;
			}
			if (data.ocrMarked) {
				const ocrMarked = JSON.parse(data.ocrMarked);
				if (ocrMarked.markerList) {
					markerList.value = ocrMarked.markerList;
				}
			}
		}
	} catch (error) {
		ElMessage.error(t('knowledgeOcr.cannotLoadData'));
		// 加载失败时也清空所有数据
		clearAll();
	}
}

// 添加清空所有数据的函数
function clearAll() {
	imageUrl.value = null;
	rotation.value = 0;
	scale.value = 1;
	markerList.value = [];
	markerTemplate.value = [];
}

// 解析数据
async function parseData() {
	if (!imageUrl.value) {
		ElMessage.warning(t('knowledgeOcr.uploadAnImageFirst'));
		return;
	}

	selectedChatModel.value = Local.get(`selectedAiModel:${AiModelType.Chat}`);

	isParsing.value = true;
	try {
		// 从 imageUrl 中提取文件名
		const fileName = other.getQueryString(imageUrl.value, 'fileName');

		const response = await parseObj({
			id: id.value,
			visionModelName: selectedVisionModel.value?.name,
			chatModelName: selectedChatModel.value?.name,
			imageResource: fileName,
			higherAnalyze: higherAnalyze.value,
			ocrMarked: JSON.stringify({
				markers: markerTemplate.value,
				markerList: markerList.value,
			}),
		});

		if (response?.data) {
			// 解析返回的 JSON 字符串
			const parsedData = JSON.parse(response.data);

			if (!parsedData.isContain) {
				ElMessage.warning(t('knowledgeOcr.theBaseImageAndTargetDataImageTypesDoNotMatch'));
				return;
			}

			// 将解析结果与标记模板匹配
			markerList.value = markerTemplate.value.map((template: any) => {
				const value = parsedData[template.name] || ''; // 使用模板的 name 属性作为键
				return {
					...template,
					markedValue: value,
				};
			});

			ElMessage.success(t('knowledgeOcr.parsingComplete'));
		}
	} catch (error) {
		void error;
		ElMessage.error(t('knowledgeOcr.parsingFailed'));
	} finally {
		isParsing.value = false;
	}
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

// 处理高级解析开关变化
function handleHigherAnalyzeChange(value: string) {
	higherAnalyze.value = value;
}

// 在组件挂载时加载数据
onMounted(() => {
	loadData();
});
</script>

<style scoped lang="scss">
/* Deep selectors for Element Plus Upload component - MUST preserve */
:deep(.ocr-upload-wrapper .el-upload) {
	width: 100%;
	height: 100%;
	display: flex;
	align-items: center;
	justify-content: center;
}

:deep(.ocr-upload-wrapper .el-upload-dragger) {
	width: 100%;
	height: 100%;
	border: none;
	background: transparent;
	display: flex;
	align-items: center;
	justify-content: center;
}
</style>
