export enum AiModelType {
	Chat = 'Chat',
	Reason = 'Reason',
	Image = 'Image',
}

export interface VoiceOption {
	label: string;
	value: string;
}

export function getVoiceOptions(provider: string, modelName: string): VoiceOption[];
