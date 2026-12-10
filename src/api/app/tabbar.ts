import request from '/@/utils/request';

export function putObj(obj?: Object) {
	return request({
		url: '/app/appTabbar',
		method: 'put',
		data: obj,
	});
}
