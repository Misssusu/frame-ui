package com.shiwensoft.frame.aigc.service.impl;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shiwensoft.frame.aigc.constant.AipptConstants;
import com.shiwensoft.frame.aigc.constant.PromptCodeConstants;
import com.shiwensoft.frame.aigc.dto.AipptOutlineGenerateDTO;
import com.shiwensoft.frame.aigc.dto.AipptSlidesGenerateDTO;
import com.shiwensoft.frame.aigc.dto.AipptVisualRegenerateDTO;
import com.shiwensoft.frame.aigc.enums.AipptSseEventType;
import com.shiwensoft.frame.aigc.enums.AipptVisualKindEnum;
import com.shiwensoft.frame.aigc.support.exception.AipptBadRequestException;
import com.shiwensoft.frame.aigc.support.exception.AipptDataException;
import com.shiwensoft.frame.aigc.support.exception.AipptNotFoundException;
import com.shiwensoft.frame.aigc.support.exception.AipptStateConflictException;
import com.shiwensoft.frame.aigc.service.AiAssistantService;
import com.shiwensoft.frame.aigc.service.AipptGenerateService;
import com.shiwensoft.frame.aigc.service.AipptProjectService;
import com.shiwensoft.frame.aigc.service.AipptTemplateService;
import com.shiwensoft.frame.aigc.support.aippt.AipptSlideComposer;
import com.shiwensoft.frame.aigc.support.aippt.AipptSlidesParser;
import com.shiwensoft.frame.aigc.support.aippt.AipptSlidesGenerationContext;
import com.shiwensoft.frame.aigc.support.aippt.AipptSlidesValidator;
import com.shiwensoft.frame.aigc.support.aippt.AipptStructuredOutlineParser;
import com.shiwensoft.frame.aigc.support.aippt.AipptStructuredOutputSchemas;
import com.shiwensoft.frame.aigc.support.aippt.AipptVisualRegenerationContext;
import com.shiwensoft.frame.aigc.support.provider.ModelProvider;
import com.shiwensoft.frame.aigc.support.structured.StructuredOutputRequestBuilder;
import com.shiwensoft.frame.aigc.support.util.PromptBuilder;
import com.shiwensoft.frame.aigc.vo.AipptContentPageProgressVO;
import com.shiwensoft.frame.aigc.vo.AipptErrorVO;
import com.shiwensoft.frame.aigc.vo.AipptGenerationDoneVO;
import com.shiwensoft.frame.aigc.vo.AipptOutlineDoneVO;
import com.shiwensoft.frame.aigc.vo.AipptOutlinePageVO;
import com.shiwensoft.frame.aigc.vo.AipptOutlineSectionVO;
import com.shiwensoft.frame.aigc.vo.AipptOutlineVO;
import com.shiwensoft.frame.aigc.vo.AipptProjectVO;
import com.shiwensoft.frame.aigc.vo.AipptSlideVO;
import com.shiwensoft.frame.aigc.vo.AipptSseEvent;
import com.shiwensoft.frame.aigc.vo.AipptTemplateVO;
import com.shiwensoft.frame.aigc.vo.AipptVisualRegenerationDoneVO;
import com.shiwensoft.frame.aigc.vo.AipptVisualPlanVO;
import com.shiwensoft.frame.common.data.tenant.TenantContextHolder;
import com.shiwensoft.frame.common.security.util.SecurityUtils;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.json.JsonSchema;
import dev.langchain4j.model.chat.response.ChatResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.tuple.Triple;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.Supplier;
import java.util.stream.IntStream;

/**
 * AI 演示文稿生成服务实现。模型调用使用同步结构化输出，接口继续通过 SSE 推送业务事件。
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AipptGenerateServiceImpl implements AipptGenerateService {

	private static final int CONTENT_PAGE_CONCURRENCY = 3;

	private final ModelProvider modelProvider;

	private final PromptBuilder promptBuilder;

	private final AipptStructuredOutlineParser structuredOutlineParser;

	private final AipptSlidesParser slidesParser;

	private final AipptSlidesValidator slidesValidator;

	private final AipptSlideComposer slideComposer;

	private final AipptProjectService projectService;

	private final AipptTemplateService templateService;

	private final ObjectMapper objectMapper;

	private final StructuredOutputRequestBuilder structuredOutputRequestBuilder;

	@Override
	public Flux<ServerSentEvent<AipptSseEvent<?>>> generateOutline(AipptOutlineGenerateDTO dto) {
		Authentication authentication = SecurityUtils.getAuthentication();
		Long tenantId = TenantContextHolder.getTenantId();
		return Flux.defer(() -> withRequestContext(authentication, tenantId,
				() -> outlineStream(dto, authentication, tenantId)))
			.onErrorResume(error -> Flux.just(errorEvent(error)));
	}

	@Override
	public Flux<ServerSentEvent<AipptSseEvent<?>>> generateSlides(AipptSlidesGenerateDTO dto) {
		Authentication authentication = SecurityUtils.getAuthentication();
		Long tenantId = TenantContextHolder.getTenantId();
		return Flux.defer(() -> withRequestContext(authentication, tenantId,
				() -> slidesStream(dto, authentication, tenantId)))
			.onErrorResume(error -> Flux.just(errorEvent(error)));
	}

	@Override
	public Mono<AipptVisualRegenerationDoneVO> regenerateVisual(AipptVisualRegenerateDTO dto) {
		Authentication authentication = SecurityUtils.getAuthentication();
		Long tenantId = TenantContextHolder.getTenantId();
		return Mono.defer(() -> {
			AipptVisualRegenerationContext context = withRequestContext(authentication, tenantId,
					() -> projectService.validateVisualRegeneration(dto.getProjectId(), dto));
			Map<String, Object> variables = new LinkedHashMap<>();
			variables.put("pageContent", visualPageContent(context.slide()));
			variables.put("targetKind", context.targetKind().name());
			variables.put("sourceMaterial", StrUtil.blankToDefault(context.evidenceSource(), "（未提供）"));
			String prompt = promptBuilder.doRender(PromptCodeConstants.AIPPT_VISUAL, variables);
			Triple<ChatModel, AiAssistantService, String> assistant = modelProvider
				.getAiJSONAssistant(context.modelName());
			ChatRequest request = structuredRequest(assistant, StrUtil.EMPTY, prompt,
					AipptStructuredOutputSchemas.VISUAL);
			Mono<AipptSlideVO> generated = Mono.fromCallable(() -> {
				String output = chatText(assistant, request, "模型未返回可视化结果");
				AipptVisualPlanVO visual = slidesParser.parseVisualOutput(output);
				AipptSlideVO slide = copySlide(context.slide());
				slide.setVisual(visual);
				if (visual.getKind() != context.targetKind() && visual.getKind() != AipptVisualKindEnum.TEXT) {
					throw new AipptBadRequestException("生成的可视化类型与用户选择不一致");
				}
				slidesValidator.validateSlide(slide);
				return slide;
			}).subscribeOn(Schedulers.boundedElastic());
			return generated.map(slide -> withRequestContext(authentication, tenantId,
					() -> projectService.commitVisualRegeneration(context, slide)));
		});
	}

	private String visualPageContent(AipptSlideVO slide) {
		try {
			Map<String, Object> page = new LinkedHashMap<>();
			page.put("index", slide.getIndex());
			page.put("type", slide.getType());
			page.put("title", slide.getTitle());
			page.put("text", slide.getText());
			page.put("items", slide.getItems());
			return objectMapper.writeValueAsString(page);
		}
		catch (com.fasterxml.jackson.core.JsonProcessingException exception) {
			throw new AipptDataException("页面内容序列化失败", exception);
		}
	}

	private AipptSlideVO copySlide(AipptSlideVO source) {
		AipptSlideVO slide = new AipptSlideVO();
		slide.setIndex(source.getIndex());
		slide.setType(source.getType());
		slide.setTitle(source.getTitle());
		slide.setText(source.getText());
		slide.setItems(source.getItems());
		return slide;
	}

	private Flux<ServerSentEvent<AipptSseEvent<?>>> outlineStream(AipptOutlineGenerateDTO dto,
			Authentication authentication, Long tenantId) {
		Map<String, Object> variables = new LinkedHashMap<>();
		variables.put("title", dto.getTitle());
		variables.put("supplement", mergeRequirements(dto.getSupplement(), dto.getRequirementFileContent()));
		variables.put("language", dto.getLanguage());
		variables.put("contentStyle", dto.getContentStyle().name());
		variables.put("contentPageCount", dto.getContentPageCount());
		String prompt = promptBuilder.doRender(PromptCodeConstants.AIPPT_OUTLINE, variables);
		Triple<ChatModel, AiAssistantService, String> assistant = modelProvider.getAiJSONAssistant(dto.getModelName());
		ChatRequest request = structuredRequest(assistant, StrUtil.EMPTY, prompt, AipptStructuredOutputSchemas.OUTLINE);
		return Mono.fromCallable(() -> {
			String output = chatText(assistant, request, "模型未返回大纲结果");
			String markdown = structuredOutlineParser.parseToMarkdown(output, dto);
			return event(AipptSseEventType.OUTLINE_DONE, new AipptOutlineDoneVO(markdown));
		}).subscribeOn(Schedulers.boundedElastic()).flux();
	}

	private String mergeRequirements(String supplement, String fileContent) {
		String manual = StrUtil.trim(supplement);
		String document = StrUtil.trim(fileContent);
		if (StrUtil.isBlank(document)) return StrUtil.nullToEmpty(manual);
		if (StrUtil.isBlank(manual)) return "【需求文件正文】\n" + document;
		return "【补充说明】\n" + manual + "\n\n【需求文件正文】\n" + document;
	}

	private ChatRequest structuredRequest(Triple<ChatModel, AiAssistantService, String> assistant,
			String systemPrompt, String userPrompt, JsonSchema schema) {
		return structuredOutputRequestBuilder.build(assistant.getRight(), systemPrompt, userPrompt, schema);
	}

	private String chatText(Triple<ChatModel, AiAssistantService, String> assistant, ChatRequest request,
			String emptyMessage) {
		ChatResponse response = assistant.getLeft().chat(request);
		if (response == null || response.aiMessage() == null || StrUtil.isBlank(response.aiMessage().text())) {
			throw new AipptBadRequestException(emptyMessage);
		}
		return response.aiMessage().text();
	}

	private <T> T withRequestContext(Authentication authentication, Long tenantId, Supplier<T> action) {
		SecurityContext previousSecurityContext = SecurityContextHolder.getContext();
		Long previousTenantId = TenantContextHolder.getTenantId();
		boolean previousTenantSkip = TenantContextHolder.getTenantSkip();
		SecurityContext generationSecurityContext = SecurityContextHolder.createEmptyContext();
		generationSecurityContext.setAuthentication(authentication);
		SecurityContextHolder.setContext(generationSecurityContext);
		TenantContextHolder.clear();
		if (tenantId != null) {
			TenantContextHolder.setTenantId(tenantId);
		}
		try {
			return action.get();
		}
		finally {
			if (previousSecurityContext.getAuthentication() == null) {
				SecurityContextHolder.clearContext();
			}
			else {
				SecurityContextHolder.setContext(previousSecurityContext);
			}
			TenantContextHolder.clear();
			if (previousTenantId != null) {
				TenantContextHolder.setTenantId(previousTenantId);
			}
			if (previousTenantSkip) {
				TenantContextHolder.setTenantSkip();
			}
		}
	}

	private Flux<ServerSentEvent<AipptSseEvent<?>>> slidesStream(AipptSlidesGenerateDTO dto,
			Authentication authentication, Long tenantId) {
		AipptTemplateVO template = templateService.getEnabled(dto.getTemplateId());
		if (!Objects.equals(dto.getTemplateVersion(), template.getTemplateVersion())) {
			throw new AipptStateConflictException("模板版本已更新，请重新选择模板");
		}
		AipptSlidesGenerationContext context = projectService.validateSlidesGeneration(dto.getProjectId(),
				dto.getModelName(), template.getId(), dto.getTemplateVersion(),
				dto.getOutline());
		String sourceMaterial = mergeRequirements(context.supplement(), context.requirementFileContent());
		Triple<ChatModel, AiAssistantService, String> assistant = modelProvider
			.getAiJSONAssistant(context.modelName());
		List<ContentPageTask> tasks = contentPageTasks(context.outline());
		AtomicReferenceArray<AipptSlideVO> generatedContentSlides = new AtomicReferenceArray<>(tasks.size());
		AtomicLong outputBytes = new AtomicLong();
		Flux<ServerSentEvent<AipptSseEvent<?>>> chunks = Flux.fromIterable(tasks)
			.flatMapSequential(task -> generateContentPage(task, tasks.size(), context, sourceMaterial, assistant,
					generatedContentSlides, outputBytes, authentication, tenantId),
					Math.max(1, Math.min(CONTENT_PAGE_CONCURRENCY, tasks.size())), 1);
		return chunks.concatWith(Flux.defer(() -> {
			List<AipptSlideVO> generated = IntStream.range(0, generatedContentSlides.length())
				.mapToObj(generatedContentSlides::get)
				.toList();
			List<AipptSlideVO> slides = slideComposer.compose(context.outline(), generated);
			List<ServerSentEvent<AipptSseEvent<?>>> tail = new ArrayList<>();
			slidesValidator.validateBatch(slides);
			AipptProjectVO committed = withRequestContext(authentication, tenantId,
					() -> projectService.commitSlidesGeneration(context, slides));
			for (AipptSlideVO slide : slides) {
				tail.add(event(AipptSseEventType.SLIDE_READY, slide));
			}
			tail.add(event(AipptSseEventType.GENERATION_DONE,
					new AipptGenerationDoneVO(committed.getId(), committed.getTemplateId(),
							committed.getTemplateVersion(), slides.size())));
			return Flux.fromIterable(tail);
		}));
	}

	private Flux<ServerSentEvent<AipptSseEvent<?>>> generateContentPage(ContentPageTask task, int total,
			AipptSlidesGenerationContext context, String sourceMaterial,
			Triple<ChatModel, AiAssistantService, String> assistant,
			AtomicReferenceArray<AipptSlideVO> generatedContentSlides, AtomicLong outputBytes,
			Authentication authentication, Long tenantId) {
		return Mono.fromCallable(() -> withRequestContext(authentication, tenantId, () -> {
			String pageOutline = pageOutline(task.section(), task.page());
			String pageEvidence = pageOutline + StrUtil.LF + sourceMaterial;
			Map<String, Object> variables = new LinkedHashMap<>();
			variables.put("outline", pageOutline);
			variables.put("pageIndex", task.index());
			variables.put("pageTitle", task.page().getTitle());
			variables.put("language", context.language());
			variables.put("contentStyle", context.contentStyle().name());
			variables.put("sourceMaterial",
					StrUtil.blankToDefault(pageEvidence, "（未提供，禁止生成数据图表）"));
			String prompt = promptBuilder.doRender(PromptCodeConstants.AIPPT_SLIDES, variables);
			ChatRequest request = structuredRequest(assistant, StrUtil.EMPTY, prompt,
					AipptStructuredOutputSchemas.CONTENT_PAGE);
			String output = chatText(assistant, request, "模型未返回内容页结果");
			if (outputBytes.addAndGet(output.getBytes(StandardCharsets.UTF_8).length)
					> AipptConstants.SLIDES_OUTPUT_MAX_BYTES) {
				throw new AipptBadRequestException("生成的幻灯片内容大小超限");
			}
			AipptSlideVO generated = slidesParser.parseContentOutput(output);
			generated.setIndex(task.index());
			generated.setTitle(task.page().getTitle());
			slidesValidator.validateSlide(generated);
			generatedContentSlides.set(task.index() - 1, generated);
			return contentPageReadyEvent(task, total, generated);
		})).subscribeOn(Schedulers.boundedElastic()).flux();
	}

	private ServerSentEvent<AipptSseEvent<?>> contentPageReadyEvent(ContentPageTask task, int total,
			AipptSlideVO slide) {
		return event(AipptSseEventType.CONTENT_PAGE_READY,
				new AipptContentPageProgressVO(task.index(), total, slide));
	}

	private List<ContentPageTask> contentPageTasks(AipptOutlineVO outline) {
		List<ContentPageTask> tasks = new ArrayList<>();
		int index = 1;
		for (AipptOutlineSectionVO section : outline.getSections()) {
			for (AipptOutlinePageVO page : section.getPages()) {
				tasks.add(new ContentPageTask(index++, section, page));
			}
		}
		return tasks;
	}

	private String pageOutline(AipptOutlineSectionVO section, AipptOutlinePageVO page) {
		StringBuilder markdown = new StringBuilder("## ").append(section.getTitle()).append(StrUtil.LF);
		if (StrUtil.isNotBlank(section.getDescription())) {
			markdown.append("> ").append(section.getDescription()).append(StrUtil.LF);
		}
		markdown.append("### ").append(page.getTitle()).append(StrUtil.LF);
		page.getPoints().forEach(point -> markdown.append("- ").append(point).append(StrUtil.LF));
		return markdown.toString();
	}

	private record ContentPageTask(int index, AipptOutlineSectionVO section, AipptOutlinePageVO page) {
	}

	private ServerSentEvent<AipptSseEvent<?>> errorEvent(Throwable error) {
		AipptErrorVO data;
		if (error instanceof AipptStateConflictException) {
			data = new AipptErrorVO("STATE_CONFLICT", "项目或模板状态已变化");
		}
		else if (error instanceof AipptNotFoundException) {
			data = new AipptErrorVO("NOT_FOUND", "项目、模板或提示词不存在");
		}
		else if (error instanceof AccessDeniedException) {
			data = new AipptErrorVO("FORBIDDEN", "无权操作该演示文稿项目");
		}
		else if (error instanceof AipptBadRequestException) {
			String code = error.getMessage() != null && error.getMessage().startsWith("生成的")
					? "INVALID_MODEL_OUTPUT" : "INVALID_REQUEST";
			data = new AipptErrorVO(code, safeBadRequestMessage(error.getMessage()));
		}
		else if (error instanceof AipptDataException) {
			data = new AipptErrorVO("DATA_ERROR", "项目数据异常，无法继续生成");
		}
		else {
			StackTraceElement origin = error.getStackTrace().length == 0 ? null : error.getStackTrace()[0];
			log.error("AIPPT 生成发生未分类异常，type={}, origin={}", error.getClass().getName(), origin);
			data = new AipptErrorVO("GENERATION_FAILED", "生成失败，请检查模型配置和输入内容");
		}
		return event(AipptSseEventType.ERROR, data);
	}

	private String safeBadRequestMessage(String message) {
		if (StrUtil.isNotBlank(message) && (message.startsWith("生成的")
				|| message.equals("生成模型必须与项目已保存模型一致"))) {
			return message;
		}
		return "生成参数或模型输出格式无效";
	}

	private ServerSentEvent<AipptSseEvent<?>> event(AipptSseEventType type, Object data) {
		return ServerSentEvent.<AipptSseEvent<?>>builder()
			.event(type.name())
			.data(AipptSseEvent.of(type, data))
			.build();
	}

}
