package com.shiwensoft.frame.aigc.controller;

import com.shiwensoft.frame.common.security.annotation.HasPermission;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class AipptProjectControllerPermissionTests {

	@Test
	void projectActionsRetainViewAddEditAndDeletePermissions() throws Exception {
		assertThat(permission("page")).containsExactly("knowledge_aippt_view");
		assertThat(permission("get")).containsExactly("knowledge_aippt_view");
		assertThat(permission("createDraft")).containsExactly("knowledge_aippt_add");
		assertThat(permission("updateDraft")).containsExactly("knowledge_aippt_edit");
		assertThat(permission("createFromOutlineText")).containsExactly("knowledge_aippt_add");
		assertThat(permission("updateFromOutlineText")).containsExactly("knowledge_aippt_edit");
		assertThat(permission("registerDocument")).containsExactly("knowledge_aippt_edit");
		assertThat(permission("refreshCover")).containsExactly("knowledge_aippt_edit");
		assertThat(permission("downloadDocument")).containsExactly("knowledge_aippt_view");
		assertThat(permission("editorConfig")).containsExactly("knowledge_aippt_view");
		assertThat(permission("copy")).containsExactly("knowledge_aippt_add");
		assertThat(permission("remove")).containsExactly("knowledge_aippt_del");
	}

	@Test
	void obsoleteTenantAdministratorEndpointAndPermissionAreAbsent() {
		assertThat(Arrays.stream(AipptProjectController.class.getDeclaredMethods()).map(Method::getName))
			.doesNotContain("pageTenant");
		assertThat(Arrays.stream(AipptProjectController.class.getDeclaredMethods())
			.map(method -> method.getAnnotation(HasPermission.class))
			.filter(annotation -> annotation != null)
			.flatMap(annotation -> Arrays.stream(annotation.value())))
			.doesNotContain("knowledge_aippt_admin");
	}

	private String[] permission(String methodName) {
		Method method = Arrays.stream(AipptProjectController.class.getDeclaredMethods())
			.filter(candidate -> candidate.getName().equals(methodName))
			.findFirst()
			.orElseThrow();
		return method.getAnnotation(HasPermission.class).value();
	}

}
