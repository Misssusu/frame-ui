package com.shiwensoft.frame.aigc.vo;

import lombok.Data;

/** 流程图或信息图节点。 */
@Data
public class AipptVisualNodeVO {

	private String id;

	private String label;

	private String detail;

	private String group;

	private String sourceRef;

}
