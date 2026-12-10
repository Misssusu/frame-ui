import request from '/@/utils/request';

export function fetchList(query?: Object) {
	return request({
		url: '/knowledge/aiPoster/list',
		method: 'get',
		params: query,
	});
}

export function putObj(obj?: Object) {
	return request({
		url: '/knowledge/aiPoster',
		method: 'put',
		data: obj,
	});
}

// 获取默认模板
export function getDefault() {
	return request({
		url: '/knowledge/aiPoster/default',
		method: 'get',
	});
}
