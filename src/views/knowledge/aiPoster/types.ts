export interface PosterFormData {
	content: string;
	qrCode: string;
	modelName: string;
}

export interface PosterTemplate {
	id: string;
	templateName: string;
	isDefault?: string;
	templateCss?: string;
	templateCode?: string;
}

// 海报渲染基准宽度，预览与缩略图共用同一坐标系
export const POSTER_BASE_WIDTH = 420;

export function getTemplateSource(template?: PosterTemplate) {
	return `${template?.templateCss ?? ''}${template?.templateCode ?? ''}`;
}
