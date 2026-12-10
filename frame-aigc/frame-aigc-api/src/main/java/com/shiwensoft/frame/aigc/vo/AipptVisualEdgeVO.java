package com.shiwensoft.frame.aigc.vo;

import lombok.Data;

/** 流程图或信息图连线。 */
@Data
public class AipptVisualEdgeVO {

	private String from;

	private String to;

	private String label;

	private String sourceRef;

}
