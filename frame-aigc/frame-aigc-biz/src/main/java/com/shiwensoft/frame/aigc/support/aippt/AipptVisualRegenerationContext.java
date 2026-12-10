package com.shiwensoft.frame.aigc.support.aippt;

import com.shiwensoft.frame.aigc.enums.AipptContentStyleEnum;
import com.shiwensoft.frame.aigc.enums.AipptVisualKindEnum;
import com.shiwensoft.frame.aigc.vo.AipptSlideVO;

/** 单页视觉重生成使用的不可变项目快照。 */
public record AipptVisualRegenerationContext(Long projectId, Integer projectVersion, String modelName,
		String language, AipptContentStyleEnum contentStyle, AipptVisualKindEnum targetKind,
		AipptSlideVO slide, String evidenceSource) {
}
