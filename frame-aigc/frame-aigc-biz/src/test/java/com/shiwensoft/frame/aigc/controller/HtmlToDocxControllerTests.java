package com.shiwensoft.frame.aigc.controller;

import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class HtmlToDocxControllerTests {

	@Test
	void shouldNotExposeUrlConversionEndpoint() {
		assertThat(Arrays.stream(HtmlToDocxController.class.getDeclaredMethods())
			.filter(method -> method.isAnnotationPresent(GetMapping.class))
			.flatMap(method -> Arrays.stream(method.getAnnotation(GetMapping.class).value()))).doesNotContain("/url");
	}

}
