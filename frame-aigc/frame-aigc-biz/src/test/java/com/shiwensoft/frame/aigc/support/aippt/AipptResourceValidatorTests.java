package com.shiwensoft.frame.aigc.support.aippt;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AipptResourceValidatorTests {

	private final AipptResourceValidator validator = new AipptResourceValidator();

	@Test
	void tokenizesEventAttributesOnlyWhenExpectingAnAttributeName() {
		assertThat(validator.containsEventHandlerAttribute("<img/onerror=evil()>")).isTrue();
		assertThat(validator.containsEventHandlerAttribute("<svg/onload>")).isTrue();
		assertThat(validator.containsEventHandlerAttribute("<IMG / ONERROR = 'evil()'>")).isTrue();

		assertThat(validator.containsEventHandlerAttribute("<img src=/online=foo>")).isFalse();
		assertThat(validator.containsEventHandlerAttribute("<img src=  /onload=asset>")).isFalse();
		assertThat(validator.containsEventHandlerAttribute("<a href=/onboarding=1>")).isFalse();
		assertThat(validator.containsEventHandlerAttribute("<img title='/ onerror=not-an-attribute' src='/safe.png'>"))
			.isFalse();
	}

}
