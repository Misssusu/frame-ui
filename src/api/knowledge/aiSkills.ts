import request from '/@/utils/request';

export function fetchList(query?: Object) {
	return request({
		url: '/knowledge/aiSkills/page',
		method: 'get',
		params: query,
	});
}

export function list() {
	return request({
		url: '/knowledge/aiSkills/list',
		method: 'get',
	});
}

export function listDesktopSkills() {
	return request({
		url: '/knowledge/aiSkills/desktop/list',
		method: 'get',
	});
}

export function getObj(id?: string) {
	return request({
		url: '/knowledge/aiSkills/details',
		method: 'get',
		params: {
			skillId: id,
		},
	});
}

export function getDetails(query?: Object) {
	return request({
		url: '/knowledge/aiSkills/details',
		method: 'get',
		params: query,
	});
}

export function addObj(obj?: Object) {
	return request({
		url: '/knowledge/aiSkills',
		method: 'post',
		data: obj,
	});
}

export function getSkillFiles(skillId: string) {
	return request({
		url: `/knowledge/aiSkills/${skillId}/files`,
		method: 'get',
	});
}

export function uploadSkill(file: File) {
	const formData = new FormData();
	formData.append('file', file);
	return request({
		url: '/knowledge/aiSkills/upload',
		method: 'post',
		data: formData,
		headers: {
			'Content-Type': 'multipart/form-data',
		},
	});
}

export function putObj(obj?: Object) {
	return request({
		url: '/knowledge/aiSkills',
		method: 'put',
		data: obj,
	});
}

export function delObjs(ids?: Object) {
	return request({
		url: '/knowledge/aiSkills',
		method: 'delete',
		data: ids,
	});
}

export function validateName(
	rule: any,
	value: any,
	callback: any,
	isEdit: boolean,
	originalName?: string
) {
	if (!value) {
		return callback();
	}

	if (isEdit && originalName && value === originalName) {
		return callback();
	}

	getDetails({ name: value })
		.then((response) => {
			const result = response.data;
			if (result !== null) {
				callback(new Error('技能名称已经存在'));
			} else {
				callback();
			}
		})
		.catch(() => {
			callback(new Error('技能名称校验失败，请稍后重试'));
		});
}
