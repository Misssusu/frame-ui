package com.shiwensoft.frame.aigc.support.proxy;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;

import java.util.List;
import java.util.Optional;

/**
 * 阿里云百炼 Qwen Image 原生同步接口能力档案。
 * <p>
 * 尺寸由提示词描述，不作为独立入参，也不从 {@code extData} 读取尺寸白名单。
 *
 * @author frame
 * @date 2026/08/31
 */
public enum BailianImageProfile implements ImageProxyProfile {

	/**
	 * 百炼 Qwen Image 原生协议档案。
	 */
	QWEN_IMAGE;

	private static final String PROFILE_ID = "bailian-qwen-image-v1";

	private static final int MAX_REFERENCE_IMAGES = 3;

	private static final int MAX_OUTPUT_TOKENS = 102400;

	/**
	 * 解析百炼图片协议档案；空白扩展数据视为已适配，非法 JSON 返回 empty。
	 * @param extData 模型扩展 JSON，允许 blank
	 * @return 已适配档案；非法 JSON 时 empty
	 */
	public static Optional<BailianImageProfile> fromExtData(String extData) {
		if (StrUtil.isBlank(extData)) {
			return Optional.of(QWEN_IMAGE);
		}
		if (!JSONUtil.isTypeJSON(extData)) {
			return Optional.empty();
		}
		try {
			JSONUtil.parseObj(extData);
			return Optional.of(QWEN_IMAGE);
		}
		catch (RuntimeException exception) {
			return Optional.empty();
		}
	}

	@Override
	public String id() {
		return PROFILE_ID;
	}

	@Override
	public ImageProxyProtocol protocol() {
		return ImageProxyProtocol.BAILIAN_QWEN_IMAGE;
	}

	@Override
	public int maxReferenceImages() {
		return MAX_REFERENCE_IMAGES;
	}

	@Override
	public List<String> outputFormats() {
		return List.of();
	}

	@Override
	public boolean spatialEditing() {
		return true;
	}

	@Override
	public boolean canvasExpansion() {
		return false;
	}

	@Override
	public boolean sequentialControlSupported() {
		return false;
	}

	@Override
	public int maxOutputTokens() {
		return MAX_OUTPUT_TOKENS;
	}

}
