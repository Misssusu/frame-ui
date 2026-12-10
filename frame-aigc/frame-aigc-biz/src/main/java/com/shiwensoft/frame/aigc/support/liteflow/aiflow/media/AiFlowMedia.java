package com.shiwensoft.frame.aigc.support.liteflow.aiflow.media;

/**
 * 已完成校验、可直接发送给多模态模型的图片内容。
 *
 * @param bytes 图片字节
 * @param mediaType 图片 MIME 类型
 */
public record AiFlowMedia(byte[] bytes, String mediaType) {
}
