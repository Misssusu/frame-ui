package com.shiwensoft.frame.aigc.support.util;

import cn.hutool.core.util.StrUtil;
import com.shiwensoft.frame.aigc.constant.QueryIntent;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Chat to File 上下文
 *
 * @author frame
 * @date 2026/04/09
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatFileContext {

    private QueryIntent intent;

    private String content;

    private boolean truncated;

    private String emptyDesc;

    public boolean hasContent() {
        return StrUtil.isNotBlank(content);
    }

}
