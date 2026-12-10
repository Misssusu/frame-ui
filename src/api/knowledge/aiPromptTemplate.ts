import request from '/@/utils/request';

// 分页查询
export function fetchList(query?: Object) {
	return request({
		url: '/knowledge/aiPromptTemplate/page',
		method: 'get',
		params: query,
	});
}

// CRUD
export function getObj(id: string) {
	return request({
		url: `/knowledge/aiPromptTemplate/details`,
		method: 'get',
		params: { id },
	});
}

/**
 * 条件查询（用于校验重复性）
 */
export function getDetails(query: Object) {
	return request({
		url: '/knowledge/aiPromptTemplate/details',
		method: 'get',
		params: query,
	});
}

export function addObj(obj?: Object) {
	return request({
		url: '/knowledge/aiPromptTemplate',
		method: 'post',
		data: obj,
	});
}

export function putObj(obj?: Object) {
	return request({
		url: '/knowledge/aiPromptTemplate',
		method: 'put',
		data: obj,
	});
}

export function delObjs(ids?: Object) {
	return request({
		url: '/knowledge/aiPromptTemplate',
		method: 'delete',
		data: ids,
	});
}

// 版本管理
export function fetchHistory(code: string) {
	return request({
		url: `/knowledge/aiPromptTemplate/history/${code}`,
		method: 'get',
	});
}

export function rollback(data: any) {
	return request({
		url: '/knowledge/aiPromptTemplate/rollback',
		method: 'post',
		data,
	});
}

// 预览
export function preview(data: any) {
	return request({
		url: '/knowledge/aiPromptTemplate/preview',
		method: 'post',
		data,
	});
}

// 刷新缓存
export function refreshCache() {
	return request({
		url: '/knowledge/aiPromptTemplate/cache/refresh',
		method: 'post',
	});
}

// 优化提示词模板
export function optimizeAiPromptTemplate(obj?: Object) {
	return request({
		url: '/knowledge/aiPromptTemplate/optimize',
		method: 'post',
		data: obj,
	});
}

/**
 * 校验编码是否已存在
 * @param rule 校验规则
 * @param value 编码值
 * @param callback 回调函数
 * @param isEdit 是否编辑模式
 * @param originalCode 原始编码（编辑时）
 */
export function validateCode(
	rule: any,
	value: any,
	callback: any,
	isEdit: boolean,
	originalCode?: string
) {
	// 编辑模式且编码未改变，跳过校验
	if (isEdit && originalCode && value === originalCode) {
		return callback();
	}

	getDetails({ code: value })
		.then((response) => {
			const result = response.data;
			// 后端返回数组，如果有数据说明编码已存在
			if (result && result.length > 0) {
				callback(new Error('该编码已存在'));
			} else {
				callback();
			}
		})
		.catch(() => {
			callback(new Error('编码校验失败，请稍后重试'));
		});
}

/**
 * 校验名称是否已存在
 * @param rule 校验规则
 * @param value 名称值
 * @param callback 回调函数
 * @param isEdit 是否编辑模式
 * @param originalName 原始名称（编辑时）
 */
export function validateName(
	rule: any,
	value: any,
	callback: any,
	isEdit: boolean,
	originalName?: string
) {
	// 编辑模式且名称未改变，跳过校验
	if (isEdit && originalName && value === originalName) {
		return callback();
	}

	getDetails({ name: value })
		.then((response) => {
			const result = response.data;
			// 后端返回数组，如果有数据说明名称已存在
			if (result && result.length > 0) {
				callback(new Error('该名称已存在'));
			} else {
				callback();
			}
		})
		.catch(() => {
			callback(new Error('名称校验失败，请稍后重试'));
		});
}
