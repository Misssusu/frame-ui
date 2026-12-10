package com.shiwensoft.frame.aigc.dto;

import java.util.List;

/** 返回已经过的节点及命中原因，供流程图高亮。 */
public record ChatRiskPreviewResult(boolean allowed, String message, List<String> path, String reason) {
}
