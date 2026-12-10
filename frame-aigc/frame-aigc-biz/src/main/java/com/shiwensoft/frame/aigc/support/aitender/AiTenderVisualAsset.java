package com.shiwensoft.frame.aigc.support.aitender;

/**
 * Word 导出阶段使用的当前信息图资产。
 */
public record AiTenderVisualAsset(Long sectionId, String title, String anchorText, byte[] pngBytes) {
}
