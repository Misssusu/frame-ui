package com.shiwensoft.frame.aigc.dto;

/**
 * 审校原始文件下载内容。
 * @param filename 下载文件名
 * @param contentType 内容类型
 * @param bytes 文件字节
 */
public record AiProofreadOriginalFile(String filename, String contentType, byte[] bytes) {
}
