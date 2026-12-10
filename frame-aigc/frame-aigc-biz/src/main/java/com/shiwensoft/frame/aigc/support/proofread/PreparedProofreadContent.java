package com.shiwensoft.frame.aigc.support.proofread;

import java.util.List;

/**
 * 已完成内容块标记的审校正文。
 */
public final class PreparedProofreadContent {

	private final String normalizedHtml;

	private final List<ProofreadContentBlock> blocks;

	private final List<ProofreadSearchSegment> searchSegments;

	PreparedProofreadContent(String normalizedHtml, List<ProofreadContentBlock> blocks,
			List<ProofreadSearchSegment> searchSegments) {
		this.normalizedHtml = normalizedHtml;
		this.blocks = List.copyOf(blocks);
		this.searchSegments = List.copyOf(searchSegments);
	}

	/**
	 * 返回 Jsoup 规范化且带内容块标识的正文 HTML。
	 * @return 正文 HTML，不包含 html/body 外壳
	 */
	public String normalizedHtml() {
		return normalizedHtml;
	}

	/**
	 * 返回发送给模型的 HTML。解析必须复用同一个准备结果，避免坐标漂移。
	 * @return 带内容块标识的模型输入 HTML
	 */
	public String modelInput() {
		return normalizedHtml;
	}

	/**
	 * 返回文档顺序排列的内容块。
	 * @return 不可变内容块列表
	 */
	public List<ProofreadContentBlock> blocks() {
		return blocks;
	}

	/**
	 * 返回全文回退检索使用的非重叠文本片段。嵌套内容块的文本归子块所有，父块的直属文本仍保留，且父块在
	 * 子块前后的直属文本会拆成不同片段，避免跨块边界匹配。
	 * @return 不可变搜索片段列表
	 */
	public List<ProofreadSearchSegment> searchSegments() {
		return searchSegments;
	}

}
