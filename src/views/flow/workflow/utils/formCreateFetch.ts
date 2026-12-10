import FcDesigner from '@form-create/designer';
import { baseURL } from '/@/utils/globalProperties';
import other from '/@/utils/other';
import { CommonHeaderEnum } from '/@/utils/request';
import { Session } from '/@/utils/storage';

/**
 * 初始化 form-create 的 fetch 拦截器
 * 自动注入 Authorization 和 TENANT-ID headers
 *
 * @example
 * // 在组件或入口文件中调用一次即可
 * import { initFormCreateFetch } from '/@/utils/formCreateFetch';
 * initFormCreateFetch();
 */
export function initFormCreateFetch(): void {
	// 保存原始 fetch 方法
	const globalDesignerFetch = FcDesigner.designerForm.fetch;
	const globalFormCreateFetch = FcDesigner.formCreate.fetch;

	// 重写 designerForm.fetch
	FcDesigner.designerForm.fetch = (config: any) => {
		injectAuthHeaders(config);
		return globalDesignerFetch(config);
	};

	// 重写 formCreate.fetch
	FcDesigner.formCreate.fetch = (config: any) => {
		injectAuthHeaders(config);
		return globalFormCreateFetch(config);
	};
}

/**
 * 注入认证 headers 到请求配置
 */
function injectAuthHeaders(config: any): void {
	const token = Session.getToken();
	const tenantId = Session.getTenant();
	config.action = normalizeRequestAction(config.action);

	config.headers = {
		...config.headers,
		...(token && { [CommonHeaderEnum.AUTHORIZATION]: `Bearer ${token}` }),
		...(tenantId && { [CommonHeaderEnum.TENANT_ID]: tenantId }),
	};
}

/**
 * 让 form-create 原生 fetch 与项目 Axios 使用相同的请求地址规则。
 * 绝对地址和已经包含 API 前缀的地址保持不变。
 */
function normalizeRequestAction(action: unknown): unknown {
	if (typeof action !== 'string' || !action) return action;
	if (/^(?:[a-z][a-z\d+.-]*:)?\/\//i.test(action)) return action;

	const normalizedBaseUrl = baseURL.replace(/\/$/, '');
	const normalizedAction = action.startsWith('/') ? action : `/${action}`;
	if (!normalizedBaseUrl || normalizedAction === normalizedBaseUrl || normalizedAction.startsWith(`${normalizedBaseUrl}/`)) {
		return normalizedAction;
	}

	const adaptedAction = other.adaptationUrl(normalizedAction) || normalizedAction;
	return `${normalizedBaseUrl}${adaptedAction.startsWith('/') ? adaptedAction : `/${adaptedAction}`}`;
}
