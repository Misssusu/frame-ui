package com.shiwensoft.frame.aigc.support.gateway;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * 可转换为 OpenAI-compatible 错误的网关治理异常。
 *
 * @author frame
 * @date 2026/08/15
 */
@Getter
public class AiGatewayException extends RuntimeException {

	private final HttpStatus status;

	private final String type;

	private final String code;

	/**
	 * 创建不带原因的网关治理异常。
	 * @param status HTTP 状态
	 * @param type OpenAI 兼容错误类型
	 * @param code 稳定错误码
	 * @param message 对调用方可见的说明
	 */
	public AiGatewayException(HttpStatus status, String type, String code, String message) {
		this(status, type, code, message, null);
	}

	/**
	 * 创建带原因的网关治理异常。
	 * @param status HTTP 状态
	 * @param type OpenAI 兼容错误类型
	 * @param code 稳定错误码
	 * @param message 对调用方可见的说明
	 * @param cause 原始失败原因，允许为 null
	 */
	public AiGatewayException(HttpStatus status, String type, String code, String message, Throwable cause) {
		super(message, cause);
		this.status = status;
		this.type = type;
		this.code = code;
	}

	/**
	 * 构造额度不足错误，HTTP 429。
	 * @param code 周期相关错误码
	 * @param message 对调用方可见的说明
	 * @return 额度异常
	 */
	public static AiGatewayException quota(String code, String message) {
		return new AiGatewayException(HttpStatus.TOO_MANY_REQUESTS, "insufficient_quota", code, message);
	}

	/**
	 * 构造 RPM/TPM/并发超限错误，HTTP 429。
	 * @param code 限流错误码
	 * @param message 对调用方可见的说明
	 * @return 限流异常
	 */
	public static AiGatewayException rate(String code, String message) {
		return new AiGatewayException(HttpStatus.TOO_MANY_REQUESTS, "rate_limit_error", code, message);
	}

	/**
	 * 构造账户停用错误，HTTP 403。
	 * @param message 对调用方可见的说明
	 * @return 停用异常
	 */
	public static AiGatewayException disabled(String message) {
		return new AiGatewayException(HttpStatus.FORBIDDEN, "permission_error", "gateway_account_disabled", message);
	}

	/**
	 * 构造账户未开通错误，HTTP 403。
	 * @return 未开通异常
	 */
	public static AiGatewayException notOpened() {
		return new AiGatewayException(HttpStatus.FORBIDDEN, "permission_error", "gateway_account_not_opened",
				"AI 网关账户尚未开通，请联系管理员");
	}

	/**
	 * 构造来源 IP 未命中白名单错误，HTTP 403。
	 * @return IP 未允许异常
	 */
	public static AiGatewayException ipNotAllowed() {
		return new AiGatewayException(HttpStatus.FORBIDDEN, "permission_error", "ip_not_allowed",
				"当前来源 IP 不在租户允许范围内");
	}

	/**
	 * 构造客户端 IP 无法可信解析错误，HTTP 403。
	 * @return 客户端 IP 不可用异常
	 */
	public static AiGatewayException clientIpUnavailable() {
		return new AiGatewayException(HttpStatus.FORBIDDEN, "permission_error", "client_ip_unavailable",
				"无法可信识别客户端 IP");
	}

	/**
	 * 构造治理状态不可用错误，HTTP 503。
	 * @param message 对调用方可见的说明
	 * @return 状态不可用异常
	 */
	public static AiGatewayException storage(String message) {
		return storage(message, null);
	}

	/**
	 * 构造带原因的治理状态不可用错误，HTTP 503。
	 * @param message 对调用方可见的说明
	 * @param cause 原始失败原因，允许为 null
	 * @return 状态不可用异常
	 */
	public static AiGatewayException storage(String message, Throwable cause) {
		return new AiGatewayException(HttpStatus.SERVICE_UNAVAILABLE, "api_error", "gateway_state_unavailable",
				message, cause);
	}

}
