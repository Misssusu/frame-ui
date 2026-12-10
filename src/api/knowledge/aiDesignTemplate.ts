import request from '/@/utils/request';

export interface AiDesignTemplate {
	id?: string;
	kind: 'ppt' | 'poster';
	name: string;
	style: string;
	cover: string;
	guide: string;
	category: string;
	sortOrder?: number;
	enabled: boolean;
}
export function listDesignTemplates() {
	return request<AiDesignTemplate[]>({ url: '/knowledge/aiDesignTemplate/list', method: 'get' });
}
export function saveDesignTemplate(data: AiDesignTemplate) {
	return request<boolean>({ url: '/knowledge/aiDesignTemplate', method: data.id ? 'put' : 'post', data });
}
export function deleteDesignTemplate(id: string) {
	return request<boolean>({ url: `/knowledge/aiDesignTemplate/${encodeURIComponent(id)}`, method: 'delete' });
}
export function templateError(error: unknown, fallback: string) {
	if (error && typeof error === 'object' && 'msg' in error && error.msg) return String(error.msg);
	return error instanceof Error ? error.message : fallback;
}

export function sortDesignTemplates(kind: AiDesignTemplate['kind'], ids: string[]) {
	return request<boolean>({ url: '/knowledge/aiDesignTemplate/sort', method: 'put', data: { kind, ids } });
}
