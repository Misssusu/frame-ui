import request from '/@/utils/request';

export function fetchList(query?: Object) {
	return request({
		url: '/pay/notify/page',
		method: 'get',
		params: query,
	});
}

export function delObjs(ids?: Object) {
	return request({
		url: '/pay/notify',
		method: 'delete',
		data: ids,
	});
}
