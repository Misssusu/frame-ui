package com.shiwensoft.frame.aigc.constant;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link DocumentParseStrategyEnums} 单元测试。
 *
 * @author frame
 * @date 2026/08/21
 */
class DocumentParseStrategyEnumsTests {

	@Test
	void fromStrategyMatchesUppercaseAiStrategy() {
		assertThat(DocumentParseStrategyEnums.fromStrategy("AI")).isEqualTo(DocumentParseStrategyEnums.AI);
	}

}
