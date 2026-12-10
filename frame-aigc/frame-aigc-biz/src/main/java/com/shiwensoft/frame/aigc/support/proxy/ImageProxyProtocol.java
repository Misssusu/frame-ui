package com.shiwensoft.frame.aigc.support.proxy;

/**
 * PigWork 图片代理使用的稳定协议标识。
 *
 * @author frame
 * @date 2026/08/19
 */
public enum ImageProxyProtocol {

	ARK_SEEDREAM("ark-seedream-v1"),
	OPENAI_IMAGE("openai-image-v1"),
	BAILIAN_QWEN_IMAGE("bailian-qwen-image-v1");

	private final String id;

	ImageProxyProtocol(String id) {
		this.id = id;
	}

	/**
	 * 返回运行时目录使用的稳定协议 ID。
	 * @return 协议 ID
	 */
	public String id() {
		return id;
	}

}
