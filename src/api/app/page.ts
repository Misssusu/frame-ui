import request from '/@/utils/request';

export function getObj(id?: string) {
	return request({
		url: '/app/appPage/' + id,
		method: 'get',
	});
}

export function putObj(obj?: Object) {
	return request({
		url: '/app/appPage',
		method: 'put',
		data: obj,
	});
}
