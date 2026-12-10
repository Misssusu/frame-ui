package com.shiwensoft.frame.aigc.controller;

import com.shiwensoft.frame.common.security.annotation.HasPermission;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;

class AipptTemplateControllerPermissionTests {

	@Test
	void userTemplateSelectionEndpointsUseProjectViewPermission() throws Exception {
		assertThat(permissionOf("list")).containsExactly("knowledge_aippt_view");
		assertThat(permissionOf("get", Long.class)).containsExactly("knowledge_aippt_view");
	}

	private String[] permissionOf(String methodName, Class<?>... parameterTypes) throws Exception {
		Method method = AipptTemplateController.class.getDeclaredMethod(methodName, parameterTypes);
		return method.getAnnotation(HasPermission.class).value();
	}

}
