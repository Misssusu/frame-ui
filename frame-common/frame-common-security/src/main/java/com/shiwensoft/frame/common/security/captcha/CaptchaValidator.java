package com.shiwensoft.frame.common.security.captcha;

import cn.hutool.core.util.StrUtil;
import com.anji.captcha.model.vo.CaptchaVO;
import com.anji.captcha.service.CaptchaService;
import com.shiwensoft.frame.common.core.constant.CacheConstants;
import com.shiwensoft.frame.common.core.constant.CommonConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;

/**
 * 行为/图形验证码统一校验入口，支持 blockPuzzle、clickWord、math 三种类型。
 *
 * <p>
 * 调用方传入 {@code captchaType} 与 {@code captchaVerification}，
 * math 类型的 {@code captchaVerification} 约定为 {@code randomStr---code}，
 * 与前端组件 {@code SmsCodeVerifyButton} / {@code SmsCodeButton} 中的拼装格式一致。
 * </p>
 *
 * @author frame
 * @date 2026-05-20
 */
@RequiredArgsConstructor
public class CaptchaValidator {

    private final CaptchaService captchaService;

    private final RedisTemplate<String, Object> redisTemplate;

    /**
     * 校验验证码。
     *
     * @param captchaType         验证码类型，取值 blockPuzzle / clickWord / math
     * @param captchaVerification 验证码凭据；math 类型为 randomStr---code
     * @return 校验结果，失败时携带提示文案
     */
    public CaptchaResult validate(String captchaType, String captchaVerification) {
        if (StrUtil.hasBlank(captchaType, captchaVerification)) {
            return CaptchaResult.failed("验证码参数不能为空");
        }

        if (StrUtil.equalsAnyIgnoreCase(captchaType, CommonConstants.IMAGE_CODE_BLOCK_PUZZLE,
                CommonConstants.IMAGE_CODE_CLICK_WORD)) {
            CaptchaVO vo = new CaptchaVO();
            vo.setCaptchaType(captchaType);
            vo.setCaptchaVerification(captchaVerification);
            return captchaService.verification(vo).isSuccess() ? CaptchaResult.ok()
                    : CaptchaResult.failed("验证码错误或已过期");
        }

        if (StrUtil.equalsIgnoreCase(captchaType, CommonConstants.IMAGE_CODE_MATH)) {
            return validateMath(captchaVerification);
        }

        return CaptchaResult.failed("验证码类型不支持");
    }

    private CaptchaResult validateMath(String captchaVerification) {
        String separator = CommonConstants.CAPTCHA_VERIFICATION_SEPARATOR;
        int separatorIndex = captchaVerification.indexOf(separator);
        if (separatorIndex < 0) {
            return CaptchaResult.failed("验证码参数不能为空");
        }

        String randomStr = captchaVerification.substring(0, separatorIndex);
        String code = captchaVerification.substring(separatorIndex + separator.length());
        if (StrUtil.hasBlank(randomStr, code)) {
            return CaptchaResult.failed("验证码参数不能为空");
        }

        return validateCachedCode(CacheConstants.IMAGE_CODE_KEY + randomStr, code);
    }

    /**
     * 从短信专用缓存校验身份凭据，不读取图形或行为验证码缓存。
     * 非空参数触发原子读取并删除，无论匹配与否均消费该缓存中的验证码。
     *
     * @param mobile 短信登录标识，格式为类型@手机号；调用方负责校验允许的登录类型
     * @param code 待校验的短信验证码
     * @return 匹配时返回成功；任一参数为 null、空白，或验证码不存在、过期、不匹配时返回失败；
     *         参数为空时不访问缓存
     */
    public CaptchaResult validateSms(String mobile, String code) {
        if (StrUtil.hasBlank(mobile, code)) {
            return CaptchaResult.failed("验证码参数不能为空");
        }
        return validateCachedCode(CacheConstants.SMS_CODE_KEY + mobile, code);
    }

    private CaptchaResult validateCachedCode(String key, String code) {
        Object codeObj = redisTemplate.opsForValue().getAndDelete(key);
        if (codeObj == null || StrUtil.isBlank(codeObj.toString()) || !StrUtil.equals(codeObj.toString(), code)) {
            return CaptchaResult.failed("验证码错误或已过期");
        }

        return CaptchaResult.ok();
    }

}
