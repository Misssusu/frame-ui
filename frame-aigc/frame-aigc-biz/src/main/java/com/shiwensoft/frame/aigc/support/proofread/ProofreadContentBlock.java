package com.shiwensoft.frame.aigc.support.proofread;

/**
 * 带稳定标识的审校内容块。
 *
 * @param blockId 内容块标识
 * @param blockOrder 内容块在文档中的顺序，从 0 开始
 * @param tagName HTML 标签名
 * @param text 块内 DOM 文本节点按文档顺序拼接后的文本
 */
public record ProofreadContentBlock(String blockId, int blockOrder, String tagName, String text) {
}
