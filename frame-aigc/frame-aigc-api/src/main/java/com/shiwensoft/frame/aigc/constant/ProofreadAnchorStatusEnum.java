package com.shiwensoft.frame.aigc.constant;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 审校命中锚点状态。
 */
@Getter
@AllArgsConstructor
public enum ProofreadAnchorStatusEnum {

	LOCATED("LOCATED"),
	UNRESOLVED("UNRESOLVED");

	private final String code;
}
