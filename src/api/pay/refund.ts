import request from '/@/utils/request';

export function fetchList(query?: Object) {
	return request({
		url: '/pay/refund/page',
		method: 'get',
		params: query,
	});
}

export function useRefundApi(obj?: Object) {
	return request({
		url: '/pay/refund',
		method: 'post',
		data: obj,
	});
}

export function delObjs(ids?: Object) {
	return request({
		url: '/pay/refund',
		method: 'delete',
		data: ids,
	});
}
