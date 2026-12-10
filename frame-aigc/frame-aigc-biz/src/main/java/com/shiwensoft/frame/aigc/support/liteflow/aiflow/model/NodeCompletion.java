package com.shiwensoft.frame.aigc.support.liteflow.aiflow.model;

import cn.hutool.core.lang.Dict;

/**
 * 流式节点完成态。
 */
public record NodeCompletion(AiNodeDefinition node, Integer tokens, long duration, Dict output) {
}
