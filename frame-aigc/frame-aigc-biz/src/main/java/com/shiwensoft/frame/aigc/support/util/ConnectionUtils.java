package com.shiwensoft.frame.aigc.support.util;

import cn.hutool.core.util.StrUtil;
import lombok.experimental.UtilityClass;

/**
 * 连接相关工具类
 *
 * @author frame
 */
@UtilityClass
public class ConnectionUtils {

    /**
     * 判断是否为连接断开异常（递归检查异常链）
     *
     * @param e 异常
     * @return true 表示连接已断开
     */
    public boolean isConnectionBroken(Throwable e) {
        if (e == null) {
            return false;
        }
        String message = e.getMessage();
        if (StrUtil.containsAnyIgnoreCase(message, "Broken pipe", "Connection reset", "already completed")) {
            return true;
        }
        return isConnectionBroken(e.getCause());
    }

}
