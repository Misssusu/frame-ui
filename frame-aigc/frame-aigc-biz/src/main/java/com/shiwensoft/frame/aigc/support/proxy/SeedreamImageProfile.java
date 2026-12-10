package com.shiwensoft.frame.aigc.support.proxy;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * PigWork 已适配的火山方舟 Seedream 图片模型能力档案。
 * <p>
 * 档案由模型 {@code extData.image.profile} 显式选择，运行时不得根据模型名称猜测能力。
 * 尺寸由提示词描述，不作为独立入参。
 *
 * @author frame
 * @date 2026/08/18
 */
public enum SeedreamImageProfile implements ImageProxyProfile {

	SEEDREAM_5_PRO("seedream-5.0-pro", 10, true, false, 18064),
	SEEDREAM_5_LITE("seedream-5.0-lite", 14, true, true, 65536),
	SEEDREAM_45("seedream-4.5", 14, false, true, 65536),
	SEEDREAM_40("seedream-4.0", 14, false, true, 65536);

	private static final List<String> OUTPUT_FORMATS = List.of("jpeg", "png");

	private final String id;

	private final int maxReferenceImages;

	private final boolean outputFormatSupported;

	private final boolean sequentialControlSupported;

	private final int maxOutputTokens;

	SeedreamImageProfile(String id, int maxReferenceImages, boolean outputFormatSupported,
			boolean sequentialControlSupported, int maxOutputTokens) {
		this.id = id;
		this.maxReferenceImages = maxReferenceImages;
		this.outputFormatSupported = outputFormatSupported;
		this.sequentialControlSupported = sequentialControlSupported;
		this.maxOutputTokens = maxOutputTokens;
	}

	/**
	 * 从模型扩展数据读取管理员显式配置的档案。
	 * @param extData 模型扩展 JSON
	 * @return 已适配档案
	 */
	public static Optional<SeedreamImageProfile> fromExtData(String extData) {
		if (StrUtil.isBlank(extData) || !JSONUtil.isTypeJSON(extData)) {
			return Optional.empty();
		}
		try {
			JSONObject image = JSONUtil.parseObj(extData).getJSONObject("image");
			String profile = image == null ? null : StrUtil.trim(image.getStr("profile"));
			return fromId(profile);
		}
		catch (RuntimeException exception) {
			return Optional.empty();
		}
	}

	/**
	 * 按稳定档案 ID 解析。
	 * @param id 档案 ID
	 * @return 已适配档案
	 */
	public static Optional<SeedreamImageProfile> fromId(String id) {
		for (SeedreamImageProfile profile : values()) {
			if (Objects.equals(profile.id, StrUtil.trim(id))) {
				return Optional.of(profile);
			}
		}
		return Optional.empty();
	}

	@Override
	public String id() {
		return id;
	}

	@Override
	public ImageProxyProtocol protocol() {
		return ImageProxyProtocol.ARK_SEEDREAM;
	}

	@Override
	public int maxReferenceImages() {
		return maxReferenceImages;
	}

	public boolean outputFormatSupported() {
		return outputFormatSupported;
	}

	@Override
	public List<String> outputFormats() {
		return outputFormatSupported ? OUTPUT_FORMATS : List.of();
	}

	@Override
	public boolean spatialEditing() {
		return true;
	}

	@Override
	public boolean canvasExpansion() {
		return true;
	}

	@Override
	public boolean sequentialControlSupported() {
		return sequentialControlSupported;
	}

	@Override
	public int maxOutputTokens() {
		return maxOutputTokens;
	}

}
