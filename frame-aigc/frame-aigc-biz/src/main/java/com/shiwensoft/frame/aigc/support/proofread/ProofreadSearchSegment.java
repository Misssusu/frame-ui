package com.shiwensoft.frame.aigc.support.proofread;

/**
 * 全文唯一回退使用的非重叠文本片段。
 *
 * @param blockId 所属内容块标识
 * @param blockOrder 所属内容块顺序，从 0 开始
 * @param startOffset 片段在所属内容块文本内的起始 UTF-16 偏移
 * @param text 片段文本
 */
public record ProofreadSearchSegment(String blockId, int blockOrder, int startOffset, String text) {

	/**
	 * 返回片段在所属内容块文本内的结束偏移。
	 * @return UTF-16 结束偏移（不包含）
	 */
	public int endOffset() {
		return startOffset + text.length();
	}

}
