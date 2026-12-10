package com.shiwensoft.frame.aigc.support.proxy;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * PigWork 已适配的 OpenAI 图片协议能力档案。
 * <p>
 * 尺寸由提示词描述；一期仅开放 JPEG/PNG、非流式和不透明输出。
 *
 * @author frame
 * @date 2026/08/19
 */
public enum OpenAiImageProfile implements ImageProxyProfile {

	/**
	 * 未配置 {@code extData.image.profile} 时的通用 OpenAI 图片协议档案，不按模型名猜测能力。
	 */
	OPENAI_IMAGE_V1("openai-image-v1", 16, List.of("jpeg", "png"), 102400),
	/**
	 * 管理员显式选择的 GPT Image 2 档案。
	 */
	GPT_IMAGE_2("gpt-image-2", 16, List.of("jpeg", "png"), 102400);

	private final String id;

	private final int maxReferenceImages;

	private final List<String> outputFormats;

	private final int maxOutputTokens;

	OpenAiImageProfile(String id, int maxReferenceImages, List<String> outputFormats, int maxOutputTokens) {
		this.id = id;
		this.maxReferenceImages = maxReferenceImages;
		this.outputFormats = outputFormats;
		this.maxOutputTokens = maxOutputTokens;
	}

	/**
	 * 从模型扩展数据读取管理员显式配置的档案；未配置时使用通用 OpenAI 图片协议档案。
	 * @param extData 模型扩展 JSON
	 * @return 已适配档案
	 */
	public static Optional<OpenAiImageProfile> fromExtData(String extData) {
		if (StrUtil.isBlank(extData) || !JSONUtil.isTypeJSON(extData)) {
			return StrUtil.isBlank(extData) ? Optional.of(OPENAI_IMAGE_V1) : Optional.empty();
		}
		try {
			JSONObject image = JSONUtil.parseObj(extData).getJSONObject("image");
			String profile = image == null ? null : StrUtil.trim(image.getStr("profile"));
			return StrUtil.isBlank(profile) ? Optional.of(OPENAI_IMAGE_V1) : fromId(profile);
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
	public static Optional<OpenAiImageProfile> fromId(String id) {
		for (OpenAiImageProfile profile : values()) {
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
		return ImageProxyProtocol.OPENAI_IMAGE;
	}

	@Override
	public int maxReferenceImages() {
		return maxReferenceImages;
	}

	@Override
	public List<String> outputFormats() {
		return outputFormats;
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
		return false;
	}

	@Override
	public int maxOutputTokens() {
		return maxOutputTokens;
	}

}
