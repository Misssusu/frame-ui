package com.shiwensoft.frame.aigc.support.proxy;

import java.util.Optional;

/**
 * 按厂商解析图片代理能力档案，禁止根据模型名称猜测协议。
 *
 * @author frame
 * @date 2026/08/19
 */
public final class ImageProxyProfiles {

	private static final String ARK_PROVIDER = "Ark";

	private static final String OPENAI_PROVIDER = "OpenAI";

	private static final String ALIYUN_PROVIDER = "Aliyun";

	private ImageProxyProfiles() {
	}

	/**
	 * 解析管理员显式配置的图片档案。
	 * @param provider 厂商编码
	 * @param extData 模型扩展 JSON
	 * @return 与厂商匹配的图片档案
	 */
	public static Optional<ImageProxyProfile> fromExtData(String provider, String extData) {
		if (ARK_PROVIDER.equals(provider)) {
			return SeedreamImageProfile.fromExtData(extData).map(profile -> profile);
		}
		if (OPENAI_PROVIDER.equals(provider)) {
			return OpenAiImageProfile.fromExtData(extData).map(profile -> profile);
		}
		if (ALIYUN_PROVIDER.equals(provider)) {
			return BailianImageProfile.fromExtData(extData).map(profile -> profile);
		}
		return Optional.empty();
	}

	/**
	 * 判断厂商是否已有图片代理适配。
	 * @param provider 厂商编码
	 * @return 是否已适配
	 */
	public static boolean supportsProvider(String provider) {
		return ARK_PROVIDER.equals(provider) || OPENAI_PROVIDER.equals(provider) || ALIYUN_PROVIDER.equals(provider);
	}

}
