package com.shiwensoft.frame.flow.support.listeners;

import java.util.List;

/**
 * 引擎事务提交后立即撤销通知；失败仍由持久化状态驱动重试。
 *
 * @param noticeIds 已置为 REMOVING 的通知事件 ID
 */
public record FlowNoticeRemovalEvent(List<String> noticeIds) {
}
