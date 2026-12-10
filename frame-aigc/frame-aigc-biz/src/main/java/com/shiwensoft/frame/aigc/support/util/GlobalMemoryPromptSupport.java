package com.shiwensoft.frame.aigc.support.util;

import cn.hutool.core.util.StrUtil;
import lombok.experimental.UtilityClass;

/**
 * 全局长期记忆提示词工具。
 *
 * @author frame
 * @date 2026/05/04
 */
@UtilityClass
public class GlobalMemoryPromptSupport {

    /**
     * 将长期记忆追加到系统提示词末尾。
     *
     * @param systemPrompt 原系统提示词
     * @param memoryPrompt 长期记忆提示词
     * @return 合并后的系统提示词
     */
    public String append(String systemPrompt, String memoryPrompt) {
        if (StrUtil.isBlank(memoryPrompt)) {
            return systemPrompt;
        }
        if (StrUtil.isBlank(systemPrompt)) {
            return memoryPrompt;
        }
        return systemPrompt + StrUtil.LF + StrUtil.LF + memoryPrompt;
    }

}
