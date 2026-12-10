package com.shiwensoft.frame.aigc.enums;

/**
 * AI 演示文稿语义可视化类型。
 */
public enum AipptVisualKindEnum {

	TEXT,
	CATEGORY_COMPARISON,
	TREND,
	PROPORTION,
	SEQUENCE_FLOW,
	BRANCH_FLOW,
	CYCLE_FLOW,
	TIMELINE,
	HIERARCHY,
	RELATION_NETWORK,
	MULTI_DIMENSION_COMPARISON
	;

	public boolean isChart() {
		return this == CATEGORY_COMPARISON || this == TREND || this == PROPORTION;
	}

	public boolean isFlow() {
		return this == SEQUENCE_FLOW || this == BRANCH_FLOW || this == CYCLE_FLOW;
	}

	public boolean isInfographic() {
		return this != TEXT && !isChart() && !isFlow();
	}

}
