package com.shiwensoft.frame.aigc.support.liteflow.aiflow.core;

import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.support.liteflow.aiflow.model.TemplateToken;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TemplateParser {

    /**
     * 匹配 ${变量}、${变量.属性.子属性} 与 ${变量[0].属性}；group(1) 为根变量名，group(2) 为属性路径
     */
    private static final Pattern REF_PATTERN = Pattern.compile("\\$\\{\\s*(\\w+)((?:\\.\\w+|\\[\\d+])*)\\s*}");

    private TemplateParser() {
    }

    public static List<TemplateToken> parse(String template) {
        List<TemplateToken> tokens = new ArrayList<>();
        if (template == null || template.isEmpty()) {
            return tokens;
        }
        Matcher matcher = REF_PATTERN.matcher(template);
        int cursor = 0;
        while (matcher.find()) {
            if (matcher.start() > cursor) {
                tokens.add(TemplateToken.text(template.substring(cursor, matcher.start())));
            }
            String propertyPath = matcher.group(2);
            tokens.add(TemplateToken.ref(matcher.group(1),
                    StrUtil.isEmpty(propertyPath) ? null : StrUtil.removePrefix(propertyPath, StrUtil.DOT)));
            cursor = matcher.end();
        }
        if (cursor < template.length()) {
            tokens.add(TemplateToken.text(template.substring(cursor)));
        }
        return tokens;
    }

}
