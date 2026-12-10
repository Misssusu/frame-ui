<template>
	<div class="layout-padding">
		<div class="layout-padding-auto layout-padding-view">
			<div class="flex h-full gap-2">
				<div class="flex-none w-1/4 min-w-[280px]">
					<div class="h-full border border-gray-100 shadow-md card dark:border-gray-700">
						<div
							class="card-body overflow-y-auto p-4 [scrollbar-width:thin] [scrollbar-color:rgba(156,163,175,0.3)_transparent] [&::-webkit-scrollbar]:w-1.5 [&::-webkit-scrollbar-track]:bg-transparent [&::-webkit-scrollbar-thumb]:rounded-full [&::-webkit-scrollbar-thumb]:bg-gray-400/30 [&::-webkit-scrollbar-thumb:hover]:bg-gray-400/50 dark:[scrollbar-color:rgba(75,85,99,0.5)_transparent] dark:[&::-webkit-scrollbar-thumb]:bg-gray-600/50 dark:[&::-webkit-scrollbar-thumb:hover]:bg-gray-600/70"
						>
							<div class="mb-5">
								<div class="flex items-center justify-between">
									<label class="text-sm font-semibold text-base-content/90">{{ $t('aiChatUi.model') }}</label>
									<div class="flex-grow ml-4">
										<ModelList :model-type="imageModelTypes" @change="handleModelChange" />
									</div>
								</div>
							</div>

							<div class="mb-5">
								<label class="block mb-3 text-sm font-semibold text-base-content/90">{{ $t('aiChatUi.imageSize') }}</label>
								<div class="grid grid-cols-3 gap-3">
									<div
										v-for="size in imageSizes"
										:key="size.value"
										@click="selectedImageSize = size.value"
										:class="[
											'flex relative justify-center items-center p-2 border rounded-lg cursor-pointer transition-all duration-200',
											selectedImageSize === size.value
												? 'bg-primary/10 border-primary ring-2 ring-primary/30'
												: 'bg-base-100 border-base-300 hover:bg-base-300',
										]"
									>
										<div class="flex flex-col items-center justify-center w-full py-1">
											<div class="relative w-10 h-6 mb-2 overflow-hidden border border-dashed rounded border-base-300">
												<img v-if="size.iconName" :src="getIconUrl(size.iconName)" :alt="size.label" class="object-contain w-full h-full" />
											</div>
											<span class="text-xs font-medium text-base-content/80">{{ size.label }}</span>
										</div>
									</div>
								</div>
							</div>

							<div class="mb-5">
								<div class="flex justify-between mb-2">
									<label class="text-sm font-semibold text-base-content/90">{{ $t('aiChatUi.imageCount') }}</label>
									<span class="text-sm font-semibold text-primary">{{ numberOfImages }}</span>
								</div>
								<el-slider v-model="numberOfImages" :min="1" :max="maxImageCount" class="mx-1"></el-slider>
							</div>

							<div class="mb-5">
								<div
									@click="showAdvancedParams = !showAdvancedParams"
									class="flex items-center justify-between p-3 -mx-1 transition-colors rounded-lg cursor-pointer hover:bg-base-200"
								>
									<span class="text-sm font-semibold text-base-content/90">{{ $t('aiChatUi.advancedParameters') }}</span>
									<el-icon class="transition-transform duration-300" :class="{ 'rotate-180': showAdvancedParams }">
										<ArrowDown />
									</el-icon>
								</div>

								<div v-show="showAdvancedParams" class="px-3 pt-2 space-y-4">
									<div v-if="shouldShowSeed">
										<label class="block mb-2 text-xs font-medium text-base-content/90">{{ $t('aiChatUi.seed') }}</label>
										<div class="flex items-center gap-2">
											<el-input v-model="seed" :placeholder="$t('aiChatUi.randomSeed')" class="flex-grow"></el-input>
											<el-button
												:icon="RefreshRight"
												@click="randomizeSeed"
												circle
												class="flex-shrink-0 transition-transform duration-300 hover:rotate-180"
											></el-button>
										</div>
									</div>

									<div>
										<div class="flex justify-between mb-2">
											<label class="text-xs font-medium text-base-content/90">{{ $t('aiChatUi.inferenceSteps') }}</label>
											<span class="text-xs font-semibold text-primary">{{ inferenceSteps }}</span>
										</div>
										<el-slider v-model="inferenceSteps" :min="1" :max="100" :step="1" class="mx-1"></el-slider>
									</div>

									<div v-if="shouldShowGuidanceScale">
										<div class="flex justify-between mb-2">
											<label class="text-xs font-medium text-base-content/90">{{ $t('aiChatUi.guidanceScale') }}</label>
											<span class="text-xs font-semibold text-primary">{{ guidanceScale }}</span>
										</div>
										<el-slider v-model="guidanceScale" :min="1" :max="20" :step="0.1" class="mx-1"></el-slider>
									</div>

									<div v-if="shouldShowNegativePrompt">
										<label class="block mb-2 text-xs font-medium text-base-content/90">{{ $t('aiChatUi.negativePrompt') }}</label>
										<el-input
											v-model="negativePrompt"
											type="textarea"
											:rows="3"
											:placeholder="$t('aiChatUi.contentToExcludeFromTheImage')"
											class="w-full rounded-lg"
										></el-input>
									</div>
								</div>
							</div>

							<div class="my-6 border-t border-base-300"></div>

							<div>
								<div class="flex items-center justify-between mb-3">
									<label class="text-sm font-semibold text-base-content/90"
										>{{ $t('aiChatUi.referenceImage')
										}}<span class="ml-1 text-xs font-normal text-base-content/50">{{ $t('aiChatUi.optional') }}</span>
									</label>
									<div v-if="hasUploadedImages">
										<el-tooltip :content="$t('aiChatUi.clearImages')" placement="top">
											<el-button type="danger" size="small" plain circle icon="Delete" @click="handleAllImagesRemove" />
										</el-tooltip>
									</div>
								</div>

								<div class="grid grid-cols-1 gap-3">
									<div v-for="(image, index) in uploadedImages" :key="image.uid" class="relative group">
										<div class="relative overflow-hidden transition-all duration-300 border-2 shadow-sm bg-base-300 rounded-xl border-base-300">
											<img
												:src="image.previewSrc"
												:alt="$t('aiChatUi.referenceImage')"
												class="object-cover w-full h-24 transition-transform duration-300 group-hover:scale-105"
											/>
											<div
												class="absolute inset-0 flex items-center justify-center transition-opacity duration-300 opacity-0 bg-black/40 group-hover:opacity-100"
											>
												<div class="flex gap-2">
													<el-button type="danger" size="small" circle icon="Delete" @click="handleImageRemove(index)" />
													<el-button type="info" size="small" circle icon="ZoomIn" @click="previewImage(index)" />
												</div>
											</div>
											<div class="absolute top-2 left-2">
												<div class="gap-1 badge badge-primary badge-sm">
													<el-icon> <Picture /> </el-icon>{{ $t('aiChatUi.referenceImageNumber', { index: index + 1 }) }}
												</div>
											</div>
										</div>
										<div class="mt-1 text-xs text-center truncate text-base-content/50">{{ image.name }}</div>
									</div>

									<div v-if="canUploadMoreImages" class="p-4 border border-dashed rounded-lg bg-base-100 border-base-300">
										<el-upload
											ref="uploadRef"
											class="flex justify-center"
											:auto-upload="false"
											:show-file-list="false"
											:on-change="handleImageUpload"
											accept="image/png,image/jpg,image/jpeg,image/webp,image/gif,image/bmp,image/tiff"
										>
											<template #trigger>
												<el-button type="primary" size="small" :loading="isUploading">
													<el-icon v-if="!isUploading" class="mr-1">
														<UploadFilled />
													</el-icon>
													{{ isUploading ? $t('aiChatUi.processing') : $t('aiChatUi.selectImage') }}
												</el-button>
											</template>
										</el-upload>
										<div class="mt-2 text-xs text-center text-base-content/50">
											{{ uploadDescription }}
										</div>
									</div>
								</div>
							</div>
						</div>
					</div>
				</div>

				<div class="flex-1 min-h-0">
					<div class="h-full border border-gray-100 shadow-md card dark:border-gray-700">
						<div class="flex flex-col h-full p-5 card-body">
							<div class="relative flex flex-col flex-1 min-h-0 overflow-hidden border bg-base-300 rounded-xl border-base-300">
								<div v-if="selectedHistoryImage" class="flex items-center justify-center w-full h-full p-2">
									<img
										:src="resolveImageUrl(selectedHistoryImage)"
										alt="History Image"
										class="object-contain max-w-full max-h-full rounded-lg shadow-md"
										:class="supportsReferenceImage ? 'cursor-pointer' : ''"
										@dblclick="supportsReferenceImage && setGeneratedImageAsReference(selectedHistoryImage)"
									/>
									<div class="absolute flex gap-2 top-3 right-3">
										<el-tooltip v-if="supportsReferenceImage" :content="$t('aiChatUi.useAsReferenceImage')" placement="top">
											<el-button
												size="small"
												type="success"
												:loading="isSettingReference"
												@click="setGeneratedImageAsReference(selectedHistoryImage)"
												>{{ $t('aiChatUi.useAsReferenceImage') }}</el-button
											>
										</el-tooltip>
										<el-tooltip :content="$t('aiChatUi.downloadImage')" placement="top">
											<el-button size="small" type="primary" circle @click="downloadSingleImage(selectedHistoryImage)" icon="Download"></el-button>
										</el-tooltip>
										<el-button
											class="backdrop-blur-sm bg-base-100/80 hover:bg-base-100"
											size="small"
											circle
											@click="selectedHistoryImage = null"
											icon="Close"
										></el-button>
									</div>
								</div>
								<div v-else-if="generatedImageUrls.length > 0" class="relative w-full h-full">
									<div class="absolute z-10 flex gap-2 top-3 right-3">
										<el-tooltip v-if="supportsReferenceImage" :content="$t('aiChatUi.useAsReferenceImage')" placement="top">
											<el-button
												size="small"
												type="success"
												:loading="isSettingReference"
												@click="setGeneratedImageAsReference(generatedImageUrls[currentImageIndex])"
												>{{ $t('aiChatUi.useAsReferenceImage') }}</el-button
											>
										</el-tooltip>
										<el-tooltip :content="$t('aiChatUi.downloadCurrentImage')" placement="top">
											<el-button size="small" type="primary" circle @click="downloadCurrentImage" icon="Download"></el-button>
										</el-tooltip>
									</div>
									<el-carousel
										:initial-index="currentImageIndex"
										height="100%"
										arrow="always"
										indicator-position="outside"
										@change="handleCarouselChange"
										class="h-full image-carousel"
									>
										<el-carousel-item v-for="(url, index) in generatedImageUrls" :key="index" class="flex items-center justify-center h-full">
											<div class="flex items-center justify-center w-full h-full p-4 image-container">
												<img
													:src="resolveImageUrl(url)"
													alt="Generated Image"
													class="object-contain max-w-full max-h-full rounded-lg shadow-md"
													:class="supportsReferenceImage ? 'cursor-pointer' : ''"
													@dblclick="supportsReferenceImage && setGeneratedImageAsReference(url)"
												/>
											</div>
										</el-carousel-item>
									</el-carousel>
								</div>
								<div v-else-if="isGenerating" class="flex flex-col items-center justify-center h-full">
									<el-icon class="text-primary animate-spin" size="48">
										<Loading />
									</el-icon>
									<span class="mt-4 font-medium text-base-content/70">{{ $t('aiChatUi.generatingImage') }}</span>
								</div>
								<div v-else class="flex items-center justify-center h-full">
									<div class="p-8 text-center">
										<span class="block mb-2 text-base-content/40">{{ $t('aiChatUi.imagesAppearHere') }}</span>
										<span class="text-xs text-base-content/40">{{ $t('aiChatUi.enterAPromptAndClickGenerate') }}</span>
									</div>
								</div>
							</div>

							<div class="flex-shrink-0 pt-4">
								<div v-if="!selectedHistoryImage" class="mb-3">
									<div class="flex items-center gap-2 mb-2">
										<span class="text-xs font-medium text-base-content/60">{{ $t('aiChatUi.examplePrompts') }}</span>
										<el-tooltip :content="showExamplePrompts ? $t('aiChatUi.collapse') : $t('aiChatUi.expand')" placement="top">
											<el-icon
												@click="showExamplePrompts = !showExamplePrompts"
												class="transition-colors cursor-pointer text-base-content/50 hover:text-primary"
												:class="{ 'rotate-180': showExamplePrompts }"
											>
												<ArrowDown />
											</el-icon>
										</el-tooltip>
									</div>
									<div v-show="showExamplePrompts" class="flex flex-wrap gap-2">
										<div
											v-for="example in examplePrompts"
											:key="example"
											@click="prompt = example"
											class="px-3 py-1.5 text-xs bg-base-100 rounded-full border border-base-300 cursor-pointer transition-all duration-200 hover:bg-primary/10 hover:border-primary hover:text-primary truncate max-w-[200px]"
										>
											{{ truncateText(example, 25) }}
										</div>
									</div>
								</div>

								<div class="p-3 transition-all duration-200 border shadow-sm rounded-xl bg-base-200/50 border-base-300">
									<div v-if="selectedHistoryImage" class="mb-2 text-center">
										<span class="text-xs text-base-content/60">
											<el-icon class="mr-1 align-middle"> <InfoFilled /> </el-icon
											>{{ $t('aiChatUi.viewingAPreviousImageEditThePromptToRegenerate') }}</span
										>
									</div>
									<div class="flex items-end gap-3">
										<el-input
											v-model="prompt"
											:placeholder="$t('aiChatUi.describeTheImageToGenerate')"
											class="flex-grow prompt-input"
											@keyup.enter.prevent="handlePromptEnter"
											autosize
											type="textarea"
											:maxlength="500"
											:input-style="{
												border: 'none',
												boxShadow: 'none',
												padding: '8px 0px',
												lineHeight: '1.5',
												resize: 'none',
												backgroundColor: 'transparent',
												minHeight: '24px',
												maxHeight: '120px',
											}"
											resize="none"
										>
										</el-input>
										<button
											@click="generateImage"
											:disabled="!prompt.trim()"
											class="flex-shrink-0 transition-all duration-200 shadow-md btn btn-circle btn-primary w-11 h-11 hover:shadow-lg hover:scale-105 disabled:opacity-50"
										>
											<el-icon v-if="isGenerating" :size="22">
												<Loading />
											</el-icon>
											<el-icon v-else :size="22">
												<Promotion />
											</el-icon>
										</button>
									</div>
								</div>
							</div>
						</div>
					</div>
				</div>

				<div class="flex-shrink-0 w-full md:w-1/4">
					<div class="h-full shadow-md card bg-base-200">
						<HistoryPanel
							ref="historyPanelRef"
							:title="$t('aiChatUi.generationHistory')"
							material-type="Image"
							thumbnailAlt="Generated Image"
							@item-click="handleHistoryItemClick"
							:default-page-size="pageSize"
							:show-time-column="true"
						/>
					</div>
				</div>
			</div>
		</div>

		<el-image-viewer v-if="showImagePreview" :url-list="previewImageList" :initial-index="previewInitialIndex" @close="showImagePreview = false" />
	</div>
</template>

<script lang="ts" setup>
import { i18n } from '/@/i18n';

import { computed, onMounted, ref } from 'vue';
import { ArrowDown, InfoFilled, Loading, Picture, Promotion, RefreshRight, UploadFilled } from '@element-plus/icons-vue';
import { ElMessage } from 'element-plus';
import type { UploadInstance } from 'element-plus';
import { genImage } from '/@/api/knowledge/aiGen';
import ModelList from '/@/components/ModelList/index.vue';
import HistoryPanel, { type HistoryItem } from './components/widgets/historyPanel.vue';
import { AiModelType, getProviderModelMeta, resolveImageModelConfig } from '/@/utils/aiModel';
import { baseURL } from '/@/utils/globalProperties';
import { Local } from '/@/utils/storage';
import { getPreviewMockImageUrls, isPreviewMode, resolvePreviewMediaUrl, showPreviewMockMessage } from '/@/views/knowledge/utils/previewMock';

import imageSize11 from '/@/assets/ai/images/image-size-1-1.svg';
import imageSize12 from '/@/assets/ai/images/image-size-1-2.svg';
import imageSize32 from '/@/assets/ai/images/image-size-3-2.svg';
import imageSize34 from '/@/assets/ai/images/image-size-3-4.svg';
import imageSize169 from '/@/assets/ai/images/image-size-16-9.svg';
import imageSize916 from '/@/assets/ai/images/image-size-9-16.svg';

type ImageSizeOption = {
	label: string;
	value: string;
	iconName: string;
};

type SelectedImageModel = {
	id: string;
	name: string;
	modelName: string;
	provider: string;
	extData?: string;
};

type UploadedImageItem = {
	uid: string;
	name: string;
	sourceType: 'upload' | 'generated-url';
	previewSrc: string;
	submitValue: string;
	file?: File;
};

const MAX_REFERENCE_IMAGES = 1;
const MAX_QWEN_REFERENCE_IMAGES = 3;
const MAX_IMAGE_COUNT = 4;
const MAX_QWEN_IMAGE_COUNT = 6;
const MAX_OPENAI_IMAGE_COUNT = 1;
const MAX_IMAGE_SIZE = 2 * 1024 * 1024;
const ALLOWED_IMAGE_TYPES = ['image/png', 'image/jpg', 'image/jpeg', 'image/webp', 'image/gif', 'image/bmp', 'image/tiff'];

const iconMap: Record<string, string> = {
	'image-size-1-1': imageSize11,
	'image-size-1-2': imageSize12,
	'image-size-3-2': imageSize32,
	'image-size-3-4': imageSize34,
	'image-size-16-9': imageSize169,
	'image-size-9-16': imageSize916,
};

const defaultImageSizeValues = ['1024x1024', '720x1440', '960x1280', '768x1024', '1024x576', '720x1280'];

const gcd = (a: number, b: number): number => (b === 0 ? a : gcd(b, a % b));

const parseImageSize = (size: string) => {
	const [width, height] = size.toLowerCase().split('x').map(Number);
	if (!width || !height) {
		return null;
	}

	return { width, height };
};

const getImageSizeLabel = (width: number, height: number) => {
	const divisor = gcd(width, height);
	return `${width / divisor}:${height / divisor}`;
};

const getImageSizeIconName = (width: number, height: number) => {
	const ratio = width / height;
	if (Math.abs(ratio - 1) < 0.02) {
		return 'image-size-1-1';
	}
	if (Math.abs(ratio - 0.5) < 0.05) {
		return 'image-size-1-2';
	}
	if (Math.abs(ratio - 1.5) < 0.05) {
		return 'image-size-3-2';
	}
	if (Math.abs(ratio - 0.75) < 0.05 || Math.abs(ratio - 1.3333333333) < 0.05) {
		return 'image-size-3-4';
	}
	if (Math.abs(ratio - 1.7777777778) < 0.05 || Math.abs(ratio - 2.3333333333) < 0.05) {
		return 'image-size-16-9';
	}
	if (Math.abs(ratio - 0.5625) < 0.05) {
		return 'image-size-9-16';
	}

	return ratio > 1 ? 'image-size-16-9' : 'image-size-3-4';
};

const buildImageSizeOptions = (sizes: string[]): ImageSizeOption[] =>
	sizes.map((size) => {
		const parsedSize = parseImageSize(size);
		if (!parsedSize) {
			return {
				label: size,
				value: size,
				iconName: 'image-size-1-1',
			};
		}

		return {
			label: getImageSizeLabel(parsedSize.width, parsedSize.height),
			value: size,
			iconName: getImageSizeIconName(parsedSize.width, parsedSize.height),
		};
	});

const defaultImageSizes = buildImageSizeOptions(defaultImageSizeValues);

const imageSizes = ref<ImageSizeOption[]>(defaultImageSizes);
const selectedImageSize = ref('1024x1024');
const numberOfImages = ref(1);
const seed = ref('');
const inferenceSteps = ref(25);
const guidanceScale = ref(7.5);
const negativePrompt = ref<string | null>(null);
const uploadRef = ref<UploadInstance | null>(null);
const isUploading = ref(false);
const isSettingReference = ref(false);

const generatedImageUrls = ref<string[]>([]);
const currentImageIndex = ref(0);
const prompt = ref('');
const isGenerating = ref(false);
const selectedHistoryImage = ref<string | null>(null);
const pageSize = ref(10);
const showExamplePrompts = ref(false);
const showAdvancedParams = ref(false);

const uploadedImages = ref<UploadedImageItem[]>([]);
const selectedModel = ref<SelectedImageModel | null>(null);

const showImagePreview = ref(false);
const previewImageList = ref<string[]>([]);
const previewInitialIndex = ref(0);

const examplePrompts = ref([
	'埃菲尔铁塔被包裹在彩色丝绸中，日落时分，高清摄影，逼真细节，金色光芒',
	'场景由三个物体组成：一本古老的书籍，一盏复古油灯和一只沉睡的猫，柔和的光线，写实风格',
	'古老的战场，虽然战争已经结束，但残留的盔甲和武器依然散落，薄雾笼罩，史诗般的氛围，8K渲染',
]);

const historyPanelRef = ref<InstanceType<typeof HistoryPanel> | null>(null);
const imageModelTypes: AiModelType[] = [AiModelType.Image];

const selectedModelMeta = computed(() => getProviderModelMeta(selectedModel.value?.provider, selectedModel.value?.modelName, AiModelType.Image));
const selectedImageConfig = computed(() => resolveImageModelConfig(selectedModelMeta.value, selectedModel.value?.extData));
const shouldShowSeed = computed(() => selectedImageConfig.value.ui?.showSeed !== false);
const shouldShowGuidanceScale = computed(() => selectedImageConfig.value.ui?.showGuidanceScale !== false);
const shouldShowNegativePrompt = computed(() => selectedImageConfig.value.ui?.showNegativePrompt !== false);
const isArkImageModel = computed(() => selectedModel.value?.provider === 'Ark');
const isAliyunQwenImageModel = computed(
	() => selectedModel.value?.provider === 'Aliyun' && selectedModel.value?.modelName?.startsWith('qwen-image-3.0') === true
);
const isOpenAiImageModel = computed(() => selectedModel.value?.provider === 'OpenAI' && selectedModel.value?.modelName === 'gpt-image-2');
const maxReferenceImages = computed(() => (isAliyunQwenImageModel.value ? MAX_QWEN_REFERENCE_IMAGES : MAX_REFERENCE_IMAGES));
const maxImageCount = computed(() => {
	if (isOpenAiImageModel.value) {
		return MAX_OPENAI_IMAGE_COUNT;
	}
	return isAliyunQwenImageModel.value ? MAX_QWEN_IMAGE_COUNT : MAX_IMAGE_COUNT;
});
const supportsReferenceImage = computed(
	() => (isArkImageModel.value || isAliyunQwenImageModel.value || isOpenAiImageModel.value) && selectedModelMeta.value?.image === true
);
const hasUploadedImages = computed(() => uploadedImages.value.length > 0);
const canUploadMoreImages = computed(() => uploadedImages.value.length < maxReferenceImages.value);
const uploadDescription = computed(() => i18n.global.t('aiChatUi.supportsPNGJPGWEBPGIFAndOtherFormats'));
const selectedImageRatio = computed(() => {
	const parsedSize = parseImageSize(selectedImageSize.value);
	return parsedSize ? getImageSizeLabel(parsedSize.width, parsedSize.height) : selectedImageSize.value;
});

const getIconUrl = (iconName: string) => iconMap[iconName] || '';
const truncateText = (text: string, maxLength: number) => (text?.length > maxLength ? `${text.substring(0, maxLength)}...` : text || '');
const resolveImageUrl = (imageUrl?: string | null) => resolvePreviewMediaUrl(imageUrl, baseURL);

const randomizeSeed = () => {
	seed.value = String(Math.floor(Math.random() * 1000000000));
};

const syncSelectedModel = (model?: SelectedImageModel | null) => {
	selectedModel.value = model || Local.get(`selectedAiModel:${AiModelType.Image}`) || null;
	updateImageSizes();
	syncImageAdvancedDefaults();
	if (numberOfImages.value > maxImageCount.value) {
		numberOfImages.value = maxImageCount.value;
	}
	if (uploadedImages.value.length > maxReferenceImages.value) {
		uploadedImages.value = uploadedImages.value.slice(0, maxReferenceImages.value);
	}
};

const updateImageSizes = () => {
	const configSizes = selectedImageConfig.value.sizes || [];
	if (configSizes.length) {
		imageSizes.value = buildImageSizeOptions(configSizes);
		selectedImageSize.value = selectedImageConfig.value.defaultSize || imageSizes.value[0]?.value || '1024x1024';
		return;
	}

	imageSizes.value = defaultImageSizes;
	selectedImageSize.value = defaultImageSizes[0]?.value || '1024x1024';
};

const syncImageAdvancedDefaults = () => {
	const defaults = selectedImageConfig.value.defaults || {};
	guidanceScale.value = typeof defaults.guidanceScale === 'number' && defaults.guidanceScale > 0 ? defaults.guidanceScale : 7.5;
};

const resetUploadedImages = (showMessage = false) => {
	uploadedImages.value = [];
	uploadRef.value?.clearFiles();
	if (showMessage) {
		ElMessage.success(i18n.global.t('aiChatUi.imageDeleted'));
	}
};

const handleModelChange = (model?: SelectedImageModel) => {
	syncSelectedModel(model);
	resetUploadedImages();
};

const validateImageFile = (rawFile: File) => {
	if (!rawFile.type || !ALLOWED_IMAGE_TYPES.includes(rawFile.type)) {
		ElMessage.error(i18n.global.t('aiChatUi.uploadASupportedImageFormatPNGJPGJPEGWEBP'));
		return false;
	}

	if (rawFile.size > MAX_IMAGE_SIZE) {
		ElMessage.error(i18n.global.t('aiChatUi.theImageFileMustNotExceed2MB'));
		return false;
	}

	return true;
};

const readFileAsDataUrl = (rawFile: Blob) =>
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

const fetchImageAsDataUrl = async (imageUrl: string) => {
	const response = await fetch(resolveImageUrl(imageUrl));
	if (!response.ok) {
		throw new Error(i18n.global.t('aiChatUi.cannotDownloadReferenceImage'));
	}

	return readFileAsDataUrl(await response.blob());
};

const replaceReferenceImages = (image: UploadedImageItem) => {
	uploadedImages.value = [image];
	uploadRef.value?.clearFiles();
};

const handleImageUpload = async (file: { raw?: File }) => {
	const rawFile = file.raw;
	if (!rawFile) {
		uploadRef.value?.clearFiles();
		return false;
	}

	if (!canUploadMoreImages.value) {
		ElMessage.warning(i18n.global.t('aiChatUi.uploadNoMoreThanP0ReferenceImages', { p0: maxReferenceImages.value }));
		uploadRef.value?.clearFiles();
		return false;
	}

	if (!validateImageFile(rawFile)) {
		uploadRef.value?.clearFiles();
		return false;
	}

	isUploading.value = true;
	try {
		const base64 = await readFileAsDataUrl(rawFile);
		const nextItem: UploadedImageItem = {
			uid: `${rawFile.name}-${Date.now()}`,
			name: rawFile.name,
			sourceType: 'upload',
			previewSrc: base64,
			submitValue: base64,
			file: rawFile,
		};

		uploadedImages.value = isAliyunQwenImageModel.value ? [...uploadedImages.value, nextItem] : [nextItem];
		ElMessage.success(i18n.global.t('aiChatUi.imageUploadedFileSizeP0MB', { p0: (rawFile.size / 1024 / 1024).toFixed(2) }));
	} catch (error) {
		void error;
		ElMessage.error(i18n.global.t('aiChatUi.cannotReadTheImageTryAgain'));
	} finally {
		isUploading.value = false;
		uploadRef.value?.clearFiles();
	}

	return false;
};

const handleImageRemove = (index: number) => {
	uploadedImages.value = uploadedImages.value.filter((_, currentIndex) => currentIndex !== index);
};

const handleAllImagesRemove = () => {
	resetUploadedImages(true);
};

const previewImage = (index: number) => {
	if (!uploadedImages.value.length) {
		return;
	}

	previewImageList.value = uploadedImages.value.map((item) => item.previewSrc);
	previewInitialIndex.value = index;
	showImagePreview.value = true;
};

const setGeneratedImageAsReference = async (imageUrl: string) => {
	if (!supportsReferenceImage.value || isSettingReference.value) {
		return;
	}

	isSettingReference.value = true;
	try {
		const previewSrc = resolveImageUrl(imageUrl);
		const submitValue = await fetchImageAsDataUrl(imageUrl);
		replaceReferenceImages({
			uid: `generated-reference-${Date.now()}`,
			name: imageUrl.split('/').pop() || `generated-reference-${Date.now()}.png`,
			sourceType: 'generated-url',
			previewSrc,
			submitValue,
		});
		ElMessage.success(i18n.global.t('aiChatUi.referenceImageSet'));
	} catch (error) {
		const errorMessage = error instanceof Error ? error.message : i18n.global.t('aiChatUi.cannotSetReferenceImageTryAgainLater');
		ElMessage.error(errorMessage);
	} finally {
		isSettingReference.value = false;
	}
};

const handlePromptEnter = (event: KeyboardEvent) => {
	if (event.shiftKey) {
		return;
	}
	generateImage();
};

const handleHistoryItemClick = (item: HistoryItem) => {
	if (item.localUrl) {
		selectedHistoryImage.value = item.localUrl;
		prompt.value = item.prompt || '';
		return;
	}
	ElMessage.info(i18n.global.t('aiChatUi.thisRecordHasNoImage'));
};

const generateImage = async () => {
	if (!prompt.value.trim()) {
		ElMessage.warning(i18n.global.t('aiChatUi.enterAPrompt'));
		return;
	}

	if (isPreviewMode) {
		generatedImageUrls.value = getPreviewMockImageUrls(numberOfImages.value);
		selectedHistoryImage.value = null;
		currentImageIndex.value = 0;
		showPreviewMockMessage(i18n.global.t('aiChatUi.textToImage'));
		return;
	}

	if (!selectedModel.value) {
		ElMessage.warning(i18n.global.t('aiChatUi.selectAnImageModel'));
		return;
	}

	isGenerating.value = true;
	generatedImageUrls.value = [];
	selectedHistoryImage.value = null;
	currentImageIndex.value = 0;

	try {
		const params: {
			model: string;
			imageSize: string;
			batchSize: number;
			seed?: number;
			numInferenceSteps?: number;
			guidanceScale?: number;
			negativePrompt?: string;
			prompt: string;
			image?: string;
			images?: string[];
		} = {
			model: selectedModel.value.name,
			imageSize: selectedImageSize.value,
			batchSize: isOpenAiImageModel.value ? MAX_OPENAI_IMAGE_COUNT : numberOfImages.value,
			prompt: `${prompt.value}\n图片比例：${selectedImageRatio.value}`,
		};

		params.seed = shouldShowSeed.value && seed.value ? Number(seed.value) : undefined;
		params.numInferenceSteps = inferenceSteps.value;
		params.guidanceScale = shouldShowGuidanceScale.value ? guidanceScale.value : undefined;
		params.negativePrompt = shouldShowNegativePrompt.value ? negativePrompt.value || undefined : undefined;

		if (uploadedImages.value[0]) {
			params.image = uploadedImages.value[0].submitValue;
		}
		if (isAliyunQwenImageModel.value && uploadedImages.value.length) {
			params.images = uploadedImages.value.map((item) => item.submitValue);
		}

		const { data: imageUrls } = await genImage(params);
		if (imageUrls && imageUrls.length) {
			generatedImageUrls.value = imageUrls;
			currentImageIndex.value = 0;
			ElMessage.success(i18n.global.t('aiChatUi.imageGenerated'));
			historyPanelRef.value?.refreshHistory();
			return;
		}

		ElMessage.error(i18n.global.t('aiChatUi.cannotGenerateImageTryAgainLater'));
	} catch (error) {
		const errorMessage = error instanceof Error ? error.message : 'Unknown error';
		ElMessage.error(i18n.global.t('aiChatUi.anErrorOccurredDuringImageGenerationTryAgainLater', { p0: errorMessage }));
	} finally {
		isGenerating.value = false;
	}
};

const handleCarouselChange = (index: number) => {
	currentImageIndex.value = index;
};

const downloadSingleImage = async (imageUrl: string) => {
	try {
		const fullUrl = resolveImageUrl(imageUrl);
		const response = await fetch(fullUrl);

		if (!response.ok) {
			throw new Error(i18n.global.t('aiChatUi.downloadFailed'));
		}

		const blob = await response.blob();
		const url = window.URL.createObjectURL(blob);
		const link = document.createElement('a');
		const fileName = `ai-image-${Date.now()}.png`;

		link.href = url;
		link.download = fileName;
		document.body.appendChild(link);
		link.click();

		document.body.removeChild(link);
		window.URL.revokeObjectURL(url);

		ElMessage.success(i18n.global.t('aiChatUi.imageDownloaded'));
	} catch (error) {
		void error;
		ElMessage.error(i18n.global.t('aiChatUi.cannotDownloadImageTryAgainLater'));
	}
};

const downloadCurrentImage = () => {
	if (!generatedImageUrls.value.length || currentImageIndex.value < 0) {
		return;
	}

	const currentUrl = generatedImageUrls.value[currentImageIndex.value];
	downloadSingleImage(currentUrl);
};

onMounted(() => {
	randomizeSeed();
	syncSelectedModel();
});
</script>
