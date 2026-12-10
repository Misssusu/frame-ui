package com.shiwensoft.frame.aigc.support.proofread;

/**
 * 审校锚点解析结果。
 *
 * @param status 解析状态
 * @param blockId 已定位或模型请求的内容块标识
 * @param blockOrder 已确定的内容块顺序，从 0 开始
 * @param startOffset 块内起始偏移（包含），UTF-16 代码单元
 * @param endOffset 块内结束偏移（不包含），UTF-16 代码单元
 * @param reason 未定位原因；已定位时为 {@code null}
 */
public record ProofreadAnchorResolution(ProofreadAnchorStatus status, String blockId, Integer blockOrder,
		Integer startOffset, Integer endOffset, ProofreadAnchorUnresolvedReason reason) {

	static ProofreadAnchorResolution located(ProofreadContentBlock block, int startOffset, int endOffset) {
		return new ProofreadAnchorResolution(ProofreadAnchorStatus.LOCATED, block.blockId(), block.blockOrder(),
				startOffset, endOffset, null);
	}

	static ProofreadAnchorResolution unresolved(ProofreadAnchorUnresolvedReason reason, String blockId,
			Integer blockOrder) {
		return new ProofreadAnchorResolution(ProofreadAnchorStatus.UNRESOLVED, blockId, blockOrder, null, null, reason);
	}

	/**
	 * 判断是否已唯一定位。
	 * @return 是否已定位
	 */
	public boolean located() {
		return status == ProofreadAnchorStatus.LOCATED;
	}

}
