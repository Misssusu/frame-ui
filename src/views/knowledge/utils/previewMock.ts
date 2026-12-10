import { i18n } from '/@/i18n';
import { ElMessage } from 'element-plus';

export const isPreviewMode = import.meta.env.VITE_PREVIEW_MODEL === 'true';

export const PREVIEW_MOCK_AUDIO_URL = 'https://interactive-examples.mdn.mozilla.net/media/cc0-audio/t-rex-roar.mp3';

export const PREVIEW_MOCK_IMAGE_URLS = [
	'https://interactive-examples.mdn.mozilla.net/media/examples/plumeria.jpg',
	'https://interactive-examples.mdn.mozilla.net/media/examples/lizard.png',
];

export const PREVIEW_MOCK_VIDEO_URL = 'https://interactive-examples.mdn.mozilla.net/media/cc0-videos/flower.mp4';

export const PREVIEW_MOCK_VIDEO_POSTER_URL = PREVIEW_MOCK_IMAGE_URLS[0];

export const PREVIEW_MOCK_ASR_TEXT = '请帮我介绍一下 PIG AI 平台的核心能力。';

export const showPreviewMockMessage = (featureName: string) => {
	ElMessage.info(i18n.global.t('knowledgePreview.mockData', { feature: featureName }));
};

export const appendPreviewMockText = (baseText: string, mockText = PREVIEW_MOCK_ASR_TEXT) => {
	const normalizedText = baseText.trimEnd();
	return normalizedText ? `${normalizedText}\n${mockText}` : mockText;
};

export const getPreviewMockImageUrls = (count = 1) => {
	const imageCount = Math.max(1, count);
	return Array.from({ length: imageCount }, (_, index) => PREVIEW_MOCK_IMAGE_URLS[index % PREVIEW_MOCK_IMAGE_URLS.length]);
};

export const resolvePreviewMediaUrl = (mediaUrl?: string | null, baseURL = '') => {
	if (!mediaUrl) {
		return '';
	}

	if (/^(https?:|data:|blob:)/i.test(mediaUrl)) {
		return mediaUrl;
	}

	if (!baseURL) {
		return mediaUrl;
	}

	return `${baseURL}${mediaUrl.startsWith('/') ? mediaUrl : `/${mediaUrl}`}`;
};

export const resolvePreviewAudioUrl = resolvePreviewMediaUrl;
