import { i18n } from '/@/i18n';
const t = (key: string, params?: Record<string, unknown>) => i18n.global.t(key, params ?? {});
import type { GatewayAccount, GatewayPeriod } from '/@/types/aiGateway';

const TOKENS_PER_MILLION = 1_000_000;
const integerFormatter = new Intl.NumberFormat('zh-CN');
const millionFormatter = new Intl.NumberFormat('zh-CN', { minimumFractionDigits: 1, maximumFractionDigits: 1 });

const callStatusLabels: Record<string, string> = {
	get SUCCESS() {
		return t('aiGatewayUi.successful');
	},
	get UPSTREAM_ERROR() {
		return t('aiGatewayUi.upstreamError');
	},
	get STREAM_ERROR() {
		return t('aiGatewayUi.streamInterrupted');
	},
	get CANCELLED() {
		return t('aiGatewayUi.cancelled');
	},
	get REJECTED() {
		return t('aiGatewayUi.rejected2');
	},
	get ADJUSTED() {
		return t('aiGatewayUi.adjusted');
	},
};

export const callStatuses = ['SUCCESS', 'UPSTREAM_ERROR', 'STREAM_ERROR', 'CANCELLED', 'REJECTED'].map((value) => ({
	value,
	get label() {
		return callStatusLabels[value];
	},
}));

const gatewayEventLabels: Record<string, string> = {
	get RESERVE() {
		return t('aiGatewayUi.quotaReservation');
	},
	get SETTLE() {
		return t('aiGatewayUi.callSettlement');
	},
	get RELEASE() {
		return t('aiGatewayUi.reservationRelease');
	},
	get ADJUST() {
		return t('aiGatewayUi.quotaAdjustment');
	},
	get QUOTA_MODE() {
		return t('aiGatewayUi.quotaMode');
	},
	get REJECT() {
		return t('aiGatewayUi.callRejection');
	},
	get ALERT() {
		return t('aiGatewayUi.quotaAlert');
	},
};

const usageSourceLabels: Record<string, string> = {
	get ACTUAL() {
		return t('aiGatewayUi.actualUsage');
	},
	get ESTIMATED() {
		return t('aiGatewayUi.estimatedUsage');
	},
};

const enumLabel = (value: string | null | undefined, labels: Record<string, string>) => (value ? labels[value] || value : '-');

export const callStatusLabel = (value?: string | null) => enumLabel(value, callStatusLabels);

export const gatewayEventLabel = (value?: string | null) => enumLabel(value, gatewayEventLabels);

export const usageSourceLabel = (value?: string | null) => enumLabel(value, usageSourceLabels);

export const gatewayPeriods: Array<{ value: GatewayPeriod; label: string; shortLabel: string }> = [
	{
		value: 'DAILY',
		get label() {
			return t('aiGatewayUi.dailyQuota');
		},
		get shortLabel() {
			return t('aiGatewayUi.daily');
		},
	},
	{
		value: 'TOTAL',
		get label() {
			return t('aiGatewayUi.permanentQuota');
		},
		get shortLabel() {
			return t('aiGatewayUi.permanent');
		},
	},
];

export const periodLabel = (period?: GatewayPeriod | null) => gatewayPeriods.find((item) => item.value === period)?.label || '-';

export const tokensToMillions = (value: number) => value / TOKENS_PER_MILLION;

export const millionsToTokens = (value: number) => Math.round(value * TOKENS_PER_MILLION);

export const formatTokens = (value?: number | null) => {
	if (value === null || value === undefined) return t('aiGatewayUi.unlimited');
	const millions = tokensToMillions(value);
	const roundedMillions = (Math.sign(millions) * Math.ceil(Math.abs(millions) * 10)) / 10;
	return `${millionFormatter.format(roundedMillions)}M`;
};

export const formatInteger = (value: number) => integerFormatter.format(value);

const normalizeLong = (value: number | string) => Number(value);

const normalizeNullableLong = (value: number | string | null) => (value === null ? null : normalizeLong(value));

export const getPeriodValues = (account: GatewayAccount, period: GatewayPeriod) => {
	switch (period) {
		case 'DAILY':
			return {
				limit: normalizeNullableLong(account.dailyTokenLimit),
				used: normalizeLong(account.dailyUsedTokens),
				reserved: normalizeLong(account.dailyReservedTokens),
			};
		case 'TOTAL':
			return {
				limit: normalizeNullableLong(account.totalTokenLimit),
				used: normalizeLong(account.totalUsedTokens),
				reserved: normalizeLong(account.totalReservedTokens),
			};
	}
};

export const effectiveLimit = (account: GatewayAccount, tenant: GatewayAccount | null, period: GatewayPeriod) => {
	const own = getPeriodValues(account, period).limit;
	if (account.accountType === 'TENANT' || own !== null) return own;
	return tenant ? getPeriodValues(tenant, period).limit : null;
};

export const quotaPercent = (account: GatewayAccount, tenant: GatewayAccount | null, period: GatewayPeriod) => {
	const { used, reserved } = getPeriodValues(account, period);
	const limit = effectiveLimit(account, tenant, period);
	if (limit === null || limit <= 0) return limit === 0 ? 100 : 0;
	return Math.min(100, Math.round(((used + reserved) / limit) * 100));
};

export const effectiveRate = (account: GatewayAccount, tenant: GatewayAccount | null, field: 'rpmLimit' | 'tpmLimit' | 'concurrencyLimit') => {
	const own = account[field];
	if (account.accountType === 'TENANT' || own !== null) return own;
	return tenant?.[field] ?? null;
};

export const rateText = (account: GatewayAccount, tenant: GatewayAccount | null, field: 'rpmLimit' | 'tpmLimit' | 'concurrencyLimit') => {
	const effective = effectiveRate(account, tenant, field);
	const value = effective === null ? t('aiGatewayUi.unlimited') : field === 'tpmLimit' ? formatTokens(effective) : formatInteger(effective);
	return account.accountType === 'USER' && account[field] === null ? t('aiGatewayUi.inheritedFromTenant', { value: value }) : value;
};

export const errorMessage = (error: unknown) => {
	if (typeof error === 'object' && error !== null && 'msg' in error) return String(error.msg);
	return t('aiGatewayUi.operationFailedTryAgainLater');
};
