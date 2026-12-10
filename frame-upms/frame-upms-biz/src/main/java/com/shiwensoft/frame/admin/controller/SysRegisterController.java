package com.shiwensoft.frame.admin.controller;

import com.shiwensoft.frame.admin.api.dto.RegisterUserDTO;
import com.shiwensoft.frame.admin.service.SysUserService;
import com.shiwensoft.frame.common.core.constant.enums.YesNoEnum;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.data.resolver.ParamResolver;
import com.shiwensoft.frame.common.log.annotation.SysLog;
import com.shiwensoft.frame.common.security.annotation.Inner;
import com.shiwensoft.frame.common.security.captcha.CaptchaResult;
import com.shiwensoft.frame.common.security.captcha.CaptchaValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.*;

/**
 * @author frame
 * @date 2022/3/30
 * <p>
 * 客户端注册功能 register.user = false
 */
@Inner(value = false)
@RestController
@RequestMapping("/register")
@RequiredArgsConstructor
public class SysRegisterController {

    private final SysUserService userService;

    private final CaptchaValidator captchaValidator;

    /**
     * 注册用户
     *
     * @param userDto 用户信息
     * @return success/false
     */
    @SysLog("注册用户")
    @PostMapping("/user")
    @ConditionalOnProperty(name = "register.user", matchIfMissing = true)
    public R<Boolean> registerUser(@RequestBody RegisterUserDTO userDto) {
        if (!YesNoEnum.YES.getCode().equals(ParamResolver.getStr("SITE_REGISTER_ENABLE", YesNoEnum.NO.getCode()))) {
            return R.failed("系统已关闭注册功能");
        }
        return userService.registerUser(userDto);
    }

    /**
     * 重置用户密码
     *
     * @param userDto 用户信息
     * @return success/false
     */
    @SysLog("重置用户密码")
    @PostMapping("/password")
    public R<Boolean> resetUserPassword(@RequestBody RegisterUserDTO userDto) {
        return userService.resetUserPassword(userDto);
    }

    /**
     * 找回密码
     *
     * @param userDto 用户信息
     * @param code    验证码
     * @return success/false
     */
    @SysLog("找回用户密码")
    @PostMapping("/forget/{code}")
    public R<Boolean> forgetUserPassword(@RequestBody RegisterUserDTO userDto, @PathVariable String code) {
        if (!YesNoEnum.YES.getCode().equals(ParamResolver.getStr("SITE_RESET_PASSWORD", YesNoEnum.NO.getCode()))) {
            return R.failed("系统已关闭找回密码功能");
        }
        return userService.forgetUserPassword(userDto, code);
    }

}
