import request from '/@/utils/request';

export function fetchList(query?: Object) {
	return request({
		url: '/knowledge/aiFunc/functions',
		method: 'get',
	});
}
