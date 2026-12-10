import request, { CommonHeaderEnum } from '/@/utils/request';
import type {
	AiTenderId,
	AiTenderModelOption,
	AiTenderOutlineSaveDTO,
	AiTenderPage,
	AiTenderProject,
	AiTenderProjectCreate,
	AiTenderProjectPageQuery,
	AiTenderRequirementsSaveDTO,
	AiTenderRun,
	AiTenderRunStartDTO,
	AiTenderSection,
	AiTenderSectionSaveDTO,
	AiTenderSource,
	AiTenderWorkspace,
} from '/@/types/aiTender';

const BASE_URL = '/knowledge/aiTender/project';

export function listAiTenderChatModels() {
	return request<AiTenderModelOption[]>({
		url: '/knowledge/aiModel/list',
		method: 'get',
		params: { modelType: 'Chat' },
	});
}

export function fetchAiTenderProjectPage(params: AiTenderProjectPageQuery) {
	return request<AiTenderPage<AiTenderProject>>({
		url: `${BASE_URL}/page`,
		method: 'get',
		params,
	});
}

export function getAiTenderWorkspace(id: AiTenderId) {
	return request<AiTenderWorkspace>({
		url: `${BASE_URL}/${id}`,
		method: 'get',
	});
}

export function getAiTenderSource(id: AiTenderId) {
	return request<AiTenderSource>({
		url: `${BASE_URL}/${id}/source`,
		method: 'get',
	});
}

export function getAiTenderSection(id: AiTenderId, sectionId: AiTenderId) {
	return request<AiTenderSection>({
		url: `${BASE_URL}/${id}/sections/${sectionId}`,
		method: 'get',
	});
}

export function createAiTenderProject(input: AiTenderProjectCreate) {
	const formData = new FormData();
	formData.append('file', input.file);
	formData.append('projectName', input.projectName);
	formData.append('projectType', input.projectType);
	if (input.modelName) formData.append('modelName', input.modelName);
	formData.append('autoIllustration', String(Boolean(input.autoIllustration)));
	for (const datasetId of input.datasetIds ?? []) formData.append('datasetIds', datasetId);
	for (const file of input.referenceFiles ?? []) formData.append('referenceFiles', file);
	return request<AiTenderWorkspace>({
		url: BASE_URL,
		method: 'post',
		data: formData,
		headers: { [CommonHeaderEnum.ENC_FLAG]: true },
		timeout: 120_000,
	});
}

export function saveAiTenderReferenceDatasets(id: AiTenderId, datasetIds: AiTenderId[]) {
	return request<AiTenderWorkspace>({
		url: `${BASE_URL}/${id}/references/datasets`,
		method: 'post',
		data: { datasetIds },
	});
}

export function uploadAiTenderReferenceFiles(id: AiTenderId, files: File[]) {
	const formData = new FormData();
	for (const file of files) formData.append('files', file);
	return request<AiTenderWorkspace>({
		url: `${BASE_URL}/${id}/references/files`,
		method: 'post',
		data: formData,
		headers: { [CommonHeaderEnum.ENC_FLAG]: true },
		timeout: 120_000,
	});
}

export function deleteAiTenderReference(id: AiTenderId, referenceId: AiTenderId) {
	return request<void>({
		url: `${BASE_URL}/${id}/references/${referenceId}`,
		method: 'delete',
	});
}

export function saveAiTenderSettings(id: AiTenderId, autoIllustration: boolean) {
	return request<AiTenderWorkspace>({
		url: `${BASE_URL}/${id}/settings`,
		method: 'post',
		data: { autoIllustration },
	});
}

export function uploadAiTenderVisualPng(id: AiTenderId, visualId: AiTenderId, file: Blob) {
	const formData = new FormData();
	formData.append('file', file, `ai-tender-visual-${visualId}.png`);
	return request<AiTenderWorkspace>({
		url: `${BASE_URL}/${id}/visuals/${visualId}/render`,
		method: 'post',
		data: formData,
		headers: { [CommonHeaderEnum.ENC_FLAG]: true },
		timeout: 120_000,
	});
}

export function failAiTenderVisualRender(id: AiTenderId, visualId: AiTenderId) {
	return request<void>({
		url: `${BASE_URL}/${id}/visuals/${visualId}/render-failed`,
		method: 'post',
	});
}

export function setAiTenderVisualEnabled(id: AiTenderId, visualId: AiTenderId, enabled: boolean) {
	return request<AiTenderWorkspace>({
		url: `${BASE_URL}/${id}/visuals/${visualId}/status`,
		method: 'post',
		data: { enabled },
	});
}

export function deleteAiTenderVisual(id: AiTenderId, visualId: AiTenderId) {
	return request<void>({
		url: `${BASE_URL}/${id}/visuals/${visualId}`,
		method: 'delete',
	});
}

export function deleteAiTenderProject(id: AiTenderId) {
	return request<void>({
		url: `${BASE_URL}/${id}`,
		method: 'delete',
	});
}

export function saveAiTenderRequirements(id: AiTenderId, data: AiTenderRequirementsSaveDTO) {
	return request<AiTenderWorkspace>({
		url: `${BASE_URL}/${id}/requirements`,
		method: 'post',
		data,
	});
}

export function saveAiTenderOutline(id: AiTenderId, data: AiTenderOutlineSaveDTO) {
	return request<AiTenderWorkspace>({
		url: `${BASE_URL}/${id}/outline`,
		method: 'post',
		data,
	});
}

export function saveAiTenderSection(id: AiTenderId, sectionId: AiTenderId, data: AiTenderSectionSaveDTO) {
	return request<AiTenderWorkspace>({
		url: `${BASE_URL}/${id}/sections/${sectionId}`,
		method: 'post',
		data,
	});
}

export function startAiTenderRun(id: AiTenderId, data: AiTenderRunStartDTO) {
	return request<AiTenderRun>({
		url: `${BASE_URL}/${id}/runs`,
		method: 'post',
		data,
	});
}

export function getAiTenderRun(runId: AiTenderId) {
	return request<AiTenderRun>({
		url: `${BASE_URL}/runs/${runId}`,
		method: 'get',
	});
}

export async function downloadAiTenderDocument(id: AiTenderId): Promise<Blob> {
	const data = (await request<Blob>({
		url: `${BASE_URL}/${id}/export`,
		method: 'get',
		responseType: 'blob',
	})) as unknown;
	if (!(data instanceof Blob)) throw new Error('标书下载响应格式错误');
	return data;
}
