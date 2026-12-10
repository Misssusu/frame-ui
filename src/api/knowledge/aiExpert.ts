import request from '/@/utils/request';
export interface AiExpert {
	expertId?: string;
	kind: 'agent' | 'team';
	name: string;
	description: string;
	prompt: string;
	avatar: string;
	enabled: boolean;
	sortOrder?: number;
	skillIds: string[];
	leadExpertId: string;
	memberIds: string[];
}
export interface ExpertSkillOption {
	skillId: string;
	name: string;
	displayName?: string;
	skillEnabled: string;
}

export interface ExpertImportResult {
	expertId: string;
	kind: AiExpert['kind'];
	expertCount: number;
	skillCount: number;
}

export function listExperts() {
	return request({ url: '/knowledge/aiExpert/list', method: 'get' });
}
export function saveExpert(data: AiExpert) {
	return request({ url: '/knowledge/aiExpert', method: data.expertId ? 'put' : 'post', data });
}
export function deleteExpert(id: string) {
	return request({ url: `/knowledge/aiExpert/${encodeURIComponent(id)}`, method: 'delete' });
}

export function importExpertPackage(file: File) {
	const data = new FormData();
	data.append('file', file);
	return request<ExpertImportResult>({
		url: '/knowledge/aiExpert/import',
		method: 'post',
		data,
		headers: { 'Content-Type': 'multipart/form-data' },
		timeout: 600000,
	});
}

export function sortExperts(kind: AiExpert['kind'], ids: string[]) {
	return request<boolean>({ url: '/knowledge/aiExpert/sort', method: 'put', data: { kind, ids } });
}
