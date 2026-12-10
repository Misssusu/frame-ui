import type { AxiosRequestConfig } from 'axios';
import request from '/@/utils/request';
import type {
	ApiResponse,
	GatewayAccount,
	GatewayAccountQuery,
	GatewayAccountUpdate,
	GatewayAdjustment,
	GatewayBatchOpenResult,
	GatewayDailyQuery,
	GatewayDailyUsage,
	GatewayEvent,
	GatewayEventQuery,
	GatewayId,
	GatewayQuotaModeChange,
	PageResult,
} from '/@/types/aiGateway';

const gatewayRequest = <T>(config: AxiosRequestConfig): Promise<ApiResponse<T>> => request<ApiResponse<T>, ApiResponse<T>>(config);

export const fetchGatewayAccounts = (params: GatewayAccountQuery) =>
	gatewayRequest<PageResult<GatewayAccount>>({ url: '/knowledge/aiGateway/accounts', method: 'get', params });

export const fetchTenantGatewayPolicy = () => gatewayRequest<GatewayAccount | null>({ url: '/knowledge/aiGateway/accounts/tenant', method: 'get' });

export const initializeTenantGatewayPolicy = () => gatewayRequest<GatewayAccount>({ url: '/knowledge/aiGateway/accounts/tenant', method: 'post' });

export const openGatewayUsers = (userIds: GatewayId[]) =>
	gatewayRequest<GatewayBatchOpenResult>({ url: '/knowledge/aiGateway/accounts/users', method: 'post', data: { userIds } });

export const updateGatewayAccount = (id: GatewayId, data: GatewayAccountUpdate) =>
	gatewayRequest<GatewayAccount>({ url: `/knowledge/aiGateway/accounts/${id}`, method: 'put', data });

export const closeGatewayAccount = (id: GatewayId) => gatewayRequest<void>({ url: `/knowledge/aiGateway/accounts/${id}`, method: 'delete' });

export const adjustGatewayQuota = (id: GatewayId, data: GatewayAdjustment) =>
	gatewayRequest<GatewayAccount>({ url: `/knowledge/aiGateway/accounts/${id}/adjust`, method: 'post', data });

export const changeGatewayQuotaMode = (id: GatewayId, data: GatewayQuotaModeChange) =>
	gatewayRequest<GatewayAccount>({ url: `/knowledge/aiGateway/accounts/${id}/quota-mode`, method: 'post', data });

export const fetchGatewayEvents = (params: GatewayEventQuery) =>
	gatewayRequest<PageResult<GatewayEvent>>({ url: '/knowledge/aiGateway/events', method: 'get', params });

export const fetchGatewayDaily = (params: GatewayDailyQuery) =>
	gatewayRequest<PageResult<GatewayDailyUsage>>({ url: '/knowledge/aiGateway/daily', method: 'get', params });
