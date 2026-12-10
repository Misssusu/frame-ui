package com.shiwensoft.frame.aigc.support.event;

import com.shiwensoft.frame.aigc.entity.AiGatewayCallEntity;

/**
 * AI 网关事实事件已经写入 MySQL。
 *
 * @param call 已进入终态的物理调用
 * @author frame
 * @date 2026/08/15
 */
public record AiGatewayFactRecorded(AiGatewayCallEntity call) {
}
