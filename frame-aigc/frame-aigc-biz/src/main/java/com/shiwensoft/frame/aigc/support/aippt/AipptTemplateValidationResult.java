package com.shiwensoft.frame.aigc.support.aippt;

import com.shiwensoft.frame.aigc.vo.AipptTemplateManifestVO;

/**
 * AI 演示文稿模板内部校验结果。
 *
 * @param normalizedJson 规范化 JSON 字节
 * @param manifest 版式清单
 * @param checksum 规范化 JSON 的 SHA-256 校验值
 */
public record AipptTemplateValidationResult(byte[] normalizedJson, AipptTemplateManifestVO manifest,
		String checksum) {
}
