export type GatewayId = string | number;

export type GatewayLong = string | number;

export type GatewayAccountType = 'TENANT' | 'USER';

export type GatewayPeriod = 'DAILY' | 'TOTAL';

export type GatewayLedgerType = 'QUOTA' | 'CALL';

export interface ApiResponse<T> {
	code: number;
	msg: string;
	data: T;
}

export interface PageResult<T> {
	records: T[];
	total: number;
	current: number;
	size: number;
}

export interface PageQuery {
	current?: number;
	size?: number;
}

export interface GatewayAccount {
	id: GatewayId;
	accountType: GatewayAccountType;
	username: string;
	deptId: GatewayId;
	status: '0' | '1';
	dailyTokenLimit: GatewayLong | null;
	dailyWindowStart: string;
	dailyUsedTokens: GatewayLong;
	dailyReservedTokens: GatewayLong;
	dailyAlertLevel: number;
	totalTokenLimit: GatewayLong | null;
	totalUsedTokens: GatewayLong;
	totalReservedTokens: GatewayLong;
	totalAlertLevel: number;
	rpmLimit: number | null;
	tpmLimit: number | null;
	concurrencyLimit: number | null;
	allowedIps: string | null;
	gatewayMaskingEnabled?: boolean;
	gatewayMaskingWords?: string[] | null;
	lastCallTime: string | null;
	createTime: string;
	updateTime: string;
}

export interface GatewayEvent {
	id: GatewayId;
	requestId: string;
	eventType: string;
	eventKey: string;
	targetAccountId: GatewayId | null;
	username: string | null;
	modelName: string | null;
	callStatus: string | null;
	httpStatus: number | null;
	errorType: string | null;
	errorCode: string | null;
	streamFlag: '0' | '1';
	upstreamRequestId: string | null;
	durationMs: number | null;
	reservedTokens: number | null;
	promptTokens: number | null;
	completionTokens: number | null;
	totalTokens: number | null;
	cachedTokens: number | null;
	reasoningTokens: number | null;
	adjustmentTokens: number | null;
	adjustedLimit: number | null;
	changeReason: string | null;
	periodType: GatewayPeriod | null;
	alertThreshold: number | null;
	usageSource: string | null;
	estimatorName: string | null;
	estimatorVersion: string | null;
	createBy: string | null;
	createTime: string;
}

export interface GatewayDailyUsage {
	id: GatewayId;
	statDate: string;
	username: string | null;
	modelName: string;
	successCount: number;
	rejectCount: number;
	errorCount: number;
	promptTokens: number;
	completionTokens: number;
	totalTokens: number;
	cachedTokens: number;
	reasoningTokens: number;
	createBy: string | null;
}

export interface GatewayAccountQuery extends PageQuery {
	accountType?: GatewayAccountType;
	username?: string;
	status?: string;
}

export interface GatewayEventQuery extends PageQuery {
	username?: string;
	requestId?: string;
	eventType?: string;
	ledgerType?: GatewayLedgerType;
	modelName?: string;
	callStatus?: string;
	errorCode?: string;
	startTime?: string;
	endTime?: string;
}

export interface GatewayDailyQuery extends PageQuery {
	username?: string;
	modelName?: string;
	startDate?: string;
	endDate?: string;
}

export interface GatewayAccountUpdate {
	status: '0' | '1';
	rpmLimit: number | null;
	tpmLimit: number | null;
	concurrencyLimit: number | null;
	allowedIps?: string | null;
	gatewayMaskingEnabled?: boolean;
	gatewayMaskingWords?: string[];
}

export interface GatewayAdjustment {
	periodType: GatewayPeriod;
	adjustmentTokens: number;
	reason: string;
}

export interface GatewayQuotaModeChange {
	periodType: GatewayPeriod;
	limited: boolean;
	limitTokens: number | null;
	reason: string;
}

export interface GatewayBatchOpenResult {
	created: GatewayAccount[];
	skippedUserIds: GatewayId[];
}
