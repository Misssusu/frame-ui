package com.shiwensoft.frame.aigc.vo;

import com.shiwensoft.frame.aigc.enums.AipptVisualKindEnum;
import com.shiwensoft.frame.aigc.enums.AipptVisualReviewStatusEnum;
import lombok.Data;

/** 页面内容同时生成的可视化计划。 */
@Data
public class AipptVisualPlanVO {

	private AipptVisualKindEnum kind;

	private String reason;

	private AipptVisualDataVO data;

	/** 仅渲染型信息图保存平台生成的 AntV 语法。 */
	private String syntax;

	private AipptVisualReviewStatusEnum reviewStatus;

	private String errorMessage;

}
