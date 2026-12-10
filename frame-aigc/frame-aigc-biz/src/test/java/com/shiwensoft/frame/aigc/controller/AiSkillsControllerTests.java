package com.shiwensoft.frame.aigc.controller;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.shiwensoft.frame.aigc.entity.AiSkillsEntity;
import com.shiwensoft.frame.aigc.entity.AiSkillsFileEntity;
import com.shiwensoft.frame.aigc.service.AiSkillsService;
import com.shiwensoft.frame.aigc.vo.AiSkillsDesktopInstallVO;
import com.shiwensoft.frame.common.core.util.R;
import com.shiwensoft.frame.common.security.annotation.HasPermission;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AiSkillsControllerTests {

	@Test
	void shouldExposeEnabledDesktopSkillContentWithExistingViewPermission() throws Exception {
		AiSkillsService service = mock(AiSkillsService.class);
		AiSkillsEntity skill = new AiSkillsEntity();
		skill.setSkillId(7L);
		skill.setName("officecli");
		skill.setSkillEnabled("1");
		AiSkillsFileEntity file = new AiSkillsFileEntity();
		file.setFilePath("references/usage.md");
		file.setFileContent("usage");
		when(service.getOne(any(Wrapper.class))).thenReturn(skill);
		when(service.getSkillFiles(7L)).thenReturn(List.of(file));

		AiSkillsController controller = new AiSkillsController(service);
		R<AiSkillsDesktopInstallVO> response = controller.getDesktopInstallContent(7L);

		assertThat(response.isOk()).isTrue();
		assertThat(response.getData().getSkill()).isSameAs(skill);
		assertThat(response.getData().getFiles()).containsExactly(file);
		Method method = AiSkillsController.class.getMethod("getDesktopInstallContent", Long.class);
		assertThat(method.getAnnotation(HasPermission.class).value()).containsExactly("knowledge_aiSkills_view");
	}

	@Test
	void shouldRejectMissingOrDisabledDesktopSkill() {
		AiSkillsService service = mock(AiSkillsService.class);
		when(service.getOne(any(Wrapper.class))).thenReturn(null);

		R<AiSkillsDesktopInstallVO> response = new AiSkillsController(service).getDesktopInstallContent(9L);

		assertThat(response.isOk()).isFalse();
		assertThat(response.getMsg()).contains("不存在或未启用");
	}

}
