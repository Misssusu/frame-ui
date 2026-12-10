package com.shiwensoft.frame.aigc.constant;

import lombok.experimental.UtilityClass;

/**
 * AI 网关治理常量。
 *
 * @author frame
 * @date 2026/08/15
 */
@UtilityClass
public class AiGatewayConstants {

	public static final String ACCOUNT_TENANT = "TENANT";

	public static final String ACCOUNT_USER = "USER";

	/**
	 * 租户默认策略账户的固定用户名，与 {@link #ACCOUNT_TENANT} 组成租户内唯一主体。 登录用户名变更后不会自动迁移原账户额度。
	 */
	public static final String TENANT_POLICY_USERNAME = "租户默认策略";

	public static final String EVENT_RESERVE = "RESERVE";

	public static final String EVENT_SETTLE = "SETTLE";

	public static final String EVENT_RELEASE = "RELEASE";

	public static final String EVENT_ADJUST = "ADJUST";

	public static final String EVENT_QUOTA_MODE = "QUOTA_MODE";

	public static final String EVENT_REJECT = "REJECT";

	public static final String EVENT_ALERT = "ALERT";

	public static final String PERIOD_DAILY = "DAILY";

	public static final String PERIOD_TOTAL = "TOTAL";

	public static final String USAGE_ACTUAL = "ACTUAL";

	public static final String USAGE_ESTIMATED = "ESTIMATED";

	public static final String CALL_SUCCESS = "SUCCESS";

	public static final String CALL_REJECTED = "REJECTED";

	public static final String CALL_CANCELLED = "CANCELLED";

	public static final String CALL_UPSTREAM_ERROR = "UPSTREAM_ERROR";

	public static final String CALL_STREAM_ERROR = "STREAM_ERROR";

	public static final String CALL_ADJUSTED = "ADJUSTED";

	public static final int CALL_STATUS_PROCESSING = 0;

	public static final int CALL_STATUS_SUCCESS = 1;

	public static final int CALL_STATUS_REJECTED = 2;

	public static final int CALL_STATUS_CANCELLED = 3;

	public static final int CALL_STATUS_UPSTREAM_ERROR = 4;

	public static final int CALL_STATUS_STREAM_ERROR = 5;

	public static final int CALL_PURPOSE_UNKNOWN = 0;

	public static final int AUDIT_ADJUST = 1;

	public static final int AUDIT_QUOTA_MODE = 2;

	public static final int AUDIT_ALERT = 3;

	public static final int PERIOD_CODE_DAILY = 1;

	public static final int PERIOD_CODE_TOTAL = 2;

	public static final int USAGE_SOURCE_UNKNOWN = 0;

	public static final int USAGE_SOURCE_ACTUAL = 1;

	public static final int USAGE_SOURCE_ESTIMATED = 2;

	public static int callStatusCode(String status) {
		if (status == null) {
			throw new IllegalArgumentException("调用状态不能为空");
		}
		return switch (status) {
			case CALL_SUCCESS -> CALL_STATUS_SUCCESS;
			case CALL_REJECTED -> CALL_STATUS_REJECTED;
			case CALL_CANCELLED -> CALL_STATUS_CANCELLED;
			case CALL_UPSTREAM_ERROR -> CALL_STATUS_UPSTREAM_ERROR;
			case CALL_STREAM_ERROR -> CALL_STATUS_STREAM_ERROR;
			default -> throw new IllegalArgumentException("未知调用状态: " + status);
		};
	}

	public static String callStatusName(Integer status) {
		if (status == null) {
			return null;
		}
		return switch (status) {
			case CALL_STATUS_SUCCESS -> CALL_SUCCESS;
			case CALL_STATUS_REJECTED -> CALL_REJECTED;
			case CALL_STATUS_CANCELLED -> CALL_CANCELLED;
			case CALL_STATUS_UPSTREAM_ERROR -> CALL_UPSTREAM_ERROR;
			case CALL_STATUS_STREAM_ERROR -> CALL_STREAM_ERROR;
			default -> null;
		};
	}

	public static int auditTypeCode(String eventType) {
		return switch (eventType) {
			case EVENT_ADJUST -> AUDIT_ADJUST;
			case EVENT_QUOTA_MODE -> AUDIT_QUOTA_MODE;
			case EVENT_ALERT -> AUDIT_ALERT;
			default -> throw new IllegalArgumentException("未知审计事件: " + eventType);
		};
	}

	public static String auditTypeName(Integer actionType) {
		if (actionType == null) {
			return null;
		}
		return switch (actionType) {
			case AUDIT_ADJUST -> EVENT_ADJUST;
			case AUDIT_QUOTA_MODE -> EVENT_QUOTA_MODE;
			case AUDIT_ALERT -> EVENT_ALERT;
			default -> null;
		};
	}

	public static int periodCode(String period) {
		return switch (period) {
			case PERIOD_DAILY -> PERIOD_CODE_DAILY;
			case PERIOD_TOTAL -> PERIOD_CODE_TOTAL;
			default -> throw new IllegalArgumentException("未知额度周期: " + period);
		};
	}

	public static String periodName(Integer period) {
		if (period == null) {
			return null;
		}
		return switch (period) {
			case PERIOD_CODE_DAILY -> PERIOD_DAILY;
			case PERIOD_CODE_TOTAL -> PERIOD_TOTAL;
			default -> null;
		};
	}

	public static int usageSourceCode(String source) {
		return USAGE_ACTUAL.equals(source) ? USAGE_SOURCE_ACTUAL
				: USAGE_ESTIMATED.equals(source) ? USAGE_SOURCE_ESTIMATED : USAGE_SOURCE_UNKNOWN;
	}

	public static String usageSourceName(Integer source) {
		if (source == null) {
			return null;
		}
		return switch (source) {
			case USAGE_SOURCE_ACTUAL -> USAGE_ACTUAL;
			case USAGE_SOURCE_ESTIMATED -> USAGE_ESTIMATED;
			default -> null;
		};
	}

}
