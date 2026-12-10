import request from '/@/utils/request';

export function fetchList(query?: Object) {
	return request({
		url: '/admin/audit/page',
		method: 'get',
		params: query,
	});
}

export function delObjs(ids?: Object) {
	return request({
		url: '/admin/audit/delete',
		method: 'delete',
		data: ids,
	});
}
