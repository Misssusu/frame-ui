package com.shiwensoft.frame.common.sensitive.core;

import com.shiwensoft.frame.common.sensitive.annotation.Sensitive;

/**
 * 脱敏逻辑增强处理
 *
 * @author frame
 * @date 2024/6/27
 */
public interface SensitiveService {
    /**
     * 是否脱敏
     */
    boolean isSensitive(Sensitive sensitive);
}
