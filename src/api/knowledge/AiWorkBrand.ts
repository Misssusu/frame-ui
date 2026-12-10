import request from '/@/utils/request';

export interface AiWorkBrandConfig {
	appName: string;
	logoLight: string;
	logoDark: string;
	loginDescription: string;
	copyright: string;
	termsUrl: string;
	privacyUrl: string;
}

export const AiWorkBrandGet = () => request({ url: '/knowledge/ai-work-brand', method: 'get' });
export const AiWorkBrandSave = (data: AiWorkBrandConfig) => request({ url: '/knowledge/ai-work-brand', method: 'put', data });
