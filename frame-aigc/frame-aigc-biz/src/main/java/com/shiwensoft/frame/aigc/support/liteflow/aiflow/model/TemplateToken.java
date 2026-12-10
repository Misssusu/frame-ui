package com.shiwensoft.frame.aigc.support.liteflow.aiflow.model;

import cn.hutool.core.util.StrUtil;

/**
 * End 节点模板解析后的最小单元。
 *
 * @param isText       是否纯文本片段
 * @param text         文本内容（isText 为 true 时有值）
 * @param variableName 引用的根变量名，例如 ${info.a} 中的 info
 * @param propertyPath 属性路径，例如 ${info.a.b} 中的 a.b，无属性访问时为 null
 */
public record TemplateToken(boolean isText, String text, String variableName, String propertyPath) {

    public static TemplateToken text(String text) {
        return new TemplateToken(true, text, null, null);
    }

    public static TemplateToken ref(String variableName) {
        return ref(variableName, null);
    }

    public static TemplateToken ref(String variableName, String propertyPath) {
        return new TemplateToken(false, null, variableName, propertyPath);
    }

    public boolean hasPropertyPath() {
        return StrUtil.isNotEmpty(propertyPath);
    }

}
