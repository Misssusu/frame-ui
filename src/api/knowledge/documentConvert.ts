import request, { CommonHeaderEnum } from '/@/utils/request';

export interface ExportDocxPayload {
	html: string;
	baseUrl?: string;
}

export const exportDocxFromHtml = (payload: ExportDocxPayload) => {
	return request({
		url: '/knowledge/html/convert/html',
		method: 'post',
		data: payload,
		responseType: 'blob',
		headers: {
			[CommonHeaderEnum.ENC_FLAG]: true,
			'Content-Type': 'application/json',
		},
	}) as Promise<Blob>;
};
