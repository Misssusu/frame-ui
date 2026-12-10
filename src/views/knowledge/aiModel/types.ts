import type { AiModelType, ProviderModel } from '/@/utils/aiModel';

export type CatalogSource = 'preset' | 'override' | 'custom';

export interface ProviderRecord {
	deletable?: boolean;
	id?: string | number;
	provider: string;
	name: string;
	logoKey?: string;
	apiKey?: string;
	hasApiKey?: boolean;
	baseUrl?: string;
	providerSort?: number;
	providerCapabilities?: string[];
	extData?: string;
}

export interface ProviderForm {
	id?: string | number;
	provider: string;
	name: string;
	logoKey?: string;
	apiKey?: string;
	baseUrl?: string;
	providerSort?: number;
	providerCapabilities?: string[];
	extData?: string;
}

export interface ModelOverrideRecord {
	id?: string | number;
	providerId?: string | number;
	provider: string;
	modelType: AiModelType | string;
	modelName: string;
	name: string;
	defaultModel?: string;
	enabled?: '0' | '1';
	responseLimit?: number;
	temperature?: number;
	topP?: number;
	imageSize?: string;
	imageQuality?: string;
	imageStyle?: string;
	dimensions?: number;
	extData?: string;
}

export interface CatalogItem extends ModelOverrideRecord {
	source: CatalogSource;
	preset?: ProviderModel;
	modelRef: string;
	displayProvider?: string;
}

export interface ModelParamForm extends ModelOverrideRecord {
	source?: CatalogSource;
	preset?: ProviderModel;
	modelRef?: string;
	type?: AiModelType | string;
	model?: string;
	voiceType?: 0 | 1;
	timbre?: string;
	stream?: boolean;
	multimodal?: '0' | '1';
	modelApiKey?: string;
	providerBaseUrl?: string;
	providerApiKey?: string;
}
