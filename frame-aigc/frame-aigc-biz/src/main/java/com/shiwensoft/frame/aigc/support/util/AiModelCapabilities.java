package com.shiwensoft.frame.aigc.support.util;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.shiwensoft.frame.aigc.constant.ModelTypeEnums;
import com.shiwensoft.frame.aigc.entity.AiModelEntity;
import lombok.extern.slf4j.Slf4j;

/**
 * 从模型类型和 extData 判断聊天模型是否具备视觉输入能力。
 *
 * @author frame
 * @date 2026/8/20
 */
@Slf4j
public final class AiModelCapabilities {

	/**
	 * extData 中的视觉能力键；仅当值为布尔 {@code true} 时表示支持图片输入。
	 */
	public static final String VISION = "vision";

	private AiModelCapabilities() {
	}

	/**
	 * 判断聊天模型是否支持视觉输入。
	 * @param model 模型配置，null 视为不支持
	 * @return true 表示模型类型为 Chat 且 {@code extData.vision=true}
	 */
	public static boolean supportsVision(AiModelEntity model) {
		return model != null && ModelTypeEnums.CHAT.getType().equals(model.getModelType())
				&& supportsVision(model.getExtData());
	}

	/**
	 * 从扩展参数读取视觉能力。
	 * @param extData 模型扩展参数 JSON，blank 或非 JSON 视为不支持
	 * @return true 表示 {@code extData.vision} 为布尔 true；解析失败时记录日志并返回 false
	 */
	public static boolean supportsVision(String extData) {
		if (StrUtil.isBlank(extData) || !JSONUtil.isTypeJSON(extData)) {
			return false;
		}
		try {
			Object value = JSONUtil.parseObj(extData).get(VISION);
			return value instanceof Boolean && Boolean.TRUE.equals(value);
		}
		catch (RuntimeException exception) {
			log.warn("解析模型视觉能力失败: {}", extData, exception);
			return false;
		}
	}

}
