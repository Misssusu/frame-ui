import request from '/@/utils/request';

export function checkName(params: { name: string; id?: string | number }) {
	return request({
		url: '/knowledge/aiModel/check-name',
		method: 'get',
		params,
	});
}

export function list(query?: Object) {
	return request({
		url: '/knowledge/aiModel/list',
		method: 'get',
		params: query,
	});
}

export function sync() {
	return request({
		url: '/knowledge/aiModel/sync',
		method: 'post',
	});
}

export function delObjs(ids?: Object) {
	return request({
		url: '/knowledge/aiModel',
		method: 'delete',
		data: ids,
	});
}

export function getOllamaModels(baseUrl: string) {
	return request({
		url: '/knowledge/aiModel/ollama/models',
		method: 'get',
		params: { baseUrl },
	});
}

export function fetchProviders() {
	return request({
		url: '/knowledge/aiModel/providers',
		method: 'get',
	});
}

export function addProvider(data: object) {
	return request({
		url: '/knowledge/aiModel/providers',
		method: 'post',
		data,
	});
}

export function deleteProvider(id: string | number) {
	return request({
		url: `/knowledge/aiModel/providers/${id}`,
		method: 'delete',
	});
}

export function updateProvider(id: string | number, data: object) {
	return request({
		url: `/knowledge/aiModel/providers/${id}`,
		method: 'put',
		data,
	});
}

export interface ProviderSortPayload {
	providerIds: Array<string | number>;
}

export function sortProviders(data: ProviderSortPayload) {
	return request({
		url: '/knowledge/aiModel/providers/sort',
		method: 'put',
		data,
	});
}

export function checkProvider(id: string | number, data: object) {
	return request({
		url: `/knowledge/aiModel/providers/${id}/check`,
		method: 'post',
		data,
	});
}

export function fetchProviderModels(providerId: string | number) {
	return request({
		url: `/knowledge/aiModel/providers/${providerId}/models`,
		method: 'get',
	});
}

export function addProviderModel(providerId: string | number, data: object) {
	return request({
		url: `/knowledge/aiModel/providers/${providerId}/models`,
		method: 'post',
		data,
	});
}

export function updateProviderModel(id: string | number, data: object) {
	return request({
		url: `/knowledge/aiModel/models/${id}`,
		method: 'put',
		data,
	});
}
