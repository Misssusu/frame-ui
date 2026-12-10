package com.shiwensoft.frame.aigc.controller;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.shiwensoft.frame.aigc.entity.AiMcpConfigEntity;
import com.shiwensoft.frame.aigc.service.AiMcpConfigService;
import com.shiwensoft.frame.aigc.vo.AiMcpConfigDesktopVO;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.security.annotation.HasPermission;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AiMcpConfigControllerTests {

	@Test
	void shouldExposeCurrentMcpWithoutEnvironmentValues() throws Exception {
		AiMcpConfigService service = mock(AiMcpConfigService.class);
		AiMcpConfigEntity config = new AiMcpConfigEntity();
		config.setMcpId(11L);
		config.setName("github");
		config.setMcpType("STDIO");
		config.setCommand("npx");
		config.setParameters("-y\n@modelcontextprotocol/server-github");
		config.setEnvironmentVariables("GITHUB_TOKEN=top-secret\nAPI_URL=https://example.test");
		config.setMcpEnabled("1");
		when(service.getOne(any(Wrapper.class))).thenReturn(config);

		AiMcpConfigController controller = new AiMcpConfigController(service);
		R<AiMcpConfigDesktopVO> response = controller.getDesktopInstallContent(11L);

		assertThat(response.isOk()).isTrue();
		assertThat(response.getData().getEnvironmentVariableNames()).containsExactly("GITHUB_TOKEN", "API_URL");
		assertThat(response.getData().toString()).doesNotContain("top-secret");
		Method method = AiMcpConfigController.class.getMethod("getDesktopInstallContent", Long.class);
		assertThat(method.getAnnotation(HasPermission.class).value()).containsExactly("knowledge_aiMcpConfig_view");
	}

	@Test
	void shouldRejectMissingOrDisabledDesktopMcp() {
		AiMcpConfigService service = mock(AiMcpConfigService.class);
		when(service.getOne(any(Wrapper.class))).thenReturn(null);

		R<AiMcpConfigDesktopVO> response = new AiMcpConfigController(service).getDesktopInstallContent(12L);

		assertThat(response.isOk()).isFalse();
		assertThat(response.getMsg()).contains("不存在或未启用");
	}

}
