package com.shiwensoft.frame.aigc.service;

import com.shiwensoft.frame.aigc.support.design.AiDesignTemplateService;

import com.shiwensoft.frame.aigc.entity.AiDesignTemplateEntity;
import com.shiwensoft.frame.common.core.exception.CheckedException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class AiDesignTemplateValidationTests {

	@Test
	void savesValidHttpCoversWithoutChangingOrderOrAuditFields() {
		AiDesignTemplateService service = spy(new AiDesignTemplateService());
		AiDesignTemplateEntity input = new AiDesignTemplateEntity();
		input.setId("template");
		input.setKind("ppt");
		input.setName("模板");
		input.setStyle("风格");
		input.setGuide("指南");
		input.setCategory("PPT");
		input.setEnabled(true);
		input.setSortOrder(999);
		input.setCreateBy("client");
		doReturn(input).when(service).getById("template");
		doReturn(true).when(service).updateById(any(AiDesignTemplateEntity.class));
		List<String> covers = List.of("https://example.com/cover.png", "http://localhost:8888/cover.png",
				"https://[::1]:65535/cover.png", "https://example.com/封面.png?size=100#preview");
		for (String cover : covers) {
			input.setCover(cover);
			assertThat(service.saveDefinition(input, true)).isTrue();
		}
		ArgumentCaptor<AiDesignTemplateEntity> saved = ArgumentCaptor.forClass(AiDesignTemplateEntity.class);
		verify(service, times(covers.size())).updateById(saved.capture());
		assertThat(saved.getAllValues()).extracting(AiDesignTemplateEntity::getCover).containsExactlyElementsOf(covers);
		assertThat(saved.getAllValues()).allSatisfy(row -> {
			assertThat(row.getSortOrder()).isNull();
			assertThat(row.getCreateBy()).isNull();
		});
	}

	@Test
	void rejectsInvalidCoverBeforeAnyDatabaseAccess() {
		AiDesignTemplateService service = spy(new AiDesignTemplateService());
		for (String cover : List.of("https://example.com:bad/", "https://example.com:65536/", "https://example.com:-2/",
				"https://example.com:-1/", "https:///cover.png", "https://", "ftp://example.com/cover.png")) {
			AiDesignTemplateEntity input = new AiDesignTemplateEntity();
			input.setCover(cover);
			assertThatThrownBy(() -> service.saveDefinition(input, false)).isInstanceOf(CheckedException.class)
				.hasMessage("请输入合法的 HTTP(S) 封面地址");
		}
		verify(service, never()).save(any(AiDesignTemplateEntity.class));
		verify(service, never()).updateById(any(AiDesignTemplateEntity.class));
		verify(service, never()).lambdaQuery();
	}

}
