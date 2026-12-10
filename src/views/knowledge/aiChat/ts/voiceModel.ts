import { list as listModels } from '/@/api/knowledge/aiModel';
import { AiModelType, getVoiceOptions, inferVoiceType } from '/@/utils/aiModel';
import type { VoiceOption } from '/@/utils/aiModel';

export const VOICE_TYPE_TTS = 0;
export const VOICE_TYPE_ASR = 1;
export const MAX_TTS_TEXT_LENGTH = 500;

export type AiChatVoiceModel = {
	id?: string | number;
	name: string;
	modelName: string;
	provider: string;
	defaultModel?: string | number;
	extData?: string;
};

export const parseVoiceExtData = (value?: string) => {
	if (!value) {
		return {};
	}

	try {
		const parsed = JSON.parse(value);
		return parsed && typeof parsed === 'object' ? parsed : {};
	} catch {
		return {};
	}
};

export const getAiChatVoiceType = (model: AiChatVoiceModel) => {
	const ext = parseVoiceExtData(model.extData) as { voiceType?: unknown };
	return inferVoiceType(model.provider, model.modelName, ext.voiceType);
};

const isDefaultVoiceModel = (model: AiChatVoiceModel) => String(model.defaultModel) === '1';

export const findDefaultVoiceModel = (models: AiChatVoiceModel[], voiceType: typeof VOICE_TYPE_TTS | typeof VOICE_TYPE_ASR) =>
	models.find((item) => getAiChatVoiceType(item) === voiceType && isDefaultVoiceModel(item)) || null;

export const resolveDefaultVoiceModel = async (voiceType: typeof VOICE_TYPE_TTS | typeof VOICE_TYPE_ASR) => {
	const { data } = await listModels({ modelType: [AiModelType.Voice] });
	return findDefaultVoiceModel((data || []) as AiChatVoiceModel[], voiceType);
};

export const getAiChatVoiceOptions = (model?: AiChatVoiceModel | null): VoiceOption[] => {
	if (!model) {
		return [];
	}
	return getVoiceOptions(model.provider, model.modelName);
};
