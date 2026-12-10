package com.shiwensoft.frame.aigc.service;

import com.shiwensoft.frame.aigc.support.expert.AiExpertService;

import com.shiwensoft.frame.aigc.support.design.AiDesignTemplateService;

import com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper;
import com.shiwensoft.frame.aigc.dto.AiResourceSortDTO;
import com.shiwensoft.frame.aigc.entity.AiDesignTemplateEntity;
import com.shiwensoft.frame.aigc.entity.AiExpertEntity;
import com.shiwensoft.frame.common.core.exception.CheckedException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import java.util.List;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class AiResourceSortTests {

	@Test
	void storesCompleteOrderWithoutOverwritingResourceContents() {
		AiExpertService experts = experts();
		assertThat(experts.sortResources(request("team", List.of("b", "a")))).isTrue();
		ArgumentCaptor<AiExpertEntity> expertRows = ArgumentCaptor.forClass(AiExpertEntity.class);
		verify(experts, times(2)).updateById(expertRows.capture());
		assertThat(expertRows.getAllValues()).extracting(AiExpertEntity::getExpertId).containsExactly("b", "a");
		assertThat(expertRows.getAllValues()).extracting(AiExpertEntity::getSortOrder).containsExactly(0, 10);
		assertThat(expertRows.getAllValues()).allSatisfy(row -> assertThat(row.getPrompt()).isNull());

		AiDesignTemplateService templates = templates();
		assertThat(templates.sortResources(request("ppt", List.of("b", "a")))).isTrue();
		ArgumentCaptor<AiDesignTemplateEntity> templateRows = ArgumentCaptor.forClass(AiDesignTemplateEntity.class);
		verify(templates, times(2)).updateById(templateRows.capture());
		assertThat(templateRows.getAllValues()).extracting(AiDesignTemplateEntity::getId).containsExactly("b", "a");
		assertThat(templateRows.getAllValues()).extracting(AiDesignTemplateEntity::getSortOrder).containsExactly(0, 10);
		assertThat(templateRows.getAllValues()).allSatisfy(row -> assertThat(row.getGuide()).isNull());
	}

	@Test
	void rejectsDuplicateMissingAndForeignIdsBeforeAnyWrite() {
		AiExpertService experts = experts();
		AiDesignTemplateService templates = templates();
		for (List<String> ids : List.of(List.of("a", "a"), List.of("a"), List.of("a", "foreign"))) {
			assertThatThrownBy(() -> experts.sortResources(request("team", ids))).isInstanceOf(CheckedException.class);
			assertThatThrownBy(() -> templates.sortResources(request("poster", ids)))
				.isInstanceOf(CheckedException.class);
		}
		assertThatThrownBy(() -> experts.sortResources(request("ppt", List.of("a", "b"))))
			.isInstanceOf(CheckedException.class);
		assertThatThrownBy(() -> templates.sortResources(request("team", List.of("a", "b"))))
			.isInstanceOf(CheckedException.class);
		verify(experts, never()).updateById(any(AiExpertEntity.class));
		verify(templates, never()).updateById(any(AiDesignTemplateEntity.class));
	}

	@SuppressWarnings("unchecked")
	private AiExpertService experts() {
		AiExpertService service = spy(new AiExpertService(mock(AiSkillsService.class)));
		LambdaQueryChainWrapper<AiExpertEntity> query = mock(LambdaQueryChainWrapper.class, RETURNS_SELF);
		doReturn(query).when(service).lambdaQuery();
		doReturn(query).when(query).eq(any(), any());
		doReturn(query).when(query).orderByAsc(any(com.baomidou.mybatisplus.core.toolkit.support.SFunction.class));
		doReturn(query).when(query).last(anyString());
		AiExpertEntity a = new AiExpertEntity();
		a.setExpertId("a");
		AiExpertEntity b = new AiExpertEntity();
		b.setExpertId("b");
		when(query.list()).thenReturn(List.of(a, b));
		doReturn(true).when(service).updateById(any(AiExpertEntity.class));
		return service;
	}

	@SuppressWarnings("unchecked")
	private AiDesignTemplateService templates() {
		AiDesignTemplateService service = spy(new AiDesignTemplateService());
		LambdaQueryChainWrapper<AiDesignTemplateEntity> query = mock(LambdaQueryChainWrapper.class, RETURNS_SELF);
		doReturn(query).when(service).lambdaQuery();
		doReturn(query).when(query).eq(any(), any());
		doReturn(query).when(query).orderByAsc(any(com.baomidou.mybatisplus.core.toolkit.support.SFunction.class));
		doReturn(query).when(query).last(anyString());
		AiDesignTemplateEntity a = new AiDesignTemplateEntity();
		a.setId("a");
		AiDesignTemplateEntity b = new AiDesignTemplateEntity();
		b.setId("b");
		when(query.list()).thenReturn(List.of(a, b));
		doReturn(true).when(service).updateById(any(AiDesignTemplateEntity.class));
		return service;
	}

	private AiResourceSortDTO request(String kind, List<String> ids) {
		AiResourceSortDTO request = new AiResourceSortDTO();
		request.setKind(kind);
		request.setIds(ids);
		return request;
	}

}
