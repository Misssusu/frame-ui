package com.shiwensoft.frame.auth.support.core;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.common.core.constant.CacheConstants;
import com.shiwensoft.frame.common.core.constant.CommonConstants;
import com.shiwensoft.frame.common.core.constant.enums.CaptchaFlagTypeEnum;
import com.shiwensoft.frame.common.core.constant.enums.LoginTypeEnum;
import com.shiwensoft.frame.common.core.exception.ValidateCodeException;
import com.shiwensoft.frame.common.core.util.MsgUtils;
import com.shiwensoft.frame.common.data.cache.RedisUtils;
import com.shiwensoft.frame.common.security.captcha.CaptchaResult;
import com.shiwensoft.frame.common.security.captcha.CaptchaValidator;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.security.web.savedrequest.RequestCache;
import org.springframework.security.web.savedrequest.SavedRequest;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * 授权登录验证码支持组件
 *
 * <p>
 * 统一处理验证码开关判断、授权客户端解析和验证码校验，避免在多个过滤器和控制器中重复实现。
 * </p>
 *
 * @author pig
 * @date 2026-03-20
 */
@Component
@RequiredArgsConstructor
public class AuthCaptchaSupport {

    private final RequestCache requestCache = new HttpSessionRequestCache();

    private final CaptchaValidator captchaValidator;

    /**
     * 解析当前授权流程中的真实客户端ID
     *
     * @param request                 当前请求
     * @param response                当前响应
     * @param includeCurrentRequestId 是否优先读取当前请求参数中的 client_id
     * @return 授权客户端ID
     */
    public String resolveAuthorizationClientId(HttpServletRequest request, HttpServletResponse response,
                                               boolean includeCurrentRequestId) {
        return resolveAuthorizationParameter(request, response, OAuth2ParameterNames.CLIENT_ID, includeCurrentRequestId);
    }

    /**
     * 解析当前授权流程中的租户ID
     *
     * @param request                 当前请求
     * @param response                当前响应
     * @param includeCurrentRequestId 是否优先读取当前请求参数中的租户ID
     * @return 租户ID
     */
    public String resolveAuthorizationTenantId(HttpServletRequest request, HttpServletResponse response,
                                               boolean includeCurrentRequestId) {
        return resolveAuthorizationParameter(request, response, CommonConstants.TENANT_ID, includeCurrentRequestId);
    }

    /**
     * 判断客户端是否开启验证码
     *
     * @param tenantId 租户ID
     * @param clientId 客户端ID
     * @return true 开启验证码
     */
    public boolean isCaptchaEnabled(String tenantId, String clientId) {
        if (StrUtil.isBlank(clientId)) {
            return true;
        }

        String finalTenantId = StrUtil.isBlank(tenantId) ? CommonConstants.TENANT_ID_1.toString() : tenantId;
        String key = String.format("%s:%s:%s", finalTenantId, CacheConstants.CLIENT_FLAG, clientId);
        String val = RedisUtils.get(key);

        if (val == null) {
            return true;
        }

        JSONObject information = JSONUtil.parseObj(val);
        return !StrUtil.equals(CaptchaFlagTypeEnum.OFF.getType(), information.getStr(CommonConstants.CAPTCHA_FLAG));
    }

    /**
     * 校验请求中的验证码
     *
     * @param request 当前请求
     * @throws ValidateCodeException 验证码校验失败
     */
    public void validateCode(HttpServletRequest request) throws ValidateCodeException {
        String code = request.getParameter("code");
        if (StrUtil.isBlank(code)) {
            throw new ValidateCodeException(MsgUtils.getMessage(AuthErrorCodes.AUTH_CAPTCHA_EMPTY));
        }

        String randomStr = request.getParameter("randomStr");
        boolean isBehavior = StrUtil.equalsAnyIgnoreCase(randomStr, CommonConstants.IMAGE_CODE_BLOCK_PUZZLE,
                CommonConstants.IMAGE_CODE_CLICK_WORD);
        String captchaType = isBehavior ? randomStr : CommonConstants.IMAGE_CODE_MATH;
        String captchaVerification = isBehavior ? code
                : randomStr + CommonConstants.CAPTCHA_VERIFICATION_SEPARATOR + code;

        CaptchaResult result = captchaValidator.validate(captchaType, captchaVerification);
        if (!result.isOk()) {
            String errorCode = isBehavior ? AuthErrorCodes.AUTH_CAPTCHA_EMPTY : AuthErrorCodes.AUTH_CAPTCHA_INVALID;
            throw new ValidateCodeException(MsgUtils.getMessage(errorCode));
        }
    }

    /**
     * 按完整类型前缀判断是否使用短信登录，不校验手机号格式或验证码。
     *
     * @param mobile 登录标识，格式为 {@code SMS@手机号} 或 {@code APP-SMS@手机号}；允许为 null
     * @return 匹配短信类型前缀时为 true；null、空串或其他类型返回 false
     */
    public boolean isSmsLogin(String mobile) {
        return StrUtil.startWith(mobile, LoginTypeEnum.SMS.getType() + StrUtil.AT)
                || StrUtil.startWith(mobile, LoginTypeEnum.APPSMS.getType() + StrUtil.AT);
    }

    /**
     * 校验请求中的短信身份凭据，不接受图形或行为验证码作为替代。
     * 类型合法且验证码非空时委托缓存校验；读取缓存后无论匹配与否均消费该验证码。
     *
     * @param request 非 null 请求，mobile 参数为 {@code SMS@手机号} 或
     *                {@code APP-SMS@手机号}，code 参数为短信验证码
     * @throws ValidateCodeException 验证码为空、登录类型不合法，或验证码不存在、过期、不匹配
     */
    public void validateSmsCode(HttpServletRequest request) {
        String mobile = request.getParameter("mobile");
        String code = request.getParameter("code");
        if (StrUtil.isBlank(code)) {
            throw new ValidateCodeException(MsgUtils.getMessage(AuthErrorCodes.AUTH_CAPTCHA_EMPTY));
        }
        if (!isSmsLogin(mobile) || !captchaValidator.validateSms(mobile, code).isOk()) {
            throw new ValidateCodeException(MsgUtils.getMessage(AuthErrorCodes.AUTH_CAPTCHA_INVALID));
        }
    }

    private String resolveAuthorizationParameter(HttpServletRequest request, HttpServletResponse response,
                                                 String parameterName, boolean includeCurrentRequestId) {
        if (includeCurrentRequestId) {
            String parameterValue = request.getParameter(parameterName);
            if (StrUtil.isNotBlank(parameterValue)) {
                return parameterValue;
            }
        }

        SavedRequest savedRequest = requestCache.getRequest(request, response);
        if (Objects.isNull(savedRequest)) {
            return null;
        }

        String[] parameterValues = savedRequest.getParameterValues(parameterName);
        if (Objects.isNull(parameterValues) || parameterValues.length == 0) {
            return null;
        }

        return parameterValues[0];
    }

}
