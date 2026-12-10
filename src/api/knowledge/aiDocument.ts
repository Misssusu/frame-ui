import request from '/@/utils/request';
import type { OrgItem } from '/@/components/OrgSelector/types';
import type { AiDocumentCrawlRequest } from '/@/types/knowledge/aiDocument';

export type AiDocumentRoleId = string | number;

export interface AiDocumentVisibility {
	id: string | number;
	roleIds?: AiDocumentRoleId[] | null;
	visibleUsers?: OrgItem[] | null;
}

export interface AiDocumentVisibilityUpdate {
	id: string | number;
	visibleUsers: OrgItem[];
}

export function fetchList(query?: Object) {
	return request({
		url: '/knowledge/aiDocument/page',
		method: 'get',
		params: query,
	});
}

export function addObj(obj?: Object) {
	return request({
		url: '/knowledge/aiDocument',
		method: 'post',
		data: obj,
	});
}

export function crawleObj(obj: AiDocumentCrawlRequest) {
	return request<string>({
		url: '/knowledge/aiDocument/crawle',
		method: 'post',
		data: obj,
	});
}

export function getObj(id?: string) {
	return request({
		url: '/knowledge/aiDocument/' + id,
		method: 'get',
	});
}

export function getDocumentVisibility(id: string | number) {
	return request<AiDocumentVisibility>({
		url: `/knowledge/aiDocument/${id}`,
		method: 'get',
		params: {
			includeRoleIds: true,
		},
	});
}

export function delObjs(ids?: Object) {
	return request({
		url: '/knowledge/aiDocument',
		method: 'delete',
		data: ids,
	});
}

export function putObj(obj?: Object) {
	return request({
		url: '/knowledge/aiDocument',
		method: 'put',
		data: obj,
	});
}

export function updateDocumentVisibility(data: AiDocumentVisibilityUpdate) {
	return request<void>({
		url: '/knowledge/aiDocument',
		method: 'put',
		data,
	});
}

export function retrySlice(obj?: Object) {
	return request({
		url: '/knowledge/aiDocument/retry/slice',
		method: 'post',
		data: obj,
	});
}

export function embedDocument(obj?: Object) {
	return request({
		url: '/knowledge/aiDocument/embed',
		method: 'post',
		data: obj,
	});
}

export function getKnowledgeGraph(documentId: string) {
	return request({
		url: `/knowledge/aiDocument/graphData/${documentId}`,
		method: 'get',
	});
}

export function getNodeText(datasetId: string, nodeId: string) {
	return request({
		url: `/knowledge/aiDocument/graphNodeData/${datasetId}/${nodeId}`,
		method: 'get',
	});
}
