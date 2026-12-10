import request from '/@/utils/request';

export function fetchList(query?: Object) {
	return request({
		url: '/knowledge/aiDataTable/page',
		method: 'get',
		params: query,
	});
}

export function delObjs(ids?: Object) {
	return request({
		url: '/knowledge/aiDataTable',
		method: 'delete',
		data: ids,
	});
}

export function putObj(obj?: Object) {
	return request({
		url: '/knowledge/aiDataTable',
		method: 'put',
		data: obj,
	});
}

export function syncObj(dsName?: string) {
	return request({
		url: '/knowledge/aiDataTable/sync/' + dsName,
		method: 'post',
	});
}

export function listTables(dsName: string) {
	return request({
		url: '/knowledge/aiDataTable/list',
		method: 'get',
		params: { dsName },
	});
}
