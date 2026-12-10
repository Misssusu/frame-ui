import request, { CommonHeaderEnum } from '/@/utils/request';
import { planAipptTemplateDownload } from '/@/utils/aippt/templateDownload';
import type {
	AipptId,
	AipptDraftSaveDTO,
	AipptModelOption,
	AipptOutlineTextApplyDTO,
	AipptPage,
	AipptProject,
	AipptOnlyOfficeEditorConfig,
	AipptProjectPageQuery,
	AipptRequirementFile,
	AipptTemplate,
	AipptVisualReviewDTO,
	AipptVisualRegenerateDTO,
	AipptVisualRegenerationDone,
} from '/@/types/aippt';

const BASE_URL = '/knowledge/aippt';

export function parseAipptRequirementFile(data: { fileName: string; fileUrl: string }) {
	return request<AipptRequirementFile>({
		url: `${BASE_URL}/generate/requirement-file/parse`,
		method: 'post',
		data,
	});
}

export function fetchAipptProjectPage(params: AipptProjectPageQuery) {
	return request<AipptPage<AipptProject>>({
		url: `${BASE_URL}/project/page`,
		method: 'get',
		params,
	});
}

export function getAipptProject(id: AipptId) {
	return request<AipptProject>({
		url: `${BASE_URL}/project/${id}`,
		method: 'get',
	});
}

export function saveAipptPlanningDraft(id: AipptId | null, data: AipptDraftSaveDTO) {
	return request<AipptProject>({
		url: id == null ? `${BASE_URL}/project/draft` : `${BASE_URL}/project/${id}/draft`,
		method: 'post',
		data,
	});
}

export function applyAipptOutlineText(id: AipptId | null, data: AipptOutlineTextApplyDTO) {
	return request<AipptProject>({
		url: id == null ? `${BASE_URL}/project/outline/apply` : `${BASE_URL}/project/${id}/outline/apply`,
		method: 'post',
		data,
	});
}

export function registerAipptDocument(id: AipptId, projectVersion: number, file: Blob) {
	const formData = new FormData();
	formData.append('file', file, `aippt-${id}.pptx`);
	return request<AipptProject>({
		url: `${BASE_URL}/project/${id}/document`,
		method: 'post',
		params: { projectVersion },
		data: formData,
		headers: { [CommonHeaderEnum.ENC_FLAG]: true },
	});
}

export function reviewAipptVisual(id: AipptId, data: AipptVisualReviewDTO) {
	return request<AipptProject>({
		url: `${BASE_URL}/project/${id}/visual-review`,
		method: 'post',
		data,
	});
}

export function regenerateAipptVisual(id: AipptId, data: AipptVisualRegenerateDTO) {
	return request<AipptVisualRegenerationDone>({
		url: `${BASE_URL}/generate/project/${id}/visual`,
		method: 'post',
		data,
	});
}

export function getAipptEditorConfig(id: AipptId) {
	return request<AipptOnlyOfficeEditorConfig>({
		url: `${BASE_URL}/project/${id}/editor-config`,
		method: 'get',
	});
}

export function refreshAipptCover(id: AipptId) {
	return request<AipptProject>({
		url: `${BASE_URL}/project/${id}/cover`,
		method: 'post',
	});
}

export async function downloadAipptDocument(id: AipptId): Promise<Blob> {
	const data = (await request<Blob>({
		url: `${BASE_URL}/project/${id}/document`,
		method: 'get',
		responseType: 'blob',
	})) as unknown;
	if (!(data instanceof Blob)) throw new Error('PPTX 下载响应格式错误');
	return data;
}

export function copyAipptProject(id: AipptId) {
	return request<AipptProject>({
		url: `${BASE_URL}/project/${id}/copy`,
		method: 'post',
	});
}

export function deleteAipptProject(id: AipptId) {
	return request<void>({
		url: `${BASE_URL}/project/${id}`,
		method: 'delete',
	});
}

export function listAipptTemplates() {
	return request<AipptTemplate[]>({
		url: `${BASE_URL}/template/list`,
		method: 'get',
	});
}

export function listAipptChatModels() {
	return request<AipptModelOption[]>({
		url: '/knowledge/aiModel/list',
		method: 'get',
		params: { modelType: 'Chat' },
	});
}

export function getAipptTemplate(id: AipptId) {
	return request<AipptTemplate>({
		url: `${BASE_URL}/template/${id}`,
		method: 'get',
	});
}

export async function downloadAipptTemplate(fileUrl: string): Promise<{ data: ArrayBuffer }> {
	const plan = planAipptTemplateDownload(fileUrl, window.location.origin);
	if (plan.kind === 'cross-origin') {
		const response = await fetch(plan.url, { method: 'GET', credentials: plan.credentials });
		if (!response.ok) throw new Error(`系统模板文件下载失败（HTTP ${response.status}）`);
		return { data: await response.arrayBuffer() };
	}
	const data = await request<ArrayBuffer>({
		url: plan.requestUrl,
		method: 'get',
		responseType: 'arraybuffer',
		headers: { [CommonHeaderEnum.ENC_FLAG]: true },
	});
	return { data: data as unknown as ArrayBuffer };
}
