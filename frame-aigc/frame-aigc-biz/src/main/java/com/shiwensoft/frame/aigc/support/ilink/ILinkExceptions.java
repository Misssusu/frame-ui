package com.shiwensoft.frame.aigc.support.ilink;

import com.github.wechat.ilink.sdk.core.exception.NotLoginException;
import com.github.wechat.ilink.sdk.core.exception.SessionExpiredException;

/**
 * iLink 异常判断工具。
 *
 * @author frame
 * @date 2026/06/16
 */
public final class ILinkExceptions {

    private ILinkExceptions() {
    }

    /**
     * 判断异常链中是否包含 iLink 登录过期/未登录异常。
     * @param exception 待判断异常，会沿 cause 链逐层检查
     * @return 命中 {@link NotLoginException} 或 {@link SessionExpiredException} 返回 true
     */
    public static boolean isLoginExpired(Throwable exception) {
        Throwable current = exception;
        while (current != null) {
            if (current instanceof NotLoginException || current instanceof SessionExpiredException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

}
