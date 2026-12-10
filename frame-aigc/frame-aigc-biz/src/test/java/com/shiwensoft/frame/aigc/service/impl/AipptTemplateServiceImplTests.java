package com.shiwensoft.frame.aigc.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.aigc.entity.AipptTemplateEntity;
import com.shiwensoft.frame.aigc.enums.AipptPageTypeEnum;
import com.shiwensoft.frame.aigc.mapper.AipptTemplateMapper;
import com.shiwensoft.frame.aigc.support.exception.AipptNotFoundException;
import com.shiwensoft.frame.aigc.vo.AipptTemplateLayoutVO;
import com.shiwensoft.frame.aigc.vo.AipptTemplateManifestVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AipptTemplateServiceImplTests {

	@Mock
	private AipptTemplateMapper mapper;

	private ObjectMapper objectMapper;

	private AipptTemplateServiceImpl service;

	@BeforeEach
	void setUp() {
		objectMapper = new ObjectMapper();
		service = new AipptTemplateServiceImpl(mapper, objectMapper);
	}

	@Test
	void listsOnlyCompleteEnabledTemplates() throws Exception {
		AipptTemplateEntity complete = template(1L, 1);
		AipptTemplateEntity incomplete = template(2L, 2);
		incomplete.setFileUrl(null);
		when(mapper.selectList(any())).thenReturn(List.of(incomplete, complete));

		var result = service.listEnabled();

		assertThat(result).hasSize(1);
		assertThat(result.get(0).getId()).isEqualTo(1L);
		assertThat(result.get(0).getManifest()).isNotNull();
		assertThat(result.get(0).getManifest().getLayouts()).hasSize(9);
	}

	@Test
	void getsCompleteEnabledTemplate() throws Exception {
		when(mapper.selectOne(any())).thenReturn(template(1L, 1));

		var result = service.getEnabled(1L);

		assertThat(result.getId()).isEqualTo(1L);
		assertThat(result.getFileUrl()).isEqualTo("/knowledge/aippt/templates/ppt-template-business.json");
	}

	@Test
	void rejectsMissingOrIncompleteTemplate() throws Exception {
		AipptTemplateEntity incomplete = template(1L, 1);
		incomplete.setManifestJson("{}");
		when(mapper.selectOne(any())).thenReturn(incomplete);

		assertThatThrownBy(() -> service.getEnabled(1L))
			.isInstanceOf(AipptNotFoundException.class)
			.hasMessage("演示文稿模板不存在或未启用");
	}

	private AipptTemplateEntity template(Long id, int sortOrder) throws Exception {
		AipptTemplateEntity entity = new AipptTemplateEntity();
		entity.setId(id);
		entity.setName("商务蓝");
		entity.setCode("business");
		entity.setStatus("1");
		entity.setBuiltIn("1");
		entity.setTemplateVersion(3);
		entity.setSortOrder(sortOrder);
		entity.setDelFlag("0");
		entity.setFileUrl("/knowledge/aippt/templates/ppt-template-business.json");
		entity.setChecksum("a".repeat(64));
		entity.setManifestJson(objectMapper.writeValueAsString(manifest()));
		entity.setLayoutCount(9);
		return entity;
	}

	private AipptTemplateManifestVO manifest() {
		List<AipptTemplateLayoutVO> layouts = new ArrayList<>();
		for (int index = 1; index <= 9; index++) {
			layouts.add(new AipptTemplateLayoutVO("slide-" + index, AipptPageTypeEnum.CONTENT,
					index == 9 ? 0 : Math.min(index, 4), index == 9 ? "VISUAL" : "TEXT"));
		}
		return new AipptTemplateManifestVO(2, layouts);
	}

}
