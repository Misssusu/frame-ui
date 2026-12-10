export type RiskSubjectType = 'user' | 'dept' | 'post' | 'role';
export type RiskNodeId = 'request' | 'whitelist' | 'sensitive' | 'source' | 'user' | 'ip' | 'allow';

export interface RiskWhitelistEntry {
	type: RiskSubjectType;
	id: string;
	name: string;
}

export interface ChatRiskConfig {
	tenantId: string;
	version: number;
	enabled: boolean;
	times: number;
	errorMsg: string;
	sensitiveWord: boolean;
	sensitiveMsg: string;
	noLimitUsernames: string[];
	whitelist: RiskWhitelistEntry[];
}

export interface ChatRiskPreviewInput {
	config: ChatRiskConfig;
	source: 'internal' | 'external';
	userId?: string;
	count: number;
	sensitiveHit: boolean;
}

export interface ChatRiskPreviewResult {
	allowed: boolean;
	message: string;
	path: RiskNodeId[];
	reason: string;
}
