import request from '/@/utils/request';

export type ReportStatus = 'GENERATING' | 'SUCCESS' | 'FAILED';
export type ReportTheme = 'tech-blue' | 'business-gray' | 'fresh-green';
export type ReportSharePath = `/knowledge/aiDataReport/share/html/${string}`;

export interface AiDataReport {
	reportId: string;
	dataId: string;
	datasetName: string;
	title: string;
	requirementText?: string;
	themeCode: ReportTheme;
	generationStatus: ReportStatus;
	errorMessage?: string;
	hasContent: boolean;
	recordIds: string[];
	shareEnabled: '0' | '1';
	sharePath?: ReportSharePath;
	generatedTime?: string;
	createTime: string;
	updateTime?: string;
}

export interface ReportForm {
	dataId: string;
	modelName: string;
	title?: string;
	requirementText?: string;
	themeCode?: ReportTheme;
	sources: ReportSourceInput[];
}

export interface ReportSourceInput {
	recordId: string;
	question: string;
	answer: string;
	chartType?: string;
	chartOption?: Record<string, unknown>;
	createTime?: string;
	rows?: Array<Record<string, string | number | boolean | null>>;
}

const BASE_URL = '/knowledge/aiDataReport';
const MAX_ERROR_BLOB_SIZE = 64 * 1024;

interface BusinessErrorResponse {
	code?: number | string;
	msg?: string;
}

const parseBusinessError = (content: string): BusinessErrorResponse | undefined => {
	try {
		const payload = JSON.parse(content) as unknown;
		if (!payload || typeof payload !== 'object' || Array.isArray(payload)) return undefined;

		const error = payload as BusinessErrorResponse;
		return Number(error.code) === 1 ? error : undefined;
	} catch {
		return undefined;
	}
};

const assertReportTextResponse = (response: unknown): string => {
	if (typeof response !== 'string') throw new Error('报告响应格式错误');

	const error = parseBusinessError(response);
	if (error) throw error;

	return response;
};

const assertReportBlobResponse = async (response: unknown): Promise<Blob> => {
	if (!(response instanceof Blob)) throw new Error('报告导出响应格式错误');

	const contentType = response.type.toLowerCase();
	const shouldInspect =
		contentType.includes('json') ||
		(response.size <= MAX_ERROR_BLOB_SIZE && (contentType.startsWith('text/plain') || !contentType));
	if (shouldInspect) {
		const error = parseBusinessError(await response.text());
		if (error) throw error;
	}

	return response;
};

export function fetchReportPage(params: Record<string, unknown>) {
	return request({
		url: `${BASE_URL}/page`,
		method: 'get',
		params,
	});
}

export function createReport(data: ReportForm) {
	return request<AiDataReport>({
		url: BASE_URL,
		method: 'post',
		data,
	});
}

export function changeReportTheme(reportId: string, themeCode: ReportTheme) {
	return request<AiDataReport>({
		url: `${BASE_URL}/${reportId}/theme`,
		method: 'put',
		data: { themeCode },
	});
}

export function saveReportBody(reportId: string, bodyHtml: string) {
	return request<AiDataReport>({
		url: `${BASE_URL}/${reportId}/content`,
		method: 'put',
		data: { bodyHtml },
	});
}

export function changeReportShare(reportId: string, enabled: boolean) {
	return request<AiDataReport>({
		url: `${BASE_URL}/${reportId}/share`,
		method: 'put',
		params: { enabled },
	});
}

export function deleteReport(reportId: string) {
	return request({
		url: `${BASE_URL}/${reportId}`,
		method: 'delete',
	});
}

export async function fetchReportPreview(reportId: string): Promise<string> {
	const response = await request<string>({
		url: `${BASE_URL}/${reportId}/preview`,
		method: 'get',
		responseType: 'text',
	});
	return assertReportTextResponse(response);
}

export async function fetchReportBody(reportId: string): Promise<string> {
	const response = await request<string>({
		url: `${BASE_URL}/${reportId}/body`,
		method: 'get',
		responseType: 'text',
	});
	return assertReportTextResponse(response);
}

export async function exportReportHtml(reportId: string): Promise<Blob> {
	const result = await request<Blob>({
		url: `${BASE_URL}/${reportId}/export/html`,
		method: 'get',
		responseType: 'blob',
	});
	return assertReportBlobResponse(result);
}
