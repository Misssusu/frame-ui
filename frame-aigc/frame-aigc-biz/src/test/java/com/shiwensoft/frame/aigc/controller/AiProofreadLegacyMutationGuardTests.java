package com.shiwensoft.frame.aigc.controller;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AiProofreadLegacyMutationGuardTests {

	@Test
	void shouldRejectLegacyStartWithoutDocumentWorkspace() {
		boolean legacyStartExists = java.util.Arrays.stream(AiProofreadCheckJobController.class.getDeclaredMethods())
				.flatMap(method -> java.util.Arrays.stream(method.getAnnotationsByType(org.springframework.web.bind.annotation.PostMapping.class)))
				.flatMap(mapping -> java.util.Arrays.stream(mapping.value()))
				.anyMatch("/start-check"::equals);

		assertThat(legacyStartExists).isFalse();
	}

}
