<template>
	<div class="layout-padding">
		<div class="layout-padding-auto layout-padding-view">
			<div class="flex h-full overflow-hidden">
				<!-- 左侧面板：视频配置 -->
				<aside
					class="flex flex-col flex-none h-full px-4 py-6 overflow-y-auto border-r w-72 bg-base-200/50 dark:bg-base-300/30 border-base-300/60 dark:border-base-content/10"
				>
					<div class="px-2 mb-8">
						<h2 class="text-lg font-bold tracking-tight text-base-content">{{ $t('aiChatUi.videoConfiguration') }}</h2>
						<p class="mt-1 text-xs font-medium text-base-content/50">{{ $t('aiChatUi.videoEngine') }}</p>
					</div>

					<div class="flex-1 px-2 space-y-6">
						<!-- 模型选择 -->
						<div class="space-y-2">
							<label class="text-xs font-semibold tracking-wider uppercase text-base-content/50">{{ $t('aiChatUi.modelSelection') }}</label>
							<ModelList ref="modelListComponent" :model-type="videoModelType" @change="handleModelChange" />
							<!-- 模型提示 -->
							<div v-if="needsReferenceImage" class="flex items-center gap-1.5 text-xs text-warning">
								<el-icon>
									<InfoFilled />
								</el-icon>
								<span>{{ $t('aiChatUi.thisModelRequiresAFirstFrameImage') }}</span>
							</div>
							<div v-else class="flex items-center gap-1.5 text-xs text-success">
								<el-icon>
									<InfoFilled />
								</el-icon>
								<span>{{ $t('aiChatUi.thisModelDoesNotRequireAFirstFrameImage') }}</span>
							</div>
						</div>

						<!-- 视频清晰度 -->
						<div v-if="availableResolutions.length > 0" class="space-y-2">
							<div class="flex items-center justify-between">
								<label class="text-xs font-semibold tracking-wider uppercase text-base-content/50">{{ $t('aiChatUi.videoResolution') }}</label>
								<span class="text-[11px] text-warning">{{ $t('aiChatUi.resolutionAffectsCostCheckTheVolcanoArkConsoleFirst') }}</span>
							</div>
							<div class="grid grid-cols-2 gap-2">
								<div
									v-for="resolution in availableResolutions"
									:key="resolution.value"
									@click="selectedResolution = resolution.value"
									class="flex flex-col items-center gap-1.5 rounded-xl p-3 transition-all"
									:class="
										selectedResolution === resolution.value
											? 'cursor-pointer bg-primary/10 text-primary ring-1 ring-primary'
											: 'cursor-pointer bg-base-200 text-base-content/40 hover:bg-base-300'
									"
								>
									<div class="flex items-center justify-center w-8 h-6">
										<img :src="getIconUrl(resolution.iconName)" :alt="resolution.label" class="object-contain w-full h-full" />
									</div>
									<span class="text-[10px] font-bold">{{ resolution.label }}</span>
								</div>
							</div>
						</div>

						<!-- 视频比例 -->
						<div v-if="availableRatios.length > 0" class="space-y-2">
							<div class="flex items-center justify-between">
								<label class="text-xs font-semibold tracking-wider uppercase text-base-content/50">{{ $t('aiChatUi.videoAspectRatio') }}</label>
								<span v-if="isRatioLockedByFirstFrame" class="text-[11px] text-base-content/50">{{
									$t('aiChatUi.anUploadedFirstFrameDeterminesTheApproximateAspectRatio')
								}}</span>
							</div>
							<div class="grid grid-cols-3 gap-2">
								<div
									v-for="ratio in availableRatios"
									:key="ratio.value"
									@click="!isRatioLockedByFirstFrame && (selectedRatio = ratio.value)"
									class="flex flex-col items-center gap-1.5 rounded-xl p-3 transition-all"
									:class="[
										selectedRatio === ratio.value ? 'bg-primary/10 text-primary ring-1 ring-primary' : 'bg-base-200 text-base-content/40',
										isRatioLockedByFirstFrame ? 'cursor-not-allowed opacity-50' : 'cursor-pointer hover:bg-base-300',
									]"
								>
									<div class="flex items-center justify-center w-8 h-6">
										<img :src="getIconUrl(ratio.iconName)" :alt="ratio.label" class="object-contain w-full h-full" />
									</div>
									<span class="text-[10px] font-bold">{{ ratio.label }}</span>
								</div>
							</div>
						</div>

						<!-- 兼容旧视频模型的尺寸选择 -->
						<div v-if="!usesSeparatedVideoOptions" class="space-y-2">
							<label class="text-xs font-semibold tracking-wider uppercase text-base-content/50">{{ $t('aiChatUi.videoAspectRatio') }}</label>
							<div class="grid grid-cols-3 gap-2">
								<div
									v-for="size in legacySizeOptions"
									:key="size.value"
									@click="selectedimageSize = size.value"
									class="flex cursor-pointer flex-col items-center gap-1.5 rounded-xl p-3 transition-all"
									:class="
										selectedimageSize === size.value
											? 'bg-primary/10 text-primary ring-1 ring-primary'
											: 'bg-base-200 text-base-content/40 hover:bg-base-300'
									"
								>
									<div class="flex items-center justify-center w-8 h-6">
										<img v-if="size.iconName" :src="getIconUrl(size.iconName)" :alt="size.label" class="object-contain w-full h-full" />
									</div>
									<span class="text-[10px] font-bold">{{ size.label }}</span>
								</div>
							</div>
						</div>

						<!-- 生成种子 -->
						<div class="space-y-2">
							<label class="text-xs font-semibold tracking-wider uppercase text-base-content/50">{{ $t('aiChatUi.generationSeed') }}</label>
							<div class="flex gap-2">
								<el-input v-model="seed" :placeholder="$t('aiChatUi.randomSeed')" class="flex-1 font-mono" />
								<button
									@click="randomizeSeed"
									class="flex items-center justify-center flex-shrink-0 w-10 transition-colors rounded-lg h-9 bg-base-200 hover:bg-base-300 text-base-content/50 hover:text-base-content"
								>
									<el-icon>
										<RefreshRight />
									</el-icon>
								</button>
							</div>
						</div>

						<!-- 反向提示词 -->
						<div class="space-y-2">
							<label class="text-xs font-semibold tracking-wider uppercase text-base-content/50">{{ $t('aiChatUi.negativePrompt') }}</label>
							<el-input
								type="textarea"
								:rows="4"
								v-model="negativePrompt"
								:placeholder="$t('aiChatUi.contentToExcludeFromTheVideo')"
								class="w-full"
							/>
						</div>

						<!-- 视频素材上传 -->
						<div v-if="needsReferenceImage || supportsLastFrame || supportsDrivingAudio" class="space-y-4">
							<div v-if="needsReferenceImage" class="space-y-2">
								<div class="flex items-center justify-between">
									<label class="text-xs font-semibold tracking-wider uppercase text-base-content/50"
										>{{ $t('aiChatUi.firstFrameImage') }}<span class="normal-case text-error">*</span>
									</label>
									<el-upload
										ref="firstFrameUploadRef"
										:auto-upload="false"
										:limit="1"
										:on-change="handleImageUpload"
										:on-remove="handleImageRemove"
										accept="image/*"
										:show-file-list="false"
									>
										<el-button size="small" type="primary">{{ $t('aiChatUi.selectImage') }}</el-button>
									</el-upload>
								</div>
								<div v-if="uploadedImageBase64" class="overflow-hidden rounded-lg">
									<img :src="uploadedImageBase64" class="object-contain w-full" :alt="$t('aiChatUi.firstFrameImage')" />
								</div>
								<div
									v-else
									class="flex items-center justify-center h-20 text-xs border border-dashed rounded-lg bg-base-200 border-base-300 text-base-content/30"
								>
									{{ $t('aiChatUi.noFirstFrameImage') }}
								</div>
							</div>

							<div v-if="supportsLastFrame" class="space-y-2">
								<div class="flex items-center justify-between">
									<label class="text-xs font-semibold tracking-wider uppercase text-base-content/50"
										>{{ $t('aiChatUi.lastFrameImage') }}<span class="normal-case text-base-content/40">{{ $t('aiChatUi.optional') }}</span>
									</label>
									<el-upload
										ref="lastFrameUploadRef"
										:auto-upload="false"
										:limit="1"
										:on-change="handleLastFrameUpload"
										:on-remove="handleLastFrameRemove"
										accept="image/*"
										:show-file-list="false"
									>
										<el-button size="small" type="primary" plain>{{ $t('aiChatUi.selectLastFrame') }}</el-button>
									</el-upload>
								</div>
								<div v-if="uploadedLastFrameBase64" class="overflow-hidden rounded-lg">
									<img :src="uploadedLastFrameBase64" class="object-contain w-full" :alt="$t('aiChatUi.lastFrameImage')" />
								</div>
								<div
									v-else
									class="flex items-center justify-center h-20 text-xs border border-dashed rounded-lg bg-base-200 border-base-300 text-base-content/30"
								>
									{{ $t('aiChatUi.noLastFrameImage') }}
								</div>
							</div>

							<div v-if="supportsDrivingAudio" class="space-y-2">
								<div class="flex items-center justify-between">
									<label class="text-xs font-semibold tracking-wider uppercase text-base-content/50"
										>{{ $t('aiChatUi.drivingAudio') }}<span class="normal-case text-base-content/40">{{ $t('aiChatUi.optional') }}</span>
									</label>
									<el-upload
										ref="audioUploadRef"
										:auto-upload="false"
										:limit="1"
										:on-change="handleAudioUpload"
										:on-remove="handleAudioRemove"
										accept=".mp3,.wav,audio/mpeg,audio/wav"
										:show-file-list="false"
									>
										<el-button size="small" type="primary" plain>{{ $t('aiChatUi.selectAudio') }}</el-button>
									</el-upload>
								</div>
								<div v-if="uploadedAudioBase64" class="p-3 space-y-2 border rounded-lg border-base-300 bg-base-200/60">
									<div class="text-xs text-base-content/60">{{ uploadedAudioFile?.name || $t('aiChatUi.drivingAudioSelected') }}</div>
									<audio controls :src="uploadedAudioBase64" class="w-full" />
								</div>
								<div
									v-else
									class="flex items-center justify-center h-20 text-xs border border-dashed rounded-lg bg-base-200 border-base-300 text-base-content/30"
								>
									{{ $t('aiChatUi.noDrivingAudio') }}
								</div>
							</div>
						</div>
					</div>
				</aside>

				<!-- 中间面板：工作区 -->
				<section class="flex flex-col flex-1 overflow-hidden bg-base-100 dark:bg-base-200/20">
					<!-- 顶部标题 -->
					<div class="px-8 pb-5 pt-7">
						<div class="flex items-center gap-3 mb-1">
							<span class="px-2 py-0.5 bg-secondary/20 text-secondary text-[10px] font-black rounded uppercase tracking-tight">
								{{ isGenerating ? $t('aiChatUi.generating2') : generatedVideoUrl ? $t('aiChatUi.complete') : $t('aiChatUi.waitingForTask') }}
							</span>
							<h1 class="text-xl font-bold text-base-content">{{ $t('aiChatUi.videoWorkspace') }}</h1>
						</div>
						<p class="text-sm text-base-content/50">{{ $t('aiChatUi.createHighFidelityVideosWithTheAIOrchestrator') }}</p>
					</div>

					<!-- 视频预览画布 -->
					<div class="flex-1 min-h-0 px-8 pb-5">
						<div
							class="relative flex flex-col items-center justify-center w-full h-full overflow-hidden border bg-base-200/40 dark:bg-base-300/20 rounded-2xl border-base-300/30 dark:border-base-content/5"
						>
							<!-- 有视频时 -->
							<template v-if="generatedVideoUrl">
								<video
									controls
									autoplay
									class="object-contain max-w-full max-h-full rounded-xl"
									:src="resolveVideoUrl(generatedVideoUrl)"
									:poster="resolveVideoUrl(posterUrl)"
								></video>
							</template>

							<!-- 生成中 -->
							<template v-else-if="isGenerating">
								<el-icon class="mb-4 text-primary animate-spin" size="48">
									<Loading />
								</el-icon>
								<p class="max-w-sm px-8 text-sm font-medium text-center text-base-content/60">{{ generatingMessage }}</p>
							</template>

							<!-- 空状态 -->
							<template v-else>
								<div class="absolute -bottom-20 -right-20 w-64 h-64 bg-primary/5 blur-[80px] rounded-full pointer-events-none"></div>
								<div class="absolute -top-20 -left-20 w-64 h-64 bg-secondary/5 blur-[80px] rounded-full pointer-events-none"></div>
								<div class="relative z-10 flex flex-col items-center max-w-sm text-center">
									<div class="flex items-center justify-center w-20 h-20 mb-5 bg-primary/10 rounded-3xl">
										<el-icon class="text-primary" size="40">
											<VideoCamera />
										</el-icon>
									</div>
									<h3 class="mb-2 text-lg font-bold text-base-content">{{ $t('aiChatUi.canvasReady') }}</h3>
									<p class="text-sm text-base-content/40">{{ $t('aiChatUi.describeYourIdeaInTheInputBoxBelowTo') }}</p>
								</div>
							</template>
						</div>
					</div>

					<!-- 底部输入区 -->
					<div class="px-8 pb-7">
						<div class="flex items-center px-1 mb-2">
							<button
								@click="applyExamplePrompt"
								type="button"
								class="inline-flex items-center px-3 py-1 text-xs font-semibold transition-colors rounded-full bg-primary/10 text-primary hover:bg-primary/15"
							>
								{{ $t('aiChatUi.commonExamples') }}
							</button>
						</div>

						<div
							class="flex items-center gap-3 p-2 pr-3 border shadow-md bg-base-100 dark:bg-base-300/30 rounded-2xl border-base-300/40 dark:border-base-content/10"
						>
							<el-input
								v-model="prompt"
								:placeholder="$t('aiChatUi.describeTheVideoToGenerate')"
								class="flex-1 prompt-input"
								@keyup.enter.prevent="handlePromptEnter"
								autosize
								type="textarea"
								:maxlength="500"
								:input-style="{
									border: 'none',
									boxShadow: 'none',
									padding: '10px 14px',
									lineHeight: '1.5',
									resize: 'none',
									backgroundColor: 'transparent',
									minHeight: '24px',
									maxHeight: '120px',
									fontSize: '14px',
								}"
								resize="none"
							/>
							<button
								@click="generateVideo"
								:disabled="!prompt.trim() || (!isPreviewMode && needsReferenceImage && !uploadedImageBase64)"
								class="flex-shrink-0 btn btn-primary px-5 h-11 rounded-xl flex items-center gap-2 font-semibold disabled:opacity-50 disabled:cursor-not-allowed transition-all hover:shadow-lg hover:scale-[1.02] active:scale-95"
							>
								<el-icon :size="18" v-if="isGenerating">
									<Loading />
								</el-icon>
								<el-icon :size="18" v-else>
									<VideoCamera />
								</el-icon>
								<span>{{ $t('aiChatUi.generate') }}</span>
							</button>
						</div>
					</div>
				</section>

				<!-- 右侧面板：生成历史 -->
				<aside class="flex flex-col flex-none h-full border-l w-80 bg-base-200/30 dark:bg-base-300/20 border-base-300/60 dark:border-base-content/10">
					<HistoryPanel
						ref="historyPanelRef"
						:title="$t('aiChatUi.generationHistory')"
						material-type="Video"
						:thumbnail-alt="$t('aiChatUi.videoThumbnail')"
						@item-click="loadHistoryVideo"
						:show-time-column="true"
						:show-status-column="true"
					/>
				</aside>
			</div>
		</div>
	</div>
</template>

<script lang="ts" setup>
import { i18n } from '/@/i18n';

import { computed, onUnmounted, ref } from 'vue';
import { RefreshRight, Loading, InfoFilled, VideoCamera } from '@element-plus/icons-vue';
import { ElMessage } from 'element-plus';
import type { UploadInstance } from 'element-plus';
import ModelList from '/@/components/ModelList/index.vue';
import HistoryPanel, { type HistoryItem } from './components/widgets/historyPanel.vue';
import { generateVideoCompletion, getVideoCompletionStatus, type VideoCompletionParams } from '/@/api/knowledge/aiGen';
import { baseURL } from '/@/utils/globalProperties';
import { Local } from '/@/utils/storage';
import { useIntervalFn } from '@vueuse/core';
import { AiModelType, getProviderModelMeta } from '/@/utils/aiModel';
import {
	isPreviewMode,
	PREVIEW_MOCK_VIDEO_POSTER_URL,
	PREVIEW_MOCK_VIDEO_URL,
	resolvePreviewMediaUrl,
	showPreviewMockMessage,
} from '/@/views/knowledge/utils/previewMock';

// Import SVG icons
import imageSize11 from '/@/assets/ai/images/image-size-1-1.svg';
import imageSize32 from '/@/assets/ai/images/image-size-3-2.svg';
import imageSize34 from '/@/assets/ai/images/image-size-3-4.svg';
import imageSize169 from '/@/assets/ai/images/image-size-16-9.svg';
import imageSize916 from '/@/assets/ai/images/image-size-9-16.svg';

// SVG icon mapping
const iconMap: Record<string, string> = {
	'image-size-1-1': imageSize11,
	'image-size-3-2': imageSize32,
	'image-size-3-4': imageSize34,
	'image-size-16-9': imageSize169,
	'image-size-9-16': imageSize916,
};

const getIconUrl = (iconName: string) => iconMap[iconName] || '';
const resolveVideoUrl = (videoUrl?: string | null) => resolvePreviewMediaUrl(videoUrl, baseURL);

// 左侧面板: 控制数据
const seed = ref('');
const negativePrompt = ref<string>(
	'色调艳丽,过曝,静态,细节模糊不清,字幕,风格,作品,画作,画面,静止,整体发灰,最差质量,低质量,JPEG压缩残留,丑陋的,残缺的,多余的手指,画得不好的手部,画得不好的脸部,畸形的,毁容的,形态畸形的肢体,手指融合,静止不动的画面,杂乱的背景,三条腿,背景人很多,倒着走'
);
const generatedVideoUrl = ref<string>('');
const posterUrl = ref<string>('');
const historyPanelRef = ref<InstanceType<typeof HistoryPanel> | null>(null);
const prompt = ref('');
const isGenerating = ref(false);
const generatingMessageKey = ref('aiChatUi.generatingVideo');
const generatingMessage = computed(() => i18n.global.t(generatingMessageKey.value));
const currentTaskId = ref<string | null>(null);
const pollAttempts = ref(0);
const examplePrompt =
	'清晨的海边栈道上，一名穿白色风衣的女生迎着海风慢慢前行，镜头从背后跟拍切换到侧面特写，发丝与衣摆自然飘动，阳光洒在海面形成闪烁高光，电影感运镜，画面细腻稳定';

const videoModelType = AiModelType.Video;

type VideoOption = {
	label: string;
	value: string;
	iconName: string;
};

const defaultImageSizes: VideoOption[] = [
	{ label: '16:9', value: '1280x720', iconName: 'image-size-16-9' },
	{ label: '9:16', value: '720x1280', iconName: 'image-size-9-16' },
	{ label: '1:1', value: '960x960', iconName: 'image-size-1-1' },
];

const ratioIconMap: Record<string, string> = {
	'16:9': 'image-size-16-9',
	'9:16': 'image-size-9-16',
	'1:1': 'image-size-1-1',
	'4:3': 'image-size-3-2',
	'3:4': 'image-size-3-4',
};

const uploadedImageFile = ref<File | null>(null);
const uploadedImageBase64 = ref<string | null>(null);
const uploadedLastFrameFile = ref<File | null>(null);
const uploadedLastFrameBase64 = ref<string | null>(null);
const uploadedAudioFile = ref<File | null>(null);
const uploadedAudioBase64 = ref<string | null>(null);
const firstFrameUploadRef = ref<UploadInstance | null>(null);
const lastFrameUploadRef = ref<UploadInstance | null>(null);
const audioUploadRef = ref<UploadInstance | null>(null);
const selectedModel = ref<{ provider?: string; modelName?: string; name?: string } | null>(Local.get('selectedAiModel:Video'));

const selectedModelMeta = computed(() => getProviderModelMeta(selectedModel.value?.provider, selectedModel.value?.modelName, AiModelType.Video));
const needsReferenceImage = computed(() => selectedModelMeta.value?.image === true);
const supportsLastFrame = computed(() => selectedModelMeta.value?.lastFrame === true);
const supportsDrivingAudio = computed(() => selectedModelMeta.value?.audio === true);
const availableResolutions = computed<VideoOption[]>(() =>
	(selectedModelMeta.value?.resolutions ?? []).map((resolution) => ({
		label: resolution,
		value: resolution,
		iconName: 'image-size-16-9',
	}))
);
const availableRatios = computed<VideoOption[]>(() =>
	(selectedModelMeta.value?.ratios ?? []).map((ratio) => ({
		label: ratio,
		value: ratio,
		iconName: ratioIconMap[ratio] || 'image-size-16-9',
	}))
);
const legacySizeOptions = computed<VideoOption[]>(() => {
	if (!selectedModelMeta.value?.sizes?.length) {
		return defaultImageSizes;
	}

	return selectedModelMeta.value.sizes.map((size) => ({
		label: size,
		value: size,
		iconName: ratioIconMap[size] || 'image-size-16-9',
	}));
});
const usesSeparatedVideoOptions = computed(() => availableResolutions.value.length > 0 || availableRatios.value.length > 0);
const isRatioLockedByFirstFrame = computed(() => usesSeparatedVideoOptions.value && needsReferenceImage.value && !!uploadedImageBase64.value);
const selectedResolution = ref(availableResolutions.value[0]?.value || '720P');
const selectedRatio = ref(availableRatios.value[0]?.value || '16:9');
const selectedimageSize = ref(legacySizeOptions.value[0]?.value || '1280x720');

const readFileAsDataUrl = (rawFile: File) =>
	new Promise<string>((resolve, reject) => {
		const reader = new FileReader();
		reader.onload = (event) => {
			if (event.target?.result) {
				resolve(String(event.target.result));
				return;
			}
			reject(new Error('empty result'));
		};
		reader.onerror = () => reject(new Error('read error'));
		reader.readAsDataURL(rawFile);
	});

const resetUploadedMedia = () => {
	uploadedImageFile.value = null;
	uploadedImageBase64.value = null;
	uploadedLastFrameFile.value = null;
	uploadedLastFrameBase64.value = null;
	uploadedAudioFile.value = null;
	uploadedAudioBase64.value = null;
	firstFrameUploadRef.value?.clearFiles();
	lastFrameUploadRef.value?.clearFiles();
	audioUploadRef.value?.clearFiles();
};

const syncSelectedModel = (model?: { provider?: string; modelName?: string; name?: string } | null) => {
	selectedModel.value = model || Local.get('selectedAiModel:Video') || null;
	selectedResolution.value = availableResolutions.value[0]?.value || '720P';
	selectedRatio.value = availableRatios.value[0]?.value || '16:9';
	selectedimageSize.value = legacySizeOptions.value[0]?.value || '1280x720';
};

const handleImageRemove = () => {
	uploadedImageFile.value = null;
	uploadedImageBase64.value = null;
	firstFrameUploadRef.value?.clearFiles();
};

const handleLastFrameRemove = () => {
	uploadedLastFrameFile.value = null;
	uploadedLastFrameBase64.value = null;
	lastFrameUploadRef.value?.clearFiles();
};

const handleAudioRemove = () => {
	uploadedAudioFile.value = null;
	uploadedAudioBase64.value = null;
	audioUploadRef.value?.clearFiles();
};

const createImageUploadHandler =
	(targetFile: typeof uploadedImageFile, targetBase64: typeof uploadedImageBase64, uploadRef: typeof firstFrameUploadRef, errorMessage: string) =>
	async (file: any) => {
		const rawFile = file.raw as File | undefined;
		if (!rawFile || !rawFile.type?.startsWith('image/')) {
			ElMessage.error(errorMessage);
			uploadRef.value?.clearFiles();
			return false;
		}

		try {
			targetFile.value = rawFile;
			targetBase64.value = await readFileAsDataUrl(rawFile);
		} catch (error) {
			void error;
			targetFile.value = null;
			targetBase64.value = null;
			ElMessage.error(i18n.global.t('aiChatUi.cannotReadTheImageTryAgain'));
		} finally {
			uploadRef.value?.clearFiles();
		}

		return false;
	};

const handleImageUpload = createImageUploadHandler(
	uploadedImageFile,
	uploadedImageBase64,
	firstFrameUploadRef,
	i18n.global.t('aiChatUi.uploadAValidFirstFrameImage')
);
const handleLastFrameUpload = createImageUploadHandler(
	uploadedLastFrameFile,
	uploadedLastFrameBase64,
	lastFrameUploadRef,
	i18n.global.t('aiChatUi.uploadAValidLastFrameImage')
);

const handleAudioUpload = async (file: any) => {
	const rawFile = file.raw as File | undefined;
	const isSupportedAudio = rawFile?.type ? ['audio/mpeg', 'audio/mp3', 'audio/wav', 'audio/x-wav'].includes(rawFile.type) : false;
	if (!rawFile || !isSupportedAudio) {
		ElMessage.error(i18n.global.t('aiChatUi.uploadAnMP3OrWAVAudioFile'));
		audioUploadRef.value?.clearFiles();
		return false;
	}

	try {
		uploadedAudioFile.value = rawFile;
		uploadedAudioBase64.value = await readFileAsDataUrl(rawFile);
	} catch (error) {
		void error;
		uploadedAudioFile.value = null;
		uploadedAudioBase64.value = null;
		ElMessage.error(i18n.global.t('aiChatUi.cannotReadAudioTryAgain'));
	} finally {
		audioUploadRef.value?.clearFiles();
	}

	return false;
};

const handleModelChange = (model?: { provider?: string; modelName?: string; name?: string }) => {
	const nextModel = model || Local.get('selectedAiModel:Video') || null;
	if (nextModel?.name && nextModel.name === selectedModel.value?.name) {
		syncSelectedModel(nextModel);
		return;
	}

	syncSelectedModel(model);
	resetUploadedMedia();
};

const randomizeSeed = () => {
	seed.value = String(Math.floor(Math.random() * 100000));
};

const handlePromptEnter = (event: KeyboardEvent) => {
	if (event.shiftKey) return;
	generateVideo();
};

const applyExamplePrompt = () => {
	prompt.value = examplePrompt;
};

const { pause, resume } = useIntervalFn(
	async () => {
		try {
			const selectedModel = Local.get(`selectedAiModel:Video`);
			const { data } = await getVideoCompletionStatus(currentTaskId.value!, selectedModel.name);

			if (data) {
				if (data.status === 'Failed') {
					const reason = data.reason ? `: ${data.reason}` : '';
					ElMessage.error(i18n.global.t('aiChatUi.videoGenerationFailedP0', { p0: reason }));
					stopPolling();
					isGenerating.value = false;
				} else if (data.status === 'Succeed') {
					if (data.results && data.results.videos && data.results.videos.length > 0) {
						const firstVideo = data.results.videos[0];
						generatedVideoUrl.value = firstVideo.url;
						posterUrl.value = firstVideo.thumbnailUrl || '';
						historyPanelRef.value?.refreshHistory();
						ElMessage.success(i18n.global.t('aiChatUi.videoGenerated'));
					} else {
						ElMessage.error(i18n.global.t('aiChatUi.videoGeneratedButNoVideoDataWasFound'));
					}
					stopPolling();
					isGenerating.value = false;
				} else {
					generatingMessageKey.value = 'aiChatUi.videoGenerationShouldFinishWithin10MinutesYouCan';
				}
			}
		} catch (error) {
			ElMessage.error(
				i18n.global.t('aiChatUi.cannotPollVideoStatusP0', { p0: error instanceof Error ? error.message : i18n.global.t('aiChatUi.unknownError') })
			);
		}

		pollAttempts.value++;
		if (pollAttempts.value >= 30) {
			ElMessage.warning(i18n.global.t('aiChatUi.videoGenerationTookTooLongWaitingStopped'));
			stopPolling();
			isGenerating.value = false;
		}
	},
	5000,
	{ immediate: false }
);

const stopPolling = () => {
	pause();
	pollAttempts.value = 0;
};

const generateVideo = async () => {
	if (!prompt.value.trim()) {
		ElMessage.warning(i18n.global.t('aiChatUi.enterAPrompt'));
		return;
	}
	if (isGenerating.value) {
		ElMessage.warning(i18n.global.t('aiChatUi.generatingVideoPleaseWait'));
		return;
	}
	if (isPreviewMode) {
		stopPolling();
		currentTaskId.value = null;
		isGenerating.value = false;
		generatedVideoUrl.value = PREVIEW_MOCK_VIDEO_URL;
		posterUrl.value = PREVIEW_MOCK_VIDEO_POSTER_URL;
		showPreviewMockMessage(i18n.global.t('aiChatUi.textToVideo'));
		return;
	}
	if (needsReferenceImage.value && !uploadedImageBase64.value) {
		ElMessage.warning(i18n.global.t('aiChatUi.uploadAFirstFrameImage'));
		return;
	}
	isGenerating.value = true;
	generatedVideoUrl.value = '';
	generatingMessageKey.value = 'aiChatUi.videoGenerationShouldFinishWithin10MinutesYouCan';
	pollAttempts.value = 0;

	try {
		const selectedModel = Local.get(`selectedAiModel:Video`);
		if (!selectedModel?.name) {
			ElMessage.warning(i18n.global.t('aiChatUi.selectAVideoModel'));
			isGenerating.value = false;
			return;
		}

		const params: VideoCompletionParams = {
			model: selectedModel.name,
			seed: seed.value ? Number(seed.value) : undefined,
			negativePrompt: negativePrompt.value || undefined,
			prompt: prompt.value,
			image: needsReferenceImage.value ? uploadedImageBase64.value || undefined : undefined,
			lastFrame: supportsLastFrame.value ? uploadedLastFrameBase64.value || undefined : undefined,
			audio: supportsDrivingAudio.value ? uploadedAudioBase64.value || undefined : undefined,
		};

		if (usesSeparatedVideoOptions.value) {
			params.resolution = availableResolutions.value.length > 0 ? selectedResolution.value : undefined;
			params.ratio = availableRatios.value.length > 0 ? selectedRatio.value : undefined;
		} else {
			params.imageSize = selectedimageSize.value;
		}

		const { data } = await generateVideoCompletion(params);
		if (data) {
			currentTaskId.value = data;
			generatingMessageKey.value = 'aiChatUi.generatingVideoPleaseWait';
			resume();
		} else {
			ElMessage.error(i18n.global.t('aiChatUi.cannotSubmitTheVideoGenerationRequest'));
			isGenerating.value = false;
		}
	} catch (error) {
		const errorMessage = error instanceof Error ? error.message : 'Unknown error';
		ElMessage.error(i18n.global.t('aiChatUi.cannotSubmitVideoGenerationRequestP0', { p0: errorMessage }));
		isGenerating.value = false;
	}
};

const loadHistoryVideo = (video: HistoryItem) => {
	generatedVideoUrl.value = video.localUrl || video.url;
	posterUrl.value = video.thumbnail;
	prompt.value = video.prompt || '';
};

onUnmounted(() => {
	stopPolling();
});

randomizeSeed();
syncSelectedModel();
</script>
