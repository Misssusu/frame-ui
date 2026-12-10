package com.shiwensoft.frame.aigc.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.aigc.constant.ModelProviderFormatEnums;
import com.shiwensoft.frame.aigc.constant.PromptCodeConstants;
import com.shiwensoft.frame.aigc.dto.AipptOutlineGenerateDTO;
import com.shiwensoft.frame.aigc.dto.AipptSlidesGenerateDTO;
import com.shiwensoft.frame.aigc.enums.AipptContentStyleEnum;
import com.shiwensoft.frame.aigc.enums.AipptSseEventType;
import com.shiwensoft.frame.aigc.service.AipptProjectService;
import com.shiwensoft.frame.aigc.service.AipptTemplateService;
import com.shiwensoft.frame.aigc.support.aippt.AipptOutlineParser;
import com.shiwensoft.frame.aigc.support.aippt.AipptSlideComposer;
import com.shiwensoft.frame.aigc.support.aippt.AipptSlidesGenerationContext;
import com.shiwensoft.frame.aigc.support.aippt.AipptSlidesParser;
import com.shiwensoft.frame.aigc.support.aippt.AipptSlidesValidator;
import com.shiwensoft.frame.aigc.support.aippt.AipptStructuredOutlineParser;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.structured.StructuredOutputRequestBuilder;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import com.shiwensoft.frame.aigc.vo.AipptOutlineDoneVO;
import com.shiwensoft.frame.aigc.vo.AipptOutlinePageVO;
import com.shiwensoft.frame.aigc.vo.AipptOutlineSectionVO;
import com.shiwensoft.frame.aigc.vo.AipptOutlineVO;
import com.shiwensoft.frame.aigc.vo.AipptProjectVO;
import com.shiwensoft.frame.aigc.vo.AipptSseEvent;
import com.shiwensoft.frame.aigc.vo.AipptTemplateVO;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import org.apache.commons.lang3.tuple.Triple;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AipptGenerateServiceImplTests {

	@Mock
	private ModelProvider modelProvider;

	@Mock
	private PromptBuilder promptBuilder;

	@Mock
	private AipptProjectService projectService;

	@Mock
	private AipptTemplateService templateService;

	@Mock
	private ChatModel chatModel;

	private AipptGenerateServiceImpl service;

	@BeforeEach
	void setUp() {
		ObjectMapper objectMapper = new ObjectMapper();
		AipptOutlineParser outlineParser = new AipptOutlineParser();
		service = new AipptGenerateServiceImpl(modelProvider, promptBuilder,
				new AipptStructuredOutlineParser(objectMapper, outlineParser), new AipptSlidesParser(objectMapper),
				new AipptSlidesValidator(), new AipptSlideComposer(), projectService, templateService, objectMapper,
				new StructuredOutputRequestBuilder(promptBuilder, objectMapper));
		SecurityContextHolder.getContext()
			.setAuthentication(new UsernamePasswordAuthenticationToken("admin", "N/A", List.of()));
	}

	@Test
	void outlineUsesNativeSchemaAndReturnsOnlyDoneEvent() {
		AipptOutlineGenerateDTO dto = outlineDto();
		when(promptBuilder.doRender(eq(PromptCodeConstants.AIPPT_OUTLINE), any())).thenReturn("生成结构化大纲");
		when(modelProvider.getAiJSONAssistant("model-a")).thenReturn(Triple.of(chatModel, null,
				ModelProviderFormatEnums.OPENAI.getFormat()));
		when(chatModel.chat(any(ChatRequest.class))).thenReturn(response(outlineJson(8)));

		List<ServerSentEvent<AipptSseEvent<?>>> events = service.generateOutline(dto).collectList().block();

		assertThat(events).hasSize(1);
		assertThat(events.get(0).data().type()).isEqualTo(AipptSseEventType.OUTLINE_DONE);
		assertThat(((AipptOutlineDoneVO) events.get(0).data().data()).outlineText())
			.contains("## 第一章", "### 页面8", "- 要点8");
		ArgumentCaptor<ChatRequest> request = ArgumentCaptor.forClass(ChatRequest.class);
		verify(chatModel).chat(request.capture());
		assertThat(request.getValue().responseFormat().jsonSchema().name()).isEqualTo("AipptOutline");
		verify(promptBuilder).doRender(eq(PromptCodeConstants.AIPPT_OUTLINE),
				argThat(variables -> Integer.valueOf(8).equals(variables.get("contentPageCount"))));
		verify(projectService, never()).saveOutlineDraft(any(), any());
	}

	@Test
	void outlineRepairsWrappedJsonBeforeBusinessValidation() {
		AipptOutlineGenerateDTO dto = outlineDto();
		when(promptBuilder.doRender(eq(PromptCodeConstants.AIPPT_OUTLINE), any())).thenReturn("生成结构化大纲");
		when(modelProvider.getAiJSONAssistant("model-a")).thenReturn(Triple.of(chatModel, null,
				ModelProviderFormatEnums.OPENAI.getFormat()));
		when(chatModel.chat(any(ChatRequest.class)))
			.thenReturn(response("```json\n" + outlineJson(8) + "\n```"));

		List<ServerSentEvent<AipptSseEvent<?>>> events = service.generateOutline(dto).collectList().block();

		assertThat(events).extracting(event -> event.data().type())
			.containsExactly(AipptSseEventType.OUTLINE_DONE);
	}

	@Test
	void outlinePageCountDifferenceDoesNotBlockGeneration() {
		AipptOutlineGenerateDTO dto = outlineDto();
		when(promptBuilder.doRender(eq(PromptCodeConstants.AIPPT_OUTLINE), any())).thenReturn("生成结构化大纲");
		when(modelProvider.getAiJSONAssistant("model-a")).thenReturn(Triple.of(chatModel, null,
				ModelProviderFormatEnums.OPENAI.getFormat()));
		when(chatModel.chat(any(ChatRequest.class))).thenReturn(response(outlineJson(1)));

		List<ServerSentEvent<AipptSseEvent<?>>> events = service.generateOutline(dto).collectList().block();

		assertThat(events).extracting(event -> event.data().type())
			.containsExactly(AipptSseEventType.OUTLINE_DONE);
		assertThat(((AipptOutlineDoneVO) events.get(0).data().data()).outlineText())
			.contains("### 页面1")
			.doesNotContain("### 页面2");
		verify(projectService, never()).saveOutlineDraft(any(), any());
	}

	@Test
	void slidesUseSynchronousStructuredOutputAndKeepSseBusinessEvents() {
		AipptOutlineVO outline = singlePageOutline();
		AipptSlidesGenerateDTO dto = slidesDto(outline);
		AipptSlidesGenerationContext context = slidesContext(outline);
		AipptTemplateVO template = new AipptTemplateVO();
		template.setId(20L);
		template.setTemplateVersion(3);
		AipptProjectVO committed = new AipptProjectVO();
		committed.setId(10L);
		committed.setTemplateId(20L);
		committed.setTemplateVersion(3);
		when(templateService.getEnabled(20L)).thenReturn(template);
		when(projectService.validateSlidesGeneration(10L, "model-a", 20L, 3, outline)).thenReturn(context);
		when(promptBuilder.doRender(eq(PromptCodeConstants.AIPPT_SLIDES), any()))
			.thenReturn("生成单个内容页");
		when(modelProvider.getAiJSONAssistant("model-a")).thenReturn(Triple.of(chatModel, null,
				ModelProviderFormatEnums.OPENAI.getFormat()));
		when(chatModel.chat(any(ChatRequest.class))).thenReturn(response("""
				{"items":[{"title":"核心目标","text":"完成年度交付"}],
				"visual":{"kind":"TEXT","reason":"文字已经足够清晰","data":null}}
				"""));
		when(projectService.commitSlidesGeneration(eq(context), any())).thenReturn(committed);

		List<ServerSentEvent<AipptSseEvent<?>>> events = service.generateSlides(dto).collectList().block();

		assertThat(events).extracting(event -> event.data().type())
			.containsExactly(AipptSseEventType.CONTENT_PAGE_READY, AipptSseEventType.SLIDE_READY,
					AipptSseEventType.SLIDE_READY, AipptSseEventType.SLIDE_READY,
					AipptSseEventType.SLIDE_READY, AipptSseEventType.SLIDE_READY,
					AipptSseEventType.GENERATION_DONE);
		assertThat(events).noneMatch(event -> event.data().type() == AipptSseEventType.SLIDES_CHUNK);
		verify(chatModel).chat(any(ChatRequest.class));
		verify(projectService).commitSlidesGeneration(eq(context), any());
	}

	@Test
	void invalidStructuredSlideReturnsErrorWithoutFallbackOrCommit() {
		AipptOutlineVO outline = singlePageOutline();
		AipptSlidesGenerateDTO dto = slidesDto(outline);
		AipptSlidesGenerationContext context = slidesContext(outline);
		AipptTemplateVO template = new AipptTemplateVO();
		template.setId(20L);
		template.setTemplateVersion(3);
		when(templateService.getEnabled(20L)).thenReturn(template);
		when(projectService.validateSlidesGeneration(10L, "model-a", 20L, 3, outline)).thenReturn(context);
		when(promptBuilder.doRender(eq(PromptCodeConstants.AIPPT_SLIDES), any()))
			.thenReturn("生成单个内容页");
		when(modelProvider.getAiJSONAssistant("model-a")).thenReturn(Triple.of(chatModel, null,
				ModelProviderFormatEnums.OPENAI.getFormat()));
		when(chatModel.chat(any(ChatRequest.class))).thenReturn(response("""
				{"items":[{"title":"","text":"正文"}],
				 "visual":{"kind":"TEXT","reason":"文字已经足够清晰","data":null}}
				"""));

		List<ServerSentEvent<AipptSseEvent<?>>> events = service.generateSlides(dto).collectList().block();

		assertThat(events).extracting(event -> event.data().type()).containsExactly(AipptSseEventType.ERROR);
		verify(projectService, never()).commitSlidesGeneration(any(), any());
	}

	private AipptOutlineGenerateDTO outlineDto() {
		AipptOutlineGenerateDTO dto = new AipptOutlineGenerateDTO();
		dto.setTitle("年度计划");
		dto.setCoverSubtitle("经营复盘");
		dto.setEndText("谢谢");
		dto.setSupplement("经营数据");
		dto.setLanguage("zh-CN");
		dto.setContentStyle(AipptContentStyleEnum.WORKPLACE);
		dto.setContentPageCount(8);
		dto.setModelName("model-a");
		return dto;
	}

	private AipptSlidesGenerateDTO slidesDto(AipptOutlineVO outline) {
		AipptSlidesGenerateDTO dto = new AipptSlidesGenerateDTO();
		dto.setProjectId(10L);
		dto.setOutline(outline);
		dto.setTemplateId(20L);
		dto.setTemplateVersion(3);
		dto.setModelName("model-a");
		return dto;
	}

	private AipptOutlineVO singlePageOutline() {
		AipptOutlinePageVO page = new AipptOutlinePageVO();
		page.setId("page-1");
		page.setTitle("年度交付");
		page.setPoints(List.of("完成年度交付"));
		AipptOutlineSectionVO section = new AipptOutlineSectionVO();
		section.setId("section-1");
		section.setTitle("年度计划");
		section.setDescription("年度计划说明");
		section.setPages(List.of(page));
		AipptOutlineVO outline = new AipptOutlineVO();
		outline.setTitle("年度计划");
		outline.setCoverSubtitle("经营复盘");
		outline.setEndText("谢谢");
		outline.setSections(List.of(section));
		return outline;
	}

	private AipptSlidesGenerationContext slidesContext(AipptOutlineVO outline) {
		return new AipptSlidesGenerationContext(10L, "model-a", "zh-CN",
				AipptContentStyleEnum.WORKPLACE, 1, 20L, 3, outline, "## 年度计划", "{}", null, null);
	}

	private String outlineJson(int pages) {
		StringBuilder result = new StringBuilder("""
				{"sections":[{"title":"第一章","description":"章节简介","pages":[
				""");
		for (int index = 1; index <= pages; index++) {
			if (index > 1) {
				result.append(',');
			}
			result.append("""
					{"title":"页面%d","points":["要点%d"]}
					""".formatted(index, index));
		}
		return result.append("]}]}").toString();
	}

	private ChatResponse response(String text) {
		return ChatResponse.builder().aiMessage(AiMessage.from(text)).build();
	}

}
