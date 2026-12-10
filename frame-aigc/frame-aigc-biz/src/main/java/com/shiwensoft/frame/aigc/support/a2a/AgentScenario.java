package com.shiwensoft.frame.aigc.support.a2a;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Agent 业务场景。 */
@Getter
@RequiredArgsConstructor
public enum AgentScenario {

	SUPER_AGENT("super-agent", true);

	private final String configKey;

	private final boolean persistent;
}
