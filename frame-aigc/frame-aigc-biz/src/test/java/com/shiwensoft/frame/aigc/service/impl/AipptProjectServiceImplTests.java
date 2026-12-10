package com.shiwensoft.frame.aigc.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.aigc.dto.AipptOutlineTextApplyDTO;
import com.shiwensoft.frame.aigc.dto.AipptVisualRegenerateDTO;
import com.shiwensoft.frame.aigc.entity.AipptProjectEntity;
import com.shiwensoft.frame.aigc.entity.AipptTemplateEntity;
import com.shiwensoft.frame.aigc.enums.AipptContentStyleEnum;
import com.shiwensoft.frame.aigc.enums.AipptProjectStatusEnum;
import com.shiwensoft.frame.aigc.enums.AipptVisualKindEnum;
import com.shiwensoft.frame.aigc.support.exception.AipptBadRequestException;
import com.shiwensoft.frame.aigc.support.exception.AipptDataException;
import com.shiwensoft.frame.aigc.support.exception.AipptNotFoundException;
import com.shiwensoft.frame.aigc.support.exception.AipptStateConflictException;
import com.shiwensoft.frame.aigc.mapper.AipptProjectMapper;
import com.shiwensoft.frame.aigc.mapper.AipptTemplateMapper;
import com.shiwensoft.frame.aigc.support.aippt.AipptAccessContext;
import com.shiwensoft.frame.aigc.support.aippt.AipptDocumentFileStore;
import com.shiwensoft.frame.aigc.support.aippt.AipptOutlineDraftCommand;
import com.shiwensoft.frame.aigc.support.aippt.AipptOutlineParser;
import com.shiwensoft.frame.aigc.support.aippt.AipptResourceValidator;
import com.shiwensoft.frame.aigc.support.aippt.AipptSlidesGenerationContext;
import com.shiwensoft.frame.aigc.support.aippt.AipptSlidesValidator;
import com.shiwensoft.frame.aigc.support.aippt.AipptVisualRegenerationContext;
import com.shiwensoft.frame.aigc.vo.AipptOutlineVO;
import com.shiwensoft.frame.aigc.vo.AipptProjectVO;
import com.shiwensoft.frame.admin.api.feign.RemoteDeptService;
import jakarta.validation.Validation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AipptProjectServiceImplTests {

	@Mock
	private AipptProjectMapper mapper;

	@Mock(lenient = true)
	private AipptTemplateMapper templateMapper;

	@Mock(lenient = true)
	private AipptAccessContext accessContext;

	@Mock(lenient = true)
	private RemoteDeptService remoteDeptService;

	@Mock(lenient = true)
	private AipptDocumentFileStore documentFileStore;

	private AipptProjectServiceImpl service;

	@BeforeEach
	void setUp() {
		service = new AipptProjectServiceImpl(mapper, templateMapper, new ObjectMapper(),
				Validation.buildDefaultValidatorFactory().getValidator(), accessContext, remoteDeptService,
				new AipptResourceValidator(), new AipptOutlineParser(), new AipptSlidesValidator(), documentFileStore);
		when(accessContext.tenantId()).thenReturn(1L);
		when(accessContext.userId()).thenReturn(2L);
		lenient().when(accessContext.deptId()).thenReturn(20L);
		lenient().when(accessContext.username()).thenReturn("tester");
		lenient().when(mapper.selectInScope(any(), any(), any())).thenReturn(project(100L, 2L, 0));
		lenient().when(templateMapper.selectEnabledVersion(any(), any())).thenReturn(enabledTemplate(10L, 1));
	}

	@Test
	void projectPagePassesFiltersAndDataScopeToMapper() {
		Page<AipptProjectEntity> mapperPage = new Page<>(1, 12);
		mapperPage.setRecords(List.of(project(100L, 9L, 0)));
		when(mapper.selectProjectPage(any(), eq("复盘"), eq(AipptProjectStatusEnum.DRAFT), eq(1L), any()))
			.thenReturn(mapperPage);

		var result = service.page(new Page<>(1, 12), " 复盘 ", AipptProjectStatusEnum.DRAFT);

		assertThat(result.getRecords()).hasSize(1);
		verify(mapper).selectProjectPage(any(), eq("复盘"), eq(AipptProjectStatusEnum.DRAFT), eq(1L), any());
	}

	@Test
	void projectInDataScopeCanBeReadAndDeleted() {
		when(mapper.selectInScope(any(), any(), any())).thenReturn(project(100L, 9L, 3));
		when(mapper.logicalDelete(100L, 1L)).thenReturn(1);

		assertThat(service.get(100L).getOwnerId()).isEqualTo(9L);
		service.remove(100L);

		verify(mapper).logicalDelete(100L, 1L);
	}

	@Test
	void missingOrMalformedStoredProjectIsRejected() {
		when(mapper.selectInScope(any(), any(), any())).thenReturn(null);
		assertThatThrownBy(() -> service.get(100L)).isInstanceOf(AipptNotFoundException.class);

		AipptProjectEntity malformed = project(100L, 2L, 0);
		malformed.setOutlineContent("{invalid-json}");
		when(mapper.selectInScope(any(), any(), any())).thenReturn(malformed);
		assertThatThrownBy(() -> service.get(100L)).isInstanceOf(AipptDataException.class)
			.hasMessageContaining("项目大纲数据格式无效");
	}

	@Test
	void copyCreatesIndependentDraft() {
		AipptProjectEntity source = project(100L, 2L, 3);
		source.setSlidesContent(validSlides());
		source.setCoverUrl("https://example.com/cover.png");
		when(mapper.selectInScope(any(), any(), any())).thenReturn(source);
		AtomicLong id = new AtomicLong(200L);
		when(mapper.insert(any(AipptProjectEntity.class))).thenAnswer(invocation -> {
			AipptProjectEntity inserted = invocation.getArgument(0);
			inserted.setId(id.get());
			return 1;
		});

		AipptProjectVO copy = service.copy(100L);

		ArgumentCaptor<AipptProjectEntity> captor = ArgumentCaptor.forClass(AipptProjectEntity.class);
		verify(mapper).insert(captor.capture());
		assertThat(copy.getId()).isEqualTo(200L);
		assertThat(captor.getValue().getStatus()).isEqualTo(AipptProjectStatusEnum.DRAFT);
		assertThat(captor.getValue().getDocumentKey()).isNull();
	}

	@Test
	void editableCopyDuplicatesPptxWithANewDocumentKey() {
		AipptProjectEntity source = project(100L, 2L, 3);
		source.setStatus(AipptProjectStatusEnum.EDITABLE);
		source.setSlidesContent(validSlides());
		source.setDocumentUrl("/files/source.pptx");
		source.setDocumentKey("source-key");
		when(mapper.selectInScope(any(), any(), any())).thenReturn(source);
		when(documentFileStore.read("/files/source.pptx")).thenReturn(new byte[] { 1, 2, 3 });
		when(documentFileStore.upload(eq(100L), any(), any())).thenReturn("/files/copy.pptx");

		service.copy(100L);

		ArgumentCaptor<AipptProjectEntity> captor = ArgumentCaptor.forClass(AipptProjectEntity.class);
		verify(mapper).insert(captor.capture());
		assertThat(captor.getValue().getDocumentUrl()).isEqualTo("/files/copy.pptx");
		assertThat(captor.getValue().getDocumentKey()).isNotEqualTo("source-key");
	}

	@Test
	void outlineTextIsParsedBeforeDraftPersistence() {
		AipptProjectEntity current = project(100L, 2L, 4);
		current.setTemplateId(10L);
		current.setTemplateVersion(1);
		current.setSlidesContent(validSlides());
		current.setDocumentUrl("/files/stale.pptx");
		current.setDocumentKey("stale-key");
		when(mapper.selectCurrentInTenantForUpdate(100L, 1L)).thenReturn(current);
		when(mapper.updateOutlineDraft(any(), eq(100L), eq(1L))).thenReturn(1);
		AipptOutlineTextApplyDTO dto = new AipptOutlineTextApplyDTO();
		dto.setTitle("年度计划");
		dto.setEndText("感谢观看");
		dto.setLanguage("zh-CN");
		dto.setContentStyle(AipptContentStyleEnum.GENERAL);
		dto.setContentPageCount(5);
		dto.setModelName("model-a");
		dto.setOutlineText("## 第一章\n### 第一页\n- 要点");

		AipptProjectVO result = service.applyOutlineText(100L, dto);

		assertThat(result.getId()).isEqualTo(100L);
		assertThat(result.getTemplateId()).isNull();
		assertThat(result.getTemplateVersion()).isNull();
		assertThat(result.getSlidesContent()).isNull();
		assertThat(result.getDocumentUrl()).isNull();
		assertThat(result.getDocumentKey()).isNull();
		verify(mapper).updateOutlineDraft(any(), eq(100L), eq(1L));
	}

	@Test
	void editableOrOutOfScopeProjectCannotRegenerateOutline() throws Exception {
		AipptOutlineDraftCommand command = AipptOutlineDraftCommand.builder()
			.outline(new ObjectMapper().readValue(validOutline(), AipptOutlineVO.class))
			.build();
		AipptProjectEntity editable = project(100L, 2L, 1);
		editable.setStatus(AipptProjectStatusEnum.EDITABLE);
		when(mapper.selectCurrentInTenantForUpdate(100L, 1L)).thenReturn(editable);
		assertThatThrownBy(() -> service.saveOutlineDraft(100L, command)).isInstanceOf(AipptStateConflictException.class);

		when(mapper.selectInScope(eq(101L), eq(1L), any())).thenReturn(null);
		assertThatThrownBy(() -> service.saveOutlineDraft(101L, command)).isInstanceOf(AipptNotFoundException.class);
		verify(mapper, never()).updateOutlineDraft(any(), any(), any());
	}

	@Test
	void slideSnapshotIsCommittedOnlyAfterValidation() throws Exception {
		AipptProjectEntity current = project(100L, 2L, 0);
		current.setModelName("model-a");
		current.setContentPageCount(5);
		when(mapper.selectCurrentInTenantForUpdate(100L, 1L)).thenReturn(current, current);
		when(mapper.commitSlidesGeneration(any(), eq(100L), eq(1L))).thenReturn(1);
		AipptOutlineVO outline = new ObjectMapper().readValue(validOutline(), AipptOutlineVO.class);

		AipptSlidesGenerationContext context = service.validateSlidesGeneration(100L, "model-a", 10L, 1, outline);
		verify(mapper, never()).commitSlidesGeneration(any(), any(), any());
		AipptProjectVO result = service.commitSlidesGeneration(context, List.of());

		assertThat(result.getTemplateId()).isEqualTo(10L);
		verify(mapper).commitSlidesGeneration(any(), eq(100L), eq(1L));
	}

	@Test
	void slideValidationRejectsModelMismatch() throws Exception {
		AipptProjectEntity current = project(100L, 2L, 0);
		current.setModelName("model-a");
		current.setContentPageCount(5);
		when(mapper.selectCurrentInTenantForUpdate(100L, 1L)).thenReturn(current);
		AipptOutlineVO outline = new ObjectMapper().readValue(validOutline(), AipptOutlineVO.class);

		assertThatThrownBy(() -> service.validateSlidesGeneration(100L, "model-b", 10L, 1, outline))
			.isInstanceOf(AipptBadRequestException.class);
	}

	@Test
	void visualRegenerationEvidenceExcludesPreviouslyGeneratedPageItems() {
		AipptProjectEntity current = project(100L, 2L, 0);
		current.setModelName("model-a");
		current.setLanguage("zh-CN");
		current.setContentStyle(AipptContentStyleEnum.GENERAL);
		current.setSupplement("原始补充说明只有完成目标");
		current.setSlidesContent(validSlides());
		when(mapper.selectInScope(any(), any(), any())).thenReturn(current);
		when(mapper.selectCurrentInTenantForUpdate(100L, 1L)).thenReturn(current);

		AipptVisualRegenerationContext context = service.validateVisualRegeneration(100L, visualRegenerateDto());

		assertThat(context.evidenceSource()).contains("完成目标", "原始补充说明只有完成目标");
		assertThat(context.evidenceSource()).doesNotContain("模型声称收入增长99%", "幻觉指标");
	}

	@Test
	void structurallyInvalidRegeneratedVisualIsRejectedWithoutCommittingThePage() throws Exception {
		AipptProjectEntity current = project(100L, 2L, 0);
		current.setModelName("model-a");
		current.setLanguage("zh-CN");
		current.setContentStyle(AipptContentStyleEnum.GENERAL);
		current.setSlidesContent(validSlides());
		when(mapper.selectInScope(any(), any(), any())).thenReturn(current);
		when(mapper.selectCurrentInTenantForUpdate(100L, 1L)).thenReturn(current);
		AipptVisualRegenerationContext context = service.validateVisualRegeneration(100L, visualRegenerateDto());
		String generatedJson = """
				{"index":4,"type":"CONTENT","title":"总结","items":[{"title":"指标","text":"收入增长"}],
				 "visual":{"kind":"TREND","reason":"展示趋势","reviewStatus":"NOT_REQUIRED","data":{
				   "categories":[],
				   "series":[{"name":"增长率","values":[99,88],"sourceRefs":["第一项","第二项"]}]}}}
				""";

		assertThatThrownBy(() -> service.commitVisualRegeneration(context,
				new ObjectMapper().readValue(generatedJson, com.shiwensoft.frame.aigc.vo.AipptSlideVO.class)))
			.isInstanceOf(AipptBadRequestException.class);
		verify(mapper, never()).updateVisualReview(any(), any(), any(), any(), any());
	}

	private AipptProjectEntity project(Long id, Long ownerId, int version) {
		AipptProjectEntity entity = new AipptProjectEntity();
		entity.setId(id);
		entity.setTenantId(1L);
		entity.setOwnerId(ownerId);
		entity.setTitle("季度复盘");
		entity.setStatus(AipptProjectStatusEnum.DRAFT);
		entity.setOutlineContent(validOutline());
		entity.setProjectVersion(version);
		entity.setDelFlag("0");
		return entity;
	}

	private AipptTemplateEntity enabledTemplate(Long id, int version) {
		AipptTemplateEntity entity = new AipptTemplateEntity();
		entity.setId(id);
		entity.setTemplateVersion(version);
		entity.setStatus("1");
		entity.setDelFlag("0");
		return entity;
	}

	private String validSlides() {
		return """
				[{"index":1,"type":"COVER","title":"季度复盘","text":"季度复盘"},
				 {"index":2,"type":"CONTENTS","title":"目录","items":[{"title":"成果","text":"成果"}]},
				 {"index":3,"type":"TRANSITION","title":"成果","text":"成果"},
				 {"index":4,"type":"CONTENT","title":"总结","items":[{"title":"幻觉指标","text":"模型声称收入增长99%"}],
				  "visual":{"kind":"TEXT","reason":"纯文字更适合当前内容","reviewStatus":"NOT_REQUIRED"}},
				 {"index":5,"type":"END","title":"感谢观看"}]
				""";
	}

	private AipptVisualRegenerateDTO visualRegenerateDto() {
		AipptVisualRegenerateDTO dto = new AipptVisualRegenerateDTO();
		dto.setProjectVersion(0);
		dto.setPageIndex(4);
		dto.setTargetKind(AipptVisualKindEnum.TREND);
		dto.setModelName("model-a");
		return dto;
	}

	private String validOutline() {
		return "{\"title\":\"季度复盘\",\"endText\":\"感谢观看\",\"sections\":[{\"id\":\"s1\",\"title\":\"成果\","
				+ "\"pages\":[{\"id\":\"p1\",\"title\":\"总结\",\"points\":[\"完成目标\"]}]}]}";
	}
}
