import request from '/@/utils/request';

export function getPage(query) {
	return request({
		url: '/mp/wx-material/page',
		method: 'get',
		params: query,
	});
}

export function addObj(obj) {
	return request({
		url: '/mp/wx-material/materialNews',
		method: 'post',
		data: obj,
	});
}

export function materialNewsUpdate(obj) {
	return request({
		url: '/mp/wx-material/materialNews',
		method: 'put',
		data: obj,
	});
}

export function delObj(query) {
	return request({
		url: '/mp/wx-material',
		method: 'delete',
		params: query,
	});
}

export function getMaterialOther(query) {
	return request({
		url: '/mp/wx-material/materialOther',
		method: 'get',
		params: query,
		responseType: 'blob',
	});
}

export function getMaterialVideo(query) {
	return request({
		url: '/mp/wx-material/materialVideo',
		method: 'get',
		params: query,
	});
}
