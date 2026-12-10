package com.shiwensoft.frame.aigc.controller;

import com.shiwensoft.frame.common.security.annotation.HasPermission;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class AiDataReportControllerPermissionTests {

	@Test
	void reportEndpointsUseIndependentPermissions() {
		assertThat(permission("page")).containsExactly("knowledge_aiDataReport_view");
		assertThat(permission("get")).containsExactly("knowledge_aiDataReport_view");
		assertThat(permission("create")).containsExactly("knowledge_aiDataReport_add");
		assertThat(permission("changeTheme")).containsExactly("knowledge_aiDataReport_edit");
		assertThat(permission("saveContent")).containsExactly("knowledge_aiDataReport_edit");
		assertThat(permission("changeShare")).containsExactly("knowledge_aiDataReport_edit");
		assertThat(permission("preview")).containsExactly("knowledge_aiDataReport_view");
		assertThat(permission("body")).containsExactly("knowledge_aiDataReport_view");
		assertThat(permission("exportHtml")).containsExactly("knowledge_aiDataReport_view");
		assertThat(permission("remove")).containsExactly("knowledge_aiDataReport_del");
	}

	private String[] permission(String methodName) {
		Method method = Arrays.stream(AiDataReportController.class.getDeclaredMethods())
			.filter(candidate -> candidate.getName().equals(methodName))
			.findFirst()
			.orElseThrow();
		return method.getAnnotation(HasPermission.class).value();
	}

}
